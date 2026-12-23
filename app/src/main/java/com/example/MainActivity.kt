package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import android.app.Activity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ads.AdMobManager
import com.example.ui.SoundPulseViewModel
import com.example.ui.components.AdBreakDialog
import com.example.ui.components.AdMobBanner
import com.example.ui.screens.BoostScreen
import com.example.ui.screens.ControlsScreen
import com.example.ui.screens.EqualizerScreen
import com.example.ui.theme.LocalStudioPalette
import com.example.ui.theme.SoundPulseTheme
import kotlinx.coroutines.launch

enum class SoundPulseTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    BOOST(R.string.nav_boost, Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq, "nav_boost"),
    EQUALIZER(R.string.nav_equalizer, Icons.Rounded.Equalizer, Icons.Outlined.Equalizer, "nav_equalizer"),
    CONTROLS(R.string.nav_settings, Icons.Rounded.Tune, Icons.Outlined.Tune, "nav_controls")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AdMobManager.initialize(this)
        setContent {
            SoundPulseApp()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundPulseApp(viewModel: SoundPulseViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var currentTab by rememberSaveable { mutableStateOf(SoundPulseTab.BOOST) }
    var widgetFeedback by remember { mutableStateOf<String?>(null) }
    var showFallbackBreakDialog by remember { mutableStateOf(false) }

    // Return to primary Boost tab on Back press from secondary tabs
    BackHandler(enabled = currentTab != SoundPulseTab.BOOST) {
        currentTab = SoundPulseTab.BOOST
    }

    // Request POST_NOTIFICATIONS runtime permission on Android 13+
    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Service runs gracefully either way */ }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Automatically show real Google Mobile Ads interstitial when the 30-min timer hits zero
    LaunchedEffect(state.isAdBreakDue) {
        if (state.isAdBreakDue) {
            val shown = activity?.let { act ->
                AdMobManager.showInterstitialIfReady(act) {
                    showFallbackBreakDialog = false
                    viewModel.acknowledgeAdBreak()
                }
            } ?: false
            if (!shown) {
                // Fall back to the informative break dialog (e.g. offline or Private DNS blocking ads)
                showFallbackBreakDialog = true
            }
        } else {
            showFallbackBreakDialog = false
        }
    }

    // Refresh Private DNS, Dolby panel, and hardware volume whenever app returns to foreground
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshSystemInfo()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val handlePinWidget: () -> Unit = {
        val pinned = viewModel.pinHomeWidget()
        val msg = if (pinned) {
            "Confirm on your home screen to add SoundPulse."
        } else {
            context.getString(R.string.widget_pin_unsupported)
        }
        widgetFeedback = msg
        scope.launch {
            snackbarHostState.showSnackbar(msg)
        }
    }

    SoundPulseTheme(themeMode = state.themeMode) {
        val palette = LocalStudioPalette.current

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = palette.canvas,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    CenterAlignedTopAppBar(
                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                            containerColor = palette.canvas,
                            titleContentColor = MaterialTheme.colorScheme.onBackground
                        ),
                        title = {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.headlineMedium
                            )
                        },
                        actions = {
                            IconButton(
                                onClick = { viewModel.toggleQuickTheme() },
                                modifier = Modifier.testTag("quick_theme_toggle")
                            ) {
                                Icon(
                                    imageVector = if (palette.isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                    contentDescription = if (palette.isDark) "Switch to light mode" else "Switch to dark mode",
                                    tint = palette.accentAmber
                                )
                            }
                        }
                    )
                },
                bottomBar = {
                    Column {
                        AdMobBanner()
                        if (!useRail) {
                            NavigationBar(
                                containerColor = palette.surface,
                                tonalElevation = 0.dp
                            ) {
                                SoundPulseTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentTab = tab },
                                        modifier = Modifier.testTag(tab.testTag),
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes)
                                            )
                                        },
                                        label = { Text(stringResource(tab.labelRes)) }
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(containerColor = palette.surface) {
                            Spacer(Modifier.weight(0.2f))
                            SoundPulseTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    modifier = Modifier.testTag(tab.testTag),
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) }
                                )
                            }
                            Spacer(Modifier.weight(1f))
                        }
                    }

                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        val contentModifier = Modifier.widthIn(max = 640.dp)
                        when (currentTab) {
                            SoundPulseTab.BOOST -> BoostScreen(
                                state = state,
                                onToggleBoost = viewModel::toggleBoost,
                                onBoostChange = viewModel::setBoostPercent,
                                onVolumeChange = viewModel::setDeviceVolume,
                                onBassChange = viewModel::setBassPercent,
                                onSpatialChange = viewModel::setSpatialPercent,
                                onOpenDolby = viewModel::openDolbyPanel,
                                onOpenDnsSettings = viewModel::openPrivateDnsSettings,
                                onPinWidget = handlePinWidget,
                                modifier = contentModifier
                            )
                            SoundPulseTab.EQUALIZER -> EqualizerScreen(
                                state = state,
                                onSelectPreset = viewModel::selectEqPreset,
                                onBandChange = viewModel::setEqBand,
                                onResetFlat = viewModel::resetEqFlat,
                                onSelectSpatialMode = viewModel::selectSpatialMode,
                                modifier = contentModifier
                            )
                            SoundPulseTab.CONTROLS -> ControlsScreen(
                                state = state,
                                onSelectTheme = viewModel::setThemeMode,
                                onToggleSafetyLimiter = viewModel::setSafetyLimiter,
                                onPinWidget = handlePinWidget,
                                widgetFeedback = widgetFeedback,
                                modifier = contentModifier
                            )
                        }
                    }
                }
            }

            // Fallback break dialog if real interstitial couldn't load (offline or Private DNS blocked)
            if (showFallbackBreakDialog && state.isAdBreakDue) {
                AdBreakDialog(
                    dnsStatus = state.privateDnsStatus,
                    strictDnsGuard = state.strictDnsGuardEnabled,
                    onOpenDnsSettings = viewModel::openPrivateDnsSettings,
                    onResume = {
                        showFallbackBreakDialog = false
                        viewModel.acknowledgeAdBreak()
                        AdMobManager.loadInterstitial(context)
                    }
                )
            }
        }
    }
}
