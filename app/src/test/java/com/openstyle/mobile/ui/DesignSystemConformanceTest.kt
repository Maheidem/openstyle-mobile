package com.openstyle.mobile.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.openstyle.mobile.ui.theme.MacDarkColors
import com.openstyle.mobile.ui.theme.MacLightColors
import com.openstyle.mobile.ui.theme.OpenstyleColors
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Harness-agnostic Design System conformance test.
 * Runs automatically on every `./gradlew testDebugUnitTest` regardless of which agent or IDE edits the repo.
 * Enforces:
 *  1. 1:1 parity between canonical W3C DTCG `design-system.tokens.json` and runtime `MacLightColors`/`MacDarkColors`.
 *  2. WCAG 2.1 AA/AAA contrast ratios on both Light and Dark palettes.
 *  3. Ratchet conformance rules on `ui/screens/` and `ui/` (zero new raw Color(0x...), zero new EditorialButtonStyle.LIVE,
 *     zero new "BIBLIOTECA" back labels, zero new StarBorder mismatches, zero animateColorAsState -> Color.Transparent).
 */
class DesignSystemConformanceTest {

    private fun resolveRepoRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".").canonicalFile
        repeat(4) {
            if (File(dir, "design-system.tokens.json").exists()) return dir
            dir = dir.parentFile ?: return@repeat
        }
        fail("Could not locate repository root containing design-system.tokens.json from ${System.getProperty("user.dir")}")
        error("unreachable")
    }

    private fun parseTokenColor(value: String): Int {
        val hexRegex = Regex("^#([0-9A-Fa-f]{6})$")
        hexRegex.matchEntire(value)?.let { m ->
            return (0xFF000000L or m.groupValues[1].toLong(16)).toInt()
        }
        val rgbaRegex = Regex("^rgba\\(\\s*(\\d+),\\s*(\\d+),\\s*(\\d+),\\s*(0?\\.\\d+|1(?:\\.0+)?)\\s*\\)$")
        rgbaRegex.matchEntire(value)?.let { m ->
            val r = m.groupValues[1].toInt()
            val g = m.groupValues[2].toInt()
            val b = m.groupValues[3].toInt()
            val a = (m.groupValues[4].toDouble() * 255.0).roundToInt()
            return ((a and 0xFF) shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)
        }
        error("Unsupported DTCG color format: $value")
    }

    private fun relativeLuminance(color: Color): Double {
        fun lin(c: Float): Double =
            if (c <= 0.03928f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        return 0.2126 * lin(color.red) + 0.7152 * lin(color.green) + 0.0722 * lin(color.blue)
    }

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    @Test
    fun runtimePalettesMatchCanonicalDtcgTokens() {
        val root = resolveRepoRoot()
        val tokens = JSONObject(File(root, "design-system.tokens.json").readText())
        val colorRoot = tokens.getJSONObject("color")

        fun tokenPair(group: String, name: String): Pair<Int, Int> {
            val obj = colorRoot.getJSONObject(group).getJSONObject(name)
            val light = parseTokenColor(obj.getString("\$value"))
            val dark = parseTokenColor(obj.getJSONObject("\$extensions").getJSONObject("openstyle").getString("dark"))
            return light to dark
        }

        val checks: List<Triple<String, Pair<Int, Int>, Pair<Color, Color>>> = listOf(
            Triple("background", tokenPair("neutral", "background"), MacLightColors.background to MacDarkColors.background),
            Triple("foreground", tokenPair("neutral", "foreground"), MacLightColors.foreground to MacDarkColors.foreground),
            Triple("card", tokenPair("neutral", "surface"), MacLightColors.card to MacDarkColors.card),
            Triple("primary", tokenPair("neutral", "foreground"), MacLightColors.primary to MacDarkColors.primary),
            Triple("primaryForeground", tokenPair("neutral", "primaryForeground"), MacLightColors.primaryForeground to MacDarkColors.primaryForeground),
            Triple("secondary", tokenPair("neutral", "secondary"), MacLightColors.secondary to MacDarkColors.secondary),
            Triple("muted", tokenPair("neutral", "secondary"), MacLightColors.muted to MacDarkColors.muted),
            Triple("mutedForeground", tokenPair("neutral", "mutedForeground"), MacLightColors.mutedForeground to MacDarkColors.mutedForeground),
            Triple("border", tokenPair("neutral", "border"), MacLightColors.border to MacDarkColors.border),
            Triple("input", tokenPair("neutral", "border"), MacLightColors.input to MacDarkColors.input),
            Triple("ring", tokenPair("focus", "ring"), MacLightColors.ring to MacDarkColors.ring),
            Triple("accentPassiveBg", tokenPair("focus", "wash"), MacLightColors.accentPassiveBg to MacDarkColors.accentPassiveBg),
            Triple("accentPassiveInk", tokenPair("focus", "ink"), MacLightColors.accentPassiveInk to MacDarkColors.accentPassiveInk),
            Triple("accentPassiveBorder", tokenPair("focus", "border"), MacLightColors.accentPassiveBorder to MacDarkColors.accentPassiveBorder),
            Triple("brandCoral", tokenPair("live", "brandCoral"), MacLightColors.brandCoral to MacDarkColors.brandCoral),
            Triple("live", tokenPair("live", "signal"), MacLightColors.live to MacDarkColors.live),
            Triple("liveTint", tokenPair("live", "tint"), MacLightColors.liveTint to MacDarkColors.liveTint),
            Triple("liveBorder", tokenPair("live", "border"), MacLightColors.liveBorder to MacDarkColors.liveBorder),
            Triple("destructive", tokenPair("feedback", "destructive"), MacLightColors.destructive to MacDarkColors.destructive),
            Triple("starAccent", tokenPair("feedback", "starAccent"), MacLightColors.starAccent to MacDarkColors.starAccent),
            Triple("darkCapsuleBg", tokenPair("neutral", "darkCapsuleBg"), MacLightColors.darkCapsuleBg to MacDarkColors.darkCapsuleBg),
            Triple("darkCapsuleInk", tokenPair("neutral", "darkCapsuleInk"), MacLightColors.darkCapsuleInk to MacDarkColors.darkCapsuleInk),
        )

        for ((field, expected, actual) in checks) {
            assertEquals(
                "[DS-TOKEN-001] MacLightColors.$field drifted from design-system.tokens.json. Update Color.kt or run ./scripts/sync-design-system.sh.",
                expected.first,
                actual.first.toArgb(),
            )
            assertEquals(
                "[DS-TOKEN-002] MacDarkColors.$field drifted from design-system.tokens.json. Update Color.kt or run ./scripts/sync-design-system.sh.",
                expected.second,
                actual.second.toArgb(),
            )
        }
    }

    @Test
    fun lightAndDarkPalettesSatisfyWcagContrast() {
        fun verifyPalette(mode: String, p: OpenstyleColors) {
            val pairs = listOf(
                Triple("foreground on background", p.foreground to p.background, 7.0),
                Triple("foreground on card", p.foreground to p.card, 7.0),
                Triple("mutedForeground on background", p.mutedForeground to p.background, 4.5),
                Triple("mutedForeground on card", p.mutedForeground to p.card, 4.5),
                Triple("primaryForeground on primary", p.primaryForeground to p.primary, 7.0),
                Triple("accentPassiveInk on card", p.accentPassiveInk to p.card, 4.5),
                Triple("live on card", p.live to p.card, 4.5),
                Triple("destructive on card", p.destructive to p.card, 4.5),
            )
            for ((label, colors, minRatio) in pairs) {
                val ratio = contrastRatio(colors.first, colors.second)
                assertTrue(
                    "[DS-WCAG-001] $mode palette '$label' contrast ${"%.2f".format(ratio)}:1 < $minRatio:1",
                    ratio >= minRatio,
                )
            }
        }
        verifyPalette("Light", MacLightColors)
        verifyPalette("Dark", MacDarkColors)
    }

    @Test
    fun uiSourceFilesRespectDesignSystemRatchet() {
        val root = resolveRepoRoot()
        val baseline = JSONObject(File(root, "design-system.baseline.json").readText()).getJSONObject("rules")
        val uiRoot = File(root, "app/src/main/java/com/openstyle/mobile/ui")
        val screensRoot = File(uiRoot, "screens")

        val screenFiles = screensRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        val allUiFiles = uiRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

        val violations = mutableListOf<String>()

        fun checkRule(
            ruleKey: String,
            code: String,
            files: List<File>,
            fix: String,
            matcher: (line: String, lines: List<String>, idx: Int) -> Boolean,
        ) {
            val ruleCfg = baseline.getJSONObject(ruleKey)
            val maxTotal = ruleCfg.getInt("maxTotal")
            val allowedByFile = ruleCfg.getJSONObject("allowedByFile")
            var total = 0

            for (file in files) {
                val rel = file.relativeTo(root).path.replace(File.separatorChar, '/')
                val lines = file.readLines()
                val hitLines = lines.mapIndexedNotNull { idx, line ->
                    if (matcher(line, lines, idx)) idx + 1 else null
                }
                total += hitLines.size
                val allowed = if (allowedByFile.has(rel)) allowedByFile.getInt(rel) else 0
                if (hitLines.size > allowed) {
                    violations += "[$code] Rule '$ruleKey' exceeded ratchet in $rel (${hitLines.size} > max $allowed) at lines $hitLines. Fix: $fix"
                }
            }
            if (total > maxTotal) {
                violations += "[$code] Rule '$ruleKey' total ($total) exceeded maxTotal ($maxTotal). Fix: $fix"
            }
        }

        val rawColorRe = Regex("\\bColor\\(0x[0-9A-Fa-f]+")
        val liveBtnRe = Regex("\\bEditorialButtonStyle\\.LIVE\\b")
        val starBorderRe = Regex("\\bIcons\\.Outlined\\.StarBorder\\b")

        checkRule(
            ruleKey = "rawColorHexInScreens",
            code = "DS-COLOR-001",
            files = screenFiles,
            fix = "Use OpenstyleTheme.colors.* instead of raw Color(0x...).",
        ) { line, _, _ -> rawColorRe.containsMatchIn(line) }

        checkRule(
            ruleKey = "editorialButtonLiveInScreens",
            code = "DS-CORAL-001",
            files = screenFiles,
            fix = "Coral Fence bans full-width red buttons; use EditorialButtonStyle.PRIMARY with a Coral dot/square leadingIcon.",
        ) { line, _, _ -> liveBtnRe.containsMatchIn(line) }

        checkRule(
            ruleKey = "bibliotecaBackLabel",
            code = "DS-NAV-001",
            files = screenFiles,
            fix = "Do not render visible 'BIBLIOTECA' back-button text; use a clean 48dp Back icon with TalkBack contentDescription.",
        ) { line, _, _ -> line.contains("\"BIBLIOTECA\"") }

        checkRule(
            ruleKey = "starBorderIconMismatch",
            code = "DS-ICON-001",
            files = allUiFiles,
            fix = "Standardize hollow star icons on Icons.Rounded.StarOutline.",
        ) { line, _, _ -> starBorderRe.containsMatchIn(line) }

        checkRule(
            ruleKey = "animateColorToTransparent",
            code = "DS-MOTION-001",
            files = allUiFiles,
            fix = "Never animate colors toward Color.Transparent; animate alpha on the target RGB via animateFloatAsState.",
        ) { line, lines, idx ->
            if (!line.contains("animateColorAsState")) false
            else lines.subList(idx, minOf(idx + 6, lines.size)).any { it.contains("Color.Transparent") }
        }

        if (violations.isNotEmpty()) {
            fail("Design System Conformance failed:\n" + violations.joinToString("\n"))
        }
    }
}
