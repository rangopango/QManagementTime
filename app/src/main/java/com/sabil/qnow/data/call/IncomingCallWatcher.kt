package com.sabil.qnow.data.call

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Rings the customer's phone when a shop calls. Runs for as long as the app process is alive
 * (app open, or kept alive by the live-token tracker), so a call gets through even when the
 * token tracker isn't running. Safe to start many times; only one watcher ever runs.
 */
@Singleton
class IncomingCallWatcher @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val repo: CallRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private val ringing = mutableSetOf<String>()

    @OptIn(ExperimentalCoroutinesApi::class)
    @Synchronized
    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            // Calls already ringing when we start listening are checked against the clock (to skip
            // old calls a shop never closed). Calls that appear while we listen are always new,
            // so they ring even if this phone's clock is wrong.
            val seen = mutableSetOf<String>()
            var first = true
            repo.observeUid().distinctUntilChanged()
                .flatMapLatest { uid -> first = true; if (uid == null) emptyFlow() else repo.observeIncomingFor(uid) }
                .retryWhen { e, _ -> Log.w(TAG, "Incoming call watch failed, retrying", e); delay(5_000); first = true; true }
                .collect { list ->
                    val now = System.currentTimeMillis()
                    val live = list.filter { c ->
                        when {
                            c.id in seen -> true
                            first -> now - c.createdAtMillis < 120_000
                            else -> true
                        }
                    }
                    first = false
                    seen += live.map { it.id }
                    update(live)
                }
        }
    }

    @Synchronized
    private fun update(calls: List<CallInfo>) {
        val ids = calls.map { it.id }.toSet()
        (ringing - ids).forEach { IncomingCallAlert.cancel(context, it) }
        calls.filter { it.id !in ringing }.forEach { IncomingCallAlert.show(context, it) }
        if (ids.isEmpty()) IncomingRinger.stop() else IncomingRinger.start(context)
        ringing.clear(); ringing += ids
    }

    private companion object { const val TAG = "QNowCalls" }
}
