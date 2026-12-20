package com.openstyle.mobile.ime

import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection

/**
 * Minimal abstraction over Android's [InputConnection] so text insertion, composing,
 * smart spacing, undo, and word deletion are 100% JVM unit-testable.
 */
interface ImeTextTarget {
    fun getTextBeforeCursor(length: Int): CharSequence?
    fun setComposingText(text: CharSequence, newCursorPosition: Int)
    fun commitText(text: CharSequence, newCursorPosition: Int)
    fun finishComposingText()
    fun deleteSurroundingText(beforeLength: Int, afterLength: Int)
    fun performEditorAction(actionCode: Int): Boolean
    fun sendEnterKey()
}

class AndroidInputConnectionTarget(
    private val connectionProvider: () -> InputConnection?,
) : ImeTextTarget {
    override fun getTextBeforeCursor(length: Int): CharSequence? =
        connectionProvider()?.getTextBeforeCursor(length, 0)

    override fun setComposingText(text: CharSequence, newCursorPosition: Int) {
        connectionProvider()?.setComposingText(text, newCursorPosition)
    }

    override fun commitText(text: CharSequence, newCursorPosition: Int) {
        connectionProvider()?.commitText(text, newCursorPosition)
    }

    override fun finishComposingText() {
        connectionProvider()?.finishComposingText()
    }

    override fun deleteSurroundingText(beforeLength: Int, afterLength: Int) {
        connectionProvider()?.deleteSurroundingText(beforeLength, afterLength)
    }

    override fun performEditorAction(actionCode: Int): Boolean =
        connectionProvider()?.performEditorAction(actionCode) ?: false

    override fun sendEnterKey() {
        val ic = connectionProvider() ?: return
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
    }
}

enum class VoiceImeActionType(val contentDescription: String) {
    SEND("Enviar"),
    SEARCH("Buscar"),
    DONE("Concluir"),
    GO("Ir"),
    NEXT("Próximo campo"),
    NEWLINE("Nova linha"),
}

data class ResolvedImeAction(
    val type: VoiceImeActionType,
    val editorActionId: Int,
)

/**
 * Stateful, pure-Kotlin text insertion coordinator for the Openstyle Voice IME.
 * Handles:
 * - Smart leading spaces before composing & committed utterances
 * - Live speculative composing spans (`setComposingText`) replaced cleanly by final `commitText`
 * - Multi-step undo stack for dictated utterances
 * - Character & word-level deletion (tap vs long-press backspace)
 * - Quick punctuation & space chips without ugly double spaces
 */
