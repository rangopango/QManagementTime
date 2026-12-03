package com.sabil.qnow.data.messaging

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.sabil.qnow.MainActivity
import com.sabil.qnow.R
import com.sabil.qnow.data.call.CallRepository
import com.sabil.qnow.data.firebase.toToken
import com.sabil.qnow.domain.model.DeclineReason
import com.sabil.qnow.domain.model.MyTokenRef
import com.sabil.qnow.domain.model.QueueToken
import com.sabil.qnow.domain.model.TokenStatus
import com.sabil.qnow.domain.model.clockTime
import com.sabil.qnow.domain.queue.BookingSlots
import com.sabil.qnow.domain.repository.QueueRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

// ============================================================================ Shop side

/**
 * Booking requests that arrive while QNow is closed on the shop's phone: a quiet check about
 * every 15 minutes (Android decides the exact moment) rings the same "🙋 Booking request" alert.
 * Each request rings once, whether the live watcher or this check saw it first.
 */
object ShopRequestAlerts {
    private const val PREFS = "shop_request_alerts"
    private const val KEY = "told"
    private const val WORK = "shop-booking-requests"

    fun start(context: Context) {
        val work = PeriodicWorkRequestBuilder<ShopRequestWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        runCatching { WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, work) }
    }

    fun stop(context: Context) {
        runCatching { WorkManager.getInstance(context).cancelUniqueWork(WORK) }
    }

    @Synchronized
    fun markTold(context: Context, tokenId: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val told = prefs.getStringSet(KEY, emptySet()).orEmpty().toMutableList()
        if (tokenId in told) return
        told += tokenId
        // Keep the list small: the newest 300 are plenty.
        prefs.edit().putStringSet(KEY, told.takeLast(300).toSet()).apply()
    }

    fun told(context: Context, tokenId: String): Boolean =
        tokenId in context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(KEY, emptySet()).orEmpty()
}

class ShopRequestWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull() ?: return Result.success()
        val db = runCatching { FirebaseFirestore.getInstance() }.getOrNull() ?: return Result.success()
        val shop = runCatching { db.collection("businesses").document(uid).get().await() }.getOrNull()
        if (shop == null || !shop.exists()) return Result.success() // not a shop
        val offset = shop.getLong("utcOffsetMinutes")?.toInt() ?: 0
        val snap = runCatching {
            db.collection("businesses").document(uid).collection("tokens").whereEqualTo("status", TokenStatus.REQUESTED.name).get().await()
        }.getOrNull() ?: return Result.retry()
        val now = System.currentTimeMillis()
        snap.documents.mapNotNull { it.toToken(uid) }
            .filter { !ShopRequestAlerts.told(ctx, it.id) && !BookingSlots.requestExpired(it, now, offset) }
            .forEach { t ->
                val label = runCatching {
                    db.collection("businesses").document(uid).collection("holders").document(t.id).get().await().getString("label")
                }.getOrNull()
                showShopAlert(ctx, t, label)
                ShopRequestAlerts.markTold(ctx, t.id)
            }
        return Result.success()
    }
}

// ============================================================================ Customer side

/** What this phone last knew about each of its bookings, so a change rings exactly once. */
object BookingStatusStore {
    private const val PREFS = "booking_status"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun key(businessId: String, tokenId: String) = "$businessId/$tokenId"

    fun status(context: Context, businessId: String, tokenId: String): String? = prefs(context).getString("s/" + key(businessId, tokenId), null)

    fun remember(context: Context, businessId: String, tokenId: String, status: String, shop: String, dayKey: Long, minute: Int) {
        prefs(context).edit()
            .putString("s/" + key(businessId, tokenId), status)
            .putString("i/" + key(businessId, tokenId), "$dayKey|$minute|$shop")
            .apply()
    }

    fun setStatus(context: Context, businessId: String, tokenId: String, status: String) {
        prefs(context).edit().putString("s/" + key(businessId, tokenId), status).apply()
    }

    /** Requests still waiting for the shop's answer: (businessId, tokenId). */
    fun pending(context: Context): List<Pair<String, String>> =
        prefs(context).all.filter { (k, v) -> k.startsWith("s/") && v == TokenStatus.REQUESTED.name }
            .keys.mapNotNull { k -> k.removePrefix("s/").split('/').takeIf { it.size == 2 }?.let { it[0] to it[1] } }

    /** (dayKey, minute, shop name) saved with the booking, for the notification text. */
    fun info(context: Context, businessId: String, tokenId: String): Triple<Long, Int, String>? {
        val raw = prefs(context).getString("i/" + key(businessId, tokenId), null) ?: return null
        val parts = raw.split('|', limit = 3)
        if (parts.size < 3) return null
        return Triple(parts[0].toLongOrNull() ?: return null, parts[1].toIntOrNull() ?: return null, parts[2])
    }
}

/** The customer's notifications about a booking request: sent, confirmed, or kindly declined. */
object BookingNotices {
    private const val WORK = "booking-request-status"

    fun requestSent(context: Context, businessId: String, tokenId: String, shop: String, dayKey: Long, minute: Int) =
        post(context, businessId, tokenId,
            "⏳ Request sent to ${shop.removePrefix("[Bot] ")}",
            "${BookingReminders.dayText(dayKey)} at ${clockTime(minute)}. You're booked once the barber approves. We'll tell you right away.")

