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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sabil.qnow.data.update.AppUpdate
import com.sabil.qnow.data.update.AppUpdater
import com.sabil.qnow.ui.i18n.Text
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

sealed interface UpdateState {
    data object None : UpdateState
    data class Available(val update: AppUpdate) : UpdateState
    data class Downloading(val update: AppUpdate, val progress: Float) : UpdateState
    data class Ready(val update: AppUpdate, val file: File) : UpdateState
    data class Failed(val update: AppUpdate) : UpdateState
}

@HiltViewModel
class UpdateViewModel @Inject constructor(val updater: AppUpdater) : ViewModel() {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.None)
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch { updater.check()?.let { _state.value = UpdateState.Available(it) } }
    }

    fun download(update: AppUpdate) {
        if (_state.value is UpdateState.Downloading) return
        _state.value = UpdateState.Downloading(update, 0f)
        viewModelScope.launch {
            val file = updater.download(update) { p -> _state.value = UpdateState.Downloading(update, p) }
            _state.value = if (file != null) UpdateState.Ready(update, file) else UpdateState.Failed(update)
        }
    }

    fun later() { _state.value = UpdateState.None }
}

private val Green = Color(0xFF43A047)

/**
 * The "new version" pop-up. Built to be understood without reading: a big green download
 * circle, a progress bar while it downloads, and one big green button.
 */
@Composable
fun UpdatePrompt(vm: UpdateViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Coming back from Android's "allow installing" setting: go straight on to the installer.
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        (vm.state.value as? UpdateState.Ready)?.let { install(context, vm.updater, it.file) }
    }
    // Once downloaded, open the installer by itself.
    LaunchedEffect(state) {
        val s = state as? UpdateState.Ready ?: return@LaunchedEffect
        if (vm.updater.canInstall()) install(context, vm.updater, s.file) else allow.launch(vm.updater.permissionIntent())
    }

    val s = state
    if (s is UpdateState.None) return
    val update = when (s) {
        is UpdateState.Available -> s.update
        is UpdateState.Downloading -> s.update
        is UpdateState.Ready -> s.update
        is UpdateState.Failed -> s.update
        UpdateState.None -> return
    }
    Dialog(onDismissRequest = { if (s !is UpdateState.Downloading) vm.later() }) {
        Column(
            Modifier.clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surface).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(96.dp).clip(CircleShape).background(if (s is UpdateState.Failed) Color(0xFFE53935) else Green),
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (s is UpdateState.Failed) Icons.Rounded.ErrorOutline else Icons.Rounded.Download, null, Modifier.size(56.dp), tint = Color.White)
            }
            Spacer(16)
            Text(
                if (s is UpdateState.Failed) "Update didn't download" else "New QNow ${update.versionName}",
                fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            )
            Spacer(8)
            Text(
                when (s) {
                    is UpdateState.Downloading -> "Downloading… ${(s.progress * 100).toInt()}%"
                    is UpdateState.Ready -> "Tap Install on the next screen."
                    is UpdateState.Failed -> "Check your internet and try again."
                    else -> "A newer version is ready. Your tokens and account stay the same."
                },
                textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(20)
            if (s is UpdateState.Downloading) {
                LinearProgressIndicator(
                    progress = { s.progress }, color = Green,
                    modifier = Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)),
                )
            } else {
                Button(
                    onClick = {
                        when (s) {
                            is UpdateState.Ready -> if (vm.updater.canInstall()) install(context, vm.updater, s.file) else allow.launch(vm.updater.permissionIntent())
                            else -> vm.download(update)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                ) {
                    Icon(Icons.Rounded.Download, null, Modifier.size(30.dp))
                    androidx.compose.foundation.layout.Spacer(Modifier.size(10.dp))
                    Text(if (s is UpdateState.Ready) "Install" else if (s is UpdateState.Failed) "Try again" else "Update", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(10)
                OutlinedButton(onClick = vm::later, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Close, null)
                        androidx.compose.foundation.layout.Spacer(Modifier.size(8.dp))
                        Text("Later")
                    }
                }
            }
        }
    }
}

@Composable
private fun Spacer(h: Int) = androidx.compose.foundation.layout.Spacer(Modifier.height(h.dp))

private fun install(context: Context, updater: AppUpdater, file: File) {
    runCatching { context.startActivity(updater.installIntent(file)) }
}
