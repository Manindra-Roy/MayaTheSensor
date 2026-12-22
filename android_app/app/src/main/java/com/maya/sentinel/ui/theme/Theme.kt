package com.maya.sentinel.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.maya.sentinel.data.MayaMood

@Immutable
data class MayaPalette(
    val isDark: Boolean,
    val ObsidianBg: Color,
    val SurfaceTop: Color,
    val SurfaceBottom: Color,
    val GlassSurface: Color,
    val GlassSurface2: Color,
    val GlassSurfaceBright: Color,
    val DockSurface: Color,
    val DialogSurface: Color,
    val InputSurface: Color,
    val ToastSurface: Color,
    val TileTop: Color,
    val ActiveTileBottom: Color,
    val ScopeBg: Color,
    val ScopeBorder: Color,
    val ScopeGridH: Color,
    val ScopeGridV: Color,
    val ChatBubbleBg: Color,
    val OledBezelBorder: Color,
    val HairlineBorder: Color,
    val SpecularHighlight: Color,
    val DockBorderTop: Color,
    val DockBorderBottom: Color,
    val CyanBorder: Color,
    val GridDot: Color,
    val SubtleDivider: Color,
    val SubtleTrack: Color,
    val SubtleSurface: Color,
    val DisabledBtnBg: Color,
    val TextPrimary: Color,
    val TextSecondary: Color,
    val TextMuted: Color,
    val TextDim: Color,
    val AccentCyan: Color,
    val AccentCyanBright: Color,
    val SignalOrange: Color,
    val SignalOrangeEnd: Color,
    val AccentYellow: Color,
    val AccentEmerald: Color,
    val AccentAmber: Color,
    val AccentRose: Color,
    val AccentIndigo: Color,
    val AccentPink: Color,
    val SleepyAccent: Color,
    val DangerText: Color,
    val DangerRoseText: Color,
    val DangerTileStart: Color,
    val DangerTileEnd: Color
)

val DarkMayaPalette = MayaPalette(
    isDark = true,
    ObsidianBg = Color(0xFF050608),
    SurfaceTop = Color(0xFF0E1117),
    SurfaceBottom = Color(0xFF090B0F),
    GlassSurface = Color(0xE60C0F14),
    GlassSurface2 = Color(0xFF131720),
    GlassSurfaceBright = Color(0xFF1B212E),
    DockSurface = Color(0xF50B0D12),
    DialogSurface = Color(0xFF0E1117),
    InputSurface = Color(0xFF0A0C10),
    ToastSurface = Color(0xF50E1117),
    TileTop = Color(0xFF181D27),
    ActiveTileBottom = Color(0xFF141821),
    ScopeBg = Color(0xFF030406),
    ScopeBorder = Color(0xFF1D2432),
    ScopeGridH = Color(0x16FFFFFF),
    ScopeGridV = Color(0x10FFFFFF),
    ChatBubbleBg = Color(0xFF0E1117),
    OledBezelBorder = Color(0xFF1D2432),
    HairlineBorder = Color(0x1FFFFFFF),
    SpecularHighlight = Color(0x38FFFFFF),
    DockBorderTop = Color(0x36FFFFFF),
    DockBorderBottom = Color(0x12FFFFFF),
    CyanBorder = Color(0x6600F0FF),
    GridDot = Color(0x0DFFFFFF),
    SubtleDivider = Color(0x0DFFFFFF),
    SubtleTrack = Color(0x1EFFFFFF),
    SubtleSurface = Color(0x0FFFFFFF),
    DisabledBtnBg = Color(0xFF1B212E),
    TextPrimary = Color(0xFFF3F2EE),
    TextSecondary = Color(0xFFD0D5DD),
    TextMuted = Color(0xFF7D8797),
    TextDim = Color(0xFF4A5362),
    AccentCyan = Color(0xFF00D8F5),
    AccentCyanBright = Color(0xFF00F0FF),
    SignalOrange = Color(0xFFFF5A26),
    SignalOrangeEnd = Color(0xFFFF3D00),
    AccentYellow = Color(0xFFFFC400),
    AccentEmerald = Color(0xFF00E676),
    AccentAmber = Color(0xFFFF6D00),
    AccentRose = Color(0xFFFF3366),
    AccentIndigo = Color(0xFF7C83FF),
    AccentPink = Color(0xFFFF5CA8),
    SleepyAccent = Color(0xFFA5B4FC),
    DangerText = Color(0xFFFFB096),
    DangerRoseText = Color(0xFFFDA4AF),
    DangerTileStart = Color(0x2EFF5A26),
    DangerTileEnd = Color(0x18131720)
)

