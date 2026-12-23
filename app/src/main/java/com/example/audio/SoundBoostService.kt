package com.example.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.BoosterRepository
import com.example.data.EngineStatus
import com.example.data.SoundBoosterState
import com.example.widget.SoundBoosterWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Foreground service maintaining system-wide audio effects, tracking the 30-minute
 * active listening session timer, and synchronizing the home screen widget.
 */
class SoundBoostService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var repository: BoosterRepository
    private lateinit var audioEngine: AudioEngineManager

    private var timerJob: Job? = null
    private var stateJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        repository = BoosterRepository.getInstance(this)
        audioEngine = AudioEngineManager(this)
        createNotificationChannel()
        observeState()
        startSessionTicker()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE_BOOST -> {
                repository.updateState { it.copy(isBoostEnabled = !it.isBoostEnabled) }
            }
            ACTION_RESET_BOOST -> {
                repository.updateState {
                    it.copy(
                        isBoostEnabled = false,
                        boostPercent = 100,
                        bassPercent = 0,
                        spatialPercent = 0
                    )
                }
            }
            ACTION_SESSION_CHANGED -> {
                val sessionId = intent.getIntExtra(EXTRA_SESSION_ID, 0)
                repository.updateState(persist = false) { it.copy(activeAudioSessionId = sessionId) }
            }
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val current = repository.state.value
        val notification = buildNotification(current)
        if (current.isBoostEnabled) {
            startForeground(NOTIFICATION_ID, notification)
        } else {
            // Still enter foreground briefly if started via startForegroundService on API 26+
            if (intent?.action == ACTION_START) {
                startForeground(NOTIFICATION_ID, notification)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.notify(NOTIFICATION_ID, notification)
        }

        return START_STICKY
    }

    private fun observeState() {
        stateJob = serviceScope.launch {
            repository.ensureLoaded()
            repository.state.collectLatest { state ->
                val status = audioEngine.apply(state)
                val labels = audioEngine.readBandLabels()
                val (vol, maxVol) = audioEngine.getMusicVolume()
                val playing = audioEngine.isMusicActive()

                if (status != state.engineStatus ||
                    labels != state.eqBandLabels ||
                    vol != state.deviceVolume ||
                    maxVol != state.deviceMaxVolume ||
                    playing != state.isMusicPlaying
                ) {
                    repository.updateState(persist = false) {
                        it.copy(
                            engineStatus = status,
                            eqBandLabels = labels,
                            deviceVolume = vol,
                            deviceMaxVolume = maxVol,
                            isMusicPlaying = playing
                        )
                    }
                }

                val nm = getSystemService(NotificationManager::class.java)
                nm?.notify(NOTIFICATION_ID, buildNotification(state.copy(engineStatus = status)))
                SoundBoosterWidgetProvider.refreshAll(this@SoundBoostService)
            }
        }
    }

    private fun startSessionTicker() {
        timerJob = serviceScope.launch {
            var tickCount = 0
            while (true) {
                delay(1000L)
                tickCount++
                val s = repository.state.value

                // Poll device volume and music state every second so UI stays responsive
                val (vol, maxVol) = audioEngine.getMusicVolume()
                val playing = audioEngine.isMusicActive()

                val shouldIncrementAdTimer = s.isBoostEnabled && s.adBreakEnabled && !s.isAdBreakDue
                if (shouldIncrementAdTimer) {
                    val nextElapsed = (s.adElapsedSeconds + 1).coerceAtMost(SoundBoosterState.AD_INTERVAL_SECONDS)
                    val due = nextElapsed >= SoundBoosterState.AD_INTERVAL_SECONDS
                    val persistTick = due || tickCount % 15 == 0
                    repository.updateState(persist = persistTick) {
                        it.copy(
                            adElapsedSeconds = nextElapsed,
                            isAdBreakDue = due,
                            deviceVolume = vol,
                            deviceMaxVolume = maxVol,
                            isMusicPlaying = playing
                        )
                    }
                } else if (vol != s.deviceVolume || maxVol != s.deviceMaxVolume || playing != s.isMusicPlaying) {
                    repository.updateState(persist = false) {
                        it.copy(
                            deviceVolume = vol,
                            deviceMaxVolume = maxVol,
                            isMusicPlaying = playing
                        )
                    }
                }
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(state: SoundBoosterState): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = Intent(this, SoundBoostService::class.java).apply {
            action = ACTION_TOGGLE_BOOST
        }
        val togglePending = PendingIntent.getService(
            this,
            1,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val resetIntent = Intent(this, SoundBoostService::class.java).apply {
            action = ACTION_RESET_BOOST
        }
        val resetPending = PendingIntent.getService(
            this,
            2,
            resetIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusTitle = if (state.isBoostEnabled) {
            "Boost ${state.boostPercent}%  •  Bass ${state.bassPercent}%"
        } else {
            "SoundPulse Standby"
        }

        val statusText = when (state.engineStatus) {
            EngineStatus.ACTIVE_GLOBAL -> "Global audio mix active"
            EngineStatus.ACTIVE_SESSION -> "Active on session #${state.activeAudioSessionId}"
            EngineStatus.LIMITED_ROM -> "Device volume mode active"
            EngineStatus.STANDBY -> "Tap Toggle to boost system audio"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_soundpulse)
            .setContentTitle(statusTitle)
            .setContentText(statusText)
            .setContentIntent(openPending)
            .setOngoing(state.isBoostEnabled)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, getString(R.string.notif_action_toggle), togglePending)
            .addAction(0, getString(R.string.notif_action_reset), resetPending)
            .build()
    }

    override fun onDestroy() {
        timerJob?.cancel()
        stateJob?.cancel()
        serviceScope.cancel()
        audioEngine.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "soundpulse_engine_channel"
        const val NOTIFICATION_ID = 1042

        const val ACTION_START = "com.example.audio.ACTION_START"
        const val ACTION_STOP = "com.example.audio.ACTION_STOP"
        const val ACTION_TOGGLE_BOOST = "com.example.audio.ACTION_TOGGLE_BOOST"
        const val ACTION_RESET_BOOST = "com.example.audio.ACTION_RESET_BOOST"
        const val ACTION_SESSION_CHANGED = "com.example.audio.ACTION_SESSION_CHANGED"
        const val EXTRA_SESSION_ID = "extra_session_id"

        fun start(context: Context) {
            val intent = Intent(context, SoundBoostService::class.java).apply {
                action = ACTION_START
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun notifySession(context: Context, sessionId: Int) {
            val repo = BoosterRepository.getInstance(context)
            repo.updateState(persist = false) { it.copy(activeAudioSessionId = sessionId) }
            if (repo.state.value.isBoostEnabled) {
                val intent = Intent(context, SoundBoostService::class.java).apply {
                    action = ACTION_SESSION_CHANGED
                    putExtra(EXTRA_SESSION_ID, sessionId)
                }
                runCatching {
                    ContextCompat.startForegroundService(context, intent)
                }
            }
        }
    }
}