class VoiceImeTextInserter(
    private val target: ImeTextTarget,
    private val maxUndoEntries: Int = 16,
) {
    private var activeComposingLength: Int = 0
    private var composingNeedsLeadingSpace: Boolean? = null
    private val undoLengths = ArrayDeque<Int>(maxUndoEntries + 1)

    val canUndo: Boolean
        get() = undoLengths.isNotEmpty()

    val hasActiveComposing: Boolean
        get() = activeComposingLength > 0

    fun resetSession() {
        activeComposingLength = 0
        composingNeedsLeadingSpace = null
        undoLengths.clear()
    }

    /**
     * Updates the live speculative composing span in the target field.
     */
    fun updateComposing(rawText: String) {
        val cleaned = rawText.trim()
        if (cleaned.isEmpty()) return

        val needsSpace = composingNeedsLeadingSpace ?: computeNeedsLeadingSpace(cleaned).also {
            composingNeedsLeadingSpace = it
        }
        val formatted = if (needsSpace) " $cleaned" else cleaned
        target.setComposingText(formatted, 1)
        activeComposingLength = formatted.length
    }

    /**
     * Commits a finalized, punctuated utterance, atomically replacing any active composing span.
     */
    fun commitUtterance(rawText: String): Boolean {
        val cleaned = rawText.trim()
        if (cleaned.isEmpty()) {
            clearComposing()
            return false
        }

        val needsSpace = composingNeedsLeadingSpace ?: computeNeedsLeadingSpace(cleaned)
        val formatted = if (needsSpace) " $cleaned" else cleaned
        target.commitText(formatted, 1)
        activeComposingLength = 0
        composingNeedsLeadingSpace = null
        pushUndo(formatted.length)
        return true
    }

    /**
     * Clears any uncommitted speculative composing span without modifying committed text.
     */
    fun clearComposing() {
        if (activeComposingLength > 0) {
            target.setComposingText("", 1)
            target.finishComposingText()
        }
        activeComposingLength = 0
        composingNeedsLeadingSpace = null
    }

    /**
     * Undoes the most recently committed utterance (or clears active composing first).
     */
    fun undoLastCommit(): Boolean {
        if (activeComposingLength > 0) {
            clearComposing()
            return true
        }
        val lengthToRemove = undoLengths.removeLastOrNull() ?: return false
        if (lengthToRemove > 0) {
            target.deleteSurroundingText(lengthToRemove, 0)
        }
        return true
    }

    /**
     * Single-tap backspace: commits/clears composing or deletes 1 character before cursor.
     */
    fun deleteOneChar() {
        if (activeComposingLength > 0) {
            target.finishComposingText()
            activeComposingLength = 0
            composingNeedsLeadingSpace = null
        }
        target.deleteSurroundingText(1, 0)
        adjustUndoAfterManualDelete(1)
    }

    /**
     * Hold-backspace: deletes trailing whitespace + the last whole word before cursor.
     */
    fun deleteLastWord() {
        if (activeComposingLength > 0) {
            clearComposing()
            return
        }
        val before = target.getTextBeforeCursor(64)?.toString().orEmpty()
        if (before.isEmpty()) return

        val deleteCount = computeDeleteLastWordCount(before)
        if (deleteCount > 0) {
            target.deleteSurroundingText(deleteCount, 0)
            adjustUndoAfterManualDelete(deleteCount)
        }
    }

    /**
     * Inserts a quick space or punctuation token (`,`, `.`, `?`, `!`).
     * Strips a stray trailing space before punctuation and appends a trailing space after punctuation.
     */
    fun insertQuickToken(token: String) {
        if (activeComposingLength > 0) {
            target.finishComposingText()
            activeComposingLength = 0
            composingNeedsLeadingSpace = null
        }
        if (token == " ") {
            target.commitText(" ", 1)
            pushUndo(1)
            return
        }
        val trimmed = token.trim()
        if (trimmed.isEmpty()) return

        val before = target.getTextBeforeCursor(8)?.toString().orEmpty()
        if (trimmed.length == 1 && trimmed[0] in CLOSING_PUNCTUATION) {
            if (before.endsWith(" ")) {
                target.deleteSurroundingText(1, 0)
                adjustUndoAfterManualDelete(1)
            }
            val inserted = "$trimmed "
            target.commitText(inserted, 1)
            pushUndo(inserted.length)
        } else {
            val needsSpace = shouldPrependSpace(before, trimmed)
            val inserted = if (needsSpace) " $trimmed" else trimmed
            target.commitText(inserted, 1)
            pushUndo(inserted.length)
        }
    }

    /**
     * Performs the host field's primary IME action (Send / Search / Done / Go / Next / Newline).
     */
    fun performAction(action: ResolvedImeAction) {
        if (activeComposingLength > 0) {
            target.finishComposingText()
            activeComposingLength = 0
            composingNeedsLeadingSpace = null
        }
        if (action.type == VoiceImeActionType.NEWLINE) {
            target.sendEnterKey()
            return
        }
        val handled = target.performEditorAction(action.editorActionId)
        if (!handled) {
            target.sendEnterKey()
        }
    }

    private fun computeNeedsLeadingSpace(nextText: String): Boolean {
        val before = target.getTextBeforeCursor(16)?.toString().orEmpty()
        val committedBefore = if (activeComposingLength > 0 && before.length >= activeComposingLength) {
            before.dropLast(activeComposingLength)
        } else {
            before
        }
        return shouldPrependSpace(committedBefore, nextText)
    }

    private fun pushUndo(length: Int) {
        if (length <= 0) return
        if (undoLengths.size >= maxUndoEntries) {
            undoLengths.removeFirst()
        }
        undoLengths.addLast(length)
    }

    private fun adjustUndoAfterManualDelete(deletedChars: Int) {
        var remaining = deletedChars
        while (remaining > 0 && undoLengths.isNotEmpty()) {
            val last = undoLengths.removeLast()
            if (last > remaining) {
                undoLengths.addLast(last - remaining)
                remaining = 0
            } else {
                remaining -= last
            }
        }
    }

    companion object {
        private val OPENING_DELIMITERS = setOf('(', '[', '{', '"', '\'', '«', '“', '‘', '—', '/', '\n', '\t')
        private val CLOSING_PUNCTUATION = setOf('.', ',', '!', '?', ':', ';', ')', ']', '}', '»', '”', '’')

        fun shouldPrependSpace(beforeCursor: String, nextText: String): Boolean {
            if (beforeCursor.isEmpty() || nextText.isEmpty()) return false
            val lastChar = beforeCursor.last()
            if (lastChar.isWhitespace() || lastChar in OPENING_DELIMITERS) return false
            val firstNext = nextText.first()
            if (firstNext in CLOSING_PUNCTUATION) return false
            return true
        }

        fun computeDeleteLastWordCount(beforeCursor: String): Int {
            if (beforeCursor.isEmpty()) return 0
            var idx = beforeCursor.length - 1
            // Skip trailing spaces (but stop at newline so we delete at most one newline if that's all there is)
            if (beforeCursor[idx] == '\n') return 1
            while (idx >= 0 && beforeCursor[idx] == ' ') {
                idx--
            }
            if (idx < 0) return beforeCursor.length
            if (beforeCursor[idx] == '\n') {
                return beforeCursor.length - 1 - idx
            }
            while (idx >= 0 && !beforeCursor[idx].isWhitespace()) {
                idx--
            }
            return (beforeCursor.length - 1 - idx).coerceAtLeast(1)
        }

        fun resolveImeAction(imeOptions: Int, inputType: Int): ResolvedImeAction {
            val noEnterAction = (imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
            val isMultiLine = (inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
            val actionId = imeOptions and EditorInfo.IME_MASK_ACTION

            if (noEnterAction) {
                return ResolvedImeAction(VoiceImeActionType.NEWLINE, EditorInfo.IME_ACTION_NONE)
            }
            return when (actionId) {
                EditorInfo.IME_ACTION_SEND -> ResolvedImeAction(VoiceImeActionType.SEND, EditorInfo.IME_ACTION_SEND)
                EditorInfo.IME_ACTION_SEARCH -> ResolvedImeAction(VoiceImeActionType.SEARCH, EditorInfo.IME_ACTION_SEARCH)
                EditorInfo.IME_ACTION_GO -> ResolvedImeAction(VoiceImeActionType.GO, EditorInfo.IME_ACTION_GO)
                EditorInfo.IME_ACTION_NEXT -> ResolvedImeAction(VoiceImeActionType.NEXT, EditorInfo.IME_ACTION_NEXT)
                EditorInfo.IME_ACTION_DONE -> if (isMultiLine) {
                    ResolvedImeAction(VoiceImeActionType.NEWLINE, EditorInfo.IME_ACTION_NONE)
                } else {
                    ResolvedImeAction(VoiceImeActionType.DONE, EditorInfo.IME_ACTION_DONE)
                }
                else -> ResolvedImeAction(VoiceImeActionType.NEWLINE, EditorInfo.IME_ACTION_NONE)
            }
        }
    }
}
