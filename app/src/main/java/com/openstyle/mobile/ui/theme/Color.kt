package com.openstyle.mobile.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
data class OpenstyleColors(
    val background: Color,
    val foreground: Color,
    val card: Color,
    val primary: Color,
    val primaryForeground: Color,
    val secondary: Color,
    val muted: Color,
    val mutedForeground: Color,
    val accent: Color,
    val accentForeground: Color,
    val destructive: Color,
    val border: Color,
    val input: Color,
    val isDark: Boolean,
)

val WarmPaperColors = OpenstyleColors(
    background = Color(0xFFF4F0E4),
    foreground = Color(0xFF16140F),
    card = Color(0xFFFBF8EE),
    primary = Color(0xFF6B8F12),
    primaryForeground = Color(0xFFFBF8EE),
    secondary = Color(0xFFECE7D6),
    muted = Color(0xFFECE7D6),
    mutedForeground = Color(0xFF7B7461),
    accent = Color(0xFFE8EFC9),
    accentForeground = Color(0xFF2E3F05),
    destructive = Color(0xFFDD6E4E),
    border = Color(0xFFD6CDB8),
    input = Color(0xFFE3DCC8),
    isDark = false,
)

val WarmInkColors = OpenstyleColors(
    background = Color(0xFF16140F),
    foreground = Color(0xFFECE7D6),
    card = Color(0xFF1E1C16),
    primary = Color(0xFF8AB62A),
    primaryForeground = Color(0xFF16140F),
    secondary = Color(0xFF2A2720),
    muted = Color(0xFF2A2720),
    mutedForeground = Color(0xFF9E977F),
    accent = Color(0xFF2E3F05),
    accentForeground = Color(0xFFE8EFC9),
    destructive = Color(0xFFE0805F),
    border = Color(0xFF3A362D),
    input = Color(0xFF3A362D),
    isDark = true,
)
