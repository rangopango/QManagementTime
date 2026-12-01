package com.sabil.qnow.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.sabil.qnow.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

data class AppUpdate(val versionCode: Int, val versionName: String, val url: String, val sha256: String?)

/**
 * Keeps QNow up to date without the Play Store. A small file on GitHub (downloads/latest.json)
 * says which version is newest; when it's newer than this app, QNow downloads the APK, checks
 * its fingerprint (SHA-256), and opens Android's installer. Android always asks the person to
 * tap Install themselves: apps can't silently update themselves outside the Play Store.
 */
@Singleton
class AppUpdater @Inject constructor(@param:ApplicationContext private val context: Context) {


sealed interface CheckResult {
        data class Newer(val update: AppUpdate) : CheckResult
        data object UpToDate : CheckResult
        data object Failed : CheckResult
        /** Test builds (from Android Studio) can't be updated from GitHub: different signing key. */
        data object TestBuild : CheckResult
    }

    /** Asks GitHub for the newest version. */
    suspend fun check(): CheckResult = withContext(Dispatchers.IO) {
        if (BuildConfig.DEBUG) return@withContext CheckResult.TestBuild
        runCatching {
            // A changing query stops phone or network caches from handing back an old answer.
            val json = JSONObject(get("$LATEST_URL?t=${System.currentTimeMillis() / 60_000}").bufferedReader().use { it.readText() })
            val u = AppUpdate(
                versionCode = json.getInt("versionCode"),
                versionName = json.getString("versionName"),
                url = json.getString("url"),
                sha256 = json.optString("sha256").takeIf { it.isNotBlank() },
            )
            if (u.versionCode > BuildConfig.VERSION_CODE && u.url.startsWith(ALLOWED_PREFIX)) CheckResult.Newer(u) else CheckResult.UpToDate
        }.getOrElse { CheckResult.Failed }
    }

    /** Downloads the update, reporting progress 0..1. Returns the checked file, or null on failure. */
    suspend fun download(update: AppUpdate, progress: (Float) -> Unit): File? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "updates").apply { deleteRecursively(); mkdirs() }
            val file = File(dir, "QNow-${update.versionName}.apk")
            val conn = open(update.url)
            val total = conn.contentLengthLong.takeIf { it > 0 }
            val digest = MessageDigest.getInstance("SHA-256")
            conn.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n); digest.update(buf, 0, n)
                        done += n
                        if (total != null) progress((done.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
            val hash = digest.digest().joinToString("") { "%02X".format(it) }
            if (update.sha256 != null && !hash.equals(update.sha256, ignoreCase = true)) {
                file.delete(); return@runCatching null
            }
            file
        }.getOrNull()
    }

    /** True once the person has allowed QNow to install updates (asked once, in Android Settings). */
    fun canInstall(): Boolean =
        Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    fun permissionIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))

    fun installIntent(file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun get(url: String) = open(url).inputStream

    private fun open(url: String): HttpURLConnection {
        var u = URL(url)
        repeat(5) {
            val c = (u.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000; readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("Cache-Control", "no-cache")
            }
            val code = c.responseCode
            if (code in 300..399) { u = URL(u, c.getHeaderField("Location")); c.disconnect(); return@repeat }
            if (code != 200) error("HTTP $code")
            return c
        }
        error("Too many redirects")
    }

    private companion object {
        const val LATEST_URL = "https://raw.githubusercontent.com/rangopango/QManagementTime/main/downloads/latest.json"
        // Only ever download QNow from its own GitHub repo.
        const val ALLOWED_PREFIX = "https://github.com/rangopango/QManagementTime/"
    }
}
