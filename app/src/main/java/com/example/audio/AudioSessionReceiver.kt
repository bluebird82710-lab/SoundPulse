package com.example.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect

/**
 * Listens for third-party media player audio effect sessions so SoundPulse can
 * attach its DSP chain directly to Spotify, YouTube Music, local players, etc.
 */
class AudioSessionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0)
        when (intent.action) {
            AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
                if (sessionId > 0) {
                    SoundBoostService.notifySession(context, sessionId)
                }
            }
            AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> {
                val repo = com.example.data.BoosterRepository.getInstance(context)
                if (repo.state.value.activeAudioSessionId == sessionId) {
                    SoundBoostService.notifySession(context, 0)
                }
            }
        }
    }
}
