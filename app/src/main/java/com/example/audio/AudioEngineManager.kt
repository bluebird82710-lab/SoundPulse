package com.example.audio

import android.content.Context
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import com.example.data.EngineStatus
import com.example.data.SoundBoosterState
import kotlin.math.roundToInt

/**
 * Manages real Android AudioEffect DSP instances (`LoudnessEnhancer`, `BassBoost`,
 * `Equalizer`, `Virtualizer`) attached either to an active media session ID or
 * the global output mix (session 0).
 */
class AudioEngineManager(context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var currentSessionId: Int = -1
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var bassBoost: BassBoost? = null
    private var equalizer: Equalizer? = null
    private var virtualizer: Virtualizer? = null

    private var bandCount: Int = 5
    private var minBandLevelMb: Short = -1500
    private var maxBandLevelMb: Short = 1500

    fun getMusicVolume(): Pair<Int, Int> {
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return current to max
    }

    fun setMusicVolume(level: Int) {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val clamped = level.coerceIn(0, max)
        runCatching {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, clamped, 0)
        }
    }

    fun isMusicActive(): Boolean = runCatching { audioManager.isMusicActive }.getOrDefault(false)

    fun readBandLabels(): List<String> {
        val eq = equalizer ?: return listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz")
        return runCatching {
            val bands = eq.numberOfBands.toInt().coerceAtLeast(1)
            (0 until bands.coerceAtMost(5)).map { idx ->
                val centerHz = eq.getCenterFreq(idx.toShort()) / 1000
                when {
                    centerHz >= 1000 -> {
                        val khz = centerHz / 1000f
                        if (khz % 1f == 0f) "${khz.toInt()}kHz" else "%.1fkHz".format(khz)
                    }
                    else -> "${centerHz}Hz"
                }
            }.let { list ->
                if (list.size == 5) list else listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz")
            }
        }.getOrDefault(listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz"))
    }

    fun apply(state: SoundBoosterState, sessionId: Int = state.activeAudioSessionId): EngineStatus {
        if (!state.isBoostEnabled) {
            setEnabled(false)
            return EngineStatus.STANDBY
        }

        ensureAttached(sessionId)

        var anyEffectActive = false

        runCatching {
            loudnessEnhancer?.let { enhancer ->
                val gainMb = if (state.boostPercent > 100) {
                    (((state.boostPercent - 100) / 100f) * SoundBoosterState.MAX_LOUDNESS_GAIN_DB * 100f)
                        .roundToInt()
                        .coerceIn(0, 1500)
                } else {
                    0
                }
                enhancer.setTargetGain(gainMb)
                enhancer.enabled = true
                anyEffectActive = true
            }
        }

        runCatching {
            bassBoost?.let { bass ->
                if (bass.strengthSupported) {
                    val strength = (state.bassPercent * 10).coerceIn(0, 1000).toShort()
                    bass.setStrength(strength)
                }
                bass.enabled = state.bassPercent > 0
                anyEffectActive = true
            }
        }

        runCatching {
            virtualizer?.let { virt ->
                if (virt.strengthSupported) {
                    val strength = (state.spatialPercent * 10).coerceIn(0, 1000).toShort()
                    virt.setStrength(strength)
                }
                virt.enabled = state.spatialPercent > 0
                anyEffectActive = true
            }
        }

        runCatching {
            equalizer?.let { eq ->
                val hwBands = eq.numberOfBands.toInt()
                val range = eq.bandLevelRange
                if (range != null && range.size == 2) {
                    minBandLevelMb = range[0]
                    maxBandLevelMb = range[1]
                }
                for (i in 0 until hwBands) {
                    val srcIndex = if (hwBands <= 1) 0 else {
                        ((i.toFloat() / (hwBands - 1)) * (state.eqBandsDb.size - 1)).roundToInt()
                            .coerceIn(0, state.eqBandsDb.lastIndex)
                    }
                    val targetMb = (state.eqBandsDb[srcIndex] * 100f)
                        .roundToInt()
                        .coerceIn(minBandLevelMb.toInt(), maxBandLevelMb.toInt())
                        .toShort()
                    eq.setBandLevel(i.toShort(), targetMb)
                }
                eq.enabled = true
                anyEffectActive = true
            }
        }

        return when {
            !anyEffectActive -> EngineStatus.LIMITED_ROM
            currentSessionId > 0 -> EngineStatus.ACTIVE_SESSION
            else -> EngineStatus.ACTIVE_GLOBAL
        }
    }

    private fun ensureAttached(sessionId: Int) {
        if (currentSessionId == sessionId && (loudnessEnhancer != null || equalizer != null)) {
            return
        }
        release()
        currentSessionId = sessionId

        loudnessEnhancer = runCatching { LoudnessEnhancer(sessionId) }.getOrNull()
        bassBoost = runCatching { BassBoost(0, sessionId) }.getOrNull()
        virtualizer = runCatching { Virtualizer(0, sessionId) }.getOrNull()
        equalizer = runCatching {
            Equalizer(0, sessionId).also { eq ->
                bandCount = eq.numberOfBands.toInt()
                eq.bandLevelRange?.takeIf { it.size == 2 }?.let {
                    minBandLevelMb = it[0]
                    maxBandLevelMb = it[1]
                }
            }
        }.getOrNull()

        // Fallback to global mix if specific app session could not be attached
        if (sessionId != 0 && loudnessEnhancer == null && equalizer == null) {
            currentSessionId = 0
            loudnessEnhancer = runCatching { LoudnessEnhancer(0) }.getOrNull()
            bassBoost = runCatching { BassBoost(0, 0) }.getOrNull()
            virtualizer = runCatching { Virtualizer(0, 0) }.getOrNull()
            equalizer = runCatching { Equalizer(0, 0) }.getOrNull()
        }
    }

    private fun setEnabled(enabled: Boolean) {
        runCatching { loudnessEnhancer?.enabled = enabled }
        runCatching { bassBoost?.enabled = enabled }
        runCatching { virtualizer?.enabled = enabled }
        runCatching { equalizer?.enabled = enabled }
    }

    fun release() {
        runCatching { loudnessEnhancer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        runCatching { equalizer?.release() }
        loudnessEnhancer = null
        bassBoost = null
        virtualizer = null
        equalizer = null
        currentSessionId = -1
    }
}
