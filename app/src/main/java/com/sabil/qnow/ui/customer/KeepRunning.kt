package com.sabil.qnow.ui.customer

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.sabil.qnow.ui.i18n.Text
import com.sabil.qnow.ui.theme.Space

private val Green = Color(0xFF43A047)
private val Amber = Color(0xFFFFA000)
private val Brown = Color(0xFF5D4037)

/** Android lets QNow keep running in the background (its battery setting for this app). */
fun keepRunningAllowed(context: Context): Boolean =
    context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) ?: true

/** The current answer, checked again whenever the screen comes back (e.g. after Android's pop-up). */
@Composable
fun rememberKeepRunningAllowed(): Boolean {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(keepRunningAllowed(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = keepRunningAllowed(context) }
    return allowed
}

/** Opens Android's own "let this app always run in the background?" question. */
@SuppressLint("BatteryLife")
fun askToKeepRunning(context: Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).setData(Uri.parse("package:${context.packageName}")))
    }.onFailure {
        // Some phones don't have the one-tap question: open the battery list instead.
        runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
    }
}

/**
 * The orange 🔋 bar. The whole bar is one big button: it opens a short, friendly explanation, and
 * from there Android's own "Allow" question. Shown only until QNow is allowed.
 */
@Composable
fun KeepRunningCard(modifier: Modifier = Modifier) {
    if (rememberKeepRunningAllowed()) return
    val context = LocalContext.current
    var explain by remember { mutableStateOf(false) }
    Surface(
        onClick = { explain = true },
        shape = MaterialTheme.shapes.large,
        color = Color(0xFFFFF3E0),
        border = BorderStroke(1.dp, Color(0xFFFFCC80)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(Space.lg), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(Amber), contentAlignment = Alignment.Center) {
                Text("🔋", fontSize = 22.sp)
            }
            Spacer(Modifier.width(Space.md))
            Column(Modifier.weight(1f)) {
                Text("Don't miss your turn", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Brown)
                Text(
                    "Tap here so the shop's calls and your alerts always reach you.",
                    style = MaterialTheme.typography.bodySmall, color = Brown,
                )
            }
            Spacer(Modifier.width(Space.sm))
            Box(Modifier.clip(CircleShape).background(Green).padding(horizontal = 14.dp, vertical = 8.dp)) {
                Text("Allow ›", color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
        }
    }
    if (explain) KeepRunningDialog(onAllow = { explain = false; askToKeepRunning(context) }, onDismiss = { explain = false })
}

/** Why it matters, picture first, so nobody is afraid to tap Allow. */
@Composable
fun KeepRunningDialog(onAllow: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Text("🔋", fontSize = 40.sp) },
        title = { Text("Let QNow keep running") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                Text(
                    "Many phones close apps to save battery. If your phone closes QNow, QNow can't tell you when it's your turn.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Reason("📞", "The barber can call you inside QNow")
                Reason("🔔", "\"15 minutes left\" and \"You're next\" come on time")
                Reason("⏰", "Your booking reminders reach you")
                Text(
                    "✅ Free and safe. QNow gets no extra access, it only uses a little battery. You can change it any time in your phone's settings.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("Next, your phone will ask you. Tap Allow there.", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
        },
        confirmButton = {
            Button(onClick = onAllow, colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = Color.White)) { Text("Allow") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Not now") } },
    )
}

@Composable
private fun Reason(emoji: String, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
            Text(emoji, fontSize = 20.sp)
        }
        Spacer(Modifier.width(Space.md))
        Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

/**
 * Something was missed (a call that never reached the phone, or a skipped turn). Says plainly
 * what happened and, when QNow wasn't allowed to keep running, that this is why, with the fix one
 * tap away. Kind, factual, never blaming.
 */
@Composable
fun MissedNoticeCard(emoji: String, title: String, body: String, modifier: Modifier = Modifier) {
    val allowed = rememberKeepRunningAllowed()
    val context = LocalContext.current
    var explain by remember { mutableStateOf(false) }
    Surface(
        onClick = { if (!allowed) explain = true },
        enabled = !allowed,
        shape = MaterialTheme.shapes.large,
        color = Color(0xFFFFEBEE),
        border = BorderStroke(1.dp, Color(0xFFEF9A9A)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(Space.lg), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(Color(0xFFE53935)), contentAlignment = Alignment.Center) {
                Text(emoji, fontSize = 22.sp)
            }
            Spacer(Modifier.width(Space.md))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color(0xFFB71C1C))
                Text(body, style = MaterialTheme.typography.bodySmall, color = Color(0xFF7F1D1D))
                if (!allowed) {
                    Text(
                        "Your phone wasn't letting QNow keep running, so it closed QNow to save battery. Tap here to allow it, so this doesn't happen again.",
                        style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = Color(0xFF7F1D1D),
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
    if (explain) KeepRunningDialog(onAllow = { explain = false; askToKeepRunning(context) }, onDismiss = { explain = false })
}
