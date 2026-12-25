package com.maya.sentinel

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.maya.sentinel.data.AppThemeMode
import com.maya.sentinel.data.ConnectionSource
import com.maya.sentinel.ui.MayaUiState
import com.maya.sentinel.ui.MayaViewModel
import com.maya.sentinel.ui.components.AppUpdateDialog
import com.maya.sentinel.ui.components.ComfortRingGauge
import com.maya.sentinel.ui.components.FloatingBottomDock
import com.maya.sentinel.ui.components.MayaTileChamferShape
import com.maya.sentinel.ui.components.MoodAuraBackground
import com.maya.sentinel.ui.screens.AnalyticsScreen
import com.maya.sentinel.ui.screens.BrainScreen
import com.maya.sentinel.ui.screens.OverviewScreen
import com.maya.sentinel.ui.screens.StudioScreen
import com.maya.sentinel.ui.screens.SystemScreen
import com.maya.sentinel.ui.theme.MayaColors
import com.maya.sentinel.ui.theme.MayaTheme
import com.maya.sentinel.ui.theme.TabularNumStyle
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val vm: MayaViewModel = viewModel()
            val state by vm.uiState.collectAsState()
            val sysDark = isSystemInDarkTheme()
            val isDark = when (state.themeMode) {
                AppThemeMode.SYSTEM -> sysDark
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
            }

            DisposableEffect(isDark) {
                val style = if (isDark) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }

            MayaTheme(darkTheme = isDark) {
                MayaSentinelApp(vm = vm, isDark = isDark)
            }
        }
    }
}

