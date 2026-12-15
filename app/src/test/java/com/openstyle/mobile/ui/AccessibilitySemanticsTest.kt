package com.openstyle.mobile.ui

import androidx.compose.ui.graphics.Color
import com.openstyle.mobile.ui.accessibility.AccessibilityLabels
import com.openstyle.mobile.ui.theme.MacDarkColors
import com.openstyle.mobile.ui.theme.MacLightColors
import com.openstyle.mobile.ui.theme.OpenstyleColors
import com.openstyle.mobile.ui.theme.OpenstyleTypography
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class AccessibilitySemanticsTest {

    @Test
    fun libraryCardDescriptionFormatsNormalStarredTaggedAndSelectionStates() {
        assertEquals(
            "Reunião de Produto — Sprint 14, 00:42, favorita, tags Produto, selecionada",
            AccessibilityLabels.libraryCardDescription(
                title = "Reunião de Produto — Sprint 14",
                durationLabel = "00:42",
                isStarred = true,
                tags = listOf("Produto"),
                inSelectionMode = true,
                isSelected = true,
            ),
        )

        assertEquals(
            "Nota rápida, 01:15",
            AccessibilityLabels.libraryCardDescription(
                title = "Nota rápida",
                durationLabel = "01:15",
                isStarred = false,
                tags = emptyList(),
                inSelectionMode = false,
                isSelected = false,
            ),
        )

        assertEquals(
            "Entrevista cliente, tags Trabalho, UX, não selecionada",
            AccessibilityLabels.libraryCardDescription(
                title = "Entrevista cliente",
                durationLabel = null,
                isStarred = false,
                tags = listOf("Trabalho", "UX"),
                inSelectionMode = true,
                isSelected = false,
            ),
        )

        assertEquals(
            "Gravação sem título",
            AccessibilityLabels.libraryCardDescription(
                title = "   ",
                durationLabel = "",
                isStarred = false,
                tags = emptyList(),
                inSelectionMode = false,
                isSelected = false,
            ),
        )
    }

    @Test
    fun toolbarAndTrashAccessibilityLabelsAreClearPtBr() {
        assertEquals("Nenhuma gravação selecionada", AccessibilityLabels.selectionToolbarCountDescription(0))
        assertEquals("1 gravação selecionada", AccessibilityLabels.selectionToolbarCountDescription(1))
        assertEquals("3 gravações selecionadas", AccessibilityLabels.selectionToolbarCountDescription(3))

        assertEquals("Selecionar todos", AccessibilityLabels.selectionToggleAllDescription(false))
        assertEquals("Desmarcar todos", AccessibilityLabels.selectionToggleAllDescription(true))

        assertEquals("Excluir 1 gravação selecionada", AccessibilityLabels.selectionDeleteActionDescription(1))
        assertEquals("Excluir 4 gravações selecionadas", AccessibilityLabels.selectionDeleteActionDescription(4))
        assertEquals("Compartilhar 1 gravação selecionada", AccessibilityLabels.selectionShareActionDescription(1))
        assertEquals("Compartilhar 2 gravações selecionadas", AccessibilityLabels.selectionShareActionDescription(2))

        assertEquals("Lixeira, vazia", AccessibilityLabels.trashChipDescription(0))
        assertEquals("Lixeira, 1 item", AccessibilityLabels.trashChipDescription(1))
        assertEquals("Lixeira, 5 itens", AccessibilityLabels.trashChipDescription(5))

        assertEquals("Restaurar Reunião", AccessibilityLabels.restoreTrashItemDescription("Reunião"))
        assertEquals("Excluir permanentemente Reunião", AccessibilityLabels.permanentlyDeleteTrashItemDescription("Reunião"))
        assertEquals("Esvaziar lixeira, 2 itens", AccessibilityLabels.emptyTrashDescription(2))

        assertEquals(
            "Modelos e Ajustes, modelo ativo COHERE 2.0",
            AccessibilityLabels.modelsButtonDescription("COHERE 2.0", hasInstalledModel = true),
        )
        assertEquals(
            "Modelos e Ajustes, instalar modelo",
            AccessibilityLabels.modelsButtonDescription(null, hasInstalledModel = false),
        )
    }

    @Test
    fun iconButtonsInLibraryAndDetailScreensProvideNonNullContentDescriptions() {
        val screenFiles = listOf(
            resolveSourceFile("app/src/main/java/com/openstyle/mobile/ui/screens/library/LibraryScreen.kt"),
            resolveSourceFile("app/src/main/java/com/openstyle/mobile/ui/screens/detail/TranscriptDetailScreen.kt"),
        )

        screenFiles.forEach { file ->
            assertTrue("Expected source file to exist: ${file.path}", file.exists())
            val source = file.readText()
            val blocks = extractIconButtonBlocks(source)
            assertTrue("Expected at least one IconButton in ${file.name}", blocks.isNotEmpty())
            blocks.forEachIndexed { idx, block ->
                assertTrue(
                    "IconButton #$idx in ${file.name} must set a contentDescription:\n$block",
                    block.contains("contentDescription ="),
                )
                assertFalse(
                    "IconButton #$idx in ${file.name} must not set contentDescription = null:\n$block",
                    Regex("""contentDescription\s*=\s*null\b""").containsMatchIn(block),
                )
            }
        }

        val detailSource = screenFiles[1].readText()
        assertTrue(
            "TranscriptDetailScreen should expose an overflow 'Mais ações' menu",
            detailSource.contains("contentDescription = \"Mais ações\""),
        )
    }

    @Test
    fun typographyLineHeightsScaleProportionallyForDynamicType() {
        val styles = listOf(
            "displayLarge" to OpenstyleTypography.displayLarge,
            "displayMedium" to OpenstyleTypography.displayMedium,
            "headlineMedium" to OpenstyleTypography.headlineMedium,
            "titleMedium" to OpenstyleTypography.titleMedium,
            "bodyLarge" to OpenstyleTypography.bodyLarge,
            "bodyMedium" to OpenstyleTypography.bodyMedium,
            "bodySmall" to OpenstyleTypography.bodySmall,
            "labelMedium" to OpenstyleTypography.labelMedium,
            "labelSmall" to OpenstyleTypography.labelSmall,
        )

        styles.forEach { (name, style) ->
            assertTrue("$name fontSize must be in sp", style.fontSize.isSp)
            assertTrue("$name lineHeight must be in sp", style.lineHeight.isSp)
            assertTrue(
                "$name fontSize (${style.fontSize.value}sp) should be >= 11.5sp for legibility",
                style.fontSize.value >= 11.5f,
            )
            val ratio = style.lineHeight.value / style.fontSize.value
            assertTrue(
                "$name lineHeight/fontSize ratio ($ratio) should be >= 1.25 to avoid overlap at 2.0x scale",
                ratio >= 1.25f,
            )
        }
    }

    @Test
    fun lightAndDarkColorPalettesMeetWcag21AaTextContrast() {
        assertPaletteMeetsWcagAa("MacLightColors", MacLightColors)
        assertPaletteMeetsWcagAa("MacDarkColors", MacDarkColors)
    }

    private fun assertPaletteMeetsWcagAa(paletteName: String, c: OpenstyleColors) {
        val pairs = listOf(
            "foreground / background" to (c.foreground to c.background),
            "foreground / card" to (c.foreground to c.card),
            "foreground / secondary" to (c.foreground to c.secondary),
            "primaryForeground / primary" to (c.primaryForeground to c.primary),
            "mutedForeground / background" to (c.mutedForeground to c.background),
            "mutedForeground / card" to (c.mutedForeground to c.card),
            "mutedForeground / secondary" to (c.mutedForeground to c.secondary),
            "accentPassiveInk / accentPassiveBg (on card)" to (c.accentPassiveInk to compositeOver(c.accentPassiveBg, c.card)),
            "accentPassiveInk / accentPassiveBg (on background)" to (c.accentPassiveInk to compositeOver(c.accentPassiveBg, c.background)),
            "liveForeground / live" to (c.liveForeground to c.live),
            "live / liveTint (on card)" to (c.live to compositeOver(c.liveTint, c.card)),
            "live / liveTint (on background)" to (c.live to compositeOver(c.liveTint, c.background)),
            "destructive / card" to (c.destructive to c.card),
            "destructive / background" to (c.destructive to c.background),
            "darkCapsuleInk / darkCapsuleBg" to (c.darkCapsuleInk to c.darkCapsuleBg),
        )

        pairs.forEach { (label, pair) ->
            val ratio = wcagContrastRatio(pair.first, pair.second)
            assertTrue(
                "$paletteName $label contrast ratio (${"%.2f".format(ratio)}:1) must be >= 4.5:1 (WCAG 2.1 AA)",
                ratio >= 4.5,
            )
        }
    }

    private fun compositeOver(foreground: Color, background: Color): Color {
        val alpha = foreground.alpha
        return Color(
            red = foreground.red * alpha + background.red * (1f - alpha),
            green = foreground.green * alpha + background.green * (1f - alpha),
            blue = foreground.blue * alpha + background.blue * (1f - alpha),
            alpha = 1f,
        )
    }

    private fun wcagContrastRatio(c1: Color, c2: Color): Double {
        val l1 = relativeLuminance(c1)
        val l2 = relativeLuminance(c2)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun relativeLuminance(color: Color): Double {
        fun linearize(channel: Float): Double {
            val c = channel.toDouble()
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linearize(color.red) +
            0.7152 * linearize(color.green) +
            0.0722 * linearize(color.blue)
    }

    private fun resolveSourceFile(relativeFromRepoRoot: String): File {
        val direct = File(relativeFromRepoRoot)
        if (direct.exists()) return direct
        val fromModule = File("..", relativeFromRepoRoot)
        if (fromModule.exists()) return fromModule
        return direct
    }

    private fun extractIconButtonBlocks(source: String): List<String> {
        val blocks = mutableListOf<String>()
        var searchFrom = 0
        while (true) {
            val start = source.indexOf("IconButton(", startIndex = searchFrom)
            if (start < 0) break
            // Advance past IconButton(...) arguments to its trailing lambda '{ ... }'
            var parenDepth = 0
            var i = start + "IconButton".length
            while (i < source.length) {
                when (source[i]) {
                    '(' -> parenDepth++
                    ')' -> {
                        parenDepth--
                        if (parenDepth == 0) {
                            i++
                            break
                        }
                    }
                }
                i++
            }
            val braceStart = source.indexOf('{', startIndex = i)
            if (braceStart < 0) break
            var braceDepth = 0
            var j = braceStart
            while (j < source.length) {
                when (source[j]) {
                    '{' -> braceDepth++
                    '}' -> {
                        braceDepth--
                        if (braceDepth == 0) {
                            blocks += source.substring(start, j + 1)
                            searchFrom = j + 1
                            break
                        }
                    }
                }
                j++
            }
            if (j >= source.length) break
        }
        return blocks
    }
}
