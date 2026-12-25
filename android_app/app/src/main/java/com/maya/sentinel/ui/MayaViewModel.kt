package com.maya.sentinel.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.maya.sentinel.BuildConfig
import com.maya.sentinel.ai.MayaAutomationEngine
import com.maya.sentinel.ai.MayaBrainEngine
import com.maya.sentinel.ai.MayaGeminiClient
import com.maya.sentinel.ai.MayaLocalPredictor
import com.maya.sentinel.ai.MayaTtsSpeaker
import com.maya.sentinel.data.AppThemeMode
import com.maya.sentinel.data.AppUpdateStatus
import com.maya.sentinel.data.AppUpdateUiState
import com.maya.sentinel.data.AutomationRule
import com.maya.sentinel.data.BrainMessage
import com.maya.sentinel.data.BrainToolCall
import com.maya.sentinel.data.ConnectionSource
import com.maya.sentinel.data.DiscoveredDevice
import com.maya.sentinel.data.EventSeverity
import com.maya.sentinel.data.GainMode
import com.maya.sentinel.data.IntelligenceEvent
import com.maya.sentinel.data.MayaAppUpdater
import com.maya.sentinel.data.MayaDiscovery
import com.maya.sentinel.data.MayaHistoryPoint
import com.maya.sentinel.data.MayaMode
import com.maya.sentinel.data.MayaMqttClient
import com.maya.sentinel.data.MayaPinDiag
import com.maya.sentinel.data.MayaPreferences
import com.maya.sentinel.data.MayaRepository
import com.maya.sentinel.data.MayaSettings
import com.maya.sentinel.data.MayaTelemetry
import com.maya.sentinel.data.MayaWifiNet
import com.maya.sentinel.data.RuleMetric
import com.maya.sentinel.data.RuleOperator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.concurrent.atomic.AtomicLong

data class MayaUiState(
    val telemetry: MayaTelemetry = MayaTelemetry(),
    val hasReceivedTelemetry: Boolean = false,
    val lastTelemetryEpochMs: Long = 0L,
    val isRefreshing: Boolean = false,
    val connectionSource: ConnectionSource = ConnectionSource.OFFLINE,
    val latencyMs: Long = 0L,
    val activeUrl: String = MayaPreferences.DEFAULT_DEVICE_URL,
    val cloudId: String = MayaPreferences.DEFAULT_CLOUD_ID,
    val mqttConnected: Boolean = false,
    val isDiscovering: Boolean = false,
    val discoveredDevices: List<DiscoveredDevice> = emptyList(),
    val history: List<MayaHistoryPoint> = emptyList(),
    val historyHydrated: Boolean = false,
    val diagPins: List<MayaPinDiag> = emptyList(),
    val diagLoading: Boolean = false,
    val diagError: String? = null,
    val wifiNetworks: List<MayaWifiNet> = emptyList(),
    val wifiScanning: Boolean = false,
    val settingsError: String? = null,
    val otaProgress: Int = 0,
    val otaStatus: String = "Select a compiled .bin firmware image for wireless OTA.",
    val otaUploading: Boolean = false,
    val toastMessage: String? = null,
    val selectedTab: Int = 0,
    // v4.0 Neural Brain & Autonomous Intelligence
    val brainMessages: List<BrainMessage> = listOf(
        BrainMessage(
            id = 1L,
            isUser = false,
            text = "M.A.Y.A. Brain ready (Local Engine). Connect an ESP32 Sentinel for live telemetry and hardware control.",
            engineTag = "LOCAL EDGE"
        )
    ),
    val brainThinking: Boolean = false,
    val geminiApiKey: String = "",
    val geminiModel: String = MayaPreferences.DEFAULT_GEMINI_MODEL,
    val ttsEnabled: Boolean = false,
    val automationRules: List<AutomationRule> = MayaAutomationEngine.defaultRules(),
    val intelligenceEvents: List<IntelligenceEvent> = emptyList(),
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val appUpdate: AppUpdateUiState = AppUpdateUiState()
)

class MayaViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = MayaPreferences(application)
    private val repo = MayaRepository()
    private val appUpdater = MayaAppUpdater()
    private val discovery = MayaDiscovery(application)
    private val gemini = MayaGeminiClient()
    private val ttsSpeaker = MayaTtsSpeaker(application)
    private val idCounter = AtomicLong(1000L)
    private val connectivityManager =
        application.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _uiState = MutableStateFlow(
        MayaUiState(
            activeUrl = prefs.deviceUrl,
            cloudId = prefs.cloudId,
            geminiApiKey = prefs.geminiApiKey,
            geminiModel = prefs.geminiModel,
            ttsEnabled = prefs.ttsEnabled,
            automationRules = MayaAutomationEngine.deserializeRules(prefs.automationRulesJson),
            themeMode = prefs.themeMode,
            appUpdate = AppUpdateUiState(
                autoCheckEnabled = prefs.autoCheckUpdates,
                lastCheckedMs = prefs.lastUpdateCheckMs
            )
        )
    )
    val uiState: StateFlow<MayaUiState> = _uiState.asStateFlow()

    private var pollingJob: Job? = null
    private var updateDownloadJob: Job? = null
    private var isForeground = true
    private var lastLocalOkMs = 0L

    @Volatile
    private var lastCommandEpochMs = 0L
    private val maxHistoryPts = 90
    private val autoCheckIntervalMs = 6L * 60L * 60L * 1000L

    private val mqttClient = MayaMqttClient(
        scope = viewModelScope,
        onTelemetryJson = { jsonStr ->
            runCatching {
                val t = MayaTelemetry.fromJson(JSONObject(jsonStr))
                if (System.currentTimeMillis() - lastLocalOkMs > 4000L) {
                    applyIncomingTelemetry(t, ConnectionSource.CLOUD_MQTT, 0L)
                }
            }
        },
        onConnectionChanged = { connected ->
            _uiState.update { state ->
                val nextSource = if (!connected && state.connectionSource == ConnectionSource.CLOUD_MQTT) {
                    ConnectionSource.OFFLINE
                } else {
                    state.connectionSource
                }
                state.copy(mqttConnected = connected, connectionSource = nextSource)
            }
        }
    )

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            if (isForeground) {
                pollOnceNow()
                mqttClient.reconnectNow()
            }
        }
    }
    private var networkCallbackRegistered = false

    init {
        mqttClient.connect(prefs.cloudId)
        startPollingLoop()
        runCatching {
            connectivityManager?.registerDefaultNetworkCallback(networkCallback)
            networkCallbackRegistered = true
        }
        viewModelScope.launch(Dispatchers.IO) {
            appUpdater.cleanupStaleApks(getApplication())
            val elapsed = System.currentTimeMillis() - prefs.lastUpdateCheckMs
            if (prefs.autoCheckUpdates && elapsed >= autoCheckIntervalMs) {
                checkForAppUpdates(manual = false)
            }
        }
    }

    fun selectTab(tabIndex: Int) {
        val idx = tabIndex.coerceIn(0, 4)
        _uiState.update { it.copy(selectedTab = idx) }
        if (idx == 2 && !_uiState.value.historyHydrated) {
            syncHistory()
        }
    }

    fun consumeToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun notifyInfo(msg: String) {
        showToast(msg)
    }

    fun setThemeMode(mode: AppThemeMode) {
        prefs.themeMode = mode
        _uiState.update { it.copy(themeMode = mode) }
        val label = when (mode) {
            AppThemeMode.SYSTEM -> "Theme: System Auto"
            AppThemeMode.DARK -> "Dark Theme enabled"
            AppThemeMode.LIGHT -> "Light Theme enabled"
        }
        showToast(label)
    }

    fun toggleTheme(currentlyDark: Boolean) {
        setThemeMode(if (currentlyDark) AppThemeMode.LIGHT else AppThemeMode.DARK)
    }

    fun clearSettingsError() {
        if (_uiState.value.settingsError != null) {
            _uiState.update { it.copy(settingsError = null) }
        }
    }

    private fun showToast(msg: String) {
        _uiState.update { it.copy(toastMessage = msg) }
    }

    fun setForeground(foreground: Boolean) {
        isForeground = foreground
        mqttClient.setForeground(foreground)
        if (foreground) {
            startPollingLoop()
            pollOnceNow()
        } else {
            pollingJob?.cancel()
            pollingJob = null
        }
    }

    fun refreshNow() {
        if (_uiState.value.isRefreshing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            mqttClient.reconnectNow()
            val ok = pollOnceSuspend()
            _uiState.update { it.copy(isRefreshing = false) }
            if (ok) {
                showToast("Synced with M.A.Y.A. (${_uiState.value.latencyMs}ms)")
            } else if (_uiState.value.mqttConnected && _uiState.value.hasReceivedTelemetry) {
                showToast("Cloud MQTT link active")
            } else {
                showToast("Device unreachable on LAN")
            }
        }
    }

    private fun startPollingLoop() {
        if (pollingJob?.isActive == true) return
        pollingJob = viewModelScope.launch {
            while (isActive && isForeground) {
                pollOnceSuspend()
                delay(1800L)
            }
        }
    }

    private fun pollOnceNow() {
        viewModelScope.launch { pollOnceSuspend() }
    }

    private suspend fun pollOnceSuspend(): Boolean {
        val url = _uiState.value.activeUrl
        val reqStartMs = System.currentTimeMillis()
        val res = repo.fetchStatus(url)
        if (res.isSuccess) {
            val (t, lat) = res.getOrThrow()
            lastLocalOkMs = System.currentTimeMillis()
            if (reqStartMs >= lastCommandEpochMs) {
                applyIncomingTelemetry(t, ConnectionSource.LOCAL_WIFI, lat)
            } else {
                _uiState.update {
                    it.copy(
                        connectionSource = ConnectionSource.LOCAL_WIFI,
                        latencyMs = lat,
                        hasReceivedTelemetry = true,
                        lastTelemetryEpochMs = lastLocalOkMs
                    )
                }
            }
            if (!_uiState.value.historyHydrated) {
                syncHistory()
            }
            return true
        } else {
            val now = System.currentTimeMillis()
            if (now - lastLocalOkMs > 8000L && !_uiState.value.mqttConnected) {
                _uiState.update { it.copy(connectionSource = ConnectionSource.OFFLINE) }
            }
            return false
        }
    }

    private fun applyIncomingTelemetry(t: MayaTelemetry, source: ConnectionSource, latencyMs: Long) {
        val nowMs = System.currentTimeMillis()
        val hourOfDay = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val pendingToolCalls = mutableListOf<BrainToolCall>()
        var rulesModified = false

        _uiState.update { state ->
            val nextHist = state.history.toMutableList()
            val probeOrAir = if (t.probeValid) t.probeTempC else t.airTempC
            val lastPt = nextHist.lastOrNull()
            val isDuplicate = lastPt != null &&
                lastPt.tsSec == t.uptimeSec &&
                lastPt.airTempC == t.airTempC &&
                lastPt.humidityPct == t.humidityPct
            if (!isDuplicate) {
                nextHist.add(
                    MayaHistoryPoint(
                        tsSec = t.uptimeSec,
                        airTempC = t.airTempC,
                        humidityPct = t.humidityPct,
                        probeTempC = probeOrAir,
                        flags = (if (t.dhtValid) 1 else 0) or (if (t.probeValid) 2 else 0)
                    )
                )
                while (nextHist.size > maxHistoryPts) {
                    nextHist.removeAt(0)
                }
            }

            val enriched = MayaLocalPredictor.enrichTelemetry(t, nextHist)
            val newEvents = state.intelligenceEvents.toMutableList()

            if (enriched.anomalyScore >= 70 && enriched.anomalyLabel != state.telemetry.anomalyLabel) {
                newEvents.add(
                    0,
                    IntelligenceEvent(
                        id = idCounter.incrementAndGet(),
                        timestampMs = nowMs,
                        severity = EventSeverity.CRITICAL,
                        tag = "ANOMALY",
                        title = "${enriched.anomalyLabel} (${enriched.anomalyScore}%)",
                        detail = enriched.insight
                    )
                )
            }

            val (nextRules, triggers) = MayaAutomationEngine.evaluate(
                rules = state.automationRules,
                telemetry = enriched,
                nowMs = nowMs,
                hourOfDay = hourOfDay
            )
            if (triggers.isNotEmpty()) {
                rulesModified = true
                for (tr in triggers) {
                    newEvents.add(0, tr.event)
                    pendingToolCalls += tr.toolCalls
                }
            }

            state.copy(
                telemetry = enriched,
                hasReceivedTelemetry = true,
                lastTelemetryEpochMs = nowMs,
                connectionSource = source,
                latencyMs = latencyMs,
                history = nextHist,
                automationRules = nextRules,
                intelligenceEvents = newEvents.take(40)
            )
        }

        if (rulesModified) {
            prefs.automationRulesJson = MayaAutomationEngine.serializeRules(_uiState.value.automationRules)
        }
        if (pendingToolCalls.isNotEmpty()) {
            viewModelScope.launch {
                executeToolCallsSuspend(pendingToolCalls, silent = true)
            }
        }
    }

    fun syncHistory() {
        val url = _uiState.value.activeUrl
        viewModelScope.launch {
            repo.fetchHistory(url).onSuccess { list ->
                if (list.isNotEmpty()) {
                    _uiState.update { it.copy(history = list, historyHydrated = true) }
                }
            }
        }
    }

    fun askMaya(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty() || _uiState.value.brainThinking) return

        val userMsg = BrainMessage(
            id = idCounter.incrementAndGet(),
            isUser = true,
            text = prompt,
            engineTag = "USER"
        )
        _uiState.update {
            it.copy(
                brainMessages = (it.brainMessages + userMsg).takeLast(30),
                brainThinking = true
            )
        }

        viewModelScope.launch {
            val snapshot = _uiState.value
            val activeRules = snapshot.automationRules.count { it.enabled }
            val response = if (snapshot.geminiApiKey.isNotBlank()) {
                val res = gemini.ask(
                    apiKey = snapshot.geminiApiKey,
                    model = snapshot.geminiModel,
                    prompt = prompt,
                    telemetry = snapshot.telemetry,
                    hasLiveData = snapshot.hasReceivedTelemetry,
                    activeRulesCount = activeRules
                )
                res.getOrElse { err ->
                    val offline = MayaBrainEngine.processOffline(
                        prompt = prompt,
                        telemetry = snapshot.telemetry,
                        hasLiveData = snapshot.hasReceivedTelemetry,
                        rulesCount = activeRules
                    )
                    offline.copy(
                        reply = "${offline.reply} (Cloud fallback: ${err.message ?: "offline"})"
                    )
                }
            } else {
                MayaBrainEngine.processOffline(
                    prompt = prompt,
                    telemetry = snapshot.telemetry,
                    hasLiveData = snapshot.hasReceivedTelemetry,
                    rulesCount = activeRules
                )
            }

            val (localLabels, cloudLabels, failLabels) = if (response.toolCalls.isNotEmpty()) {
                executeToolCallsSuspend(response.toolCalls, silent = false)
            } else {
                Triple(emptyList(), emptyList(), emptyList())
            }
            val succeededLabels = localLabels + cloudLabels

            val finalReply = when {
                succeededLabels.isEmpty() && failLabels.isNotEmpty() ->
                    "Unable to execute ${failLabels.joinToString(", ")}: ESP32 device is unreachable on LAN and Cloud MQTT."
                failLabels.isNotEmpty() ->
                    "Executed: ${succeededLabels.joinToString(", ")}. Unreachable: ${failLabels.joinToString(", ")}."
                response.engineTag == "LOCAL EDGE" && cloudLabels.isNotEmpty() && localLabels.isEmpty() ->
                    "Sent via Cloud MQTT: ${cloudLabels.joinToString(", ")}."
                response.engineTag == "LOCAL EDGE" && localLabels.isNotEmpty() ->
                    "Executed on ESP32: ${succeededLabels.joinToString(", ")}."
                else -> response.reply
            }

            val assistantMsg = BrainMessage(
                id = idCounter.incrementAndGet(),
                isUser = false,
                text = finalReply,
                engineTag = response.engineTag,
                executedTools = succeededLabels
            )
            _uiState.update {
                it.copy(
                    brainMessages = (it.brainMessages + assistantMsg).takeLast(30),
                    brainThinking = false
                )
            }

            if (_uiState.value.ttsEnabled) {
                ttsSpeaker.speak(finalReply)
            }
        }
    }

    private enum class CommandTransport { LOCAL_LAN, CLOUD_MQTT, FAILED }

    private suspend fun executeToolCallsSuspend(
        calls: List<BrainToolCall>,
        silent: Boolean
    ): Triple<List<String>, List<String>, List<String>> {
        val localOk = mutableListOf<String>()
        val cloudOk = mutableListOf<String>()
        val failed = mutableListOf<String>()
        for (call in calls) {
            val transport = if (call.cmd == "set_coffee_target") {
                val c = call.value.toFloatOrNull()?.coerceIn(25f, 95f)
                if (c != null) {
                    val cleanSettings = _uiState.value.telemetry.settings.copy(coffeeTarget = c).sanitized()
                    val url = _uiState.value.activeUrl
                    val cid = _uiState.value.cloudId
                    val saved = repo.saveSettings(url, cleanSettings, cid)
                    if (saved) {
                        _uiState.update { it.copy(telemetry = it.telemetry.copy(settings = cleanSettings)) }
                        CommandTransport.LOCAL_LAN
                    } else {
                        CommandTransport.FAILED
                    }
                } else {
                    CommandTransport.FAILED
                }
            } else {
                sendCommandSuspend(call.cmd, call.value, showFailureToast = false)
            }

            when (transport) {
                CommandTransport.LOCAL_LAN -> localOk += call.label
                CommandTransport.CLOUD_MQTT -> cloudOk += call.label
                CommandTransport.FAILED -> failed += call.label
            }

            if (!silent) {
                val ev = when (transport) {
                    CommandTransport.LOCAL_LAN -> IntelligenceEvent(
                        id = idCounter.incrementAndGet(),
                        timestampMs = System.currentTimeMillis(),
                        severity = EventSeverity.ACTION,
                        tag = "COPILOT",
                        title = "Executed: ${call.label}",
                        detail = "LAN HTTP cmd=${call.cmd} val=${call.value.ifBlank { "-" }}"
                    )
                    CommandTransport.CLOUD_MQTT -> IntelligenceEvent(
                        id = idCounter.incrementAndGet(),
                        timestampMs = System.currentTimeMillis(),
                        severity = EventSeverity.ACTION,
                        tag = "COPILOT",
                        title = "Sent via Cloud MQTT: ${call.label}",
                        detail = "MQTT cmd=${call.cmd} val=${call.value.ifBlank { "-" }}"
                    )
                    CommandTransport.FAILED -> IntelligenceEvent(
                        id = idCounter.incrementAndGet(),
                        timestampMs = System.currentTimeMillis(),
                        severity = EventSeverity.WARN,
                        tag = "COPILOT",
                        title = "Command Unreachable: ${call.label}",
                        detail = "ESP32 offline on LAN & MQTT (cmd=${call.cmd})"
                    )
                }
                _uiState.update { it.copy(intelligenceEvents = (listOf(ev) + it.intelligenceEvents).take(40)) }
            }
        }
        return Triple(localOk, cloudOk, failed)
    }

    fun toggleRule(ruleId: String) {
        _uiState.update { state ->
            val updated = state.automationRules.map {
                if (it.id == ruleId) it.copy(enabled = !it.enabled) else it
            }
            prefs.automationRulesJson = MayaAutomationEngine.serializeRules(updated)
            state.copy(automationRules = updated)
        }
    }

    fun addCustomRule(
        name: String,
        metric: RuleMetric,
        operator: RuleOperator,
        threshold: Float,
        actionCmd: String,
        actionVal: String,
        actionLabel: String
    ) {
        val cleanName = name.trim().ifEmpty { "${metric.label} ${operator.symbol} ${"%.0f".format(threshold)}" }
        val rule = AutomationRule(
            id = "custom_${idCounter.incrementAndGet()}",
            name = cleanName,
            metric = metric,
            operator = operator,
            threshold = threshold,
            actionCmd = actionCmd,
            actionVal = actionVal,
            actionLabel = actionLabel,
            enabled = true,
            cooldownSec = 300,
            builtIn = false
        )
        _uiState.update { state ->
            val updated = state.automationRules + rule
            prefs.automationRulesJson = MayaAutomationEngine.serializeRules(updated)
            state.copy(automationRules = updated)
        }
        showToast("Rule added: $cleanName")
    }

    fun deleteRule(ruleId: String) {
        _uiState.update { state ->
            val updated = state.automationRules.filterNot { it.id == ruleId && !it.builtIn }
            prefs.automationRulesJson = MayaAutomationEngine.serializeRules(updated)
            state.copy(automationRules = updated)
        }
    }

    fun updateGeminiConfig(apiKey: String, model: String) {
        val cleanKey = apiKey.trim()
        val cleanModel = model.trim().ifEmpty { MayaPreferences.DEFAULT_GEMINI_MODEL }
        prefs.geminiApiKey = cleanKey
        prefs.geminiModel = cleanModel
        _uiState.update { it.copy(geminiApiKey = cleanKey, geminiModel = cleanModel) }
        showToast(if (cleanKey.isNotEmpty()) "Gemini Copilot configured ($cleanModel)" else "Switched to Offline Local AI")
    }

    fun toggleTts() {
        val next = !_uiState.value.ttsEnabled
        prefs.ttsEnabled = next
        _uiState.update { it.copy(ttsEnabled = next) }
        showToast(if (next) "Voice briefings ON" else "Voice briefings OFF")
    }

    fun clearBrainChat() {
        _uiState.update {
            it.copy(
                brainMessages = listOf(
                    BrainMessage(
                        id = idCounter.incrementAndGet(),
                        isUser = false,
                        text = "Neural Copilot buffer cleared. Ready for commands or diagnostics.",
                        engineTag = if (it.geminiApiKey.isNotBlank()) "GEMINI LIVE" else "LOCAL EDGE"
                    )
                )
            )
        }
    }

    fun sendCommand(cmd: String, value: String = "", toastOnLocal: String? = null) {
        viewModelScope.launch {
            sendCommandSuspend(cmd, value, toastOnLocal, showFailureToast = true)
        }
    }

    private suspend fun sendCommandSuspend(
        cmd: String,
        value: String = "",
        toastOnLocal: String? = null,
        showFailureToast: Boolean = true
    ): CommandTransport {
        lastCommandEpochMs = System.currentTimeMillis()
        val prevTelemetry = _uiState.value.telemetry
        val hasTelemetryLink = _uiState.value.hasReceivedTelemetry
        val canOptimisticallyApply = hasTelemetryLink && _uiState.value.connectionSource != ConnectionSource.OFFLINE
        if (canOptimisticallyApply) {
            applyOptimisticCommand(cmd, value)
        }
        val url = _uiState.value.activeUrl
        val ok = repo.sendCommand(url, cmd, value)
        return if (ok) {
            if (toastOnLocal != null) showToast(toastOnLocal)
            delay(120)
            pollOnceSuspend()
            CommandTransport.LOCAL_LAN
        } else if (hasTelemetryLink && mqttClient.publishCommand(cmd, value)) {
            if (showFailureToast) showToast("Sent via Cloud MQTT")
            CommandTransport.CLOUD_MQTT
        } else {
            if (canOptimisticallyApply) {
                _uiState.update { it.copy(telemetry = prevTelemetry) }
            }
            if (showFailureToast) showToast("Device unreachable")
            CommandTransport.FAILED
        }
    }

    private fun applyOptimisticCommand(cmd: String, value: String) {
        _uiState.update { state ->
            val cur = state.telemetry
            val updated = when (cmd) {
                "mode" -> cur.copy(
                    mode = MayaMode.fromId(value.toIntOrNull() ?: cur.mode.id),
                    alarm = false
                )
                "disarm" -> cur.copy(alarm = false, mode = MayaMode.COMPANION)
                "volume" -> {
                    val v = (value.toIntOrNull() ?: cur.volume).coerceIn(0, 100)
                    cur.copy(volume = v, muted = if (v > 0) false else cur.muted)
                }
                "mute" -> {
                    val nextMuted = if (value == "toggle") !cur.muted else (value == "1" || value == "true")
                    cur.copy(muted = nextMuted)
                }
                "gain_mode" -> cur.copy(gainMode = GainMode.fromId(value.toIntOrNull() ?: cur.gainMode.id))
                "oled_page" -> {
                    if (value == "auto") cur.copy(oledLocked = false)
                    else cur.copy(oledLocked = true, oledPage = (value.toIntOrNull() ?: 0).coerceIn(0, 3))
                }
                else -> cur
            }
            state.copy(telemetry = updated)
        }
    }

    fun setMode(mode: MayaMode) = sendCommand("mode", mode.id.toString())
    fun setVolume(vol: Int) = sendCommand("volume", vol.coerceIn(0, 100).toString())
    fun toggleMute() = sendCommand("mute", "toggle")
    fun setGainMode(gm: GainMode) = sendCommand("gain_mode", gm.id.toString())
    fun setOledPage(pageArg: String) = sendCommand("oled_page", pageArg)

    fun runDiagnostics() {
        val url = _uiState.value.activeUrl
        _uiState.update { it.copy(diagLoading = true, diagError = null) }
        viewModelScope.launch {
            repo.fetchDiagnostics(url).fold(
                onSuccess = { pins ->
                    _uiState.update { it.copy(diagPins = pins, diagLoading = false) }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(diagLoading = false, diagError = err.message ?: "Diagnostics failed")
                    }
                }
            )
        }
    }

    fun saveSettings(settings: MayaSettings) {
        val errors = settings.validate()
        if (errors.isNotEmpty()) {
            _uiState.update { it.copy(settingsError = errors.first()) }
            showToast(errors.first())
            return
        }
        val cleanSettings = settings.sanitized()
        _uiState.update { it.copy(settingsError = null) }
        val url = _uiState.value.activeUrl
        val cid = _uiState.value.cloudId
        viewModelScope.launch {
            val ok = repo.saveSettings(url, cleanSettings, cid)
            if (ok) {
                _uiState.update { it.copy(telemetry = it.telemetry.copy(settings = cleanSettings)) }
                showToast("Thresholds saved to ESP32 Flash")
                delay(150)
                pollOnceSuspend()
            } else {
                showToast("Failed to save thresholds")
            }
        }
    }

    fun scanWifi() {
        val url = _uiState.value.activeUrl
        _uiState.update { it.copy(wifiScanning = true) }
        viewModelScope.launch {
            repo.scanWifi(url).fold(
                onSuccess = { nets ->
                    _uiState.update { it.copy(wifiNetworks = nets, wifiScanning = false) }
                    if (nets.isEmpty()) showToast("No 2.4GHz networks found")
                },
                onFailure = {
                    _uiState.update { it.copy(wifiScanning = false) }
                    showToast("WiFi scan failed")
                }
            )
        }
    }

    fun saveWifi(ssid: String, pass: String) {
        val trimmed = ssid.trim()
        if (trimmed.isEmpty()) {
            showToast("Enter a WiFi SSID")
            return
        }
        val url = _uiState.value.activeUrl
        viewModelScope.launch {
            val ok = repo.saveWifi(url, trimmed, pass)
            showToast(if (ok) "WiFi saved! ESP32 reconnecting..." else "Failed to update WiFi")
        }
    }

    fun discoverDevices() {
        _uiState.update { it.copy(isDiscovering = true) }
        viewModelScope.launch {
            val found = discovery.discoverMayaDevices()
            if (found.isNotEmpty()) {
                val first = found.first()
                prefs.deviceUrl = first.url
                prefs.lastDiscoveredIp = first.url
                _uiState.update {
                    it.copy(
                        isDiscovering = false,
                        discoveredDevices = found,
                        activeUrl = first.url,
                        historyHydrated = false
                    )
                }
                showToast("Found ${first.name} at ${first.url}")
                pollOnceNow()
            } else {
                _uiState.update { it.copy(isDiscovering = false, discoveredDevices = emptyList()) }
                showToast("No mDNS device found on LAN")
            }
        }
    }

    fun updateConnectionLinks(rawUrl: String, rawCloudId: String) {
        val trimmedCid = rawCloudId.trim()
        if (trimmedCid.isNotEmpty() && !MayaSettings.isValidCloudId(trimmedCid)) {
            showToast("Cloud ID must be 4–48 alphanumeric, '-' or '_' chars")
            return
        }
        val normalized = MayaPreferences.normalizeUrl(rawUrl)
        val urlChanged = normalized != _uiState.value.activeUrl
        prefs.deviceUrl = normalized
        val cidChanged = trimmedCid.isNotEmpty() && trimmedCid != _uiState.value.cloudId
        if (trimmedCid.isNotEmpty()) {
            prefs.cloudId = trimmedCid
        }
        if (urlChanged) {
            lastLocalOkMs = 0L
        }
        _uiState.update {
            it.copy(
                activeUrl = normalized,
                cloudId = prefs.cloudId,
                historyHydrated = false
            )
        }
        if (cidChanged) {
            mqttClient.disconnect()
            mqttClient.connect(prefs.cloudId)
        }
        showToast("Connection updated")
        pollOnceNow()
    }

    fun uploadOtaUri(uri: Uri) {
        val cr = getApplication<Application>().contentResolver
        var fileName = "firmware.bin"
        var fileSize = -1L
        cr.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) fileName = cursor.getString(nameIdx) ?: fileName
                if (sizeIdx >= 0) fileSize = cursor.getLong(sizeIdx)
            }
        }

        if (!fileName.endsWith(".bin", ignoreCase = true)) {
            _uiState.update { it.copy(otaStatus = "Invalid file: select a compiled .bin firmware image.") }
            showToast("Select a valid .bin firmware file")
            return
        }
        if (fileSize > 0 && fileSize !in 4096L..3_145_728L) {
            _uiState.update { it.copy(otaStatus = "Invalid firmware size ($fileSize B). Expected 4 KB – 3 MB.") }
            showToast("Invalid .bin firmware size")
            return
        }

        val url = _uiState.value.activeUrl
        _uiState.update {
            it.copy(
                otaUploading = true,
                otaProgress = 0,
                otaStatus = "Uploading $fileName..."
            )
        }

        viewModelScope.launch {
            val res = repo.uploadOta(
                baseUrl = url,
                streamProvider = { cr.openInputStream(uri) },
                fileName = fileName,
                contentLength = fileSize,
                onProgress = { pct ->
                    _uiState.update {
                        it.copy(otaProgress = pct, otaStatus = "Flashing OTA: $pct%")
                    }
                }
            )
            res.fold(
                onSuccess = { msg ->
                    _uiState.update {
                        it.copy(otaUploading = false, otaProgress = 100, otaStatus = msg)
                    }
                    showToast("OTA Success! Rebooting...")
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            otaUploading = false,
                            otaStatus = "OTA Failed: ${err.message ?: "Unknown error"}"
                        )
                    }
                    showToast("OTA upload failed")
                }
            )
        }
    }

    fun checkForAppUpdates(manual: Boolean = true) {
        val currentStatus = _uiState.value.appUpdate.status
        if (currentStatus == AppUpdateStatus.DOWNLOADING ||
            currentStatus == AppUpdateStatus.VERIFYING ||
            currentStatus == AppUpdateStatus.CHECKING
        ) {
            return
        }

        _uiState.update { state ->
            state.copy(
                appUpdate = state.appUpdate.copy(
                    status = AppUpdateStatus.CHECKING,
                    errorMessage = null,
                    statusMessage = "Checking GitHub Releases..."
                )
            )
        }

        viewModelScope.launch {
            val res = appUpdater.checkForUpdate(BuildConfig.VERSION_NAME)
            res.fold(
                onSuccess = { release ->
                    val now = System.currentTimeMillis()
                    prefs.lastUpdateCheckMs = now
                    if (release == null) {
                        _uiState.update { state ->
                            state.copy(
                                appUpdate = state.appUpdate.copy(
                                    status = AppUpdateStatus.UP_TO_DATE,
                                    availableRelease = null,
                                    downloadedApkPath = null,
                                    sha256Verified = false,
                                    downloadProgress = 0,
                                    lastCheckedMs = now,
                                    showPromptDialog = false,
                                    errorMessage = null,
                                    statusMessage = "You're on the latest version (v${BuildConfig.VERSION_NAME})"
                                )
                            )
                        }
                        if (manual) showToast("M.A.Y.A. is up to date (v${BuildConfig.VERSION_NAME})")
                    } else {
                        val isSkipped = !manual && release.tagName == prefs.skippedUpdateTag
                        if (manual && release.tagName == prefs.skippedUpdateTag) {
                            prefs.skippedUpdateTag = ""
                        }
                        val cachedApk = appUpdater.getCachedApkFile(getApplication(), release)
                        val isReady = cachedApk != null
                        val sameApkCached = isReady &&
                            _uiState.value.appUpdate.downloadedApkPath == cachedApk?.absolutePath
                        _uiState.update { state ->
                            state.copy(
                                appUpdate = state.appUpdate.copy(
                                    status = if (isReady) AppUpdateStatus.READY_TO_INSTALL else AppUpdateStatus.AVAILABLE,
                                    availableRelease = release,
                                    downloadedApkPath = cachedApk?.absolutePath,
                                    sha256Verified = if (sameApkCached) state.appUpdate.sha256Verified else false,
                                    downloadProgress = if (isReady) 100 else 0,
                                    lastCheckedMs = now,
                                    showPromptDialog = !isSkipped,
                                    errorMessage = null,
                                    statusMessage = when {
                                        isReady -> "Update ${release.tagName} ready to install"
                                        isSkipped -> "Update ${release.tagName} available (skipped)"
                                        else -> "Update ${release.tagName} available"
                                    }
                                )
                            )
                        }
                        if (manual) showToast("Update ${release.tagName} available!")
                    }
                },
                onFailure = { err ->
                    val msg = err.message ?: "Unable to check for updates"
                    if (manual) {
                        _uiState.update { state ->
                            state.copy(
                                appUpdate = state.appUpdate.copy(
                                    status = AppUpdateStatus.ERROR,
                                    errorMessage = msg,
                                    statusMessage = "Update check failed"
                                )
                            )
                        }
                        showToast(msg)
                    } else {
                        _uiState.update { state ->
                            state.copy(
                                appUpdate = state.appUpdate.copy(
                                    status = if (state.appUpdate.availableRelease != null) {
                                        AppUpdateStatus.AVAILABLE
                                    } else {
                                        AppUpdateStatus.IDLE
                                    },
                                    statusMessage = ""
                                )
                            )
                        }
                    }
                }
            )
        }
    }

    fun downloadAppUpdate() {
        val release = _uiState.value.appUpdate.availableRelease ?: return
        if (updateDownloadJob?.isActive == true) return

        _uiState.update { state ->
            state.copy(
                appUpdate = state.appUpdate.copy(
                    status = AppUpdateStatus.DOWNLOADING,
                    downloadProgress = 0,
                    downloadedBytes = 0L,
                    totalBytes = release.apkSizeBytes,
                    errorMessage = null,
                    statusMessage = "Starting download..."
                )
            )
        }

        updateDownloadJob = viewModelScope.launch {
            val res = appUpdater.downloadApk(
                context = getApplication(),
                release = release,
                onProgress = { pct, dl, total ->
                    _uiState.update { state ->
                        state.copy(
                            appUpdate = state.appUpdate.copy(
                                status = AppUpdateStatus.DOWNLOADING,
                                downloadProgress = pct,
                                downloadedBytes = dl,
                                totalBytes = total,
                                statusMessage = "Downloading $pct%..."
                            )
                        )
                    }
                },
                onVerifying = {
                    _uiState.update { state ->
                        state.copy(
                            appUpdate = state.appUpdate.copy(
                                status = AppUpdateStatus.VERIFYING,
                                statusMessage = "Verifying SHA-256 checksum..."
                            )
                        )
                    }
                }
            )

            res.fold(
                onSuccess = { (file, verified) ->
                    val nextReqId = idCounter.incrementAndGet()
                    _uiState.update { state ->
                        state.copy(
                            appUpdate = state.appUpdate.copy(
                                status = AppUpdateStatus.READY_TO_INSTALL,
                                downloadProgress = 100,
                                downloadedApkPath = file.absolutePath,
                                sha256Verified = verified,
                                errorMessage = null,
                                statusMessage = if (verified) {
                                    "Verified & ready to install"
                                } else {
                                    "Ready to install"
                                },
                                pendingInstallRequestId = nextReqId
                            )
                        )
                    }
                    showToast(if (verified) "Update verified! Launching installer..." else "Update ready! Launching installer...")
                },
                onFailure = { err ->
                    if (err is CancellationException) {
                        _uiState.update { state ->
                            state.copy(
                                appUpdate = state.appUpdate.copy(
                                    status = AppUpdateStatus.AVAILABLE,
                                    downloadProgress = 0,
                                    downloadedBytes = 0L,
                                    statusMessage = "Download cancelled"
                                )
                            )
                        }
                    } else {
                        val msg = err.message ?: "Download failed"
                        _uiState.update { state ->
                            state.copy(
                                appUpdate = state.appUpdate.copy(
                                    status = AppUpdateStatus.ERROR,
                                    errorMessage = msg,
                                    statusMessage = "Update download failed"
                                )
                            )
                        }
                        showToast(msg)
                    }
                }
            )
            updateDownloadJob = null
        }
    }

    fun cancelAppUpdateDownload() {
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        _uiState.update { state ->
            state.copy(
                appUpdate = state.appUpdate.copy(
                    status = if (state.appUpdate.availableRelease != null) {
                        AppUpdateStatus.AVAILABLE
                    } else {
                        AppUpdateStatus.IDLE
                    },
                    downloadProgress = 0,
                    downloadedBytes = 0L,
                    errorMessage = null,
                    statusMessage = "Download cancelled"
                )
            )
        }
        showToast("Update download cancelled")
    }

    fun requestInstallUpdate() {
        val path = _uiState.value.appUpdate.downloadedApkPath ?: return
        if (!File(path).exists()) {
            _uiState.update { state ->
                state.copy(
                    appUpdate = state.appUpdate.copy(
                        status = AppUpdateStatus.AVAILABLE,
                        downloadedApkPath = null,
                        downloadProgress = 0,
                        statusMessage = "APK missing — please download again"
                    )
                )
            }
            showToast("Downloaded APK missing; please re-download")
            return
        }
        val reqId = idCounter.incrementAndGet()
        _uiState.update { state ->
            state.copy(appUpdate = state.appUpdate.copy(pendingInstallRequestId = reqId))
        }
    }

    fun consumeInstallRequest() {
        _uiState.update { state ->
            state.copy(appUpdate = state.appUpdate.copy(pendingInstallRequestId = 0L))
        }
    }

    fun markAwaitingInstallPermission() {
        _uiState.update { state ->
            state.copy(
                appUpdate = state.appUpdate.copy(
                    status = AppUpdateStatus.AWAITING_PERMISSION,
                    statusMessage = "Enable \"Install unknown apps\" to continue"
                )
            )
        }
    }

    fun onInstallPermissionResult(granted: Boolean) {
        if (granted) {
            _uiState.update { state ->
                state.copy(
                    appUpdate = state.appUpdate.copy(
                        status = AppUpdateStatus.READY_TO_INSTALL,
                        statusMessage = "Permission granted — launching installer"
                    )
                )
            }
            requestInstallUpdate()
        } else {
            _uiState.update { state ->
                state.copy(
                    appUpdate = state.appUpdate.copy(
                        status = AppUpdateStatus.AWAITING_PERMISSION,
                        statusMessage = "Install permission required"
                    )
                )
            }
            showToast("Allow install permission to update M.A.Y.A.")
        }
    }

    fun onInstallLaunchFailed(reason: String?) {
        val msg = reason ?: "Could not open Android package installer"
        _uiState.update { state ->
            state.copy(
                appUpdate = state.appUpdate.copy(
                    status = AppUpdateStatus.ERROR,
                    errorMessage = msg,
                    statusMessage = "Installer launch failed"
                )
            )
        }
        showToast(msg)
    }

    fun dismissUpdateDialog() {
        _uiState.update { state ->
            state.copy(appUpdate = state.appUpdate.copy(showPromptDialog = false))
        }
    }

    fun openUpdateDialog() {
        if (_uiState.value.appUpdate.availableRelease != null) {
            _uiState.update { state ->
                state.copy(appUpdate = state.appUpdate.copy(showPromptDialog = true))
            }
        }
    }

    fun skipAvailableUpdate() {
        val tag = _uiState.value.appUpdate.availableRelease?.tagName ?: return
        prefs.skippedUpdateTag = tag
        _uiState.update { state ->
            state.copy(
                appUpdate = state.appUpdate.copy(
                    showPromptDialog = false,
                    statusMessage = "Skipped $tag (check manually anytime)"
                )
            )
        }
        showToast("Skipped $tag")
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        prefs.autoCheckUpdates = enabled
        _uiState.update { state ->
            state.copy(appUpdate = state.appUpdate.copy(autoCheckEnabled = enabled))
        }
        showToast(if (enabled) "Auto update checks ON" else "Auto update checks OFF")
    }

    fun canInstallPackages(): Boolean = appUpdater.canInstallPackages(getApplication())

    fun getUnknownSourcesIntent(): Intent = appUpdater.buildUnknownSourcesSettingsIntent(getApplication())

    fun getInstallIntentForDownloadedApk(): Intent? {
        val path = _uiState.value.appUpdate.downloadedApkPath ?: return null
        val file = File(path)
        if (!file.exists()) return null
        return appUpdater.buildInstallIntent(getApplication(), file)
    }

    fun releasesPageUrl(): String = appUpdater.releasesPageUrl()

    override fun onCleared() {
        super.onCleared()
        updateDownloadJob?.cancel()
        if (networkCallbackRegistered) {
            runCatching { connectivityManager?.unregisterNetworkCallback(networkCallback) }
        }
        ttsSpeaker.shutdown()
        mqttClient.disconnect()
    }
}
