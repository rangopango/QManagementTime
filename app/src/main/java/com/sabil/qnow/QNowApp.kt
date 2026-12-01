package com.sabil.qnow

import android.app.Application
import com.google.firebase.FirebaseApp
import com.sabil.qnow.core.CrashReport
import com.sabil.qnow.data.messaging.QueueNotifier
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class QNowApp : Application() {

    @Inject lateinit var notifier: QueueNotifier
    @Inject lateinit var callWatcher: com.sabil.qnow.data.call.IncomingCallWatcher
    @Inject lateinit var bookingAlerts: com.sabil.qnow.data.messaging.NewBookingAlerts

    override fun onCreate() {
        super.onCreate()
        CrashReport.install(this)
        notifier.createChannel()
        // App Check protects the AI (Gemini) calls; only when Firebase is configured.
        if (isFirebaseConfigured) runCatching { com.sabil.qnow.core.AppCheckSetup.install() }
        // Ring this phone when a shop calls, whenever the app is running (not only while tracking a token).
        if (isFirebaseConfigured) callWatcher.start()
        // On a shop's device: a notification for every new customer booking.
        if (isFirebaseConfigured) bookingAlerts.start()
        // OpenStreetMap tiles: identify the app (required by the tile usage policy) and cache inside app storage.
        org.osmdroid.config.Configuration.getInstance().apply {
            userAgentValue = BuildConfig.APPLICATION_ID
            osmdroidBasePath = java.io.File(cacheDir, "osmdroid")
            osmdroidTileCache = java.io.File(cacheDir, "osmdroid/tiles")
        }
    }

    /** False when the build has no google-services.json (Firebase never initialised). */
    val isFirebaseConfigured: Boolean
        get() = FirebaseApp.getApps(this).isNotEmpty()
}
