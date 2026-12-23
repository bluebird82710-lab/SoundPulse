package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.audio.SoundBoostService
import com.example.data.BoosterRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Quick-access home screen widget synced with [BoosterRepository] and [SoundBoostService].
 */
class SoundBoosterWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = BoosterRepository.getInstance(context)
                repo.ensureLoaded()
                val state = repo.state.value
                appWidgetIds.forEach { id ->
                    appWidgetManager.updateAppWidget(id, buildRemoteViews(context, state))
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action !in setOf(
                ACTION_TOGGLE_BOOST,
                ACTION_BOOST_PLUS,
                ACTION_BOOST_MINUS,
                ACTION_TOGGLE_BASS
            )
        ) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = BoosterRepository.getInstance(context)
                repo.ensureLoaded()
                when (action) {
                    ACTION_TOGGLE_BOOST -> {
                        repo.updateState { it.copy(isBoostEnabled = !it.isBoostEnabled) }
                    }
                    ACTION_BOOST_PLUS -> {
                        repo.updateState {
                            val next = (it.boostPercent + 10).coerceAtMost(it.maxAllowedBoost)
                            it.copy(boostPercent = next, isBoostEnabled = true)
                        }
                    }
                    ACTION_BOOST_MINUS -> {
                        repo.updateState {
                            val next = (it.boostPercent - 10).coerceAtLeast(0)
                            it.copy(boostPercent = next)
                        }
                    }
                    ACTION_TOGGLE_BASS -> {
                        repo.updateState {
                            val nextBass = if (it.bassPercent > 0) 0 else 60
                            it.copy(bassPercent = nextBass, isBoostEnabled = true)
                        }
                    }
                }
                SoundBoostService.start(context)
                refreshAll(context)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE_BOOST = "com.example.widget.ACTION_TOGGLE_BOOST"
        const val ACTION_BOOST_PLUS = "com.example.widget.ACTION_BOOST_PLUS"
        const val ACTION_BOOST_MINUS = "com.example.widget.ACTION_BOOST_MINUS"
        const val ACTION_TOGGLE_BASS = "com.example.widget.ACTION_TOGGLE_BASS"

        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, SoundBoosterWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            val state = BoosterRepository.getInstance(context).state.value
            val views = buildRemoteViews(context, state)
            ids.forEach { manager.updateAppWidget(it, views) }
        }

        fun requestPin(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            val manager = AppWidgetManager.getInstance(context)
            if (!manager.isRequestPinAppWidgetSupported) return false
            val component = ComponentName(context, SoundBoosterWidgetProvider::class.java)
            return manager.requestPinAppWidget(component, null, null)
        }

        private fun buildRemoteViews(
            context: Context,
            state: com.example.data.SoundBoosterState
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_sound_booster)
            views.setTextViewText(R.id.widget_boost_value, "${state.boostPercent}%")
            views.setTextViewText(
                R.id.widget_toggle_btn,
                if (state.isBoostEnabled) "ON" else "OFF"
            )
            views.setInt(
                R.id.widget_toggle_btn,
                "setBackgroundResource",
                if (state.isBoostEnabled) R.drawable.widget_btn_active else R.drawable.widget_btn_idle
            )
            views.setTextColor(
                R.id.widget_toggle_btn,
                if (state.isBoostEnabled) Color.parseColor("#10141A") else Color.parseColor("#F2F5F9")
            )

            val bassActive = state.bassPercent > 0 && state.isBoostEnabled
            views.setTextViewText(R.id.widget_bass_btn, "Bass ${state.bassPercent}%")
            views.setInt(
                R.id.widget_bass_btn,
                "setBackgroundResource",
                if (bassActive) R.drawable.widget_btn_active else R.drawable.widget_btn_idle
            )
            views.setTextColor(
                R.id.widget_bass_btn,
                if (bassActive) Color.parseColor("#10141A") else Color.parseColor("#F2F5F9")
            )

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            views.setOnClickPendingIntent(
                R.id.widget_header_area,
                PendingIntent.getActivity(
                    context,
                    10,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            views.setOnClickPendingIntent(R.id.widget_toggle_btn, actionIntent(context, ACTION_TOGGLE_BOOST, 11))
            views.setOnClickPendingIntent(R.id.widget_minus_btn, actionIntent(context, ACTION_BOOST_MINUS, 12))
            views.setOnClickPendingIntent(R.id.widget_plus_btn, actionIntent(context, ACTION_BOOST_PLUS, 13))
            views.setOnClickPendingIntent(R.id.widget_bass_btn, actionIntent(context, ACTION_TOGGLE_BASS, 14))
            return views
        }

        private fun actionIntent(context: Context, action: String, reqCode: Int): PendingIntent {
            val intent = Intent(context, SoundBoosterWidgetProvider::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
