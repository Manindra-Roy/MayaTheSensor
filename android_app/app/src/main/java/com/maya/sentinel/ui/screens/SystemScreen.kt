package com.maya.sentinel.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maya.sentinel.data.AppThemeMode
import com.maya.sentinel.data.AppUpdateStatus
import com.maya.sentinel.data.MayaAppUpdater
import com.maya.sentinel.data.MayaPinDiag
import com.maya.sentinel.data.MayaSettings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.maya.sentinel.ui.MayaUiState
import com.maya.sentinel.ui.components.AnimatedMetricBar
import com.maya.sentinel.ui.components.LuminousCtaButton
import com.maya.sentinel.ui.components.MayaTileChamferShape
import com.maya.sentinel.ui.components.ObsidianGlassCard
import com.maya.sentinel.ui.components.SectionHeader
import com.maya.sentinel.ui.components.StatusChip
import com.maya.sentinel.ui.theme.LocalMayaColors
import com.maya.sentinel.ui.theme.MayaColors
import com.maya.sentinel.ui.theme.TabularNumStyle

@Composable
fun SystemScreen(
    state: MayaUiState,
    onRescanHardware: () -> Unit,
    onTestPush: () -> Unit,
    onRebootEsp32: () -> Unit,
    onRunDiagnostics: () -> Unit,
    onSaveSettings: (MayaSettings) -> Unit,
    onScanWifi: () -> Unit,
    onSaveWifi: (String, String) -> Unit,
    onAutoDiscover: () -> Unit,
    onApplyConnectionLinks: (String, String) -> Unit,
    onUploadOtaUri: (Uri) -> Unit,
    onSaveGeminiConfig: (String, String) -> Unit = { _, _ -> },
    onSelectThemeMode: (AppThemeMode) -> Unit = {},
    onClearSettingsError: () -> Unit = {},
    canInstallPackages: Boolean = true,
    onCheckForUpdates: () -> Unit = {},
    onDownloadUpdate: () -> Unit = {},
    onCancelUpdateDownload: () -> Unit = {},
    onInstallUpdate: () -> Unit = {},
    onOpenUpdateNotes: () -> Unit = {},
    onToggleAutoCheckUpdates: (Boolean) -> Unit = {},
    onOpenReleasesPage: () -> Unit = {}
) {
    val t = state.telemetry
    val hasData = state.hasReceivedTelemetry
    var showRebootConfirm by remember { mutableStateOf(false) }

    // Threshold inputs (re-hydrates cleanly whenever activeUrl changes)
    var coffeeIn by remember { mutableStateOf("58.0") }
    var hiTempIn by remember { mutableStateOf("34.0") }
    var loTempIn by remember { mutableStateOf("14.0") }
    var hiHumIn by remember { mutableStateOf("75") }
    var oledSlpIn by remember { mutableStateOf("180") }
    var autoArmIn by remember { mutableStateOf("1800") }
    var ntfyIn by remember { mutableStateOf(true) }
    var hydrated by remember(state.activeUrl) { mutableStateOf(false) }

    LaunchedEffect(state.activeUrl, hasData, t.uptimeSec) {
        if (!hydrated && hasData) {
            coffeeIn = "%.1f".format(t.settings.coffeeTarget)
            hiTempIn = "%.1f".format(t.settings.highTempAlert)
            loTempIn = "%.1f".format(t.settings.lowTempAlert)
            hiHumIn = "%.0f".format(t.settings.highHumidity)
            oledSlpIn = t.settings.oledSleepSec.toString()
            autoArmIn = t.settings.autoArmSec.toString()
            ntfyIn = t.settings.ntfyEnabled
            hydrated = true
        }
    }

    // WiFi & Connection inputs
    var wifiSsidIn by remember { mutableStateOf("") }
    var wifiPassIn by remember { mutableStateOf("") }
    var showWifiPass by remember { mutableStateOf(false) }
    var urlIn by remember(state.activeUrl) { mutableStateOf(state.activeUrl) }
    var cloudIdIn by remember(state.cloudId) { mutableStateOf(state.cloudId) }
    var geminiKeyIn by remember(state.geminiApiKey) { mutableStateOf(state.geminiApiKey) }
    var geminiModelIn by remember(state.geminiModel) { mutableStateOf(state.geminiModel) }
    var showGeminiKey by remember { mutableStateOf(false) }

    val otaPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onUploadOtaUri(uri)
    }

    if (showRebootConfirm) {
        AlertDialog(
            onDismissRequest = { showRebootConfirm = false },
            containerColor = MayaColors.DialogSurface,
            title = {
                Text(
                    "REBOOT M.A.Y.A. SENTINEL?",
                    color = MayaColors.TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = { Text("The ESP32 will restart and reconnect in ~5 seconds.", color = MayaColors.TextMuted) },
            confirmButton = {
                TextButton(onClick = {
                    showRebootConfirm = false
                    onRebootEsp32()
                }) { Text("REBOOT", color = MayaColors.SignalOrange, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showRebootConfirm = false }) { Text("CANCEL", color = MayaColors.TextMuted, fontFamily = FontFamily.Monospace) }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 114.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // SYS//00 Appearance & Theme Selector
        item {
            ObsidianGlassCard {
                SectionHeader(
                    title = "INTERFACE THEME",
                    codeTag = "SYS//00",
                    icon = Icons.Rounded.Palette,
                    accent = MayaColors.AccentCyanBright,
                    trailing = {
                        StatusChip(
                            text = state.themeMode.spec,
                            color = MayaColors.AccentCyanBright,
                            showDot = true
                        )
                    }
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MayaTileChamferShape)
                        .background(MayaColors.GlassSurface2)
                        .border(0.85.dp, MayaColors.HairlineBorder, MayaTileChamferShape)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val itemShape = CutCornerShape(topStart = 3.dp, topEnd = 9.dp, bottomEnd = 3.dp, bottomStart = 9.dp)
                    AppThemeMode.entries.forEach { mode ->
                        val active = state.themeMode == mode
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(itemShape)
                                .then(
                                    if (active) {
                                        Modifier
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(
                                                        MayaColors.AccentCyanBright.copy(alpha = 0.18f),
                                                        MayaColors.ActiveTileBottom
                                                    )
                                                )
                                            )
                                            .border(0.8.dp, MayaColors.AccentCyanBright.copy(alpha = 0.45f), itemShape)
                                    } else Modifier
                                )
                                .clickable { onSelectThemeMode(mode) }
                                .padding(horizontal = 4.dp, vertical = 9.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = mode.label,
                                color = if (active) MayaColors.TextPrimary else MayaColors.TextSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                maxLines = 1
                            )
                            Spacer(Modifier.height(1.dp))
                            Text(
                                text = mode.spec,
                                color = if (active) MayaColors.AccentCyanBright else MayaColors.TextMuted,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 8.5.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // SYS//01 Hardware & MCU Telemetry
        item {
            ObsidianGlassCard {
                SectionHeader(
                    title = "HARDWARE & MCU BUS",
                    codeTag = "SYS//01",
                    icon = Icons.Rounded.Memory,
                    accent = MayaColors.AccentCyanBright,
                    trailing = {
                        StatusChip(
                            text = if (hasData) "v${t.version}" else "OFFLINE",
                            color = if (hasData) MayaColors.AccentCyanBright else MayaColors.TextMuted
                        )
                    }
                )
                Spacer(Modifier.height(10.dp))

                SysRow(
                    "0.96\" I2C OLED (SDA 21 / SCL 22)",
                    when {
                        !hasData -> "AWAITING LINK"
                        t.oledOk -> "0x${t.oledAddr.toString(16).uppercase()} ONLINE"
                        else -> "NOT FOUND"
                    },
                    when {
                        !hasData -> MayaColors.TextMuted
                        t.oledOk -> MayaColors.AccentEmerald
                        else -> MayaColors.SignalOrange
                    },
                    showDot = hasData
                )
                SysRow(
                    "DHT22 Air Sensor (GPIO 4)",
                    when {
                        !hasData -> "AWAITING LINK"
                        t.dhtValid -> "ONLINE (${"%.1f".format(t.airTempC)}°C / ${"%.0f".format(t.humidityPct)}%)"
                        else -> "CHECK GPIO 4"
                    },
                    when {
                        !hasData -> MayaColors.TextMuted
                        t.dhtValid -> MayaColors.AccentEmerald
                        else -> MayaColors.AccentRose
                    },
                    showDot = hasData
                )
                SysRow(
                    "DS18B20 1-Wire Probe",
                    when {
                        !hasData -> "AWAITING LINK"
                        t.probeValid -> "ONLINE (${"%.1f".format(t.probeTempC)}°C on GPIO ${t.probePin})"
                        else -> t.oneWireDiag.ifBlank { "Offline" }
                    },
                    when {
                        !hasData -> MayaColors.TextMuted
                        t.probeValid -> MayaColors.AccentEmerald
                        else -> MayaColors.AccentYellow
                    },
                    showDot = hasData
                )
                SysRow(
                    "HC-SR501 PIR Radar (GPIO ${t.pirPin})",
                    if (hasData) "READY (${t.motionCount} hits)" else "AWAITING LINK",
                    if (hasData) MayaColors.AccentEmerald else MayaColors.TextMuted,
                    showDot = hasData
                )
                SysRow(
                    "WiFi Network",
                    when {
                        !hasData -> "--"
                        t.wifiOk -> "${t.ssid} (${t.rssi} dBm)"
                        else -> "AP Mode (${t.apIp})"
                    },
                    if (hasData) MayaColors.TextPrimary else MayaColors.TextMuted
                )
                SysRow(
                    "Heap Free / Min Ever",
                    if (hasData && t.freeHeap > 0) "${"%.1f".format(t.freeHeap / 1024f)} KB / ${"%.1f".format(t.minFreeHeap / 1024f)} KB" else "--",
                    if (hasData) MayaColors.TextPrimary else MayaColors.TextMuted
                )
                SysRow(
                    "Last Reset Reason",
                    if (hasData) t.resetReason else "--",
                    if (hasData) MayaColors.AccentCyanBright else MayaColors.TextMuted,
                    divider = false
                )

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ActionTile("RE-SCAN", "I2C / 1-Wire", Icons.Rounded.Refresh, false, Modifier.weight(1f), onRescanHardware)
                    ActionTile("TEST PUSH", "ntfy.sh", Icons.Rounded.Router, false, Modifier.weight(1f), onTestPush)
                    ActionTile("REBOOT", "ESP32", Icons.Rounded.PowerSettingsNew, true, Modifier.weight(1f)) { showRebootConfirm = true }
                }
            }
        }

        // SYS//02 Live 1-Wire Pin Oscilloscope
        item {
            ObsidianGlassCard {
                SectionHeader(
                    title = "1-WIRE PIN OSCILLOSCOPE",
                    codeTag = "SYS//02",
                    icon = Icons.AutoMirrored.Rounded.ShowChart,
                    accent = MayaColors.AccentCyanBright,
                    trailing = {
                        StatusChip(
                            text = if (state.diagLoading) "CAPTURING" else "RUN SCOPE",
                            color = MayaColors.AccentCyanBright,
                            modifier = Modifier.clickable(enabled = !state.diagLoading, onClick = onRunDiagnostics)
                        )
                    }
                )
                Spacer(Modifier.height(10.dp))

                if (state.diagError != null) {
                    Text(state.diagError, color = MayaColors.AccentRose, fontFamily = FontFamily.Monospace, fontSize = 11.5.sp)
                } else if (state.diagPins.isEmpty()) {
                    Text(
                        text = "Tap \"RUN SCOPE\" to capture 4µs 1-Wire logic waveforms across candidate ESP32 GPIOs.",
                        color = MayaColors.TextMuted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.diagPins.forEach { pin ->
                            ScopePinCard(pin)
                        }
                    }
                }
            }
        }

        // SYS//03 Connection & Native mDNS Discovery
        item {
            ObsidianGlassCard {
                SectionHeader(
                    title = "DEVICE LINK & mDNS",
                    codeTag = "SYS//03",
                    icon = Icons.Rounded.Router,
                    accent = MayaColors.AccentEmerald,
                    trailing = {
                        StatusChip(
                            text = if (state.isDiscovering) "SCANNING" else "AUTO-DISCOVER",
                            color = MayaColors.AccentEmerald,
                            modifier = Modifier.clickable(enabled = !state.isDiscovering, onClick = onAutoDiscover)
                        )
                    }
                )

                if (state.discoveredDevices.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.discoveredDevices.forEach { dev ->
                            val selected = dev.url == state.activeUrl
                            val shape = CutCornerShape(topStart = 3.dp, topEnd = 10.dp, bottomEnd = 3.dp, bottomStart = 10.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .background(if (selected) MayaColors.AccentEmerald.copy(alpha = 0.14f) else MayaColors.GlassSurface2)
                                    .border(0.85.dp, if (selected) MayaColors.AccentEmerald.copy(alpha = 0.45f) else MayaColors.HairlineBorder, shape)
                                    .clickable {
                                        urlIn = dev.url
                                        onApplyConnectionLinks(dev.url, cloudIdIn)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Icon(Icons.Rounded.Radar, null, tint = MayaColors.AccentEmerald, modifier = Modifier.size(15.dp))
                                    Text(dev.name, color = MayaColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Text(
                                    text = dev.url.removePrefix("http://"),
                                    style = TabularNumStyle.copy(color = MayaColors.AccentEmerald, fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                MayaField("Local Device URL", urlIn, { urlIn = it }, placeholder = "http://maya.local")
                Spacer(Modifier.height(8.dp))
                MayaField("Cloud MQTT ID", cloudIdIn, { cloudIdIn = it }, placeholder = "maya-sentinel-7788")
                Spacer(Modifier.height(12.dp))
                LuminousCtaButton(
                    text = "Apply & Reconnect",
                    icon = Icons.Rounded.Refresh
                ) {
                    onApplyConnectionLinks(urlIn, cloudIdIn)
                }
            }
        }

        // SYS//04 Smart Thresholds & Alerts
        item {
            ObsidianGlassCard {
                SectionHeader(
                    title = "SMART THRESHOLDS",
                    codeTag = "SYS//04",
                    icon = Icons.Rounded.Tune,
                    accent = MayaColors.AccentEmerald,
                    trailing = {
                        StatusChip(
                            text = if (hasData) "NVS SYNCED" else "DEFAULTS",
                            color = if (hasData) MayaColors.AccentEmerald else MayaColors.TextMuted
                        )
                    }
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MayaField("Coffee Target °C", coffeeIn, { coffeeIn = it; onClearSettingsError() }, Modifier.weight(1f), KeyboardType.Decimal)
                    MayaField("High Heat °C", hiTempIn, { hiTempIn = it; onClearSettingsError() }, Modifier.weight(1f), KeyboardType.Decimal)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MayaField("Cold Alert °C", loTempIn, { loTempIn = it; onClearSettingsError() }, Modifier.weight(1f), KeyboardType.Decimal)
                    MayaField("High Humidity %", hiHumIn, { hiHumIn = it; onClearSettingsError() }, Modifier.weight(1f), KeyboardType.Number)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MayaField("OLED Sleep (s)", oledSlpIn, { oledSlpIn = it; onClearSettingsError() }, Modifier.weight(1f), KeyboardType.Number)
                    MayaField("Auto-Arm (s)", autoArmIn, { autoArmIn = it; onClearSettingsError() }, Modifier.weight(1f), KeyboardType.Number)
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("ntfy.sh Cloud Push Alerts", color = MayaColors.TextSecondary, fontSize = 12.5.sp)
                    Switch(
                        checked = ntfyIn,
                        onCheckedChange = { ntfyIn = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = MayaColors.AccentCyanBright
                        )
                    )
                }
                if (state.settingsError != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = state.settingsError,
                        color = MayaColors.AccentRose,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(10.dp))
                LuminousCtaButton(text = "Save Thresholds to Flash") {
                    onSaveSettings(
                        MayaSettings(
                            coffeeTarget = coffeeIn.toFloatOrNull() ?: Float.NaN,
                            highTempAlert = hiTempIn.toFloatOrNull() ?: Float.NaN,
                            lowTempAlert = loTempIn.toFloatOrNull() ?: Float.NaN,
                            highHumidity = hiHumIn.toFloatOrNull() ?: Float.NaN,
                            oledSleepSec = oledSlpIn.toIntOrNull() ?: -1,
                            autoArmSec = autoArmIn.toIntOrNull() ?: -1,
                            ntfyEnabled = ntfyIn
                        )
                    )
                }
            }
        }

        // SYS//05 WiFi Scanner & Provisioning
        item {
            ObsidianGlassCard {
                SectionHeader(
                    title = "WIFI PROVISIONING",
                    codeTag = "SYS//05",
                    icon = Icons.Rounded.Wifi,
                    accent = MayaColors.AccentCyanBright,
                    trailing = {
                        StatusChip(
                            text = if (state.wifiScanning) "SCANNING" else "SCAN WIFI",
                            color = MayaColors.AccentCyanBright,
                            modifier = Modifier.clickable(enabled = !state.wifiScanning, onClick = onScanWifi)
                        )
                    }
                )

                if (state.wifiNetworks.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.wifiNetworks.forEach { net ->
                            val shape = CutCornerShape(topStart = 3.dp, topEnd = 10.dp, bottomEnd = 3.dp, bottomStart = 10.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .background(MayaColors.GlassSurface2)
                                    .border(0.85.dp, MayaColors.HairlineBorder, shape)
                                    .clickable { wifiSsidIn = net.ssid }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Icon(Icons.Rounded.WifiFind, null, tint = MayaColors.AccentCyanBright, modifier = Modifier.size(15.dp))
                                    Text(net.ssid, color = MayaColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                    if (net.encrypted) {
                                        Icon(Icons.Rounded.Lock, null, tint = MayaColors.TextMuted, modifier = Modifier.size(12.dp))
                                    }
                                }
                                Text(
                                    text = "${net.rssi} dBm",
                                    style = TabularNumStyle.copy(color = MayaColors.AccentCyanBright, fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                MayaField("WiFi SSID", wifiSsidIn, { wifiSsidIn = it }, placeholder = "Router SSID")
                Spacer(Modifier.height(8.dp))
                MayaField(
                    label = "WiFi Password",
                    value = wifiPassIn,
                    onValueChange = { wifiPassIn = it },
                    placeholder = "Password",
                    password = !showWifiPass,
                    trailingIcon = {
                        IconButton(onClick = { showWifiPass = !showWifiPass }) {
                            Icon(
                                imageVector = if (showWifiPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showWifiPass) "Hide password" else "Show password",
                                tint = MayaColors.TextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                )
                Spacer(Modifier.height(12.dp))
                LuminousCtaButton(
                    text = "Connect & Save WiFi",
                    icon = Icons.Rounded.Wifi
                ) {
                    onSaveWifi(wifiSsidIn, wifiPassIn)
                }
            }
        }

        // SYS//06 Wireless OTA Firmware Updater
        item {
            ObsidianGlassCard {
                SectionHeader(
                    title = "WIRELESS OTA FIRMWARE",
                    codeTag = "SYS//06",
                    icon = Icons.Rounded.SystemUpdate,
                    accent = MayaColors.AccentEmerald,
                    trailing = {
                        StatusChip(
                            text = when {
                                state.otaUploading || state.otaProgress > 0 -> "${state.otaProgress}%"
                                hasData -> "READY"
                                else -> "OFFLINE"
                            },
                            color = if (hasData || state.otaUploading || state.otaProgress > 0) MayaColors.AccentEmerald else MayaColors.TextMuted
                        )
                    }
                )
                Spacer(Modifier.height(8.dp))
                Text(state.otaStatus, color = MayaColors.TextMuted, fontSize = 12.sp, lineHeight = 16.sp)
                Spacer(Modifier.height(10.dp))
                AnimatedMetricBar(
                    progress = state.otaProgress / 100f,
                    colors = listOf(MayaColors.AccentEmerald, MayaColors.AccentCyanBright)
                )
                Spacer(Modifier.height(12.dp))
                LuminousCtaButton(
                    text = if (state.otaUploading) "Uploading ${state.otaProgress}%..." else "Pick .bin & Flash OTA",
                    icon = Icons.Rounded.SystemUpdate,
                    enabled = !state.otaUploading
                ) {
                    otaPicker.launch(arrayOf("application/octet-stream", "*/*"))
                }
            }
        }

        // AI//07 Gemini Neural Copilot (Optional Cloud LLM Upgrade)
        item {
            val cloudReady = state.geminiApiKey.isNotBlank()
            ObsidianGlassCard(accentGlow = MayaColors.AccentIndigo) {
                SectionHeader(
                    title = "GEMINI NEURAL COPILOT",
                    codeTag = "AI//07",
                    icon = Icons.Rounded.Psychology,
                    accent = MayaColors.AccentIndigo,
                    trailing = {
                        StatusChip(
                            text = if (cloudReady) "CLOUD LLM READY" else "LOCAL EDGE ONLY",
                            color = if (cloudReady) MayaColors.AccentIndigo else MayaColors.AccentEmerald,
                            showDot = cloudReady
                        )
                    }
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Optional: add a Gemini API key to unlock conversational reasoning with tool calls. Leave blank to run 100% offline.",
                    color = MayaColors.TextMuted,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp
                )
                Spacer(Modifier.height(10.dp))
                MayaField(
                    label = "Gemini API Key (Optional)",
                    value = geminiKeyIn,
                    onValueChange = { geminiKeyIn = it },
                    placeholder = "AIza...",
                    password = !showGeminiKey,
                    trailingIcon = {
                        IconButton(onClick = { showGeminiKey = !showGeminiKey }) {
                            Icon(
                                imageVector = if (showGeminiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showGeminiKey) "Hide key" else "Show key",
                                tint = MayaColors.TextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("gemini-2.5-flash", "gemini-2.5-pro").forEach { modelId ->
                        val active = geminiModelIn == modelId
                        StatusChip(
                            text = modelId.uppercase(),
                            color = if (active) MayaColors.AccentIndigo else MayaColors.TextMuted,
                            showDot = active,
                            modifier = Modifier.clickable { geminiModelIn = modelId }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                LuminousCtaButton(
                    text = "Save AI Config",
                    icon = Icons.Rounded.Psychology
                ) {
                    onSaveGeminiConfig(geminiKeyIn, geminiModelIn)
                }
            }
        }

        // SYS//08 In-App Updates (GitHub Releases + SHA-256 Verification)
        item {
            val u = state.appUpdate
            val chipInfo = when (u.status) {
                AppUpdateStatus.CHECKING -> "CHECKING" to MayaColors.AccentCyanBright
                AppUpdateStatus.UP_TO_DATE -> "UP TO DATE" to MayaColors.AccentEmerald
                AppUpdateStatus.AVAILABLE -> "UPDATE ${u.availableRelease?.tagName.orEmpty()}" to MayaColors.AccentEmerald
                AppUpdateStatus.DOWNLOADING -> "DL ${u.downloadProgress}%" to MayaColors.AccentCyanBright
                AppUpdateStatus.VERIFYING -> "VERIFYING" to MayaColors.AccentCyanBright
                AppUpdateStatus.READY_TO_INSTALL -> "READY" to MayaColors.AccentEmerald
                AppUpdateStatus.AWAITING_PERMISSION -> "PERMISSION" to MayaColors.AccentYellow
                AppUpdateStatus.ERROR -> "ERROR" to MayaColors.AccentRose
                AppUpdateStatus.IDLE -> "v${u.currentVersion}" to MayaColors.TextMuted
            }
            val lastCheckedLabel = if (u.lastCheckedMs > 0L) {
                remember(u.lastCheckedMs) {
                    SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(u.lastCheckedMs))
                }
            } else {
                "Never"
            }

            ObsidianGlassCard(
                accentGlow = if (u.availableRelease != null) MayaColors.AccentEmerald else null
            ) {
                SectionHeader(
                    title = "APP UPDATES",
                    codeTag = "SYS//08",
                    icon = Icons.Rounded.SystemUpdate,
                    accent = MayaColors.AccentEmerald,
                    trailing = {
                        StatusChip(
                            text = chipInfo.first,
                            color = chipInfo.second,
                            showDot = u.availableRelease != null || u.status == AppUpdateStatus.UP_TO_DATE
                        )
                    }
                )
                Spacer(Modifier.height(10.dp))
                SysRow(
                    "Installed Version",
                    "v${u.currentVersion} • BUILD ${u.currentVersionCode}",
                    MayaColors.TextPrimary
                )
                SysRow(
                    "Latest Release",
                    u.availableRelease?.let { "v${it.versionName} (${MayaAppUpdater.formatBytes(it.apkSizeBytes)})" }
                        ?: if (u.status == AppUpdateStatus.UP_TO_DATE) "v${u.currentVersion} (Latest)" else "Not checked",
                    if (u.availableRelease != null) MayaColors.AccentEmerald else MayaColors.TextSecondary
                )
                SysRow(
                    "Last Checked",
                    lastCheckedLabel,
                    MayaColors.TextMuted,
                    divider = false
                )

                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-check on launch", color = MayaColors.TextSecondary, fontSize = 12.5.sp)
                    Switch(
                        checked = u.autoCheckEnabled,
                        onCheckedChange = onToggleAutoCheckUpdates,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = MayaColors.AccentEmerald
                        )
                    )
                }

                if (u.status == AppUpdateStatus.DOWNLOADING || u.status == AppUpdateStatus.VERIFYING) {
                    Spacer(Modifier.height(8.dp))
                    AnimatedMetricBar(
                        progress = if (u.status == AppUpdateStatus.VERIFYING) 1f else u.downloadProgress / 100f,
                        colors = listOf(MayaColors.AccentCyanBright, MayaColors.AccentEmerald)
                    )
                    Spacer(Modifier.height(5.dp))
                    val dlText = if (u.status == AppUpdateStatus.VERIFYING) {
                        "Verifying SHA-256 signature..."
                    } else {
                        val dl = MayaAppUpdater.formatBytes(u.downloadedBytes)
                        val tot = if (u.totalBytes > 0L) " / ${MayaAppUpdater.formatBytes(u.totalBytes)}" else ""
                        "Downloading ${u.downloadProgress}% ($dl$tot)"
                    }
                    Text(
                        text = dlText,
                        style = TabularNumStyle.copy(
                            color = MayaColors.AccentCyanBright,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                } else if (u.status == AppUpdateStatus.READY_TO_INSTALL || u.status == AppUpdateStatus.AWAITING_PERMISSION) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = null,
                            tint = if (canInstallPackages) MayaColors.AccentEmerald else MayaColors.AccentYellow,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = when {
                                !canInstallPackages -> "Allow \"Install unknown apps\" permission to install."
                                u.sha256Verified -> "SHA-256 verified against SHA256SUMS.txt."
                                else -> "APK downloaded and ready to install."
                            },
                            color = if (canInstallPackages) MayaColors.AccentEmerald else MayaColors.AccentYellow,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else if (u.errorMessage != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = u.errorMessage,
                        color = MayaColors.AccentRose,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp
                    )
                } else if (u.statusMessage.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = u.statusMessage,
                        color = MayaColors.TextMuted,
                        fontSize = 11.5.sp
                    )
                }

                Spacer(Modifier.height(12.dp))
                when (u.status) {
                    AppUpdateStatus.DOWNLOADING, AppUpdateStatus.VERIFYING -> {
                        LuminousCtaButton(
                            text = "Cancel Download",
                            enabled = u.status == AppUpdateStatus.DOWNLOADING,
                            onClick = onCancelUpdateDownload
                        )
                    }
                    AppUpdateStatus.READY_TO_INSTALL, AppUpdateStatus.AWAITING_PERMISSION -> {
                        LuminousCtaButton(
                            text = if (canInstallPackages) "Install Update" else "Grant Install Permission",
                            icon = if (canInstallPackages) Icons.Rounded.SystemUpdate else Icons.Rounded.Security,
                            onClick = onInstallUpdate
                        )
                    }
                    AppUpdateStatus.AVAILABLE -> {
                        LuminousCtaButton(
                            text = "Download & Install",
                            icon = Icons.Rounded.SystemUpdate,
                            onClick = onDownloadUpdate
                        )
                    }
                    else -> {
                        LuminousCtaButton(
                            text = if (u.status == AppUpdateStatus.CHECKING) "Checking..." else "Check for Updates",
                            icon = Icons.Rounded.Refresh,
                            enabled = u.status != AppUpdateStatus.CHECKING,
                            onClick = onCheckForUpdates
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (u.availableRelease != null) {
                        ActionTile(
                            title = "VIEW NOTES",
                            sub = u.availableRelease.tagName,
                            icon = Icons.Rounded.SystemUpdate,
                            danger = false,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenUpdateNotes
                        )
                    }
                    ActionTile(
                        title = "GITHUB RELEASES",
                        sub = "Open in browser",
                        icon = Icons.Rounded.OpenInBrowser,
                        danger = false,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenReleasesPage
                    )
                }
            }
        }
    }
}

@Composable
private fun ScopePinCard(pin: MayaPinDiag) {
    val shape = CutCornerShape(topStart = 4.dp, topEnd = 12.dp, bottomEnd = 4.dp, bottomStart = 12.dp)
    val badgeColor = when {
        pin.valid -> MayaColors.AccentEmerald
        pin.present -> MayaColors.SignalOrange
        else -> MayaColors.TextMuted
    }
    val palette = LocalMayaColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.ScopeBg)
            .border(0.85.dp, palette.ScopeBorder, shape)
            .padding(11.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "GPIO ${pin.gpio}" + if (pin.valid) " • ${"%.2f".format(pin.tempC)}°C" else "",
                style = TabularNumStyle.copy(color = palette.TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            )
            StatusChip(
                text = if (pin.valid) "VALID" else if (pin.present) "PRESENCE" else "IDLE",
                color = badgeColor,
                showDot = pin.valid || pin.present
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(pin.diag, color = palette.TextMuted, fontFamily = FontFamily.Monospace, fontSize = 10.sp)

        if (pin.wave.isNotEmpty()) {
            Spacer(Modifier.height(7.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
            ) {
                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                drawLine(palette.ScopeGridH, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), 0.8.dp.toPx(), pathEffect = dash)
                listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
                    drawLine(palette.ScopeGridV, Offset(size.width * frac, 0f), Offset(size.width * frac, size.height), 0.8.dp.toPx(), pathEffect = dash)
                }

                val n = pin.wave.length
                val stepW = size.width / n.toFloat()
                val highY = 3.dp.toPx()
                val lowY = size.height - 3.dp.toPx()
                val path = Path()
                for (i in 0 until n) {
                    val y = if (pin.wave[i] == '1') highY else lowY
                    val x = i * stepW
                    if (i == 0) {
                        path.moveTo(x, y)
                    } else {
                        val prevY = if (pin.wave[i - 1] == '1') highY else lowY
                        if (prevY != y) path.lineTo(x, y)
                        path.lineTo(x + stepW, y)
                    }
                }
                val traceColor = if (pin.valid) palette.AccentEmerald else palette.AccentCyanBright
                drawPath(
                    path = path,
                    color = traceColor.copy(alpha = 0.22f),
                    style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round)
                )
                drawPath(
                    path = path,
                    color = traceColor,
                    style = Stroke(width = 1.6.dp.toPx())
                )
            }
        }
    }
}

@Composable
private fun SysRow(
    k: String,
    v: String,
    vColor: Color,
    divider: Boolean = true,
    showDot: Boolean = false
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(k, color = MayaColors.TextMuted, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(start = 8.dp)
            ) {
                if (showDot) {
                    Box(
                        modifier = Modifier
                            .size(5.5.dp)
                            .background(vColor)
                    )
                }
                Text(
                    text = v,
                    style = TabularNumStyle.copy(
                        color = vColor,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
        if (divider) HorizontalDivider(color = MayaColors.SubtleDivider)
    }
}

@Composable
private fun ActionTile(
    title: String,
    sub: String,
    icon: ImageVector,
    danger: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val accent = if (danger) MayaColors.SignalOrange else MayaColors.AccentCyanBright
    Column(
        modifier = modifier
            .clip(MayaTileChamferShape)
            .background(
                if (danger) Brush.verticalGradient(listOf(MayaColors.DangerTileStart, MayaColors.DangerTileEnd))
                else Brush.verticalGradient(listOf(MayaColors.TileTop, MayaColors.GlassSurface2))
            )
            .border(
                0.85.dp,
                if (danger) MayaColors.SignalOrange.copy(alpha = 0.45f) else MayaColors.HairlineBorder,
                MayaTileChamferShape
            )
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = title,
            color = if (danger) MayaColors.DangerText else MayaColors.TextPrimary,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold
        )
        Text(sub, color = MayaColors.TextMuted, fontSize = 9.5.sp)
    }
}

@Composable
private fun MayaField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    placeholder: String = "",
    password: Boolean = false,
    trailingIcon: (@Composable () -> Unit)? = null
) {
    val fieldShape = CutCornerShape(topStart = 4.dp, topEnd = 10.dp, bottomEnd = 4.dp, bottomStart = 10.dp)
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontFamily = FontFamily.Monospace, fontSize = 10.5.sp) },
        placeholder = if (placeholder.isNotEmpty()) { { Text(placeholder, fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, color = MayaColors.TextDim) } } else null,
        singleLine = true,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        trailingIcon = trailingIcon,
        shape = fieldShape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MayaColors.AccentCyanBright,
            unfocusedBorderColor = MayaColors.HairlineBorder,
            focusedContainerColor = MayaColors.InputSurface,
            unfocusedContainerColor = MayaColors.InputSurface,
            focusedLabelColor = MayaColors.AccentCyanBright,
            unfocusedLabelColor = MayaColors.TextMuted,
            focusedTextColor = MayaColors.TextPrimary,
            unfocusedTextColor = MayaColors.TextPrimary
        ),
        modifier = modifier.fillMaxWidth()
    )
}
