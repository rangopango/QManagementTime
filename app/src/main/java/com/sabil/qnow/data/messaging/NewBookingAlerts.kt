package com.sabil.qnow.data.messaging

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.sabil.qnow.MainActivity
import com.sabil.qnow.R
import com.sabil.qnow.data.call.CallRepository
import com.sabil.qnow.domain.model.QueueToken
import com.sabil.qnow.domain.model.TokenHolder
import com.sabil.qnow.domain.model.TokenSource
import com.sabil.qnow.domain.model.TokenStatus
import com.sabil.qnow.domain.model.clockTime
import com.sabil.qnow.domain.queue.DayKey
import com.sabil.qnow.domain.repository.BusinessRepository
import com.sabil.qnow.domain.repository.QueueRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * On the shop's own phone or tablet: rings a notification whenever a customer books, either a
 * token for now ("🎟️ New token #8") or a time for later ("📅 New booking Tue 3 Dec, 10:30 AM").
 * Walk-ins the shop adds itself don't ring. Works while QNow is running on the shop's device
 * (no paid push server), which is normally all day since the queue screen stays open.
 */
@Singleton
class NewBookingAlerts @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val calls: CallRepository,
    private val businesses: BusinessRepository,
    private val queue: QueueRepository,
    private val announcer: com.sabil.qnow.data.local.Announcer,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    @Volatile private var latestHolders: Map<String, TokenHolder> = emptyMap()
    private val earlyTold = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    @OptIn(ExperimentalCoroutinesApi::class)
    @Synchronized
    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            var known: MutableSet<String>? = null
            calls.observeUid().distinctUntilChanged()
                .flatMapLatest { uid ->
                    known = null
                    if (uid == null) emptyFlow() else businesses.observeBusiness(uid)
                }
                // Only shops: a customer has no business document, so nothing more is read.
                .map { biz -> biz?.let { it.id to DayKey.of(System.currentTimeMillis(), it.utcOffsetMinutes) } }
                .distinctUntilChanged()
                .flatMapLatest { key ->
                    known = null
                    if (key == null) emptyFlow()
                    else combine(queue.observeHistory(key.first, key.second), queue.observeHoldersFrom(key.first, key.second)) { t, h -> t to h }
                }
                .retryWhen { e, _ -> Log.w(TAG, "New-booking watch failed, retrying", e); delay(10_000); known = null; true }
                .collect { (tokens, holders) ->
                    latestHolders = holders
                    val seen = known
                    if (seen == null) {
                        // What's already there when we start isn't new.
                        known = tokens.map { it.id }.toMutableSet()
                        earlyTold.addAll(tokens.filter { it.earlyFromMillis != null }.map { it.id })
                        return@collect
                    }
                    // A booked customer tapped "I can come earlier": tell the shop.
                    tokens.filter { it.earlyFromMillis != null && it.status == TokenStatus.WAITING && earlyTold.add(it.id) }.forEach { t ->
                        showEarlyAlert(context, t, latestHolders[t.id]?.label)
                    }
                    tokens.filter { it.id !in seen }.forEach { t ->
                        seen += t.id
                        // A booking request rings too: the shop has to say yes.
                        if ((t.status == TokenStatus.WAITING && t.source != TokenSource.WALK_IN) || t.status == TokenStatus.REQUESTED) {
                            ShopRequestAlerts.markTold(context, t.id)
                            // Said out loud too, for barbers who can't read the notification.
                            if (t.status == TokenStatus.REQUESTED) announcer.sayBookingRequest()
                            // Who booked arrives a moment after the token; wait briefly for the name.
                            scope.launch {
                                repeat(6) { if (latestHolders[t.id] == null) delay(500) }
                                show(t, latestHolders[t.id])
                            }
                        }
                    }
                }
        }
    }

    private fun show(t: QueueToken, holder: TokenHolder?) = showShopAlert(context, t, holder?.label)

    private companion object {
        const val TAG = "QNowBookings"
    }
}

/**
 * The shop's notification for a new token, a new booking, or a booking request (which needs a
 * yes). Shared by the live watcher and the 15-minute background check.
 */
internal fun showShopAlert(context: Context, t: QueueToken, holderLabel: String?) {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
    val ch = NotificationChannel(SHOP_CHANNEL, "New bookings", NotificationManager.IMPORTANCE_HIGH)
        .apply { description = "When a customer books or asks for a time at your shop" }
    context.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    val who = holderLabel?.takeIf { it.isNotBlank() } ?: "A customer"
    val title: String
    var text = listOfNotNull(who, t.serviceName, t.staffName?.let { "wants $it" }).joinToString(" · ")
    if (t.bookedFor != null) {
        val d = LocalDate.ofEpochDay(t.dayKey)
        val day = "${d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())} ${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())}"
        if (t.status == TokenStatus.REQUESTED) {
            title = "🙋 Booking request · $day, ${clockTime(t.bookedFor)}"
            text += ". Tap to approve."
        } else {
            title = "🗓️ New booking · $day, ${clockTime(t.bookedFor)}"
        }
    } else {
        title = "🎟️ New token #${t.number}"
    }
    val open = PendingIntent.getActivity(
        context, 7001,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    val n = NotificationCompat.Builder(context, SHOP_CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(ContextCompat.getColor(context, R.color.brand_primary))
        .setContentTitle(title)
        .setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_EVENT)
        .setAutoCancel(true)
        .setContentIntent(open)
        .build()
    @Suppress("MissingPermission")
    NotificationManagerCompat.from(context).notify("booking/${t.id}", 2, n)
}

/** "🙋 Rahul (booked 8:00) can come now": the shop can call them in if a chair is free. */
internal fun showEarlyAlert(context: Context, t: QueueToken, holderLabel: String?) {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
    val who = holderLabel?.takeIf { it.isNotBlank() } ?: "A customer"
    val text = "Booked for ${clockTime(t.bookedFor ?: 0)}. If a chair is free, call them in early."
    val open = PendingIntent.getActivity(
        context, 7002,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    val n = NotificationCompat.Builder(context, SHOP_CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(ContextCompat.getColor(context, R.color.brand_primary))
        .setContentTitle("🙋 $who can come now")
        .setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .setContentIntent(open)
        .build()
    @Suppress("MissingPermission")
    NotificationManagerCompat.from(context).notify("early/${t.id}", 3, n)
}

private const val SHOP_CHANNEL = "new_bookings"