    fun confirmed(context: Context, businessId: String, tokenId: String, shop: String, dayKey: Long, minute: Int) =
        post(context, businessId, tokenId,
            "✅ Booking confirmed",
            "${shop.removePrefix("[Bot] ")} confirmed ${BookingReminders.dayText(dayKey)} at ${clockTime(minute)}. We'll remind you on the day.")

    fun declined(context: Context, businessId: String, tokenId: String, shop: String, dayKey: Long, minute: Int, reason: DeclineReason?) =
        post(context, businessId, tokenId,
            "🙏 ${shop.removePrefix("[Bot] ")} can't take ${clockTime(minute)}, ${BookingReminders.dayText(dayKey)}",
            (reason ?: DeclineReason.AWAY).customerText + " Tap to pick another time.")

    /** Checks every ~15 minutes while a request is open, so the answer arrives even with QNow closed. */
    fun watchInBackground(context: Context) {
        val work = PeriodicWorkRequestBuilder<BookingStatusWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        runCatching { WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, work) }
    }

    fun stopWatching(context: Context) {
        runCatching { WorkManager.getInstance(context).cancelUniqueWork(WORK) }
    }

    private fun post(context: Context, businessId: String, tokenId: String, title: String, body: String) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = PendingIntent.getActivity(
            context, ("req" + tokenId).hashCode(),
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_BUSINESS_ID, businessId)
                .putExtra(MainActivity.EXTRA_TOKEN_ID, tokenId)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, QueueNotifier.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.brand_primary))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        @Suppress("MissingPermission")
        // Same slot as the reminders for this booking: the newest message replaces the older one.
        NotificationManagerCompat.from(context).notify("booking/$businessId/$tokenId", 1, n)
    }

    /**
     * A booking's status changed from what this phone last knew: tell the customer if it's news
     * (confirmed or declined), then remember the new status. Returns true if something was said.
     */
    fun onStatus(context: Context, businessId: String, t: QueueToken, shop: String): Boolean {
        val minute = t.bookedFor ?: return false
        val before = BookingStatusStore.status(context, businessId, t.id)
        val now = t.status.name
        if (before == now) return false
        BookingStatusStore.remember(context, businessId, t.id, now, shop, t.dayKey, minute)
        if (before != TokenStatus.REQUESTED.name) return false
        when (t.status) {
            TokenStatus.WAITING -> confirmed(context, businessId, t.id, shop, t.dayKey, minute)
            TokenStatus.DECLINED -> declined(context, businessId, t.id, shop, t.dayKey, minute, t.declineReason)
            else -> return false
        }
        return true
    }
}

/** The background check behind [BookingNotices.watchInBackground]: reads only the open requests. */
class BookingStatusWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val pending = BookingStatusStore.pending(ctx)
        if (pending.isEmpty()) { BookingNotices.stopWatching(ctx); return Result.success() }
        val db = runCatching { FirebaseFirestore.getInstance() }.getOrNull() ?: return Result.success()
        pending.forEach { (biz, tokenId) ->
            val t = runCatching { db.collection("businesses").document(biz).collection("tokens").document(tokenId).get().await().toToken(biz) }.getOrNull()
                ?: return@forEach
            val shop = BookingStatusStore.info(ctx, biz, tokenId)?.third ?: "the shop"
            BookingNotices.onStatus(ctx, biz, t, shop)
        }
        if (BookingStatusStore.pending(ctx).isEmpty()) BookingNotices.stopWatching(ctx)
        return Result.success()
    }
}

/**
 * While QNow runs on a customer's phone: follows their bookings live, so "confirmed" or "can't
 * take it" arrives the moment the shop answers. The background check covers the rest.
 */
@Singleton
class BookingStatusAlerts @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val calls: CallRepository,
    private val queue: QueueRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    @Synchronized
    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            calls.observeUid().distinctUntilChanged()
                .flatMapLatest { uid -> if (uid == null) emptyFlow() else queue.observeMyTokens() }
                .map { refs ->
                    val today = com.sabil.qnow.domain.model.localDayKey()
                    refs.filter { it.bookedFor != null && (it.dayKey ?: -1) >= today }
                }
                .distinctUntilChanged()
                .flatMapLatest { refs ->
                    if (refs.isEmpty()) flowOf(emptyList())
                    else combine(refs.map { ref -> queue.observeToken(ref.businessId, ref.tokenId).map { ref to it }.catch { emit(ref to null) } }) { it.toList() }
                }
                .retryWhen { e, _ -> Log.w("QNowBookings", "Booking status watch failed, retrying", e); delay(15_000); true }
                .collect { pairs ->
                    var open = false
                    pairs.forEach { (ref: MyTokenRef, t: QueueToken?) ->
                        if (t == null) return@forEach
                        if (BookingStatusStore.status(context, ref.businessId, t.id) == null) {
                            // First time this phone sees it (e.g. booked on another phone): just remember.
                            BookingStatusStore.remember(context, ref.businessId, t.id, t.status.name, ref.businessName, t.dayKey, t.bookedFor ?: 0)
                        } else {
                            BookingNotices.onStatus(context, ref.businessId, t, ref.businessName)
                        }
                        if (t.status == TokenStatus.REQUESTED) open = true
                    }
                    if (open) BookingNotices.watchInBackground(context)
                }
        }
    }
}
