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
    // Coral Fence (--live): EXCLUSIVELY live recording (REC badge, pulsing dot, stop square icon, live equalizer, live waveform)
    val brandCoral: Color,
    val live: Color,
    val liveForeground: Color,
    val liveTint: Color,
    val liveBorder: Color,
    // Destructive actions & Favorite star accent
    val destructive: Color,
    val starAccent: Color,
    // Dark Capsule (floating action pill e.g. "Seguir áudio")
    val darkCapsuleBg: Color,
    val darkCapsuleInk: Color,
    // Speaker diarization editorial accents (cycle for up to 8 speakers)
    val speaker1: Color,
    val speaker2: Color,
    val speaker3: Color,
    val speaker4: Color,
    val isDark: Boolean,
) {
    fun speakerAccent(speakerId: Int): Color = when (((speakerId - 1) % 4 + 4) % 4) {
        0 -> speaker1
        1 -> speaker2
        2 -> speaker3
        else -> speaker4
    }
}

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
    mutedForeground = Color(0xFF4E5563),
    border = Color(0xFFCFD5DD),
    input = Color(0xFFCFD5DD),
    ring = Color(0xFF2563EB),
    accentPassiveBg = Color(0xFFE8F1FC),
    accentPassiveInk = Color(0xFF1D4ED8),
    accentPassiveBorder = Color(0x382563EB),
    brandCoral = Color(0xFFE4574D),
    live = Color(0xFFC5352C),
    liveForeground = Color(0xFFFFFFFF),
    liveTint = Color(0xFFFBEAE8),
    liveBorder = Color(0x4DC5352C),
    destructive = Color(0xFFDC2626),
    starAccent = Color(0xFFD97706),
    darkCapsuleBg = Color(0xFF19181A),
    darkCapsuleInk = Color(0xFFF5F1E4),
    speaker1 = Color(0xFF4338CA),
    speaker2 = Color(0xFF0F766E),
    speaker3 = Color(0xFF7E22CE),
    speaker4 = Color(0xFFA16207),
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
    mutedForeground = Color(0xFFA3A9B5),
    border = Color(0xFF3E434E),
    input = Color(0xFF3E434E),
    ring = Color(0xFF5B8DEF),
    accentPassiveBg = Color(0x295B8DEF),
    accentPassiveInk = Color(0xFF8FB4F5),
    accentPassiveBorder = Color(0x4D5B8DEF),
    brandCoral = Color(0xFFF07B72),
    live = Color(0xFFF07B72),
    liveForeground = Color(0xFF17181B),
    liveTint = Color(0x29F07B72),
    liveBorder = Color(0x52F07B72),
    destructive = Color(0xFFF87171),
    starAccent = Color(0xFFFBBF24),
    darkCapsuleBg = Color(0xFFE8E9EB),
    darkCapsuleInk = Color(0xFF17181B),
    speaker1 = Color(0xFFA5B4FC),
    speaker2 = Color(0xFF5EEAD4),
    speaker3 = Color(0xFFD8B4FE),
    speaker4 = Color(0xFFFCD34D),
    isDark = true,
)
