package com.sabil.qnow.data.call

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.sabil.qnow.data.demo.DemoMode
import com.sabil.qnow.data.firebase.observe
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

enum class CallStatus { RINGING, ACCEPTED, ENDED, DECLINED, MISSED }

data class CallInfo(
    val id: String,
    val businessId: String,
    val tokenId: String,
    val customerId: String,
    val shopName: String,
    val customerLabel: String,
    val tokenNumber: Int,
    val status: CallStatus,
    val offer: String?,
    val answer: String?,
    val createdAtMillis: Long,
    /** The customer's phone confirmed it is ringing. */
    val reachedPhone: Boolean = false,
)

data class Candidate(val sdpMid: String?, val sdpMLineIndex: Int, val sdp: String)

/**
 * Sets up shop ↔ customer voice calls through Firestore (the "who wants to talk to whom" part).
 * The voice itself goes directly between the two phones (WebRTC), so no phone numbers are ever
 * shared and nothing is recorded. Only the shop can start a call, and only to someone holding a
 * token in its queue (firestore.rules).
 */
@Singleton
class CallRepository @Inject constructor(
    private val dbProvider: Provider<FirebaseFirestore>,
    private val authProvider: Provider<FirebaseAuth>,
    private val demo: DemoMode,
) {
    private val db get() = dbProvider.get()
    private fun calls() = db.collection("calls")
    val uid: String? get() = if (demo.enabled) null else authProvider.get().currentUser?.uid

    suspend fun startCall(businessId: String, tokenId: String, customerId: String, shopName: String, customerLabel: String, tokenNumber: Int, offerSdp: String): String {
        val ref = calls().document()
        ref.set(mapOf(
            "businessId" to businessId,
            "tokenId" to tokenId,
            "customerId" to customerId,
            "callerId" to uid,
            "shopName" to shopName.take(80),
            "customerLabel" to customerLabel.take(40),
            "tokenNumber" to tokenNumber,
            "status" to CallStatus.RINGING.name,
            "offer" to offerSdp,
            "createdAt" to FieldValue.serverTimestamp(),
        )).await()
        return ref.id
    }

    suspend fun answer(callId: String, answerSdp: String) {
        calls().document(callId).update(mapOf("answer" to answerSdp, "status" to CallStatus.ACCEPTED.name)).await()
    }

    /** The customer's phone is ringing: tells the shop the call got through. */
    suspend fun markRinging(callId: String) {
        runCatching { calls().document(callId).update("ringingAt", FieldValue.serverTimestamp()).await() }
    }

    suspend fun setStatus(callId: String, status: CallStatus) {
        runCatching { calls().document(callId).update(mapOf("status" to status.name, "endedAt" to FieldValue.serverTimestamp())).await() }
    }

    fun observeCall(callId: String): Flow<CallInfo?> =
        calls().document(callId).observe().map { it?.let(::toCall) }

    /** Calls ringing for this customer right now (two equality filters: no extra index needed). */
    fun observeIncoming(): Flow<List<CallInfo>> {
        val me = uid ?: return emptyFlow()
        return observeIncomingFor(me)
    }

    /**
     * Every call the shop made to this customer about one token (two equality filters: no extra
     * index). Lets the customer see a call they missed, and whether it ever reached their phone.
     */
    fun observeCallsForToken(tokenId: String): Flow<List<CallInfo>> {
        val me = uid ?: return kotlinx.coroutines.flow.flowOf(emptyList())
        return calls().whereEqualTo("customerId", me).whereEqualTo("tokenId", tokenId)
            .observe().map { snap -> snap.documents.mapNotNull(::toCall).sortedByDescending { it.createdAtMillis } }
    }

    fun observeIncomingFor(me: String): Flow<List<CallInfo>> =
        calls().whereEqualTo("customerId", me).whereEqualTo("status", CallStatus.RINGING.name)
            .observe().map { snap -> snap.documents.mapNotNull(::toCall) }

    /** The signed-in user's id, following sign-in and sign-out. Null in demo mode or when signed out. */
    fun observeUid(): Flow<String?> = callbackFlow {
        if (demo.enabled) { trySend(null); awaitClose { }; return@callbackFlow }
        val auth = authProvider.get()
        val l = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.uid) }
        auth.addAuthStateListener(l)
        awaitClose { auth.removeAuthStateListener(l) }
    }

    suspend fun addCandidate(callId: String, fromCaller: Boolean, c: Candidate) {
        calls().document(callId).collection(if (fromCaller) "callerCandidates" else "calleeCandidates")
            .add(mapOf("sdpMid" to c.sdpMid, "sdpMLineIndex" to c.sdpMLineIndex, "sdp" to c.sdp)).await()
    }

    /** New ICE candidates from the other phone. */
    fun observeCandidates(callId: String, fromCaller: Boolean): Flow<Candidate> = callbackFlow {
        val reg = calls().document(callId).collection(if (fromCaller) "callerCandidates" else "calleeCandidates")
            .addSnapshotListener { snap, _ ->
                snap?.documentChanges?.filter { it.type == DocumentChange.Type.ADDED }?.forEach { ch ->
                    val d = ch.document
                    trySend(Candidate(d.getString("sdpMid"), (d.getLong("sdpMLineIndex") ?: 0).toInt(), d.getString("sdp").orEmpty()))
                }
            }
        awaitClose { reg.remove() }
    }

    private fun toCall(d: com.google.firebase.firestore.DocumentSnapshot): CallInfo? {
        if (!d.exists()) return null
        return CallInfo(
            id = d.id,
            businessId = d.getString("businessId").orEmpty(),
            tokenId = d.getString("tokenId").orEmpty(),
            customerId = d.getString("customerId").orEmpty(),
            shopName = d.getString("shopName").orEmpty(),
            customerLabel = d.getString("customerLabel").orEmpty(),
            tokenNumber = (d.getLong("tokenNumber") ?: 0).toInt(),
            status = CallStatus.entries.firstOrNull { it.name == d.getString("status") } ?: CallStatus.ENDED,
            offer = d.getString("offer"),
            answer = d.getString("answer"),
            createdAtMillis = d.getTimestamp("createdAt")?.toDate()?.time ?: System.currentTimeMillis(),
            reachedPhone = d.contains("ringingAt"),
        )
    }
}
