package com.maya.sentinel.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.maya.sentinel.data.AppUpdateStatus
import com.maya.sentinel.data.AppUpdateUiState
import com.maya.sentinel.data.MayaAppUpdater
import com.maya.sentinel.ui.theme.MayaColors
import com.maya.sentinel.ui.theme.TabularNumStyle

@Composable
fun AppUpdateDialog(
    state: AppUpdateUiState,
    canInstallPackages: Boolean,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: () -> Unit,
    onLater: () -> Unit,
    onSkip: () -> Unit,
    onOpenGitHub: (String) -> Unit
) {
    val release = state.availableRelease ?: return
    val isBusy = state.status == AppUpdateStatus.DOWNLOADING || state.status == AppUpdateStatus.VERIFYING
    val dialogShape = CutCornerShape(topStart = 8.dp, topEnd = 20.dp, bottomEnd = 8.dp, bottomStart = 20.dp)
    val notesShape = CutCornerShape(topStart = 4.dp, topEnd = 12.dp, bottomEnd = 4.dp, bottomStart = 12.dp)

    Dialog(
        onDismissRequest = { if (!isBusy) onLater() },
        properties = DialogProperties(dismissOnClickOutside = !isBusy, dismissOnBackPress = !isBusy)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(dialogShape)
                .background(
                    Brush.verticalGradient(listOf(MayaColors.SurfaceTop, MayaColors.DialogSurface))
                )
                .border(1.dp, MayaColors.CyanBorder, dialogShape)
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = MayaColors.AccentEmerald,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "UPDATE AVAILABLE",
                        color = MayaColors.TextPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.8.sp
                    )
                }
                StatusChip(
                    text = release.tagName,
                    color = MayaColors.AccentEmerald,
                    showDot = true
                )
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(notesShape)
                    .background(MayaColors.GlassSurface2)
                    .border(0.8.dp, MayaColors.HairlineBorder, notesShape)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "VERSION TRANSITION",
                        color = MayaColors.TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "v${state.currentVersion}  →  v${release.versionName}",
                        style = TabularNumStyle.copy(
                            color = MayaColors.TextPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
                if (release.apkSizeBytes > 0L) {
                    StatusChip(
                        text = MayaAppUpdater.formatBytes(release.apkSizeBytes),
                        color = MayaColors.AccentCyanBright
                    )
                }
            }

            if (release.releaseNotes.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "RELEASE NOTES",
                    color = MayaColors.SignalOrange,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.7.sp
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp, max = 180.dp)
                        .clip(notesShape)
                        .background(MayaColors.InputSurface)
                        .border(0.8.dp, MayaColors.HairlineBorder, notesShape)
                        .verticalScroll(rememberScrollState())
                        .padding(11.dp)
                ) {
                    Text(
                        text = release.releaseNotes,
                        color = MayaColors.TextSecondary,
                        fontSize = 11.5.sp,
                        lineHeight = 16.5.sp
                    )
                }
            }

            if (state.status == AppUpdateStatus.DOWNLOADING || state.status == AppUpdateStatus.VERIFYING) {
                Spacer(Modifier.height(12.dp))
                AnimatedMetricBar(
                    progress = if (state.status == AppUpdateStatus.VERIFYING) 1f else state.downloadProgress / 100f,
                    colors = listOf(MayaColors.AccentCyanBright, MayaColors.AccentEmerald)
                )
                Spacer(Modifier.height(6.dp))
                val progressText = if (state.status == AppUpdateStatus.VERIFYING) {
                    "Verifying SHA-256 checksum..."
                } else {
                    val dl = MayaAppUpdater.formatBytes(state.downloadedBytes)
                    val tot = if (state.totalBytes > 0L) " / ${MayaAppUpdater.formatBytes(state.totalBytes)}" else ""
                    "Downloading ${state.downloadProgress}% ($dl$tot)"
                }
                Text(
                    text = progressText,
                    style = TabularNumStyle.copy(
                        color = MayaColors.AccentCyanBright,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            } else if (state.status == AppUpdateStatus.READY_TO_INSTALL || state.status == AppUpdateStatus.AWAITING_PERMISSION) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(notesShape)
                        .background(MayaColors.AccentEmerald.copy(alpha = 0.12f))
                        .border(0.8.dp, MayaColors.AccentEmerald.copy(alpha = 0.4f), notesShape)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (state.sha256Verified) Icons.Rounded.Security else Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MayaColors.AccentEmerald,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = when {
                            !canInstallPackages -> "Allow \"Install unknown apps\" for M.A.Y.A. to finish installing."
                            state.sha256Verified -> "APK downloaded & SHA-256 verified."
                            else -> "APK downloaded and ready to install."
                        },
                        color = MayaColors.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 15.sp
                    )
                }
            }

            if (state.errorMessage != null) {
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = MayaColors.AccentRose,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = state.errorMessage,
                        color = MayaColors.AccentRose,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            when (state.status) {
                AppUpdateStatus.DOWNLOADING, AppUpdateStatus.VERIFYING -> {
                    LuminousCtaButton(
                        text = "Cancel Download",
                        enabled = state.status == AppUpdateStatus.DOWNLOADING,
                        onClick = onCancelDownload
                    )
                }
                AppUpdateStatus.READY_TO_INSTALL, AppUpdateStatus.AWAITING_PERMISSION -> {
                    LuminousCtaButton(
                        text = if (canInstallPackages) "Install Now" else "Grant Permission",
                        icon = if (canInstallPackages) Icons.Rounded.SystemUpdate else Icons.Rounded.Security,
                        onClick = onInstall
                    )
                }
                else -> {
                    LuminousCtaButton(
                        text = "Download & Install",
                        icon = Icons.Rounded.Download,
                        onClick = onDownload
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = MayaColors.SubtleDivider)
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DialogTextAction(
                    text = "GITHUB",
                    icon = Icons.Rounded.OpenInBrowser,
                    color = MayaColors.AccentCyanBright,
                    enabled = release.htmlUrl.isNotBlank()
                ) {
                    onOpenGitHub(release.htmlUrl)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (!isBusy) {
                        DialogTextAction(
                            text = "SKIP",
                            color = MayaColors.TextMuted,
                            enabled = true,
                            onClick = onSkip
                        )
                        DialogTextAction(
                            text = "LATER",
                            color = MayaColors.TextSecondary,
                            enabled = true,
                            onClick = onLater
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DialogTextAction(
    text: String,
    color: Color,
    enabled: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(CutCornerShape(4.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) color else MayaColors.TextDim,
                modifier = Modifier.size(13.dp)
            )
        }
        Text(
            text = text,
            color = if (enabled) color else MayaColors.TextDim,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp
        )
    }
}
