package com.example.audio

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.audiofx.AudioEffect
import android.provider.Settings
import com.example.data.DolbyPanelInfo

/**
 * Discovers and launches the device's built-in Dolby Atmos or system audio effects panel
 * without claiming proprietary codec ownership.
 */
object DolbyPanelLauncher {

    private val knownDolbyPackages = listOf(
        "com.dolby.daxappui" to "Dolby Atmos",
        "com.dolby.daxapp" to "Dolby Atmos",
        "com.samsung.android.soundassistant" to "Sound Assistant"
    )

    fun inspect(context: Context): DolbyPanelInfo {
        val pm = context.packageManager

        for ((pkg, label) in knownDolbyPackages) {
            val launchIntent = pm.getLaunchIntentForPackage(pkg)
            if (launchIntent != null) {
                return DolbyPanelInfo(
                    hasDedicatedDolby = pkg.contains("dolby"),
                    hasSystemEqualizer = true,
                    controllerLabel = label,
                    targetPackage = pkg
                )
            }
        }

        val fxIntent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL)
        val resolved = pm.resolveActivity(fxIntent, PackageManager.MATCH_DEFAULT_ONLY)
        if (resolved != null) {
            val appLabel = resolved.loadLabel(pm).toString().ifBlank { "System Audio Effects" }
            return DolbyPanelInfo(
                hasDedicatedDolby = appLabel.contains("dolby", ignoreCase = true),
                hasSystemEqualizer = true,
                controllerLabel = appLabel,
                targetPackage = resolved.activityInfo.packageName
            )
        }

        return DolbyPanelInfo(
            hasDedicatedDolby = false,
            hasSystemEqualizer = false,
            controllerLabel = "System sound settings",
            targetPackage = null
        )
    }

    fun launch(context: Context, audioSessionId: Int = 0): Boolean {
        val info = inspect(context)
        val pm = context.packageManager

        // 1. Try dedicated Dolby Atmos / OEM sound package
        info.targetPackage?.let { pkg ->
            val pkgIntent = pm.getLaunchIntentForPackage(pkg)
            if (pkgIntent != null) {
                pkgIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (runCatching { context.startActivity(pkgIntent) }.isSuccess) return true
            }
        }

        // 2. Try standard Android audio effects control panel
        val fxIntent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
            putExtra(AudioEffect.EXTRA_AUDIO_SESSION, audioSessionId)
            putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (pm.resolveActivity(fxIntent, PackageManager.MATCH_DEFAULT_ONLY) != null) {
            if (runCatching { context.startActivity(fxIntent) }.isSuccess) return true
        }

        // 3. Fallback to Android Sound settings
        val soundSettings = Intent(Settings.ACTION_SOUND_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(soundSettings) }.isSuccess
    }
}
