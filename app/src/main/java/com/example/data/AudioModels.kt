package com.example.data

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class SpatialMode(val label: String, val virtualizerPercent: Int, val eqTiltDb: List<Int>) {
    OFF("Off", 0, listOf(0, 0, 0, 0, 0)),
    MUSIC("Music", 55, listOf(2, 1, 0, 2, 3)),
    CINEMA("Cinema", 80, listOf(4, 2, 1, 1, 2)),
    GAME("Game", 70, listOf(3, 0, 2, 3, 4))
}

enum class EqPreset(val id: String, val label: String, val bandsDb: List<Float>) {
    FLAT("flat", "Flat", listOf(0f, 0f, 0f, 0f, 0f)),
    DEEP_BASS("deep_bass", "Deep Bass", listOf(8f, 5f, 0f, 1f, 2f)),
    CLUB("club", "Club", listOf(6f, 4f, 1f, 3f, 5f)),
    VOCAL("vocal", "Vocal", listOf(-2f, 1f, 5f, 4f, 1f)),
    ROCK("rock", "Rock", listOf(5f, 3f, -1f, 3f, 5f)),
    POP("pop", "Pop", listOf(2f, 4f, 1f, 3f, 4f)),
    HIP_HOP("hip_hop", "Hip-Hop", listOf(7f, 4f, 0f, 2f, 3f)),
    JAZZ("jazz", "Jazz", listOf(3f, 2f, 1f, 2f, 4f)),
    CLASSICAL("classical", "Classical", listOf(2f, 1f, 0f, 2f, 4f)),
    CUSTOM("custom", "Custom", listOf(0f, 0f, 0f, 0f, 0f));

    companion object {
        fun fromId(id: String): EqPreset = entries.firstOrNull { it.id == id } ?: FLAT
    }
}

enum class EngineStatus {
    STANDBY,
    ACTIVE_GLOBAL,
    ACTIVE_SESSION,
    LIMITED_ROM
}

data class PrivateDnsStatus(
    val isPrivateDnsActive: Boolean = false,
    val serverName: String? = null,
    val isNetworkConnected: Boolean = true,
    val checkedAtMillis: Long = 0L
)

data class DolbyPanelInfo(
    val hasDedicatedDolby: Boolean = false,
    val hasSystemEqualizer: Boolean = false,
    val controllerLabel: String = "System sound settings",
    val targetPackage: String? = null
)

data class SoundBoosterState(
    val isBoostEnabled: Boolean = false,
    /** 0..200 where 100 = 0 dB unity, >100 applies LoudnessEnhancer gain. */
    val boostPercent: Int = 100,
    /** 0..100 mapped to BassBoost strength 0..1000. */
    val bassPercent: Int = 0,
    /** 0..100 mapped to Virtualizer strength 0..1000. */
    val spatialPercent: Int = 0,
    val spatialMode: SpatialMode = SpatialMode.OFF,
    val eqPreset: EqPreset = EqPreset.FLAT,
    /** 5-band equalizer gains in dB (-15f..+15f). */
    val eqBandsDb: List<Float> = listOf(0f, 0f, 0f, 0f, 0f),
    val eqBandLabels: List<String> = listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz"),
    val safetyLimiterEnabled: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.DARK,
    /** Active listening seconds accumulated since last 30-min ad break (0..1800). */
    val adElapsedSeconds: Int = 0,
    val isAdBreakDue: Boolean = false,
    val adBreakEnabled: Boolean = true,
    val strictDnsGuardEnabled: Boolean = true,
    val activeAudioSessionId: Int = 0,
    val engineStatus: EngineStatus = EngineStatus.STANDBY,
    val isMusicPlaying: Boolean = false,
    val deviceVolume: Int = 8,
    val deviceMaxVolume: Int = 15,
    val privateDnsStatus: PrivateDnsStatus = PrivateDnsStatus(),
    val dolbyPanelInfo: DolbyPanelInfo = DolbyPanelInfo()
) {
    val maxAllowedBoost: Int
        get() = if (safetyLimiterEnabled) 160 else 200

    val adRemainingSeconds: Int
        get() = (AD_INTERVAL_SECONDS - adElapsedSeconds).coerceAtLeast(0)

    val extraGainDb: Float
        get() = if (!isBoostEnabled || boostPercent <= 100) 0f
        else ((boostPercent - 100) / 100f) * MAX_LOUDNESS_GAIN_DB

    companion object {
        const val AD_INTERVAL_SECONDS = 30 * 60 // 30 minutes
        const val MAX_LOUDNESS_GAIN_DB = 15f // 1500 mB
        const val DEFAULT_MIN_EQ_DB = -15f
        const val DEFAULT_MAX_EQ_DB = 15f
    }
}
