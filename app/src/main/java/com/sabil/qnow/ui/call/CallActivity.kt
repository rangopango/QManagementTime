package com.sabil.qnow.ui.call

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabil.qnow.data.call.CallPhase
import com.sabil.qnow.data.call.CallRepository
import com.sabil.qnow.data.call.CallSession
import com.sabil.qnow.data.call.CallStatus
import com.sabil.qnow.ui.i18n.Text
import com.sabil.qnow.ui.theme.QNowTheme
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CallViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    val repo: CallRepository,
) : ViewModel() {
    var session: CallSession? = null
        private set

    fun start(isCaller: Boolean): CallSession = session ?: CallSession(context, repo, isCaller).also { session = it }

    override fun onCleared() {
        session?.hangUp()
        super.onCleared()
    }
}

/**
 * Full-screen voice call between a shop and a customer. Shops start calls from their queue;
 * customers get a ringing alert and answer here. No phone numbers are involved.
 */
@AndroidEntryPoint
class CallActivity : ComponentActivity() {
    private val vm: CallViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Show over the lock screen and wake the screen for an incoming call.
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val isCaller = intent.getStringExtra(EXTRA_ROLE) == ROLE_CALLER
        val incomingId = intent.getStringExtra(EXTRA_CALL_ID)
        incomingId?.let { NotificationManagerCompat.from(this).cancel("call/$it", 1) }

        // Declined straight from the notification.
        if (!isCaller && incomingId != null && intent.getBooleanExtra(EXTRA_DECLINE, false)) {
            com.sabil.qnow.data.call.IncomingRinger.stop()
            declineCall(vm.repo, incomingId)
            finish(); return
        }

        val session = vm.start(isCaller)
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val number = intent.getIntExtra(EXTRA_NUMBER, 0)

        setContent {
            QNowTheme {
                val phase by session.phase.collectAsStateWithLifecycle()
                val reached by session.reached.collectAsStateWithLifecycle()
                // Shop side: if the customer's phone hasn't rung after a few seconds, say so.
                var waitedLong by remember { mutableStateOf(false) }
                LaunchedEffect(phase) { if (phase == CallPhase.RINGING) { delay(8_000); waitedLong = true } }
                var answered by remember { mutableStateOf(isCaller || intent.getBooleanExtra(EXTRA_AUTO_ANSWER, false)) }
                var started by remember { mutableStateOf(false) }
                var muted by remember { mutableStateOf(false) }
                var speaker by remember { mutableStateOf(false) }

                val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
                    if (!ok) {
                        Toast.makeText(this, "QNow needs the microphone to make calls.", Toast.LENGTH_LONG).show()
                        if (!isCaller && incomingId != null) session.hangUp(CallStatus.DECLINED)
                        finish()
                    } else begin(session, isCaller, incomingId).also { started = true }
                }
                fun go() {
                    stopRinging()
                    if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        begin(session, isCaller, incomingId); started = true
                    } else mic.launch(Manifest.permission.RECORD_AUDIO)
                }
                LaunchedEffect(answered) { if (answered && !started) go() }
                // Customer side: the phone rings (from the background watcher) until they answer.
                // Shop side: a "tring-tring" ringback tone while the customer's phone is ringing.
                LaunchedEffect(phase) {
                    if (isCaller && (phase == CallPhase.STARTING || phase == CallPhase.RINGING)) startRingback() else stopRingback()
                }
                // Incoming call cancelled by the shop before it was answered.
                if (!isCaller && incomingId != null && !answered) {
                    val callFlow = remember(incomingId) { vm.repo.observeCall(incomingId) }
                    val call by callFlow.collectAsStateWithLifecycle(null)
                    LaunchedEffect(call?.status) {
                        if (call != null && call?.status != CallStatus.RINGING) { stopRinging(); finish() }
                    }
                }
                LaunchedEffect(phase) {
                    if (phase == CallPhase.ENDED || phase == CallPhase.FAILED) {
                        stopRinging()
                        if (phase == CallPhase.FAILED) Toast.makeText(this@CallActivity, "Call couldn't connect. Try again in a moment.", Toast.LENGTH_LONG).show()
                        delay(1200); finish()
                    }
                }

