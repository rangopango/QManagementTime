package com.sabil.qnow.data.call

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.sabil.qnow.R
import com.sabil.qnow.ui.call.CallActivity

/**
 * Plays the phone's own ringtone while a shop is calling, so the customer hears it even if the
 * notification sound is muted for the app. Stops on answer, decline, or when the shop hangs up.
 * Follows the phone's ring volume and silent mode.
 */
object IncomingRinger {
    private var ringtone: android.media.Ringtone? = null
    private val stopper = android.os.Handler(android.os.Looper.getMainLooper())

    @Synchronized
    fun start(context: Context) {
        if (ringtone?.isPlaying == true) return
        ringtone = runCatching {
            RingtoneManager.getRingtone(context.applicationContext, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))?.apply {
                audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                if (android.os.Build.VERSION.SDK_INT >= 28) isLooping = true
                play()
            }
        }.getOrNull()
        // Never ring longer than the shop waits.
        stopper.removeCallbacksAndMessages(null)
        stopper.postDelayed({ stop() }, 50_000)
    }

    @Synchronized
    fun stop() {
        runCatching { ringtone?.stop() }
        ringtone = null
    }
}

/** The ringing "Raju's Barber is calling you" alert on the customer's phone. */
object IncomingCallAlert {
    // The sound comes from IncomingRinger, so the alert itself is silent (no double ringing).
    private const val CHANNEL = "calls_v2"

    fun createChannel(context: Context) {
        val ch = NotificationChannel(CHANNEL, "Calls from shops", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "When a shop calls you about your token"
            setSound(null, null)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 800, 600, 800, 600, 800)
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    private fun intent(context: Context, call: CallInfo, answer: Boolean, decline: Boolean, code: Int) = PendingIntent.getActivity(
        context, call.id.hashCode() + code,
        Intent(context, CallActivity::class.java)
            .putExtra(CallActivity.EXTRA_ROLE, CallActivity.ROLE_CALLEE)
            .putExtra(CallActivity.EXTRA_CALL_ID, call.id)
            .putExtra(CallActivity.EXTRA_TITLE, call.shopName)
            .putExtra(CallActivity.EXTRA_NUMBER, call.tokenNumber)
            .putExtra(CallActivity.EXTRA_AUTO_ANSWER, answer)
            .putExtra(CallActivity.EXTRA_DECLINE, decline)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun show(context: Context, call: CallInfo) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        createChannel(context)
        val open = intent(context, call, answer = false, decline = false, code = 0)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.brand_primary))
            .setContentTitle("${call.shopName} is calling")
            .setContentText("About your token #${call.tokenNumber}")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setOngoing(true)
            .setAutoCancel(true)
            .setTimeoutAfter(45_000)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .addAction(0, "Decline", intent(context, call, answer = false, decline = true, code = 1))
            .addAction(0, "Answer", intent(context, call, answer = true, decline = false, code = 2))
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify("call/${call.id}", 1, n)
    }

    fun cancel(context: Context, callId: String) = NotificationManagerCompat.from(context).cancel("call/$callId", 1)
}
