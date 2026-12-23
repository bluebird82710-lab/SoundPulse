package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.EngineStatus
import com.example.data.SoundBoosterState
import com.example.ui.components.RotaryBoostKnob
import com.example.ui.components.SpectrumBarVisualizer
import com.example.ui.components.StudioCard
import com.example.ui.theme.LocalStudioPalette
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BoostScreen(
    state: SoundBoosterState,
    onToggleBoost: () -> Unit,
    onBoostChange: (Int) -> Unit,
    onVolumeChange: (Int) -> Unit,
    onBassChange: (Int) -> Unit,
    onSpatialChange: (Int) -> Unit,
    onOpenDolby: () -> Unit,
    onOpenDnsSettings: () -> Unit,
    onPinWidget: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Inline DNS warning banner when Private DNS is active
        if (state.privateDnsStatus.isPrivateDnsActive && state.strictDnsGuardEnabled) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = palette.clipContainer,
                    border = BorderStroke(1.dp, palette.clipRed.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenDnsSettings)
                        .testTag("dns_warning_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = "Private DNS warning",
                            tint = palette.clipRed,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Private DNS detected",
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.clipRed
                            )
                            Text(
                                text = state.privateDnsStatus.serverName
                                    ?.let { "$it • Tap to open settings" }
                                    ?: "Tap to disable in system Network settings",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "Open settings",
                            tint = palette.clipRed,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Hero rotary boost console card
        item {
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EngineStatusBadge(status = state.engineStatus, sessionId = state.activeAudioSessionId)
                }

                Spacer(Modifier.height(10.dp))

                RotaryBoostKnob(
                    boostPercent = state.boostPercent,
                    maxAllowedBoost = state.maxAllowedBoost,
                    isEnabled = state.isBoostEnabled,
                    extraGainDb = state.extraGainDb,
                    onBoostChange = onBoostChange,
                    onTogglePower = onToggleBoost,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )

                Spacer(Modifier.height(12.dp))

                SpectrumBarVisualizer(
                    isEnabled = state.isBoostEnabled,
                    isMusicPlaying = state.isMusicPlaying,
                    boostPercent = state.boostPercent,
                    bassPercent = state.bassPercent
                )

                Spacer(Modifier.height(14.dp))

                // Quick boost presets
                val presets = listOf(0, 60, 100, 125, 160, 200).filter { it <= state.maxAllowedBoost }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presets.forEach { pct ->
                        val selected = state.isBoostEnabled && state.boostPercent == pct
                        Surface(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { onBoostChange(pct) }
                                .testTag("boost_chip_$pct"),
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) palette.accentAmber else palette.trackWell,
                            border = BorderStroke(
                                1.dp,
                                if (selected) palette.accentAmber else palette.hairline
                            )
                        ) {
                            Text(
                                text = if (pct == 0) "MUTE" else "$pct%",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = state.isBoostEnabled && state.boostPercent >= 145) {
                    Row(
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = "Hearing safety warning",
                            tint = palette.clipRed,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.volume_safety_warning),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.clipRed
                        )
                    }
                }
            }
        }

        // Media Volume & Bass / Spatial sliders
        item {
            StudioCard {
                SliderRow(
                    icon = {
                        Icon(
                            Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = null,
                            tint = palette.accentTeal,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    title = stringResource(R.string.device_volume),
                    valueLabel = "${state.deviceVolume}/${state.deviceMaxVolume}",
                    value = state.deviceVolume.toFloat(),
                    range = 0f..state.deviceMaxVolume.toFloat().coerceAtLeast(1f),
                    accentColor = palette.accentTeal,
                    testTag = "device_volume_slider",
                    onValueChange = { onVolumeChange(it.toInt()) }
                )

                Spacer(Modifier.height(10.dp))

                SliderRow(
                    icon = {
                        Icon(
                            Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = palette.accentAmber,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    title = stringResource(R.string.bass_boost),
                    valueLabel = "${state.bassPercent}%",
                    value = state.bassPercent.toFloat(),
                    range = 0f..100f,
                    accentColor = palette.accentAmber,
                    testTag = "bass_boost_slider",
                    onValueChange = { onBassChange(it.toInt()) }
                )

                Spacer(Modifier.height(10.dp))

                SliderRow(
                    icon = {
                        Icon(
                            Icons.Rounded.SurroundSound,
                            contentDescription = null,
                            tint = palette.accentTeal,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    title = stringResource(R.string.spatial_surround),
                    valueLabel = "${state.spatialPercent}%",
                    value = state.spatialPercent.toFloat(),
                    range = 0f..100f,
                    accentColor = palette.accentTeal,
                    testTag = "spatial_slider",
                    onValueChange = { onSpatialChange(it.toInt()) }
                )
            }
        }

        // Dolby Atmos / System Sound Panel launcher
        item {
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SurroundSound,
                        contentDescription = null,
                        tint = palette.accentAmber,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.dolby_panel_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (state.dolbyPanelInfo.hasDedicatedDolby || state.dolbyPanelInfo.hasSystemEqualizer) {
                                "Detected: ${state.dolbyPanelInfo.controllerLabel}"
                            } else {
                                stringResource(R.string.dolby_fallback_desc)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onOpenDolby,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_dolby_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accentAmber,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.dolby_open_btn))
                    }
                    FilledTonalButton(
                        onClick = onPinWidget,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_pin_widget_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Widgets,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Pin widget")
                    }
                }
            }
        }
    }
}

@Composable
private fun EngineStatusBadge(status: EngineStatus, sessionId: Int) {
    val palette = LocalStudioPalette.current
    val (label, color, bg) = when (status) {
        EngineStatus.ACTIVE_GLOBAL -> Triple(
            stringResource(R.string.engine_active_global),
            palette.accentTeal,
            palette.tealContainer
        )
        EngineStatus.ACTIVE_SESSION -> Triple(
            "Session #$sessionId",
            palette.accentTeal,
            palette.tealContainer
        )
        EngineStatus.LIMITED_ROM -> Triple(
            stringResource(R.string.engine_limited_rom),
            palette.accentAmber,
            MaterialTheme.colorScheme.primaryContainer
        )
        EngineStatus.STANDBY -> Triple(
            stringResource(R.string.engine_standby),
            MaterialTheme.colorScheme.onSurfaceVariant,
            palette.trackWell
        )
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bg
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun SliderRow(
    icon: @Composable () -> Unit,
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accentColor: androidx.compose.ui.graphics.Color,
    testTag: String,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            icon()
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = accentColor
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.testTag(testTag),
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = LocalStudioPalette.current.trackWell
            )
        )
    }
}

fun formatCountdown(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "AD %02d:%02d".format(mins, secs)
}