val LightMayaPalette = MayaPalette(
    isDark = false,
    ObsidianBg = Color(0xFFF1F4F8),
    SurfaceTop = Color(0xFFFFFFFF),
    SurfaceBottom = Color(0xFFF7F9FC),
    GlassSurface = Color(0xF5FFFFFF),
    GlassSurface2 = Color(0xFFEAEFF6),
    GlassSurfaceBright = Color(0xFFDCE4EF),
    DockSurface = Color(0xFAFFFFFF),
    DialogSurface = Color(0xFFFFFFFF),
    InputSurface = Color(0xFFF8FAFC),
    ToastSurface = Color(0xFAFFFFFF),
    TileTop = Color(0xFFFFFFFF),
    ActiveTileBottom = Color(0xFFEBF1F8),
    ScopeBg = Color(0xFFF8FAFC),
    ScopeBorder = Color(0xFFCBD5E1),
    ScopeGridH = Color(0x1C0F172A),
    ScopeGridV = Color(0x120F172A),
    ChatBubbleBg = Color(0xFFFFFFFF),
    OledBezelBorder = Color(0xFF334155),
    HairlineBorder = Color(0x240F172A),
    SpecularHighlight = Color(0x3C0F172A),
    DockBorderTop = Color(0x2E0F172A),
    DockBorderBottom = Color(0x160F172A),
    CyanBorder = Color(0x700284C7),
    GridDot = Color(0x160F172A),
    SubtleDivider = Color(0x160F172A),
    SubtleTrack = Color(0x1C0F172A),
    SubtleSurface = Color(0x0D0F172A),
    DisabledBtnBg = Color(0xFFCBD5E1),
    TextPrimary = Color(0xFF0F172A),
    TextSecondary = Color(0xFF334155),
    TextMuted = Color(0xFF64748B),
    TextDim = Color(0xFF94A3B8),
    AccentCyan = Color(0xFF0284C7),
    AccentCyanBright = Color(0xFF0284C7),
    SignalOrange = Color(0xFFE64A19),
    SignalOrangeEnd = Color(0xFFD84315),
    AccentYellow = Color(0xFFB45309),
    AccentEmerald = Color(0xFF059669),
    AccentAmber = Color(0xFFC2410C),
    AccentRose = Color(0xFFE11D48),
    AccentIndigo = Color(0xFF4F46E5),
    AccentPink = Color(0xFFDB2777),
    SleepyAccent = Color(0xFF4F46E5),
    DangerText = Color(0xFFC2410C),
    DangerRoseText = Color(0xFFBE123C),
    DangerTileStart = Color(0x24E64A19),
    DangerTileEnd = Color(0x10E64A19)
)

val LocalMayaColors = staticCompositionLocalOf { DarkMayaPalette }

object MayaColors {
    val isDark: Boolean @Composable get() = LocalMayaColors.current.isDark
    val ObsidianBg: Color @Composable get() = LocalMayaColors.current.ObsidianBg
    val SurfaceTop: Color @Composable get() = LocalMayaColors.current.SurfaceTop
    val SurfaceBottom: Color @Composable get() = LocalMayaColors.current.SurfaceBottom
    val GlassSurface: Color @Composable get() = LocalMayaColors.current.GlassSurface
    val GlassSurface2: Color @Composable get() = LocalMayaColors.current.GlassSurface2
    val GlassSurfaceBright: Color @Composable get() = LocalMayaColors.current.GlassSurfaceBright
    val DockSurface: Color @Composable get() = LocalMayaColors.current.DockSurface
    val DialogSurface: Color @Composable get() = LocalMayaColors.current.DialogSurface
    val InputSurface: Color @Composable get() = LocalMayaColors.current.InputSurface
    val ToastSurface: Color @Composable get() = LocalMayaColors.current.ToastSurface
    val TileTop: Color @Composable get() = LocalMayaColors.current.TileTop
    val ActiveTileBottom: Color @Composable get() = LocalMayaColors.current.ActiveTileBottom
    val ScopeBg: Color @Composable get() = LocalMayaColors.current.ScopeBg
    val ScopeBorder: Color @Composable get() = LocalMayaColors.current.ScopeBorder
    val ScopeGridH: Color @Composable get() = LocalMayaColors.current.ScopeGridH
    val ScopeGridV: Color @Composable get() = LocalMayaColors.current.ScopeGridV
    val ChatBubbleBg: Color @Composable get() = LocalMayaColors.current.ChatBubbleBg
    val OledBezelBorder: Color @Composable get() = LocalMayaColors.current.OledBezelBorder
    val HairlineBorder: Color @Composable get() = LocalMayaColors.current.HairlineBorder
    val SpecularHighlight: Color @Composable get() = LocalMayaColors.current.SpecularHighlight
    val DockBorderTop: Color @Composable get() = LocalMayaColors.current.DockBorderTop
    val DockBorderBottom: Color @Composable get() = LocalMayaColors.current.DockBorderBottom
    val CyanBorder: Color @Composable get() = LocalMayaColors.current.CyanBorder
    val GridDot: Color @Composable get() = LocalMayaColors.current.GridDot
    val SubtleDivider: Color @Composable get() = LocalMayaColors.current.SubtleDivider
    val SubtleTrack: Color @Composable get() = LocalMayaColors.current.SubtleTrack
    val SubtleSurface: Color @Composable get() = LocalMayaColors.current.SubtleSurface
    val DisabledBtnBg: Color @Composable get() = LocalMayaColors.current.DisabledBtnBg

