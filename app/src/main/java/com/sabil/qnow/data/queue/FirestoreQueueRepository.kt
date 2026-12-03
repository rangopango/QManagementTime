package com.sabil.qnow.data.queue

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Transaction
import com.sabil.qnow.data.firebase.Paths
import com.sabil.qnow.data.firebase.business
import com.sabil.qnow.data.firebase.observe
import com.sabil.qnow.data.firebase.timestampOf
import com.sabil.qnow.data.firebase.toBusiness
import com.sabil.qnow.data.firebase.toHolder
import com.sabil.qnow.data.firebase.toMyTokenRef
import com.sabil.qnow.data.firebase.toToken
import com.sabil.qnow.domain.model.Business
import com.sabil.qnow.domain.model.BusinessStatus
import com.sabil.qnow.domain.model.MyTokenRef
import com.sabil.qnow.domain.model.QueueToken
import com.sabil.qnow.domain.model.Service
import com.sabil.qnow.domain.model.Staff
import com.sabil.qnow.domain.model.TokenHolder
import com.sabil.qnow.domain.model.TokenSource
import com.sabil.qnow.domain.model.TokenStatus
import com.sabil.qnow.domain.queue.DayKey
import com.sabil.qnow.domain.repository.AlreadyInQueueException
import com.sabil.qnow.domain.repository.BusinessNotOpenException
import com.sabil.qnow.domain.repository.SlotTakenException
import com.sabil.qnow.domain.queue.BookingSlots
import com.sabil.qnow.domain.repository.QueueRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FirestoreQueueRepository @Inject constructor(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
) : QueueRepository {

    private fun uid() = auth.currentUser?.uid ?: error("Not signed in")
    private fun tokens(businessId: String) = db.business(businessId).collection(Paths.TOKENS)
    private fun holders(businessId: String) = db.business(businessId).collection(Paths.HOLDERS)
    private fun me() = db.collection(Paths.USERS).document(uid())

    private val activeStatuses = listOf(TokenStatus.WAITING.name, TokenStatus.SERVING.name, TokenStatus.GRACE.name)

    override fun observeLiveQueue(businessId: String, dayKey: Long): Flow<List<QueueToken>> =
        tokens(businessId)
            .whereEqualTo("dayKey", dayKey)
            .whereIn("status", activeStatuses)
            .orderBy("number")
            .observe()
            .map { snap -> snap.documents.mapNotNull { it.toToken(businessId) } }

    override fun observeToken(businessId: String, tokenId: String): Flow<QueueToken?> =
        tokens(businessId).document(tokenId).observe().map { it?.toToken(businessId) }

    override fun observeMyTokens(): Flow<List<MyTokenRef>> =
        me().collection(Paths.MY_TOKENS)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(20)
            .observe()
            .map { snap -> snap.documents.mapNotNull { it.toMyTokenRef() } }

    /**
     * Reads the business's counter and writes the next number in one transaction. Firestore
     * retries the whole thing if someone else booked in between, and the token's document id
     * is "{day}-{number}", so a duplicate number can't be written even by a modified client
     * (firestore.rules checks the counter and the id together).
     */
    override suspend fun bookToken(business: Business, service: Service?, forName: String?, staff: Staff?): MyTokenRef {
        val uid = uid()
        val label = (forName?.trim()?.takeIf { it.isNotBlank() }
            ?: auth.currentUser?.displayName?.substringBefore(' ')?.takeIf { it.isNotBlank() }
            ?: "App customer").take(40)
        val bizRef = db.business(business.id)
        val lockRef = me().collection(Paths.ACTIVE_TOKENS).document(business.id)

        val ref = db.runTransaction { tx ->
            val biz = tx.get(bizRef).toBusiness() ?: throw BusinessNotOpenException()
            if (biz.status == BusinessStatus.CLOSED) throw BusinessNotOpenException()
            val lock = tx.get(lockRef)
            lock.getString("tokenId")?.let { heldId ->
                val held = tx.get(tokens(business.id).document(heldId)).toToken(business.id)
                // A token left "waiting" from an earlier day is over and doesn't block today.
                val today = DayKey.of(System.currentTimeMillis(), biz.utcOffsetMinutes)
                if (held != null && held.status.isActive && held.dayKey >= today) throw AlreadyInQueueException()
            }
            val created = issue(tx, biz, service, TokenSource.APP, staff)
            tx.set(holders(business.id).document(created.id), mapOf(
                "customerId" to uid,
                "label" to label,
                "dayKey" to created.dayKey,
            ))
            tx.set(lockRef, mapOf("tokenId" to created.id))
            tx.set(me().collection(Paths.MY_TOKENS).document("${business.id}_${created.id}"), mapOf(
                "businessId" to business.id,
                "tokenId" to created.id,
                "number" to created.number,
                "businessName" to biz.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "reviewed" to false,
            ))
            MyTokenRef(business.id, created.id, created.number, biz.name, System.currentTimeMillis(), false)
        }.await()
        return ref
    }

    private data class Issued(val id: String, val number: Int, val dayKey: Long)

    private fun issue(tx: Transaction, biz: Business, service: Service?, source: TokenSource, staff: Staff?): Issued {
        val dayKey = DayKey.of(System.currentTimeMillis(), biz.utcOffsetMinutes)
        val number = if (biz.queue.dayKey == dayKey) biz.queue.lastNumber + 1 else 1
        val id = DayKey.tokenId(dayKey, number)
        // Only a worker who still works here can be asked for.
        val worker = staff?.takeIf { s -> biz.staff.any { it.id == s.id } }
        tx.update(db.business(biz.id), "queue", mapOf("dayKey" to dayKey, "lastNumber" to number))
        tx.set(tokens(biz.id).document(id), mapOf(
            "dayKey" to dayKey,
            "number" to number,
            "status" to TokenStatus.WAITING.name,
            "serviceId" to service?.id,
            "serviceName" to service?.name,
            "durationMinutes" to (service?.durationMinutes ?: biz.averageServiceMinutes),
            "price" to (service?.price ?: 0.0),
            "staffId" to worker?.id,
            "staffName" to worker?.name,
            "source" to source.name,
            "createdAt" to FieldValue.serverTimestamp(),
        ))
        return Issued(id, number, dayKey)
    }

    /**
     * Takes the first free "seat" for that time. Seats are about half the chairs, so walk-ins
     * always keep some. The id "{day}-b{minute}-{seat}" means a seat can't be booked twice.
     */
    override suspend fun bookAhead(business: Business, service: Service?, dayKey: Long, startMinute: Int, forName: String?, staff: Staff?): MyTokenRef {
        val uid = uid()
        val label = (forName?.trim()?.takeIf { it.isNotBlank() }
            ?: auth.currentUser?.displayName?.substringBefore(' ')?.takeIf { it.isNotBlank() }
            ?: "App customer").take(40)
        val duration = service?.durationMinutes ?: business.averageServiceMinutes
        val dayTokens = tokensOn(business.id, dayKey)
        val seat = BookingSlots.freeSeat(dayTokens, business, startMinute, duration) ?: throw SlotTakenException()
        // A time and seat booked before and freed again gets the next "-n" id.
        val attempt = BookingSlots.nextAttempt(dayTokens, startMinute, seat)
        val id = BookingSlots.bookingId(dayKey, startMinute, seat, attempt)
        val worker = staff?.takeIf { s -> business.staff.any { it.id == s.id } }
        // The shop says yes first, unless it accepts bookings automatically.
        val status = if (business.autoAccept) TokenStatus.WAITING else TokenStatus.REQUESTED
        db.runTransaction { tx ->
            val ref = tokens(business.id).document(id)
            if (tx.get(ref).exists()) throw SlotTakenException()
            tx.set(ref, buildMap {
                put("dayKey", dayKey)
                put("number", 0)
                put("status", status.name)
                put("serviceId", service?.id)
                put("serviceName", service?.name)
                put("durationMinutes", duration)
                put("price", service?.price ?: 0.0)
                put("staffId", worker?.id)
                put("staffName", worker?.name)
                put("source", TokenSource.BOOKING.name)
                put("createdAt", FieldValue.serverTimestamp())
                put("bookedFor", startMinute)
                put("seat", seat)
                if (attempt > 0) put("attempt", attempt)
            })
            tx.set(holders(business.id).document(id), mapOf("customerId" to uid, "label" to label, "dayKey" to dayKey))
            tx.set(me().collection(Paths.MY_TOKENS).document("${business.id}_$id"), mapOf(
                "businessId" to business.id,
                "tokenId" to id,
                "number" to 0,
                "businessName" to business.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "reviewed" to false,
                "dayKey" to dayKey,
                "bookedFor" to startMinute,
            ))
        }.await()
        return MyTokenRef(business.id, id, 0, business.name, System.currentTimeMillis(), false, dayKey, startMinute)
    }

    override suspend fun tokensOn(businessId: String, dayKey: Long): List<QueueToken> =
        tokens(businessId).whereEqualTo("dayKey", dayKey).get().await().documents.mapNotNull { it.toToken(businessId) }

    /** One range filter only (no extra index); bookings are picked out on the phone. */
    override fun observeBookings(businessId: String, fromDayKey: Long): Flow<List<QueueToken>> =
        tokens(businessId).whereGreaterThanOrEqualTo("dayKey", fromDayKey).observe()
            .map { snap -> snap.documents.mapNotNull { it.toToken(businessId) }.filter { it.isBooking } }

    override fun observeHoldersFrom(businessId: String, fromDayKey: Long): Flow<Map<String, TokenHolder>> =
        holders(businessId).whereGreaterThanOrEqualTo("dayKey", fromDayKey).observe()
            .map { snap -> snap.documents.associate { it.id to it.toHolder() } }

    override suspend fun cancelToken(businessId: String, tokenId: String) {
        tokens(businessId).document(tokenId).update(mapOf(
            "status" to TokenStatus.CANCELLED.name,
            "completedAt" to FieldValue.serverTimestamp(),
        )).await()
    }

    override suspend fun comeEarly(businessId: String, tokenId: String) {
        tokens(businessId).document(tokenId).update("earlyFrom", FieldValue.serverTimestamp()).await()
    }

    override suspend fun approveBooking(businessId: String, tokenId: String) {
        tokens(businessId).document(tokenId).update(mapOf(
            "status" to TokenStatus.WAITING.name,
            "confirmedAt" to FieldValue.serverTimestamp(),
        )).await()
    }

    override suspend fun declineBooking(businessId: String, tokenId: String, reason: com.sabil.qnow.domain.model.DeclineReason) {
        tokens(businessId).document(tokenId).update(mapOf(
            "status" to TokenStatus.DECLINED.name,
            "declineReason" to reason.name,
            "completedAt" to FieldValue.serverTimestamp(),
        )).await()
    }

    override suspend fun checkIn(businessId: String, tokenId: String) {
        tokens(businessId).document(tokenId).update("arrivedAt", FieldValue.serverTimestamp()).await()
    }

    override suspend fun markVisitDone(businessId: String, tokenId: String) {
        me().collection(Paths.MY_TOKENS).document("${businessId}_$tokenId").update("done", true).await()
    }

    /** Two equality filters only, so Firestore needs no extra index. */
    override fun observeVisitCount(businessId: String): Flow<Int> =
        me().collection(Paths.MY_TOKENS)
            .whereEqualTo("businessId", businessId)
            .whereEqualTo("done", true)
            .observe()
            .map { it.size() }

    override fun observeHolders(businessId: String, dayKey: Long): Flow<Map<String, TokenHolder>> =
        holders(businessId).whereEqualTo("dayKey", dayKey).observe()
            .map { snap -> snap.documents.associate { it.id to it.toHolder() } }

    override fun observeHistory(businessId: String, fromDayKey: Long): Flow<List<QueueToken>> =
        tokens(businessId)
            .whereGreaterThanOrEqualTo("dayKey", fromDayKey)
            .observe()
            .map { snap -> snap.documents.mapNotNull { it.toToken(businessId) } }

    override suspend fun addWalkIn(business: Business, service: Service?, label: String, staff: Staff?): Int =
        db.runTransaction { tx ->
            val biz = tx.get(db.business(business.id)).toBusiness() ?: error("Business not found")
            val issued = issue(tx, biz, service, TokenSource.WALK_IN, staff)
            tx.set(holders(business.id).document(issued.id), mapOf(
                "customerId" to null,
                "label" to label.trim().ifBlank { "Walk-in" }.take(40),
                "dayKey" to issued.dayKey,
            ))
            issued.number
        }.await()

    override suspend fun complete(businessId: String, tokenId: String, next: QueueToken?, paidBy: com.sabil.qnow.domain.model.PaidBy?, doneBy: Staff?) {
        db.runBatch { b ->
            b.update(tokens(businessId).document(tokenId), buildMap<String, Any?> {
                put("status", TokenStatus.DONE.name)
                put("completedAt", FieldValue.serverTimestamp())
                put("paidBy", paidBy?.name)
                // The barber who actually did it (each barber's own count and money in Summary).
                if (doneBy != null) { put("staffId", doneBy.id); put("staffName", doneBy.name) }
            })
            if (next != null) b.update(tokens(businessId).document(next.id), serving())
        }.await()
    }

    override suspend fun callNext(businessId: String, tokens: List<QueueToken>) {
        if (tokens.isEmpty()) return
        val collection = tokens(businessId)
        db.runBatch { b -> tokens.forEach { b.update(collection.document(it.id), serving()) } }.await()
    }

    private fun serving() = mapOf(
        "status" to TokenStatus.SERVING.name,
        "calledAt" to FieldValue.serverTimestamp(),
        "graceEndsAt" to null,
    )

    override suspend fun startGrace(business: Business, tokenId: String) {
        val ends = System.currentTimeMillis() + business.graceMinutes * 60_000L
        tokens(business.id).document(tokenId).update(mapOf(
            "status" to TokenStatus.GRACE.name,
            "graceEndsAt" to timestampOf(ends),
        )).await()
    }

    override suspend fun markArrived(businessId: String, tokenId: String) {
        tokens(businessId).document(tokenId).update(serving()).await()
    }

    override suspend fun markNoShow(businessId: String, tokenId: String) {
        tokens(businessId).document(tokenId).update(mapOf(
            "status" to TokenStatus.NO_SHOW.name,
            "completedAt" to FieldValue.serverTimestamp(),
        )).await()
    }
}
