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
    val border: Color,
    val input: Color,
    val ring: Color,
    // Blue Fence (--accent-passive): active selection, progress, 10 ms active word highlight
    val accentPassiveBg: Color,
    val accentPassiveInk: Color,
    val accentPassiveBorder: Color,
    // Coral Fence (--live): EXCLUSIVELY live recording (REC badge, pulsing dot, stop button, live waveform)
    val live: Color,
    val liveForeground: Color,
    val liveTint: Color,
    val liveBorder: Color,
    // Destructive actions
    val destructive: Color,
    // Dark Capsule (floating action pill e.g. "Seguir áudio")
    val darkCapsuleBg: Color,
    val darkCapsuleInk: Color,
    val isDark: Boolean,
)

/**
 * Openstyle Mac v3.3 Light palette (`globals.css` `:root`).
 */
val MacLightColors = OpenstyleColors(
    background = Color(0xFFF6F7F9),
    foreground = Color(0xFF1D2129),
    card = Color(0xFFFFFFFF),
    primary = Color(0xFF1D2129),
    primaryForeground = Color(0xFFFFFFFF),
    secondary = Color(0xFFEEF0F2),
    muted = Color(0xFFEEF0F2),
    mutedForeground = Color(0xFF6B7280),
    border = Color(0xFFE5E7EB),
    input = Color(0xFFE5E7EB),
    ring = Color(0xFF2563EB),
    accentPassiveBg = Color(0xFFE8F1FC),
    accentPassiveInk = Color(0xFF1D4ED8),
    accentPassiveBorder = Color(0x382563EB),
    live = Color(0xFFE4574D),
    liveForeground = Color(0xFFFFFFFF),
    liveTint = Color(0xFFFBEAE8),
    liveBorder = Color(0x4DE4574D),
    destructive = Color(0xFFDC2626),
    darkCapsuleBg = Color(0xFF19181A),
    darkCapsuleInk = Color(0xFFF5F1E4),
    isDark = false,
)

/**
 * Openstyle Mac v3.3 Dark palette (`globals.css` `.dark`).
 */
val MacDarkColors = OpenstyleColors(
    background = Color(0xFF17181B),
    foreground = Color(0xFFE8E9EB),
    card = Color(0xFF1F2126),
    primary = Color(0xFFE8E9EB),
    primaryForeground = Color(0xFF17181B),
    secondary = Color(0xFF2A2D33),
    muted = Color(0xFF2A2D33),
    mutedForeground = Color(0xFF8B8F98),
    border = Color(0xFF2E3138),
    input = Color(0xFF2E3138),
    ring = Color(0xFF5B8DEF),
    accentPassiveBg = Color(0x295B8DEF),
    accentPassiveInk = Color(0xFF8FB4F5),
    accentPassiveBorder = Color(0x4D5B8DEF),
    live = Color(0xFFE86A60),
    liveForeground = Color(0xFF17181B),
    liveTint = Color(0x29E86A60),
    liveBorder = Color(0x52E86A60),
    destructive = Color(0xFFF87171),
    darkCapsuleBg = Color(0xFFE8E9EB),
    darkCapsuleInk = Color(0xFF17181B),
    isDark = true,
)