@Composable
private fun MayaSentinelApp(
    vm: MayaViewModel,
    isDark: Boolean
) {
    val state by vm.uiState.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    val installPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        vm.onInstallPermissionResult(vm.canInstallPackages())
    }

    val openBrowserUrl: (String) -> Unit = { url ->
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        }.onFailure {
            vm.notifyInfo("Could not open browser")
        }
    }

    LaunchedEffect(state.appUpdate.pendingInstallRequestId) {
        if (state.appUpdate.pendingInstallRequestId > 0L) {
            vm.consumeInstallRequest()
            if (!vm.canInstallPackages()) {
                vm.markAwaitingInstallPermission()
                runCatching {
                    installPermLauncher.launch(vm.getUnknownSourcesIntent())
                }.onFailure { err ->
                    vm.onInstallLaunchFailed(err.message ?: "Unable to open install permission settings")
                }
            } else {
                val installIntent = vm.getInstallIntentForDownloadedApk()
                if (installIntent == null) {
                    vm.onInstallLaunchFailed("Downloaded APK not found. Please retry.")
                } else {
                    runCatching {
                        context.startActivity(installIntent)
                    }.onFailure { err ->
                        vm.onInstallLaunchFailed(err.message ?: "Unable to launch package installer")
                    }
                }
            }
        }
    }

    BackHandler(enabled = state.selectedTab != 0) {
        vm.selectTab(0)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) vm.setForeground(true)
            else if (event == Lifecycle.Event.ON_STOP) vm.setForeground(false)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.toastMessage) {
        if (state.toastMessage != null) {
            delay(2200L)
            vm.consumeToast()
        }
    }

    MoodAuraBackground(mood = state.telemetry.mood) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            TopCommandBar(
                state = state,
                isDark = isDark,
                onRefreshClick = { vm.refreshNow() },
                onToggleTheme = { vm.toggleTheme(isDark) }
            )

            Box(modifier = Modifier.weight(1f)) {
                Crossfade(targetState = state.selectedTab, label = "tabCrossfade") { tab ->
                    when (tab) {
                        0 -> OverviewScreen(
                            telemetry = state.telemetry,
                            hasLiveData = state.hasReceivedTelemetry,
                            connectionSource = state.connectionSource,
                            isDiscovering = state.isDiscovering,
                            isRefreshing = state.isRefreshing,
                            onTapGreet = { vm.sendCommand("chime") },
                            onDisarm = { vm.sendCommand("disarm", toastOnLocal = "Alarm disarmed") },
                            onSelectMode = { vm.setMode(it) },
                            onOpenBrain = { vm.selectTab(1) },
                            onOpenAnalytics = { vm.selectTab(2) },
                            onAutoDiscover = { vm.discoverDevices() },
                            onOpenSystem = { vm.selectTab(4) }
                        )
                        1 -> BrainScreen(
                            state = state,
                            onAskMaya = { vm.askMaya(it) },
                            onToggleTts = { vm.toggleTts() },
                            onClearChat = { vm.clearBrainChat() },
                            onToggleRule = { vm.toggleRule(it) },
                            onAddRule = { n, m, o, th, c, v, l -> vm.addCustomRule(n, m, o, th, c, v, l) },
                            onDeleteRule = { vm.deleteRule(it) },
                            onNotify = { vm.notifyInfo(it) }
                        )
                        2 -> AnalyticsScreen(
                            telemetry = state.telemetry,
                            history = state.history,
                            hasLiveData = state.hasReceivedTelemetry,
                            onSyncHistory = { vm.syncHistory() }
                        )
                        3 -> StudioScreen(
                            telemetry = state.telemetry,
                            hasLiveData = state.hasReceivedTelemetry,
                            isConnected = state.connectionSource != ConnectionSource.OFFLINE,
                            onSelectOledPage = { vm.setOledPage(it) },
                            onWakeOled = { vm.sendCommand("oled_wake", toastOnLocal = "OLED screen woken") },
                            onPlaySound = { vm.sendCommand(it) },
                            onSetVolume = { vm.setVolume(it) },
                            onToggleMute = { vm.toggleMute() },
                            onSelectGainMode = { vm.setGainMode(it) },
                            onStopAudio = { vm.sendCommand("stop_audio", toastOnLocal = "Audio silenced") }
                        )
                        else -> SystemScreen(
                            state = state,
                            onRescanHardware = { vm.sendCommand("rescan", toastOnLocal = "Hardware bus re-scanned") },
                            onTestPush = { vm.sendCommand("test_push", toastOnLocal = "Test push alert queued") },
                            onRebootEsp32 = { vm.sendCommand("reboot", toastOnLocal = "Rebooting ESP32...") },
                            onRunDiagnostics = { vm.runDiagnostics() },
                            onSaveSettings = { vm.saveSettings(it) },
                            onScanWifi = { vm.scanWifi() },
                            onSaveWifi = { s, p -> vm.saveWifi(s, p) },
                            onAutoDiscover = { vm.discoverDevices() },
                            onApplyConnectionLinks = { u, c -> vm.updateConnectionLinks(u, c) },
                            onUploadOtaUri = { uri -> vm.uploadOtaUri(uri) },
                            onSaveGeminiConfig = { k, m -> vm.updateGeminiConfig(k, m) },
                            onSelectThemeMode = { mode -> vm.setThemeMode(mode) },
                            onClearSettingsError = { vm.clearSettingsError() },
                            canInstallPackages = vm.canInstallPackages(),
                            onCheckForUpdates = { vm.checkForAppUpdates(manual = true) },
                            onDownloadUpdate = { vm.downloadAppUpdate() },
                            onCancelUpdateDownload = { vm.cancelAppUpdateDownload() },
                            onInstallUpdate = { vm.requestInstallUpdate() },
                            onOpenUpdateNotes = { vm.openUpdateDialog() },
                            onToggleAutoCheckUpdates = { vm.setAutoCheckUpdates(it) },
                            onOpenReleasesPage = { openBrowserUrl(vm.releasesPageUrl()) }
                        )
                    }
                }
            }
        }

        // Chamfered 5-Slot Hardware Bottom Deck
        FloatingBottomDock(
            selectedTab = state.selectedTab,
            onSelect = { vm.selectTab(it) },
            hasAppUpdate = state.appUpdate.availableRelease != null,
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        if (state.appUpdate.showPromptDialog && state.appUpdate.availableRelease != null) {
            AppUpdateDialog(
                state = state.appUpdate,
                canInstallPackages = vm.canInstallPackages(),
                onDownload = { vm.downloadAppUpdate() },
                onCancelDownload = { vm.cancelAppUpdateDownload() },
                onInstall = { vm.requestInstallUpdate() },
                onLater = { vm.dismissUpdateDialog() },
                onSkip = { vm.skipAvailableUpdate() },
                onOpenGitHub = openBrowserUrl
            )
        }

        // Floating Toast Pill anchored cleanly above the bottom deck (never overlaps headers)
        AnimatedVisibility(
            visible = state.toastMessage != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 92.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(MayaTileChamferShape)
                    .background(MayaColors.ToastSurface)
                    .border(0.9.dp, MayaColors.CyanBorder, MayaTileChamferShape)
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(MayaColors.AccentCyanBright)
                )
                Text(
                    text = state.toastMessage.orEmpty(),
                    color = MayaColors.TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun TopCommandBar(
    state: MayaUiState,
    isDark: Boolean,
    onRefreshClick: () -> Unit,
    onToggleTheme: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val t = state.telemetry
    val statusColor = when {
        state.isRefreshing -> MayaColors.AccentCyanBright
        t.alarm -> MayaColors.AccentRose
        state.connectionSource == ConnectionSource.LOCAL_WIFI -> MayaColors.AccentEmerald
        state.connectionSource == ConnectionSource.CLOUD_MQTT -> MayaColors.AccentCyanBright
        else -> MayaColors.TextMuted
    }
    val hostClean = state.activeUrl.removePrefix("http://").removePrefix("https://")
    val ageSec = if (state.lastTelemetryEpochMs > 0L) {
        ((System.currentTimeMillis() - state.lastTelemetryEpochMs) / 1000L).coerceAtLeast(0L)
    } else 0L
    val statusLine = when {
        state.isRefreshing -> "SYNCING // $hostClean"
        t.alarm -> "ALERT // INTRUDER"
        state.connectionSource == ConnectionSource.LOCAL_WIFI -> "LOCAL ${state.latencyMs}ms"
        state.connectionSource == ConnectionSource.CLOUD_MQTT -> "CLOUD MQTT"
        state.hasReceivedTelemetry -> "CACHED • ${ageSec}s"
        else -> "OFFLINE // $hostClean"
    }

    val waveTransition = rememberInfiniteTransition(label = "carrierWave")
    val phase by waveTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (t.alarm || state.isRefreshing) 550 else 1600,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "carrierPhase"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(MayaTileChamferShape)
                    .background(Color(0xFF090D16))
                    .border(0.9.dp, MayaColors.CyanBorder, MayaTileChamferShape),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_maya_brand),
                    contentDescription = null,
                    modifier = Modifier.size(26.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "[ M.A.Y.A. ]",
                        color = MayaColors.TextPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.8.sp,
                        maxLines = 1
                    )
                    Text(
                        text = "SENTINEL // v4",
                        color = MayaColors.SignalOrange,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp,
                        maxLines = 1
                    )
                }

                Spacer(Modifier.height(4.dp))

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onRefreshClick)
                        .padding(vertical = 2.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Live Animated Mini Carrier / ECG Waveform
                    Canvas(
                        modifier = Modifier
                            .width(42.dp)
                            .height(12.dp)
                    ) {
                        val midY = size.height / 2f
                        val pts = 24
                        val path = Path()
                        val isOnline = state.connectionSource != ConnectionSource.OFFLINE || state.isRefreshing
                        for (i in 0..pts) {
                            val frac = i.toFloat() / pts
                            val x = frac * size.width
                            val y = when {
                                t.alarm -> {
                                    val saw = sin(frac * 6f * PI.toFloat() + phase)
                                    midY - saw * (size.height * 0.44f)
                                }
                                isOnline -> {
                                    val env = exp(-((frac - 0.5f) * 3.2f) * ((frac - 0.5f) * 3.2f))
                                    val pulse = sin(frac * 4f * PI.toFloat() - phase) * env
                                    midY - pulse * (size.height * 0.42f)
                                }
                                else -> midY
                            }
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(
                            path = path,
                            color = statusColor,
                            style = Stroke(
                                width = 1.4.dp.toPx(),
                                cap = StrokeCap.Round,
                                pathEffect = if (!isOnline && !t.alarm) PathEffect.dashPathEffect(floatArrayOf(5f, 4f)) else null
                            )
                        )
                    }

                    Text(
                        text = statusLine,
                        style = TabularNumStyle.copy(
                            color = statusColor,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(width = 38.dp, height = 42.dp)
                .clip(MayaTileChamferShape)
                .background(MayaColors.GlassSurface2)
                .border(0.85.dp, MayaColors.HairlineBorder, MayaTileChamferShape)
                .clickable {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleTheme()
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                contentDescription = if (isDark) "Switch to Light Theme" else "Switch to Dark Theme",
                tint = if (isDark) MayaColors.AccentYellow else MayaColors.AccentIndigo,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(8.dp))
        ComfortRingGauge(score = t.comfortScore, hasData = state.hasReceivedTelemetry)
    }
}
