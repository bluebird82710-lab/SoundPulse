package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private val Context.soundPulseDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "soundpulse_prefs"
)

/**
 * Process-wide single source of truth shared between Compose UI,
 * [com.example.audio.SoundBoostService], and [com.example.widget.SoundBoosterWidgetProvider].
 */
class BoosterRepository private constructor(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(SoundBoosterState())
    val state: StateFlow<SoundBoosterState> = _state.asStateFlow()

    @Volatile
    private var loaded = false

    init {
        scope.launch {
            loadFromDataStore()
        }
    }

    suspend fun ensureLoaded() {
        if (!loaded) {
            loadFromDataStore()
        }
    }

    private suspend fun loadFromDataStore() {
        runCatching {
            val prefs = appContext.soundPulseDataStore.data.first()
            val eqCsv = prefs[KEY_EQ_BANDS] ?: "0,0,0,0,0"
            val parsedBands = eqCsv.split(",")
                .mapNotNull { it.trim().toFloatOrNull() }
                .take(5)
                .let { if (it.size == 5) it else listOf(0f, 0f, 0f, 0f, 0f) }

            val themeMode = ThemeMode.entries.firstOrNull {
                it.name == prefs[KEY_THEME_MODE]
            } ?: ThemeMode.DARK

            val spatialMode = SpatialMode.entries.firstOrNull {
                it.name == prefs[KEY_SPATIAL_MODE]
            } ?: SpatialMode.OFF

            val preset = EqPreset.fromId(prefs[KEY_EQ_PRESET] ?: EqPreset.FLAT.id)
            val limiter = prefs[KEY_SAFETY_LIMITER] ?: true
            val maxBoost = if (limiter) 160 else 200
            val elapsed = (prefs[KEY_AD_ELAPSED] ?: 0).coerceIn(0, SoundBoosterState.AD_INTERVAL_SECONDS)

            _state.update { current ->
                current.copy(
                    isBoostEnabled = prefs[KEY_BOOST_ENABLED] ?: false,
                    boostPercent = (prefs[KEY_BOOST_PERCENT] ?: 125).coerceIn(0, maxBoost),
                    bassPercent = (prefs[KEY_BASS_PERCENT] ?: 35).coerceIn(0, 100),
                    spatialPercent = (prefs[KEY_SPATIAL_PERCENT] ?: 0).coerceIn(0, 100),
                    spatialMode = spatialMode,
                    eqPreset = preset,
                    eqBandsDb = parsedBands,
                    safetyLimiterEnabled = limiter,
                    themeMode = themeMode,
                    adElapsedSeconds = elapsed,
                    isAdBreakDue = elapsed >= SoundBoosterState.AD_INTERVAL_SECONDS,
                    adBreakEnabled = prefs[KEY_AD_BREAK_ENABLED] ?: true,
                    strictDnsGuardEnabled = prefs[KEY_STRICT_DNS_GUARD] ?: true
                )
            }
        }
        loaded = true
    }

    fun updateState(persist: Boolean = true, transform: (SoundBoosterState) -> SoundBoosterState) {
        var updated: SoundBoosterState? = null
        _state.update { current ->
            val next = transform(current)
            updated = next
            next
        }
        if (persist && updated != null) {
            val snapshot = updated!!
            scope.launch {
                saveToDataStore(snapshot)
            }
        }
    }

    private suspend fun saveToDataStore(s: SoundBoosterState) {
        runCatching {
            appContext.soundPulseDataStore.edit { prefs ->
                prefs[KEY_BOOST_ENABLED] = s.isBoostEnabled
                prefs[KEY_BOOST_PERCENT] = s.boostPercent
                prefs[KEY_BASS_PERCENT] = s.bassPercent
                prefs[KEY_SPATIAL_PERCENT] = s.spatialPercent
                prefs[KEY_SPATIAL_MODE] = s.spatialMode.name
                prefs[KEY_EQ_PRESET] = s.eqPreset.id
                prefs[KEY_EQ_BANDS] = s.eqBandsDb.joinToString(",")
                prefs[KEY_SAFETY_LIMITER] = s.safetyLimiterEnabled
                prefs[KEY_THEME_MODE] = s.themeMode.name
                prefs[KEY_AD_ELAPSED] = s.adElapsedSeconds
                prefs[KEY_AD_BREAK_ENABLED] = s.adBreakEnabled
                prefs[KEY_STRICT_DNS_GUARD] = s.strictDnsGuardEnabled
            }
        }
    }

    companion object {
        private val KEY_BOOST_ENABLED = booleanPreferencesKey("boost_enabled")
        private val KEY_BOOST_PERCENT = intPreferencesKey("boost_percent")
        private val KEY_BASS_PERCENT = intPreferencesKey("bass_percent")
        private val KEY_SPATIAL_PERCENT = intPreferencesKey("spatial_percent")
        private val KEY_SPATIAL_MODE = stringPreferencesKey("spatial_mode")
        private val KEY_EQ_PRESET = stringPreferencesKey("eq_preset")
        private val KEY_EQ_BANDS = stringPreferencesKey("eq_bands")
        private val KEY_SAFETY_LIMITER = booleanPreferencesKey("safety_limiter")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_AD_ELAPSED = intPreferencesKey("ad_elapsed_seconds")
        private val KEY_AD_BREAK_ENABLED = booleanPreferencesKey("ad_break_enabled")
        private val KEY_STRICT_DNS_GUARD = booleanPreferencesKey("strict_dns_guard")

        @Volatile
        private var instance: BoosterRepository? = null

        fun getInstance(context: Context): BoosterRepository {
            return instance ?: synchronized(this) {
                instance ?: BoosterRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
