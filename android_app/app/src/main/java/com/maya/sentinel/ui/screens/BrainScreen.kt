package com.maya.sentinel.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Psychology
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maya.sentinel.data.EventSeverity
import com.maya.sentinel.data.RuleMetric
import com.maya.sentinel.data.RuleOperator
import com.maya.sentinel.ui.MayaUiState
import com.maya.sentinel.ui.components.MayaTileChamferShape
import com.maya.sentinel.ui.components.ObsidianGlassCard
import com.maya.sentinel.ui.components.SectionHeader
import com.maya.sentinel.ui.components.StatusChip
import com.maya.sentinel.ui.theme.MayaColors
import com.maya.sentinel.ui.theme.TabularNumStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BrainScreen(
    state: MayaUiState,
    onAskMaya: (String) -> Unit,
    onToggleTts: () -> Unit,
    onClearChat: () -> Unit,
    onToggleRule: (String) -> Unit,
    onAddRule: (String, RuleMetric, RuleOperator, Float, String, String, String) -> Unit,
    onDeleteRule: (String) -> Unit,
    onNotify: (String) -> Unit
) {
    val t = state.telemetry
    val hasData = state.hasReceivedTelemetry
    val geminiActive = state.geminiApiKey.isNotBlank()
    var inputText by remember { mutableStateOf("") }
    var showNewRuleDialog by remember { mutableStateOf(false) }

    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()?.trim().orEmpty()
            if (spoken.isNotEmpty()) {
                onAskMaya(spoken)
            }
        }
    }

    if (showNewRuleDialog) {
        NewRuleDialog(
            onDismiss = { showNewRuleDialog = false },
            onSave = { name, metric, op, thresh, cmd, value, label ->
                showNewRuleDialog = false
                onAddRule(name, metric, op, thresh, cmd, value, label)
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 114.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // AI//01 Neural Copilot Terminal
        item {
            ObsidianGlassCard(accentGlow = if (geminiActive) MayaColors.AccentIndigo else MayaColors.AccentCyanBright) {
                SectionHeader(
                    title = "NEURAL COPILOT",
                    codeTag = "AI//01",
                    icon = Icons.Rounded.Psychology,
                    accent = MayaColors.AccentIndigo,
                    trailing = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StatusChip(
                                text = if (geminiActive) "GEMINI LIVE" else "LOCAL EDGE",
                                color = if (geminiActive) MayaColors.AccentIndigo else MayaColors.AccentEmerald,
                                showDot = true
                            )
                            Icon(
                                imageVector = if (state.ttsEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                                contentDescription = "Toggle Voice Replies",
                                tint = if (state.ttsEnabled) MayaColors.AccentCyanBright else MayaColors.TextMuted,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable(onClick = onToggleTts)
                            )
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Clear Chat",
                                tint = MayaColors.TextMuted,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable(onClick = onClearChat)
                            )
                        }
                    }
                )

                Spacer(Modifier.height(10.dp))

                // Quick-Action Prompt Chips
                val quickPrompts = remember {
                    listOf(
                        "Room Brief" to "Give me a complete room status briefing",
                        "Coffee ETA" to "What is my coffee drink ETA?",
                        "Anomaly Audit" to "Audit mold risk and anomalies",
                        "Arm Sentinel" to "Arm Sentinel mode",
                        "Quiet Mode" to "Set volume to 25% and soft night gain"
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickPrompts.forEach { (chipLabel, promptText) ->
                        StatusChip(
                            text = chipLabel.uppercase(),
                            color = MayaColors.AccentCyanBright,
                            modifier = Modifier.clickable(enabled = !state.brainThinking) {
                                onAskMaya(promptText)
                            }
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Chat Messages
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MayaTileChamferShape)
                        .background(MayaColors.ScopeBg)
                        .border(0.85.dp, MayaColors.ScopeBorder, MayaTileChamferShape)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.brainMessages.takeLast(6).forEach { msg ->
                        val msgShape = CutCornerShape(
                            topStart = if (msg.isUser) 10.dp else 3.dp,
                            topEnd = if (msg.isUser) 3.dp else 10.dp,
                            bottomEnd = 6.dp,
                            bottomStart = 6.dp
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(msgShape)
                                .background(
                                    if (msg.isUser) MayaColors.AccentIndigo.copy(alpha = 0.14f)
                                    else MayaColors.ChatBubbleBg
                                )
                                .border(
                                    0.75.dp,
                                    if (msg.isUser) MayaColors.AccentIndigo.copy(alpha = 0.35f)
                                    else MayaColors.HairlineBorder,
                                    msgShape
                                )
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (msg.isUser) "YOU" else "M.A.Y.A. // ${msg.engineTag}",
                                    color = if (msg.isUser) MayaColors.AccentIndigo else MayaColors.AccentCyanBright,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = msg.text,
                                color = MayaColors.TextPrimary,
                                fontSize = 12.sp,
                                lineHeight = 16.5.sp
                            )
                            if (msg.executedTools.isNotEmpty()) {
                                Spacer(Modifier.height(5.dp))
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    msg.executedTools.forEach { toolTag ->
                                        StatusChip(
                                            text = "EXEC: $toolTag",
                                            color = MayaColors.SignalOrange
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (state.brainThinking) {
                        Text(
                            text = "NEURAL CORE // SYNTHESIZING...",
                            color = MayaColors.AccentIndigo,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Prompt Input + Voice Mic + Send
                val fieldShape = CutCornerShape(topStart = 4.dp, topEnd = 10.dp, bottomEnd = 4.dp, bottomStart = 10.dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = {
                            Text(
                                "Ask M.A.Y.A. or issue command...",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = MayaColors.TextDim
                            )
                        },
                        singleLine = true,
                        shape = fieldShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MayaColors.AccentIndigo,
                            unfocusedBorderColor = MayaColors.HairlineBorder,
                            focusedContainerColor = MayaColors.InputSurface,
                            unfocusedContainerColor = MayaColors.InputSurface,
                            focusedTextColor = MayaColors.TextPrimary,
                            unfocusedTextColor = MayaColors.TextPrimary
                        ),
                        modifier = Modifier.weight(1f)
                    )

                    val btnShape = CutCornerShape(topStart = 3.dp, topEnd = 9.dp, bottomEnd = 3.dp, bottomStart = 9.dp)
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(btnShape)
                            .background(MayaColors.GlassSurface2)
                            .border(0.85.dp, MayaColors.HairlineBorder, btnShape)
                            .clickable {
                                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to M.A.Y.A. Sentinel AI")
                                }
                                runCatching { voiceLauncher.launch(intent) }
                                    .onFailure { onNotify("Voice recognizer unavailable on this device") }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = "Voice Command",
                            tint = MayaColors.AccentCyanBright,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(btnShape)
                            .background(
                                Brush.horizontalGradient(listOf(MayaColors.SignalOrange, MayaColors.SignalOrangeEnd))
                            )
                            .clickable(enabled = !state.brainThinking && inputText.isNotBlank()) {
                                val q = inputText
                                inputText = ""
                                onAskMaya(q)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // AI//02 Predictive Telemetry Matrix
        item {
            ObsidianGlassCard {
                SectionHeader(
                    title = "PREDICTIVE TELEMETRY",
                    codeTag = "AI//02",
                    icon = Icons.Rounded.AutoAwesome,
                    accent = MayaColors.AccentCyanBright
                )
                Spacer(Modifier.height(12.dp))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PredictTile(
                            label = "30M FORECAST",
                            value = if (hasData) "${"%.1f".format(t.predTemp30m)}°C" else "--.-°C",
                            sub = if (hasData) "${t.thermalTrend} (${"%+.2f".format(t.airSlopeCPerHr)}/hr)" else "Awaiting link",
                            accent = MayaColors.AccentCyanBright,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        val etaText = when {
                            !hasData || !t.probeValid -> "STANDBY"
                            t.probeEtaSec == 0 -> "READY!"
                            t.probeEtaSec > 0 -> "${t.probeEtaSec / 60}m ${t.probeEtaSec % 60}s"
                            else -> "TRACKING"
                        }
                        PredictTile(
                            label = "NEWTON DRINK ETA",
                            value = etaText,
                            sub = if (hasData && t.probeValid) "Target ${"%.0f".format(t.settings.coffeeTarget)}°C" else "Probe offline",
                            accent = MayaColors.AccentYellow,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PredictTile(
                            label = "MOLD / CONDENSE",
                            value = if (hasData) "${t.moldRiskScore}%" else "--%",
                            sub = if (hasData) "Dew ${"%.1f".format(t.dewPointC)}°C" else "Awaiting link",
                            accent = if (hasData && t.moldRiskScore >= 65) MayaColors.SignalOrange else MayaColors.AccentEmerald,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        PredictTile(
                            label = "ANOMALY / OCC",
                            value = if (hasData) "${t.anomalyScore}% • ${t.occupancyPct}%" else "--% • --%",
                            sub = if (hasData) "${t.anomalyLabel} • ${t.presenceState}" else "Awaiting link",
                            accent = if (hasData && t.anomalyScore >= 70) MayaColors.AccentRose else MayaColors.AccentIndigo,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            }
        }

        // AI//03 Autonomous Rules Engine
        item {
            ObsidianGlassCard {
                SectionHeader(
                    title = "AUTONOMOUS RULES",
                    codeTag = "AI//03",
                    icon = Icons.Rounded.Bolt,
                    accent = MayaColors.SignalOrange,
                    trailing = {
                        StatusChip(
                            text = "+ NEW RULE",
                            color = MayaColors.SignalOrange,
                            modifier = Modifier.clickable { showNewRuleDialog = true }
                        )
                    }
                )
                Spacer(Modifier.height(10.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.automationRules.forEach { rule ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MayaTileChamferShape)
                                .background(MayaColors.GlassSurface2)
                                .border(0.85.dp, MayaColors.HairlineBorder, MayaTileChamferShape)
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rule.name,
                                    color = MayaColors.TextPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "IF ${rule.metric.label} ${rule.operator.symbol} ${"%.0f".format(rule.threshold)}${rule.metric.unit} → ${rule.actionLabel}",
                                    color = MayaColors.TextMuted,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!rule.builtIn) {
                                    IconButton(onClick = { onDeleteRule(rule.id) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete Rule",
                                            tint = MayaColors.TextMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Switch(
                                    checked = rule.enabled,
                                    onCheckedChange = { onToggleRule(rule.id) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = MayaColors.SignalOrange
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        // AI//04 Intelligence Event Feed
        item {
            val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
            ObsidianGlassCard {
                SectionHeader(
                    title = "INTELLIGENCE FEED",
                    codeTag = "AI//04",
                    icon = Icons.Rounded.History,
                    accent = MayaColors.AccentCyanBright,
                    trailing = {
                        StatusChip(
                            text = "${state.intelligenceEvents.size} EVENTS",
                            color = MayaColors.TextMuted
                        )
                    }
                )
                Spacer(Modifier.height(10.dp))

                if (state.intelligenceEvents.isEmpty()) {
                    Text(
                        text = "No autonomous actions or anomaly events logged yet. Rule triggers and copilot tool executions appear here.",
                        color = MayaColors.TextMuted,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp
                    )
                } else {
                    Column {
                        state.intelligenceEvents.take(12).forEachIndexed { idx, ev ->
                            val c = when (ev.severity) {
                                EventSeverity.CRITICAL -> MayaColors.AccentRose
                                EventSeverity.WARN -> MayaColors.SignalOrange
                                EventSeverity.ACTION -> MayaColors.AccentCyanBright
                                EventSeverity.INFO -> MayaColors.AccentEmerald
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "[${ev.tag}] ${ev.title}",
                                        color = c,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = ev.detail,
                                        color = MayaColors.TextSecondary,
                                        fontSize = 11.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = fmt.format(Date(ev.timestampMs)),
                                    style = TabularNumStyle.copy(
                                        color = MayaColors.TextDim,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 9.5.sp
                                    )
                                )
                            }
                            if (idx < state.intelligenceEvents.take(12).lastIndex) {
                                HorizontalDivider(color = MayaColors.SubtleDivider)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PredictTile(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(MayaTileChamferShape)
            .background(MayaColors.GlassSurface2)
            .border(0.85.dp, accent.copy(alpha = 0.35f), MayaTileChamferShape)
            .padding(11.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = MayaColors.TextMuted,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = value,
            style = TabularNumStyle.copy(
                color = accent,
                fontFamily = FontFamily.Monospace,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = sub,
            color = MayaColors.TextSecondary,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun NewRuleDialog(
    onDismiss: () -> Unit,
    onSave: (String, RuleMetric, RuleOperator, Float, String, String, String) -> Unit
) {
    val metrics = listOf(RuleMetric.AIR_TEMP, RuleMetric.HUMIDITY, RuleMetric.MOLD_RISK, RuleMetric.ANOMALY_SCORE, RuleMetric.IDLE_SEC)
    val actions = listOf(
        Triple("mode", "1", "Arm Sentinel"),
        Triple("mute", "1", "Mute Audio"),
        Triple("zen_bell", "", "Play Zen Bell"),
        Triple("alert_only", "", "Log Alert Only")
    )
    var metricIdx by remember { mutableStateOf(0) }
    var op by remember { mutableStateOf(RuleOperator.GTE) }
    var threshIn by remember { mutableStateOf("32") }
    var actionIdx by remember { mutableStateOf(2) }
    var nameIn by remember { mutableStateOf("") }

    val parsedThreshold = threshIn.toFloatOrNull()?.takeIf { it.isFinite() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MayaColors.DialogSurface,
        title = {
            Text(
                text = "CREATE SMART RULE",
                color = MayaColors.TextPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = nameIn,
                    onValueChange = { nameIn = it },
                    label = { Text("Rule Name (optional)", fontSize = 11.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MayaColors.TextPrimary,
                        unfocusedTextColor = MayaColors.TextPrimary,
                        focusedLabelColor = MayaColors.AccentCyanBright,
                        unfocusedLabelColor = MayaColors.TextMuted,
                        focusedContainerColor = MayaColors.InputSurface,
                        unfocusedContainerColor = MayaColors.InputSurface,
                        focusedBorderColor = MayaColors.AccentCyanBright,
                        unfocusedBorderColor = MayaColors.HairlineBorder
                    )
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    metrics.forEachIndexed { idx, m ->
                        StatusChip(
                            text = m.label.uppercase(),
                            color = if (idx == metricIdx) MayaColors.AccentCyanBright else MayaColors.TextMuted,
                            modifier = Modifier.clickable { metricIdx = idx }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusChip(
                        text = "OP: ${op.symbol}",
                        color = MayaColors.SignalOrange,
                        modifier = Modifier.clickable {
                            op = if (op == RuleOperator.GTE) RuleOperator.LTE else RuleOperator.GTE
                        }
                    )
                    OutlinedTextField(
                        value = threshIn,
                        onValueChange = { threshIn = it },
                        label = { Text("Value (${metrics[metricIdx].unit})", fontSize = 11.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        isError = parsedThreshold == null,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = MayaColors.TextPrimary,
                            unfocusedTextColor = MayaColors.TextPrimary,
                            focusedLabelColor = MayaColors.AccentCyanBright,
                            unfocusedLabelColor = MayaColors.TextMuted,
                            focusedContainerColor = MayaColors.InputSurface,
                            unfocusedContainerColor = MayaColors.InputSurface,
                            focusedBorderColor = MayaColors.AccentCyanBright,
                            unfocusedBorderColor = MayaColors.HairlineBorder
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
                if (parsedThreshold == null) {
                    Text(
                        text = "Enter a valid numeric threshold.",
                        color = MayaColors.AccentRose,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp
                    )
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    actions.forEachIndexed { idx, (_, _, label) ->
                        StatusChip(
                            text = label.uppercase(),
                            color = if (idx == actionIdx) MayaColors.AccentEmerald else MayaColors.TextMuted,
                            modifier = Modifier.clickable { actionIdx = idx }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = parsedThreshold != null,
                onClick = {
                    val thr = parsedThreshold ?: return@TextButton
                    val (cmd, v, lbl) = actions[actionIdx]
                    onSave(nameIn, metrics[metricIdx], op, thr, cmd, v, lbl)
                }
            ) {
                Text(
                    "SAVE",
                    color = if (parsedThreshold != null) MayaColors.SignalOrange else MayaColors.TextDim,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", color = MayaColors.TextMuted, fontFamily = FontFamily.Monospace)
            }
        }
    )
}
