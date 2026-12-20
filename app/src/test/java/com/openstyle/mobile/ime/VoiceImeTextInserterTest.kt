package com.openstyle.mobile.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.openstyle.mobile.model.ModelCatalog
import com.openstyle.mobile.model.ModelInstallState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeImeTextTarget(initialText: String = "") : ImeTextTarget {
    private val buffer = StringBuilder(initialText)
    private var composingStart: Int = -1
    private var composingEnd: Int = -1
    var lastEditorAction: Int? = null
    var enterKeyCount: Int = 0
    var editorActionHandled: Boolean = true

    val text: String
        get() = buffer.toString()

    val composingText: String
        get() = if (composingStart in 0..composingEnd && composingEnd <= buffer.length) {
            buffer.substring(composingStart, composingEnd)
        } else {
            ""
        }

    override fun getTextBeforeCursor(length: Int): CharSequence {
        val start = (buffer.length - length).coerceAtLeast(0)
        return buffer.substring(start, buffer.length)
    }

    override fun setComposingText(text: CharSequence, newCursorPosition: Int) {
        if (composingStart >= 0 && composingEnd >= composingStart) {
            buffer.replace(composingStart, composingEnd, text.toString())
            composingEnd = composingStart + text.length
        } else {
            composingStart = buffer.length
            buffer.append(text)
            composingEnd = buffer.length
        }
    }

    override fun commitText(text: CharSequence, newCursorPosition: Int) {
        if (composingStart >= 0 && composingEnd >= composingStart) {
            buffer.replace(composingStart, composingEnd, text.toString())
        } else {
            buffer.append(text)
        }
        composingStart = -1
        composingEnd = -1
    }

    override fun finishComposingText() {
        composingStart = -1
        composingEnd = -1
    }

    override fun deleteSurroundingText(beforeLength: Int, afterLength: Int) {
        val toDelete = beforeLength.coerceAtMost(buffer.length)
        if (toDelete > 0) {
            buffer.delete(buffer.length - toDelete, buffer.length)
        }
    }

    override fun performEditorAction(actionCode: Int): Boolean {
        lastEditorAction = actionCode
        return editorActionHandled
    }

    override fun sendEnterKey() {
        enterKeyCount++
        buffer.append('\n')
    }
}

class VoiceImeTextInserterTest {

    @Test
    fun `composing updates are atomically replaced by finalized punctuated commit with smart spacing`() {
        val target = FakeImeTextTarget("Olá")
        val inserter = VoiceImeTextInserter(target)

        inserter.updateComposing("tudo bem")
        assertEquals("Olá tudo bem", target.text)
        assertEquals(" tudo bem", target.composingText)
        assertTrue(inserter.hasActiveComposing)

        inserter.updateComposing("tudo bem por aí")
        assertEquals("Olá tudo bem por aí", target.text)
        assertEquals(" tudo bem por aí", target.composingText)

        assertTrue(inserter.commitUtterance("tudo bem por aí?"))
        assertEquals("Olá tudo bem por aí?", target.text)
        assertEquals("", target.composingText)
        assertFalse(inserter.hasActiveComposing)
        assertTrue(inserter.canUndo)
    }

    @Test
    fun `smart spacing avoids double spaces after whitespace or opening delimiters`() {
        assertFalse(VoiceImeTextInserter.shouldPrependSpace("", "Oi"))
        assertFalse(VoiceImeTextInserter.shouldPrependSpace("Oi ", "mundo"))
        assertFalse(VoiceImeTextInserter.shouldPrependSpace("Linha 1\n", "Linha 2"))
        assertFalse(VoiceImeTextInserter.shouldPrependSpace("(", "teste"))
        assertFalse(VoiceImeTextInserter.shouldPrependSpace("Oi", "."))
        assertTrue(VoiceImeTextInserter.shouldPrependSpace("Oi", "mundo"))
        assertTrue(VoiceImeTextInserter.shouldPrependSpace("Frase.", "Próxima"))
    }

    @Test
    fun `undo clears active composing first then removes committed utterances LIFO`() {
        val target = FakeImeTextTarget("Início.")
        val inserter = VoiceImeTextInserter(target)

        inserter.commitUtterance("Primeira frase.")
        inserter.commitUtterance("Segunda frase.")
        inserter.updateComposing("rascunho")
        assertEquals("Início. Primeira frase. Segunda frase. rascunho", target.text)

        assertTrue(inserter.undoLastCommit())
        assertEquals("Início. Primeira frase. Segunda frase.", target.text)

        assertTrue(inserter.undoLastCommit())
        assertEquals("Início. Primeira frase.", target.text)

        assertTrue(inserter.undoLastCommit())
        assertEquals("Início.", target.text)

        assertFalse(inserter.canUndo)
        assertFalse(inserter.undoLastCommit())
    }