                CallScreen(
                    isCaller = isCaller, title = title, number = number, phase = phase, answered = answered,
                    reached = reached, notReached = isCaller && phase == CallPhase.RINGING && !reached && waitedLong,
                    muted = muted, speaker = speaker,
                    onAnswer = { answered = true },
                    onDecline = { stopRinging(); session.hangUp(CallStatus.DECLINED); if (!started) { declineCall(vm.repo, incomingId); finish() } },
                    onHangUp = { session.hangUp(CallStatus.ENDED); finish() },
                    onMute = { muted = !muted; session.setMuted(muted) },
                    onSpeaker = { speaker = !speaker; session.setSpeaker(speaker) },
                )
            }
        }
    }

    /** A newer call arrived while this screen showed an older, unanswered one: show the new one. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (CallSession.busy || intent.getStringExtra(EXTRA_CALL_ID) == this.intent.getStringExtra(EXTRA_CALL_ID)) return
        finish()
        startActivity(intent)
    }

    private fun begin(session: CallSession, isCaller: Boolean, incomingId: String?) {
        if (isCaller) {
            session.call(
                businessId = intent.getStringExtra(EXTRA_BUSINESS).orEmpty(),
                tokenId = intent.getStringExtra(EXTRA_TOKEN).orEmpty(),
                customerId = intent.getStringExtra(EXTRA_CUSTOMER).orEmpty(),
                shopName = intent.getStringExtra(EXTRA_SHOP).orEmpty(),
                customerLabel = intent.getStringExtra(EXTRA_TITLE).orEmpty(),
                tokenNumber = intent.getIntExtra(EXTRA_NUMBER, 0),
            )
        } else if (incomingId != null) {
            session.answer(incomingId)
        }
    }

    /** Stops the customer's ringtone (played by [IncomingRinger]) once they act on the call. */
    private fun stopRinging() { com.sabil.qnow.data.call.IncomingRinger.stop() }

    private var ringback: android.media.ToneGenerator? = null

    private fun startRingback() {
        if (ringback != null) return
        ringback = runCatching { android.media.ToneGenerator(android.media.AudioManager.STREAM_VOICE_CALL, 80) }.getOrNull()
        ringback?.startTone(android.media.ToneGenerator.TONE_SUP_RINGTONE)
    }

    private fun stopRingback() {
        runCatching { ringback?.stopTone(); ringback?.release() }
        ringback = null
    }

    override fun onDestroy() {
        stopRingback()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_ROLE = "role"
        const val ROLE_CALLER = "caller"
        const val ROLE_CALLEE = "callee"
        const val EXTRA_CALL_ID = "callId"
        const val EXTRA_AUTO_ANSWER = "autoAnswer"
        const val EXTRA_DECLINE = "decline"
        const val EXTRA_TITLE = "title"
        const val EXTRA_NUMBER = "number"
        const val EXTRA_BUSINESS = "businessId"
        const val EXTRA_TOKEN = "tokenId"
        const val EXTRA_CUSTOMER = "customerId"
        const val EXTRA_SHOP = "shop"

        /** Shop side: call the customer holding [tokenId]. */
        fun callCustomer(context: Context, businessId: String, tokenId: String, customerId: String, shopName: String, customerLabel: String, number: Int) {
            // One call at a time: a second tap must not ring the customer again.
            if (CallSession.busy) {
                Toast.makeText(context, "You're already on a call. End it first.", Toast.LENGTH_SHORT).show()
                return
            }
            context.startActivity(
                Intent(context, CallActivity::class.java)
                    .putExtra(EXTRA_ROLE, ROLE_CALLER)
                    .putExtra(EXTRA_BUSINESS, businessId).putExtra(EXTRA_TOKEN, tokenId).putExtra(EXTRA_CUSTOMER, customerId)
                    .putExtra(EXTRA_SHOP, shopName).putExtra(EXTRA_TITLE, customerLabel).putExtra(EXTRA_NUMBER, number),
            )
        }
    }
}

