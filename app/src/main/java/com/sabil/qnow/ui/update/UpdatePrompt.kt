package com.sabil.qnow.ui.update

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabil.qnow.BuildConfig
import com.sabil.qnow.data.update.AppUpdater
import com.sabil.qnow.data.update.UpdateCenter
import com.sabil.qnow.data.update.UpdateState
import com.sabil.qnow.ui.i18n.Text
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject

@HiltViewModel
class UpdateViewModel @Inject constructor(val center: UpdateCenter) : ViewModel()

private val Green = Color(0xFF43A047)
private val Red = Color(0xFFE53935)
private val Grey = Color(0xFF78909C)

/**
 * The update pop-up, shown over every screen. Built to be understood without reading: a big
 * coloured circle (green = new version / up to date, red = problem, grey = offline), a progress
 * bar while it downloads, and one big button.
 */
@Composable
fun UpdatePrompt(vm: UpdateViewModel) {
    val center = vm.center
    LaunchedEffect(Unit) { center.autoCheck() }
    val state by center.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Coming back from Android's "allow installing" setting: go straight on to the installer.
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        (center.state.value as? UpdateState.Ready)?.let { if (center.updater.canInstall()) install(context, center.updater, it.file) }
    }
    fun installOrAsk(file: File) {
        if (center.updater.canInstall()) install(context, center.updater, file) else allow.launch(center.updater.permissionIntent())
    }
    // Once downloaded, open the installer by itself.
    LaunchedEffect(state) { (state as? UpdateState.Ready)?.let { installOrAsk(it.file) } }

    val s = state
    if (s is UpdateState.None) return

    data class Look(val icon: ImageVector?, val color: Color, val title: String, val text: String)
    val look = when (s) {
        UpdateState.Checking -> Look(null, Green, "Checking for updates…", "")
        UpdateState.UpToDate -> Look(Icons.Rounded.Check, Green, "You have the latest QNow", "Version ${BuildConfig.VERSION_NAME}")
        UpdateState.CheckFailed -> Look(Icons.Rounded.WifiOff, Grey, "Couldn't check", "Check your internet and try again.")
        UpdateState.TestBuild -> Look(Icons.Rounded.ErrorOutline, Grey, "Test version", "This copy was installed from a computer, so it can't update itself.")
        is UpdateState.Available -> Look(Icons.Rounded.Download, Green, "New QNow ${s.update.versionName}", "A newer version is ready. Your tokens and account stay the same.")
        is UpdateState.Downloading -> Look(Icons.Rounded.Download, Green, "New QNow ${s.update.versionName}", "Downloading… ${(s.progress * 100).toInt()}%")
        is UpdateState.Ready -> Look(Icons.Rounded.Download, Green, "New QNow ${s.update.versionName}", "Tap Install on the next screen.")
        is UpdateState.Failed -> Look(Icons.Rounded.ErrorOutline, Red, "Update didn't download", "Check your internet and try again.")
        UpdateState.None -> return
    }

    Dialog(onDismissRequest = center::dismiss) {
        Column(
            Modifier.clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surface).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(96.dp).clip(CircleShape).background(look.color), contentAlignment = Alignment.Center) {
                if (look.icon == null) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(48.dp))
                else Icon(look.icon, null, Modifier.size(56.dp), tint = Color.White)
            }
            Gap(16)
            Text(look.title, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            if (look.text.isNotEmpty()) {
                Gap(8)
                Text(look.text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Gap(20)
            when (s) {
                UpdateState.Checking -> Unit
                is UpdateState.Downloading -> LinearProgressIndicator(
                    progress = { s.progress }, color = Green,
                    modifier = Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)),
                )
                is UpdateState.Available, is UpdateState.Ready, is UpdateState.Failed -> {
                    BigButton(
                        if (s is UpdateState.Ready) "Install" else if (s is UpdateState.Failed) "Try again" else "Update",
                        Icons.Rounded.Download,
                    ) {
                        when (s) {
                            is UpdateState.Ready -> installOrAsk(s.file)
                            is UpdateState.Available -> center.download(s.update)
                            is UpdateState.Failed -> center.download(s.update)
                            else -> Unit
                        }
                    }
                    Gap(10)
                    OutlinedButton(onClick = center::dismiss, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Close, null)
                            androidx.compose.foundation.layout.Spacer(Modifier.size(8.dp))
                            Text("Later")
                        }
                    }
                }
                UpdateState.CheckFailed -> {
                    BigButton("Try again", Icons.Rounded.Download, center::checkNow)
                    Gap(10)
                    OutlinedButton(onClick = center::dismiss, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Close") }
                }
                else -> BigButton("OK", Icons.Rounded.Check, center::dismiss)
            }
        }
    }
}

/**
 * Profile's "App version" row. When a new version is waiting it shows a green NEW badge and
 * "New version x.x · Tap to update", and stays like that until the app is updated.
 */
@Composable
fun AppVersionRow(vm: UpdateViewModel) {
    val available by vm.center.available.collectAsStateWithLifecycle()
    val update = available
    com.sabil.qnow.ui.customer.SettingRow(
        androidx.compose.material.icons.Icons.Rounded.SystemUpdate,
        if (update != null) "Update available" else "App version",
        if (update != null) "New version ${update.versionName} · Tap to update" else "${BuildConfig.VERSION_NAME} · Tap to check for updates",
        tint = Green,
        trailing = if (update != null) ({ com.sabil.qnow.ui.components.Pill("NEW", Green, live = true) }) else null,
        onClick = vm.center::openFromSettings,
    )
}

@Composable
private fun BigButton(label: String, icon: ImageVector, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = Color.White),
        modifier = Modifier.fillMaxWidth().height(64.dp),
    ) {
        Icon(icon, null, Modifier.size(30.dp))
        androidx.compose.foundation.layout.Spacer(Modifier.size(10.dp))
        Text(label, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Gap(h: Int) = androidx.compose.foundation.layout.Spacer(Modifier.height(h.dp))

private fun install(context: Context, updater: AppUpdater, file: File) {
    runCatching { context.startActivity(updater.installIntent(file)) }
}
