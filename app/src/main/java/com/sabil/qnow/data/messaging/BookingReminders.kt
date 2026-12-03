package com.sabil.qnow.data.messaging

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.google.firebase.firestore.FirebaseFirestore
import com.sabil.qnow.MainActivity
import com.sabil.qnow.R
import com.sabil.qnow.domain.model.MyTokenRef
import com.sabil.qnow.domain.model.clockTime
import com.sabil.qnow.domain.queue.BookingSlots
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reminders for a booking, made on the customer's own phone (free: no server push needed):
 * the evening before, the morning of the day, an hour before, and just before the time
 * ("tap I'm here"). They only ring once the shop has confirmed the booking.
 *
 * Each reminder first checks the booking is still on. If the shop cancelled it, the customer is
 * told that instead, so nobody walks to a shop for nothing.
 */
@Singleton
class BookingReminders @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    enum class Kind(val key: String) {
        /** 7 PM the evening before. */
        EVENING_BEFORE("eve"),
        /** 8 AM on the day ("☀️ Today at 4:30 PM"), for bookings from 10 AM on. */
        MORNING_OF("morning"),
        HOUR_BEFORE("hour"),
        /** 5 minutes before: "tap I'm here". */
        AT_TIME("now");

        /** When this reminder rings for a booking, or null when it doesn't apply. */
        fun at(dayKey: Long, minute: Int, utcOffsetMinutes: Int): Long? {
            val start = BookingSlots.startMillis(dayKey, minute, utcOffsetMinutes)
            return when (this) {
                EVENING_BEFORE -> BookingSlots.startMillis(dayKey - 1, 19 * 60, utcOffsetMinutes)
                MORNING_OF -> if (minute >= 10 * 60) BookingSlots.startMillis(dayKey, 8 * 60, utcOffsetMinutes) else null
                HOUR_BEFORE -> start - 60 * 60_000L
                AT_TIME -> start - 5 * 60_000L
            }
        }
    }

    /**
     * Right after booking: plan the reminders, remember the booking on this phone, and tell the
     * customer where things stand: "⏳ request sent" (the shop says yes next) or "✅ confirmed".
     */
    fun afterBooking(businessId: String, tokenId: String, shopName: String, dayKey: Long, minute: Int, utcOffsetMinutes: Int, requested: Boolean) {
        schedule(businessId, tokenId, shopName, dayKey, minute, utcOffsetMinutes)
        val status = if (requested) com.sabil.qnow.domain.model.TokenStatus.REQUESTED else com.sabil.qnow.domain.model.TokenStatus.WAITING
        BookingStatusStore.remember(context, businessId, tokenId, status.name, shopName, dayKey, minute)
        if (requested) {
            BookingNotices.requestSent(context, businessId, tokenId, shopName, dayKey, minute)
            BookingNotices.watchInBackground(context)
        } else {
            BookingNotices.confirmed(context, businessId, tokenId, shopName, dayKey, minute)
        }
    }

    /**
     * Plans the reminders for one booking. [utcOffsetMinutes] is the shop's time zone (the phone's
     * own when not known). Re-planning the same booking keeps reminders already waiting.
     * They only ring once the shop has confirmed the booking.
     */
    fun schedule(businessId: String, tokenId: String, shopName: String, dayKey: Long, minute: Int, utcOffsetMinutes: Int = phoneOffset()) {
        val now = System.currentTimeMillis()
        Kind.entries.forEach { kind ->
            val at = kind.at(dayKey, minute, utcOffsetMinutes) ?: return@forEach
            // A reminder whose moment has passed is skipped (e.g. no "evening before" for a booking tonight).
            if (at <= now) return@forEach
            val work = OneTimeWorkRequestBuilder<BookingReminderWorker>()
                .setInitialDelay(at - now, TimeUnit.MILLISECONDS)
                .setInputData(workDataOf(
                    "businessId" to businessId, "tokenId" to tokenId, "shop" to shopName,
                    "dayKey" to dayKey, "minute" to minute, "kind" to kind.key,
                ))
                .addTag(tag(businessId, tokenId))
                .build()
            runCatching {
                WorkManager.getInstance(context).enqueueUniqueWork(name(businessId, tokenId, kind), ExistingWorkPolicy.KEEP, work)
            }
        }
    }

    /** Plans reminders for every upcoming booking on this phone's list (e.g. booked on another phone). */
    fun sync(refs: List<MyTokenRef>) {
        val today = com.sabil.qnow.domain.model.localDayKey()
        refs.filter { it.bookedFor != null && (it.dayKey ?: -1) >= today }.forEach { r ->
            schedule(r.businessId, r.tokenId, r.businessName, r.dayKey!!, r.bookedFor!!)
        }
    }

    fun cancel(businessId: String, tokenId: String) {
        runCatching { WorkManager.getInstance(context).cancelAllWorkByTag(tag(businessId, tokenId)) }
        // No more "is it confirmed yet?" checks for a booking the customer cancelled.
        BookingStatusStore.setStatus(context, businessId, tokenId, com.sabil.qnow.domain.model.TokenStatus.CANCELLED.name)
    }

    private fun tag(businessId: String, tokenId: String) = "booking-$businessId-$tokenId"
    private fun name(businessId: String, tokenId: String, kind: Kind) = "booking-$businessId-$tokenId-${kind.key}"

    companion object {
        fun phoneOffset(now: Long = System.currentTimeMillis()) = TimeZone.getDefault().getOffset(now) / 60_000

        /** "Tue 3 Dec". */
        fun dayText(dayKey: Long): String {
            val d = LocalDate.ofEpochDay(dayKey)
            return "${d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())} ${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())}"
        }
    }
}

class BookingReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return Result.success()
        }
        val businessId = inputData.getString("businessId") ?: return Result.success()
        val tokenId = inputData.getString("tokenId") ?: return Result.success()
        val shop = inputData.getString("shop").orEmpty().removePrefix("[Bot] ").ifBlank { "the shop" }
        val dayKey = inputData.getLong("dayKey", 0)
        val minute = inputData.getInt("minute", 0)
        val kind = BookingReminders.Kind.entries.firstOrNull { it.key == inputData.getString("kind") } ?: return Result.success()
        val time = clockTime(minute)

        // Is the booking still on (and confirmed)? Read it fresh; offline, use what this phone last knew.
        val status = withTimeoutOrNull(15_000) {
            runCatching {
                FirebaseFirestore.getInstance().collection("businesses").document(businessId)
                    .collection("tokens").document(tokenId).get().await().getString("status")
            }.getOrNull()
        }
        // Offline: go by what this phone last knew. Only a confirmed booking gets reminders.
        val known = status ?: BookingStatusStore.status(ctx, businessId, tokenId)
        val (title, body) = when (known) {
            "WAITING" -> when (kind) {
                BookingReminders.Kind.EVENING_BEFORE -> "🗓️ Tomorrow at $time" to "Your booking at $shop. See you there!"
                BookingReminders.Kind.MORNING_OF -> "☀️ Today at $time" to "Good morning! Your booking at $shop is today at $time."
                BookingReminders.Kind.HOUR_BEFORE -> "⏰ In 1 hour: $time" to "Your booking at $shop. Leave in time. When you get there, tap ✋ I'm here."
                BookingReminders.Kind.AT_TIME -> "✋ Are you at $shop?" to "Your time is $time. Tap I'm here so you go next."
            }
            // Still waiting for the shop's yes, or declined (that has its own message): no reminder.
            "REQUESTED", "DECLINED" -> return Result.success()
            // Only one "cancelled" message: from the first reminder that finds it.
            "CANCELLED" -> {
                val prefs = ctx.getSharedPreferences("booking_reminders", Context.MODE_PRIVATE)
                val key = "cancel-told/$businessId/$tokenId"
                if (prefs.getBoolean(key, false)) return Result.success()
                prefs.edit().putBoolean(key, true).apply()
                "❌ Booking cancelled" to "Your booking at $shop on ${BookingReminders.dayText(dayKey)} at $time was cancelled. Tap to book again."
            }
            // Done, in the chair or skipped: nothing to remind.
            else -> return Result.success()
        }
        val open = PendingIntent.getActivity(
            ctx, tokenId.hashCode(),
            Intent(ctx, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_BUSINESS_ID, businessId)
                .putExtra(MainActivity.EXTRA_TOKEN_ID, tokenId)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(ctx, QueueNotifier.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(ctx, R.color.brand_primary))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        @Suppress("MissingPermission")
        // One slot per booking: a newer reminder replaces the older one.
        NotificationManagerCompat.from(ctx).notify("booking/$businessId/$tokenId", 1, n)
        return Result.success()
    }
}
