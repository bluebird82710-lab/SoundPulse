package com.example.ui

import android.app.Application
import android.media.AudioManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.DolbyPanelLauncher
import com.example.audio.SoundBoostService
import com.example.data.BoosterRepository
import com.example.data.EqPreset
import com.example.data.SoundBoosterState
import com.example.data.SpatialMode
import com.example.data.ThemeMode
import com.example.network.PrivateDnsMonitor
import com.example.widget.SoundBoosterWidgetProvider
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class SoundPulseViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = BoosterRepository.getInstance(appContext)
    private val audioManager = appContext.getSystemService(AudioManager::class.java)

    val uiState: StateFlow<SoundBoosterState> = repository.state

    private val dnsMonitor = PrivateDnsMonitor(appContext) { status ->
        repository.updateState(persist = false) { it.copy(privateDnsStatus = status) }
    }

    init {
        viewModelScope.launch {
            repository.ensureLoaded()
            refreshSystemInfo()
            SoundBoostService.start(appContext)
        }
        dnsMonitor.start()
    }

    fun refreshSystemInfo() {
        val dolby = DolbyPanelLauncher.inspect(appContext)
        val dns = dnsMonitor.inspectCurrent()
        val vol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 8
        val maxVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
        val playing = runCatching { audioManager?.isMusicActive == true }.getOrDefault(false)

        repository.updateState(persist = false) {
            it.copy(
                dolbyPanelInfo = dolby,
                privateDnsStatus = dns,
                deviceVolume = vol,
                deviceMaxVolume = maxVol,
                isMusicPlaying = playing
            )
        }
    }

    fun toggleBoost() {
        repository.updateState { it.copy(isBoostEnabled = !it.isBoostEnabled) }
        SoundBoostService.start(appContext)
        SoundBoosterWidgetProvider.refreshAll(appContext)
    }

    fun setBoostPercent(percent: Int) {
        repository.updateState { state ->
            val clamped = percent.coerceIn(0, state.maxAllowedBoost)
            state.copy(
                boostPercent = clamped,
                isBoostEnabled = if (clamped > 0) true else state.isBoostEnabled
            )
        }
        SoundBoostService.start(appContext)
        SoundBoosterWidgetProvider.refreshAll(appContext)
    }

    fun setDeviceVolume(level: Int) {
        val max = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15
        val clamped = level.coerceIn(0, max)
        runCatching {
            audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, clamped, 0)
        }
        repository.updateState(persist = false) {
            it.copy(deviceVolume = clamped, deviceMaxVolume = max.coerceAtLeast(1))
        }
    }

    fun setBassPercent(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        repository.updateState { it.copy(bassPercent = clamped) }
        SoundBoostService.start(appContext)
        SoundBoosterWidgetProvider.refreshAll(appContext)
    }

    fun setSpatialPercent(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        repository.updateState { it.copy(spatialPercent = clamped) }
        SoundBoostService.start(appContext)
    }

    fun selectSpatialMode(mode: SpatialMode) {
        repository.updateState { state ->
            val blendedBands = if (mode == SpatialMode.OFF) {
                state.eqPreset.bandsDb
            } else {
                state.eqPreset.bandsDb.mapIndexed { i, base ->
                    (base + mode.eqTiltDb.getOrElse(i) { 0 }).coerceIn(-15f, 15f)
                }
            }
            state.copy(
                spatialMode = mode,
                spatialPercent = mode.virtualizerPercent,
                eqBandsDb = blendedBands,
                isBoostEnabled = if (mode != SpatialMode.OFF) true else state.isBoostEnabled
            )
        }
        SoundBoostService.start(appContext)
    }

    fun selectEqPreset(preset: EqPreset) {
        repository.updateState {
            it.copy(
                eqPreset = preset,
                eqBandsDb = preset.bandsDb
            )
        }
        SoundBoostService.start(appContext)
    }

    fun setEqBand(index: Int, db: Float) {
        if (index !in 0..4) return
        val clamped = db.coerceIn(-15f, 15f)
        repository.updateState { state ->
            val nextBands = state.eqBandsDb.toMutableList().apply {
                this[index] = clamped
            }
            state.copy(eqBandsDb = nextBands, eqPreset = EqPreset.CUSTOM)
        }
        SoundBoostService.start(appContext)
    }

    fun resetEqFlat() {
        selectEqPreset(EqPreset.FLAT)
    }

    fun setSafetyLimiter(enabled: Boolean) {
        repository.updateState { state ->
            val maxAllowed = if (enabled) 160 else 200
            state.copy(
                safetyLimiterEnabled = enabled,
                boostPercent = state.boostPercent.coerceAtMost(maxAllowed)
            )
        }
        SoundBoostService.start(appContext)
    }

    fun setThemeMode(mode: ThemeMode) {
        repository.updateState { it.copy(themeMode = mode) }
    }

    fun toggleQuickTheme() {
        repository.updateState { state ->
            val next = if (state.themeMode == ThemeMode.LIGHT) ThemeMode.DARK else ThemeMode.LIGHT
            state.copy(themeMode = next)
        }
    }

    fun setAdBreakEnabled(enabled: Boolean) {
        repository.updateState { it.copy(adBreakEnabled = enabled) }
    }

    fun setStrictDnsGuard(enabled: Boolean) {
        repository.updateState { it.copy(strictDnsGuardEnabled = enabled) }
    }

    fun triggerAdBreakPreview() {
        repository.updateState(persist = false) {
            it.copy(isAdBreakDue = true)
        }
    }

    fun acknowledgeAdBreak() {
        repository.updateState {
            it.copy(
                adElapsedSeconds = 0,
                isAdBreakDue = false
            )
        }
    }

    fun openDolbyPanel() {
        DolbyPanelLauncher.launch(appContext, uiState.value.activeAudioSessionId)
    }

    fun openPrivateDnsSettings() {
        PrivateDnsMonitor.openPrivateDnsSettings(appContext)
    }

    fun pinHomeWidget(): Boolean {
        return SoundBoosterWidgetProvider.requestPin(appContext)
    }

    override fun onCleared() {
        dnsMonitor.stop()
        super.onCleared()
    }
}
