package com.sabil.qnow.data.messaging

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.sabil.qnow.MainActivity
import com.sabil.qnow.R
import java.util.concurrent.TimeUnit

/**
 * "Time for your next visit?" — a reminder on the customer's own phone some weeks after a
 * finished visit. Runs on the phone (no server), so it's free and nothing is sent anywhere.
 * A newer visit to the same shop replaces the old reminder.
 */
object ComeBackReminder {
    const val DAYS = 28L

    fun schedule(context: Context, businessId: String, tokenId: String, shopName: String) {
        val work = OneTimeWorkRequestBuilder<ComeBackWorker>()
            .setInitialDelay(DAYS, TimeUnit.DAYS)
            .setInputData(workDataOf("businessId" to businessId, "tokenId" to tokenId, "shop" to shopName))
            .build()
        runCatching {
            WorkManager.getInstance(context).enqueueUniqueWork("comeback-$businessId", ExistingWorkPolicy.REPLACE, work)
        }
    }
}

class ComeBackWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val ctx = applicationContext
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return Result.success()
        }
        val businessId = inputData.getString("businessId") ?: return Result.success()
        val tokenId = inputData.getString("tokenId") ?: return Result.success()
        val shop = inputData.getString("shop").orEmpty().ifBlank { "your barber" }
        val open = PendingIntent.getActivity(
            ctx, businessId.hashCode(),
            Intent(ctx, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_BUSINESS_ID, businessId)
                .putExtra(MainActivity.EXTRA_TOKEN_ID, tokenId)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val body = "It's been about 4 weeks since your visit to $shop. Tap to see the queue and get a token."
        val n = NotificationCompat.Builder(ctx, QueueNotifier.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(ctx, R.color.brand_primary))
            .setContentTitle("Time for a fresh look?")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(ctx).notify("comeback/$businessId", 1, n)
        return Result.success()
    }
}
