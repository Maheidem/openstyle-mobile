package com.openstyle.mobile.data.db

import com.openstyle.mobile.asr.WordTimestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WordTimestampCodecTest {
    @Test
    fun roundTripPreservesPtBrAccentsAndEscapes() {
        val original = listOf(
            WordTimestamp(1480L, 2010L, "Viajantes"),
            WordTimestamp(2010L, 2150L, "que"),
            WordTimestamp(2150L, 2540L, "\"países\""),
            WordTimestamp(2540L, 2970L, "álcool\\tabaco"),
            WordTimestamp(3000L, 3420L, "coração!"),
        )
        val json = WordTimestampCodec.encode(original)
        val decoded = WordTimestampCodec.decode(json)
        assertEquals(original, decoded)
    }

    @Test
    fun emptyAndBlankJsonDecodeCleanly() {
        assertTrue(WordTimestampCodec.decode("").isEmpty())
        assertTrue(WordTimestampCodec.decode("[]").isEmpty())
        assertTrue(WordTimestampCodec.decode(null).isEmpty())
        assertEquals("[]", WordTimestampCodec.encode(emptyList()))
    }

    @Test
    fun findActiveWordIndexMatchesExact10msIntervalsAndGraceTail() {
        val words = listOf(
            WordTimestamp(1000L, 1400L, "Bom"),
            WordTimestamp(1500L, 1900L, "dia"),
            WordTimestamp(2400L, 2800L, "pessoal"),
        )
        assertEquals(-1, WordTimestampCodec.findActiveWordIndex(words, 500L))
        assertEquals(0, WordTimestampCodec.findActiveWordIndex(words, 1000L))
        assertEquals(0, WordTimestampCodec.findActiveWordIndex(words, 1390L))
        // Inside 120 ms tail grace before next word
        assertEquals(0, WordTimestampCodec.findActiveWordIndex(words, 1480L))
        // At exact start of word 1
        assertEquals(1, WordTimestampCodec.findActiveWordIndex(words, 1500L))
        // Long silence gap after word 1 (> 120 ms)
        assertEquals(-1, WordTimestampCodec.findActiveWordIndex(words, 2200L))
        // Inside word 2
        assertEquals(2, WordTimestampCodec.findActiveWordIndex(words, 2600L))
    }
}
