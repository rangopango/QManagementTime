package com.sabil.qnow.data.update

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

sealed interface UpdateState {
    data object None : UpdateState
    /** Only shown when the person tapped "App version" themselves. */
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data object CheckFailed : UpdateState
    data object TestBuild : UpdateState
    data class Available(val update: AppUpdate) : UpdateState
    data class Downloading(val update: AppUpdate, val progress: Float) : UpdateState
    data class Ready(val update: AppUpdate, val file: File) : UpdateState
    data class Failed(val update: AppUpdate) : UpdateState
}

/**
 * One place for the whole app's update state, so the automatic check when QNow opens and the
 * "App version" button in Profile share it. The pop-up (UpdatePrompt) shows whatever is here.
 */
@Singleton
class UpdateCenter @Inject constructor(val updater: AppUpdater) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow<UpdateState>(UpdateState.None)
    val state: StateFlow<UpdateState> = _state
    private var autoChecked = false

    /** A newer version found on GitHub. Stays set after "Later", so Profile can keep showing it. */
    private val _available = MutableStateFlow<AppUpdate?>(null)
    val available: StateFlow<AppUpdate?> = _available

    /** Profile's App version row: show the waiting update, or check now. */
    fun openFromSettings() {
        val u = _available.value
        if (u != null && _state.value !is UpdateState.Downloading) _state.value = UpdateState.Available(u) else checkNow()
    }

    /** When QNow opens: quiet unless there's a new version. */
    fun autoCheck() {
        if (autoChecked) return
        autoChecked = true
        scope.launch {
            (updater.check() as? AppUpdater.CheckResult.Newer)?.let {
                _available.value = it.update
                if (_state.value == UpdateState.None) _state.value = UpdateState.Available(it.update)
            }
        }
    }

    /** "App version" tapped: always says what it found. */
    fun checkNow() {
        if (_state.value is UpdateState.Downloading) return
        _state.value = UpdateState.Checking
        scope.launch {
            val r = updater.check()
            if (r is AppUpdater.CheckResult.Newer) _available.value = r.update
            if (r == AppUpdater.CheckResult.UpToDate) _available.value = null
            _state.value = when (r) {
                is AppUpdater.CheckResult.Newer -> UpdateState.Available(r.update)
                AppUpdater.CheckResult.UpToDate -> UpdateState.UpToDate
                AppUpdater.CheckResult.Failed -> UpdateState.CheckFailed
                AppUpdater.CheckResult.TestBuild -> UpdateState.TestBuild
            }
        }
    }

    fun download(update: AppUpdate) {
        if (_state.value is UpdateState.Downloading) return
        _state.value = UpdateState.Downloading(update, 0f)
        scope.launch {
            val file = updater.download(update) { p -> _state.value = UpdateState.Downloading(update, p) }
            _state.value = if (file != null) UpdateState.Ready(update, file) else UpdateState.Failed(update)
        }
    }

    fun dismiss() { if (_state.value !is UpdateState.Downloading) _state.value = UpdateState.None }
}
