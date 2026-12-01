package com.sabil.qnow.data.call

import android.content.Context
import android.media.AudioManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule

enum class CallPhase { STARTING, RINGING, CONNECTING, CONNECTED, ENDED, FAILED }

/**
 * One voice call, phone to phone. The shop's phone is the caller, the customer's the callee.
 * Uses Google's free public STUN server to find a direct route; on some mobile networks a
 * direct route isn't possible and the call can't connect (a paid relay would fix that).
 */
class CallSession(
    private val context: Context,
    private val repo: CallRepository,
    private val isCaller: Boolean,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _phase = MutableStateFlow(CallPhase.STARTING)
    val phase: StateFlow<CallPhase> = _phase
    val callId = MutableStateFlow<String?>(null)
    /** Shop side: the customer's phone confirmed it is ringing. */
    private val _reached = MutableStateFlow(false)
    val reached: StateFlow<Boolean> = _reached

    private var factory: PeerConnectionFactory? = null
    private var pc: PeerConnection? = null
    private var track: AudioTrack? = null
    private val audio = context.getSystemService(AudioManager::class.java)
    private val pendingLocal = mutableListOf<IceCandidate>()

    private fun setup() {
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(context.applicationContext).createInitializationOptions())
        val adm = JavaAudioDeviceModule.builder(context.applicationContext)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .createAudioDeviceModule()
        val f = PeerConnectionFactory.builder().setAudioDeviceModule(adm).createPeerConnectionFactory()
        factory = f
        val ice = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
        )
        val config = PeerConnection.RTCConfiguration(ice).apply { sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN }
        pc = f.createPeerConnection(config, object : PeerConnection.Observer {
            override fun onIceCandidate(c: IceCandidate) {
                val id = callId.value
                if (id == null) synchronized(pendingLocal) { pendingLocal += c }
                else scope.launch { runCatching { repo.addCandidate(id, isCaller, Candidate(c.sdpMid, c.sdpMLineIndex, c.sdp)) } }
            }
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) {
                when (state) {
                    PeerConnection.IceConnectionState.CONNECTED, PeerConnection.IceConnectionState.COMPLETED -> _phase.value = CallPhase.CONNECTED
                    PeerConnection.IceConnectionState.FAILED -> if (_phase.value != CallPhase.ENDED) _phase.value = CallPhase.FAILED
                    else -> Unit
                }
            }
            override fun onSignalingChange(s: PeerConnection.SignalingState) = Unit
            override fun onIceConnectionReceivingChange(b: Boolean) = Unit
            override fun onIceGatheringChange(s: PeerConnection.IceGatheringState) = Unit
            override fun onIceCandidatesRemoved(c: Array<out IceCandidate>) = Unit
            override fun onAddStream(s: MediaStream) = Unit
            override fun onRemoveStream(s: MediaStream) = Unit
            override fun onDataChannel(d: DataChannel) = Unit
            override fun onRenegotiationNeeded() = Unit
            override fun onAddTrack(r: RtpReceiver, s: Array<out MediaStream>) = Unit
        })
        val source = f.createAudioSource(MediaConstraints())
        track = f.createAudioTrack("qnow-audio", source).also { pc?.addTrack(it, listOf("qnow")) }
        audio.mode = AudioManager.MODE_IN_COMMUNICATION
        audio.isSpeakerphoneOn = false
    }

    /** Shop side: ring the customer. */
    fun call(businessId: String, tokenId: String, customerId: String, shopName: String, customerLabel: String, tokenNumber: Int) = scope.launch {
        current = this@CallSession
        runCatching {
            setup()
            val offer = createSdp(offer = true)
            setLocal(offer)
            val id = kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                repo.startCall(businessId, tokenId, customerId, shopName, customerLabel, tokenNumber, offer.description)
            }
            callId.value = id
            // Hung up while the call was still being set up: don't leave it ringing on the customer's phone.
            if (_phase.value == CallPhase.ENDED) { repo.setStatus(id, CallStatus.ENDED); return@launch }
            flushPending(id)
            _phase.value = CallPhase.RINGING
            launch { repo.observeCandidates(id, fromCaller = false).collect(::addRemote) }
            launch {
                repo.observeCall(id).collect { c ->
                    if (c?.reachedPhone == true) _reached.value = true
                    when (c?.status) {
                        CallStatus.ACCEPTED -> if (pc?.remoteDescription == null && c.answer != null) {
                            _phase.value = CallPhase.CONNECTING
                            setRemote(SessionDescription(SessionDescription.Type.ANSWER, c.answer))
                        }
                        CallStatus.DECLINED, CallStatus.ENDED, CallStatus.MISSED -> finish(sendStatus = null)
                        else -> Unit
                    }
                }
            }
            // Nobody answered in 45 seconds.
            launch { kotlinx.coroutines.delay(45_000); if (_phase.value == CallPhase.RINGING) finish(CallStatus.MISSED) }
        }.onFailure { _phase.value = CallPhase.FAILED }
    }

    /** Customer side: pick up. */
    fun answer(id: String) = scope.launch {
        current = this@CallSession
        runCatching {
            callId.value = id
            setup()
            val call = repo.observeCall(id).filterNotNull().first()
            if (call.status != CallStatus.RINGING || call.offer == null) { _phase.value = CallPhase.ENDED; return@launch }
            _phase.value = CallPhase.CONNECTING
            setRemote(SessionDescription(SessionDescription.Type.OFFER, call.offer))
            val answer = createSdp(offer = false)
            setLocal(answer)
            repo.answer(id, answer.description)
            flushPending(id)
            launch { repo.observeCandidates(id, fromCaller = true).collect(::addRemote) }
            launch {
                repo.observeCall(id).collect { c ->
                    if (c?.status == CallStatus.ENDED || c?.status == CallStatus.MISSED) finish(sendStatus = null)
                }
            }
        }.onFailure { _phase.value = CallPhase.FAILED }
    }

    fun setSpeaker(on: Boolean) { audio.isSpeakerphoneOn = on }
    fun setMuted(muted: Boolean) { track?.setEnabled(!muted) }

    /** Hang up (or decline). */
    fun hangUp(status: CallStatus = CallStatus.ENDED) = scope.launch { finish(status) }

    private suspend fun finish(sendStatus: CallStatus?) {
        if (_phase.value == CallPhase.ENDED) return
        _phase.value = CallPhase.ENDED
        if (current === this) current = null
        val id = callId.value
        if (sendStatus != null && id != null) repo.setStatus(id, sendStatus)
        release()
    }

    companion object {
        /** The call this phone is on right now (ringing out, connecting or talking), if any. */
        @Volatile var current: CallSession? = null
            private set

        val busy: Boolean get() = current?.phase?.value.let { it != null && it != CallPhase.ENDED && it != CallPhase.FAILED }
    }

    private fun release() {
        runCatching { pc?.close() }
        runCatching { pc?.dispose() }
        runCatching { factory?.dispose() }
        pc = null; factory = null
        audio.mode = AudioManager.MODE_NORMAL
        audio.isSpeakerphoneOn = false
        scope.cancel()
    }

    private fun flushPending(id: String) {
        val list = synchronized(pendingLocal) { pendingLocal.toList().also { pendingLocal.clear() } }
        list.forEach { c -> scope.launch { runCatching { repo.addCandidate(id, isCaller, Candidate(c.sdpMid, c.sdpMLineIndex, c.sdp)) } } }
    }

    private val pendingRemote = mutableListOf<IceCandidate>()

    /** Candidates can arrive before the other side's answer; keep them until it's set. */
    private fun addRemote(c: Candidate) {
        val ice = IceCandidate(c.sdpMid, c.sdpMLineIndex, c.sdp)
        synchronized(pendingRemote) {
            if (pc?.remoteDescription == null) { pendingRemote += ice; return }
        }
        pc?.addIceCandidate(ice)
    }

    private fun drainRemote() {
        val list = synchronized(pendingRemote) { pendingRemote.toList().also { pendingRemote.clear() } }
        list.forEach { pc?.addIceCandidate(it) }
    }

    private suspend fun createSdp(offer: Boolean): SessionDescription {
        val done = CompletableDeferred<SessionDescription>()
        val obs = object : SdpObserver {
            override fun onCreateSuccess(sdp: SessionDescription) { done.complete(sdp) }
            override fun onCreateFailure(e: String?) { done.completeExceptionally(IllegalStateException(e)) }
            override fun onSetSuccess() = Unit
            override fun onSetFailure(e: String?) = Unit
        }
        val constraints = MediaConstraints().apply { mandatory += MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true") }
        if (offer) pc!!.createOffer(obs, constraints) else pc!!.createAnswer(obs, constraints)
        return done.await()
    }

    private suspend fun setLocal(sdp: SessionDescription) = setDescription(sdp, local = true)
    private suspend fun setRemote(sdp: SessionDescription) { setDescription(sdp, local = false); drainRemote() }

    private suspend fun setDescription(sdp: SessionDescription, local: Boolean) {
        val done = CompletableDeferred<Unit>()
        val obs = object : SdpObserver {
            override fun onCreateSuccess(s: SessionDescription?) = Unit
            override fun onCreateFailure(e: String?) = Unit
            override fun onSetSuccess() { done.complete(Unit) }
            override fun onSetFailure(e: String?) { done.completeExceptionally(IllegalStateException(e)) }
        }
        if (local) pc!!.setLocalDescription(obs, sdp) else pc!!.setRemoteDescription(obs, sdp)
        done.await()
    }
}
