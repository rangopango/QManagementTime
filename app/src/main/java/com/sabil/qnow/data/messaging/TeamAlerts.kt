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
import com.sabil.qnow.domain.repository.PromoRepository
import com.sabil.qnow.domain.repository.SupportRepository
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
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * On a QNow team phone only: a notification for every new help request from a customer and
 * every new offer a shop puts up, so the team knows without opening anything. Other phones read
 * nothing here (they aren't on the team).
 */
@Singleton
class TeamAlerts @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val calls: CallRepository,
    private val promos: PromoRepository,
    private val support: SupportRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    @Synchronized
    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            var knownTickets: MutableSet<String>? = null
            var knownOffers: MutableSet<String>? = null
            calls.observeUid().distinctUntilChanged()
                .flatMapLatest { uid -> if (uid == null) emptyFlow() else promos.observeIsAdmin() }
                .distinctUntilChanged()
                .flatMapLatest { admin ->
                    knownTickets = null; knownOffers = null
                    if (!admin) emptyFlow() else combine(support.observeAll(), promos.observeAllPromos()) { t, p -> t to p }
                }
                .retryWhen { e, _ -> Log.w("QNowTeam", "Team alerts failed, retrying", e); delay(30_000); true }
                .collect { (tickets, offers) ->
                    val kt = knownTickets
                    val ko = knownOffers
                    if (kt == null || ko == null) {
                        // What's there when the app starts isn't new.
                        knownTickets = tickets.map { it.id }.toMutableSet()
                        knownOffers = offers.map { it.id }.toMutableSet()
                        return@collect
                    }
                    tickets.filter { it.id !in kt }.forEach { t ->
                        kt += t.id
                        if (t.status == "OPEN") show("help/${t.id}", "💬 New help request: ${t.category}", t.message)
                    }
                    offers.filter { it.id !in ko }.forEach { p ->
                        ko += p.id
                        if (p.ownerId != null) show("offer/${p.id}", "🏷️ New shop offer: ${p.title}", "From ${p.sponsor ?: "a shop"}. It's live; switch it off in QNow Team if it's not okay.")
                    }
                }
        }
    }

    private fun show(tag: String, title: String, text: String) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val ch = NotificationChannel(CHANNEL, "QNow team", NotificationManager.IMPORTANCE_HIGH).apply { description = "Help requests and new shop offers" }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        val open = PendingIntent.getActivity(
            context, 7100, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.brand_primary))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(tag, 5, n)
    }

    private companion object { const val CHANNEL = "team_alerts" }
}