    @Test
    fun `deleteLastWord removes trailing spaces and last whole word cleanly`() {
        val target = FakeImeTextTarget("Teste de ditado offline   ")
        val inserter = VoiceImeTextInserter(target)

        inserter.deleteLastWord()
        assertEquals("Teste de ditado ", target.text)

        inserter.deleteLastWord()
        assertEquals("Teste de ", target.text)

        inserter.deleteOneChar()
        assertEquals("Teste de", target.text)
    }

    @Test
    fun `insertQuickToken strips stray trailing space before punctuation`() {
        val target = FakeImeTextTarget("Tudo certo ")
        val inserter = VoiceImeTextInserter(target)

        inserter.insertQuickToken("?")
        assertEquals("Tudo certo? ", target.text)

        inserter.insertQuickToken(" ")
        assertEquals("Tudo certo?  ", target.text)
    }

    @Test
    fun `resolveImeAction adapts to Send Search Done and Multiline fields`() {
        val send = VoiceImeTextInserter.resolveImeAction(
            imeOptions = EditorInfo.IME_ACTION_SEND,
            inputType = InputType.TYPE_CLASS_TEXT,
        )
        assertEquals(VoiceImeActionType.SEND, send.type)

        val search = VoiceImeTextInserter.resolveImeAction(
            imeOptions = EditorInfo.IME_ACTION_SEARCH,
            inputType = InputType.TYPE_CLASS_TEXT,
        )
        assertEquals(VoiceImeActionType.SEARCH, search.type)

        val multilineDone = VoiceImeTextInserter.resolveImeAction(
            imeOptions = EditorInfo.IME_ACTION_DONE,
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE,
        )
        assertEquals(VoiceImeActionType.NEWLINE, multilineDone.type)

        val noEnterFlag = VoiceImeTextInserter.resolveImeAction(
            imeOptions = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_ENTER_ACTION,
            inputType = InputType.TYPE_CLASS_TEXT,
        )
        assertEquals(VoiceImeActionType.NEWLINE, noEnterFlag.type)
    }

    @Test
    fun `resolveVoiceImeModel respects explicit keyboard model choice and app active model`() {
        val bothInstalled = mapOf(
            ModelCatalog.ID_COHERE_Q8_0 to ModelInstallState.Installed(2_352_361_856L),
            ModelCatalog.ID_COHERE_NANO_Q8_0 to ModelInstallState.Installed(527_797_280L),
        )
        // Default ("Mesmo do app"): follows the app's activeModelId (Cohere 2.0 Full) even when Nano is installed
        assertEquals(
            ModelCatalog.ID_COHERE_Q8_0,
            VoiceImeController.resolveVoiceImeModel(
                states = bothInstalled,
                voiceImeModelId = "",
                preferredAppModelId = ModelCatalog.ID_COHERE_Q8_0,
            )?.id,
        )

        // Explicit keyboard override to Nano
        assertEquals(
            ModelCatalog.ID_COHERE_NANO_Q8_0,
            VoiceImeController.resolveVoiceImeModel(
                states = bothInstalled,
                voiceImeModelId = ModelCatalog.ID_COHERE_NANO_Q8_0,
                preferredAppModelId = ModelCatalog.ID_COHERE_Q8_0,
            )?.id,
        )

        // Explicit keyboard override to Full even if app uses Nano
        assertEquals(
            ModelCatalog.ID_COHERE_Q8_0,
            VoiceImeController.resolveVoiceImeModel(
                states = bothInstalled,
                voiceImeModelId = ModelCatalog.ID_COHERE_Q8_0,
                preferredAppModelId = ModelCatalog.ID_COHERE_NANO_Q8_0,
            )?.id,
        )

        // Falls back cleanly if explicit keyboard model isn't installed
        val onlyFullInstalled = mapOf(
            ModelCatalog.ID_COHERE_Q8_0 to ModelInstallState.Installed(2_352_361_856L),
        )
        assertEquals(
            ModelCatalog.ID_COHERE_Q8_0,
            VoiceImeController.resolveVoiceImeModel(
                states = onlyFullInstalled,
                voiceImeModelId = ModelCatalog.ID_COHERE_NANO_Q8_0,
                preferredAppModelId = ModelCatalog.ID_COHERE_Q8_0,
            )?.id,
        )

        assertNull(
            VoiceImeController.resolveVoiceImeModel(
                states = emptyMap(),
                voiceImeModelId = "",
                preferredAppModelId = ModelCatalog.ID_COHERE_Q8_0,
            ),
        )
    }

    @Test
    fun `nextQuickLanguage cycles PT to EN to AUTO to PT`() {
        assertEquals("en", VoiceImeController.nextQuickLanguage("pt"))
        assertEquals("auto", VoiceImeController.nextQuickLanguage("en"))
        assertEquals("pt", VoiceImeController.nextQuickLanguage("auto"))
        assertEquals("pt", VoiceImeController.nextQuickLanguage(""))
    }
}