/** Runs on its own scope so it finishes even though the screen closes straight away. */
private fun declineCall(repo: CallRepository, callId: String?) {
    if (callId == null) return
    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { repo.setStatus(callId, CallStatus.DECLINED) }
}

@Composable
private fun CallScreen(
    isCaller: Boolean, title: String, number: Int, phase: CallPhase, answered: Boolean,
    reached: Boolean, notReached: Boolean,
    muted: Boolean, speaker: Boolean,
    onAnswer: () -> Unit, onDecline: () -> Unit, onHangUp: () -> Unit, onMute: () -> Unit, onSpeaker: () -> Unit,
) {
    var seconds by remember { mutableLongStateOf(0) }
    LaunchedEffect(phase) { if (phase == CallPhase.CONNECTED) while (true) { delay(1000); seconds++ } }
    val status = when {
        !answered -> "is calling you about token #$number"
        phase == CallPhase.STARTING || phase == CallPhase.CONNECTING -> "Connecting…"
        phase == CallPhase.RINGING && isCaller && !reached -> "Calling…"
        phase == CallPhase.RINGING -> "Ringing…"
        phase == CallPhase.CONNECTED -> "%d:%02d".format(seconds / 60, seconds % 60)
        phase == CallPhase.FAILED -> "Couldn't connect"
        else -> "Call ended"
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF0E1726)).safeDrawingPadding()) {
        Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(48.dp))
            Box(Modifier.size(120.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(if (isCaller) Icons.Rounded.Person else Icons.Rounded.Storefront, null, Modifier.size(64.dp), tint = Color.White)
            }
            Spacer(Modifier.height(24.dp))
            Text(title.ifBlank { if (isCaller) "Customer" else "Your shop" }, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            if (isCaller) Text("Token #$number", color = Color.White.copy(alpha = 0.7f), fontSize = 20.sp)
            Spacer(Modifier.height(12.dp))
            Text(status, color = Color.White.copy(alpha = 0.85f), fontSize = 20.sp, textAlign = TextAlign.Center)
            Text("QNow call · your phone number stays private", color = Color.White.copy(alpha = 0.45f), fontSize = 14.sp)
            if (notReached) {
                // The customer's phone hasn't confirmed ringing: QNow is probably closed or old there.
                Spacer(Modifier.height(20.dp))
                Row(
                    Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).background(Color(0xFFFFA000).copy(alpha = 0.22f)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("📵", fontSize = 28.sp)
                    Spacer(Modifier.size(10.dp))
                    Text(
                        "Their phone isn't ringing yet. QNow may be closed or out of date on their phone, or it has no internet.",
                        color = Color.White, fontSize = 15.sp,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            if (!answered) {
                Row(horizontalArrangement = Arrangement.spacedBy(72.dp)) {
                    RoundButton(Icons.Rounded.CallEnd, "Decline", Color(0xFFE53935), onDecline)
                    RoundButton(Icons.Rounded.Call, "Answer", Color(0xFF43A047), onAnswer)
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                    // Muted = red with a crossed-out mic, so it's clear without reading.
                    RoundButton(if (muted) Icons.Rounded.MicOff else Icons.Rounded.Mic, "Mute", if (muted) Color(0xFFE53935) else Color.White.copy(alpha = 0.15f), onMute)
                    RoundButton(Icons.Rounded.CallEnd, "End", Color(0xFFE53935), onHangUp)
                    // On = bright green with a loud-speaker icon; off = grey with a quiet one, so it reads without words.
                    RoundButton(
                        if (speaker) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeDown,
                        "Speaker",
                        if (speaker) Color(0xFF43A047) else Color.White.copy(alpha = 0.15f),
                        onSpeaker,
                    )
                }
            }
            Spacer(Modifier.height(48.dp))
        }
    }
}

@Composable
private fun RoundButton(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(76.dp).clip(CircleShape).background(color).clickable(onClickLabel = label, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, Modifier.size(36.dp), tint = Color.White) }
        Spacer(Modifier.height(8.dp))
        Text(label, color = Color.White, fontSize = 15.sp)
    }
}