    val TextPrimary: Color @Composable get() = LocalMayaColors.current.TextPrimary
    val TextSecondary: Color @Composable get() = LocalMayaColors.current.TextSecondary
    val TextMuted: Color @Composable get() = LocalMayaColors.current.TextMuted
    val TextDim: Color @Composable get() = LocalMayaColors.current.TextDim

    val AccentCyan: Color @Composable get() = LocalMayaColors.current.AccentCyan
    val AccentCyanBright: Color @Composable get() = LocalMayaColors.current.AccentCyanBright
    val SignalOrange: Color @Composable get() = LocalMayaColors.current.SignalOrange
    val SignalOrangeEnd: Color @Composable get() = LocalMayaColors.current.SignalOrangeEnd
    val AccentYellow: Color @Composable get() = LocalMayaColors.current.AccentYellow
    val AccentEmerald: Color @Composable get() = LocalMayaColors.current.AccentEmerald
    val AccentAmber: Color @Composable get() = LocalMayaColors.current.AccentAmber
    val AccentRose: Color @Composable get() = LocalMayaColors.current.AccentRose
    val AccentIndigo: Color @Composable get() = LocalMayaColors.current.AccentIndigo
    val AccentPink: Color @Composable get() = LocalMayaColors.current.AccentPink
    val SleepyAccent: Color @Composable get() = LocalMayaColors.current.SleepyAccent

    val DangerText: Color @Composable get() = LocalMayaColors.current.DangerText
    val DangerRoseText: Color @Composable get() = LocalMayaColors.current.DangerRoseText
    val DangerTileStart: Color @Composable get() = LocalMayaColors.current.DangerTileStart
    val DangerTileEnd: Color @Composable get() = LocalMayaColors.current.DangerTileEnd
}

@Composable
fun moodAuraColor(mood: MayaMood): Color {
    val palette = LocalMayaColors.current
    val alpha = if (palette.isDark) 0.22f else 0.14f
    return when (mood) {
        MayaMood.ALERT -> palette.AccentRose.copy(alpha = if (palette.isDark) 0.24f else 0.16f)
        MayaMood.HOT -> palette.SignalOrange.copy(alpha = alpha)
        MayaMood.COLD -> palette.AccentCyan.copy(alpha = alpha)
        MayaMood.CURIOUS -> palette.AccentIndigo.copy(alpha = alpha)
        MayaMood.LOVE -> palette.AccentPink.copy(alpha = alpha)
        MayaMood.SLEEPY -> palette.AccentIndigo.copy(alpha = alpha * 0.78f)
        MayaMood.HAPPY -> palette.AccentCyanBright.copy(alpha = alpha * 0.78f)
    }
}

@Composable
fun moodAccentColor(mood: MayaMood): Color {
    val palette = LocalMayaColors.current
    return when (mood) {
        MayaMood.ALERT -> palette.AccentRose
        MayaMood.HOT -> palette.SignalOrange
        MayaMood.COLD -> palette.AccentCyanBright
        MayaMood.CURIOUS -> palette.AccentIndigo
        MayaMood.LOVE -> palette.AccentPink
        MayaMood.SLEEPY -> palette.SleepyAccent
        MayaMood.HAPPY -> palette.AccentCyanBright
    }
}

val TabularNumStyle = TextStyle(
    fontFeatureSettings = "tnum",
    fontFamily = FontFamily.SansSerif
)

@Composable
fun MayaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkMayaPalette else LightMayaPalette
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.AccentCyanBright,
            secondary = palette.SignalOrange,
            tertiary = palette.AccentEmerald,
            background = palette.ObsidianBg,
            surface = palette.GlassSurface,
            surfaceVariant = palette.GlassSurface2,
            onPrimary = Color(0xFF04121F),
            onSecondary = palette.TextPrimary,
            onBackground = palette.TextPrimary,
            onSurface = palette.TextPrimary,
            onSurfaceVariant = palette.TextMuted,
            error = palette.AccentRose
        )
    } else {
        lightColorScheme(
            primary = palette.AccentCyanBright,
            secondary = palette.SignalOrange,
            tertiary = palette.AccentEmerald,
            background = palette.ObsidianBg,
            surface = palette.GlassSurface,
            surfaceVariant = palette.GlassSurface2,
            onPrimary = Color.White,
            onSecondary = Color.White,
            onBackground = palette.TextPrimary,
            onSurface = palette.TextPrimary,
            onSurfaceVariant = palette.TextMuted,
            error = palette.AccentRose
        )
    }

    val typography = Typography(
        titleLarge = TextStyle(
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.3).sp,
            color = palette.TextPrimary
        ),
        titleMedium = TextStyle(
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = palette.TextPrimary
        ),
        bodyMedium = TextStyle(
            fontSize = 13.sp,
            fontWeight = FontWeight.Normal,
            color = palette.TextPrimary
        ),
        labelSmall = TextStyle(
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            color = palette.TextMuted
        )
    )

    CompositionLocalProvider(LocalMayaColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content
        )
    }
}
