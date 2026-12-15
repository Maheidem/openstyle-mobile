package com.openstyle.mobile.audio

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

class WaveformPeakExtractorTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Before
    fun setUp() {
        WaveformPeakExtractor.clearCache()
    }

    @Test
    fun extractsNormalizedBucketsForAlternatingBurstsAndSilence() {
        val file = File(tempFolder.root, "alternating.wav")
        // 4 seconds at 16 kHz:
        // [0..1s] loud 440 Hz tone, [1..2s] silence, [2..3s] medium 440 Hz tone, [3..4s] silence
        writeSyntheticWav(
            file = file,
            durationSec = 4,
            amplitudeForSecond = { sec ->
                when (sec) {
                    0 -> 20_000
                    2 -> 10_000
                    else -> 0
                }
            },
        )

        val env = WaveformPeakExtractor.extractFromFile(file, bucketMs = 250)

        assertFalse(env.isEmpty)
        assertEquals(250, env.bucketMs)
        assertEquals(4_000L, env.durationMs)
        assertEquals(16, env.peaks.size)

        // All peaks must lie strictly in [0f, 1f]
        env.peaks.forEach { p ->
            assertFalse("Peak must not be NaN", p.isNaN())
            assertTrue("Peak $p out of [0, 1]", p in 0f..1f)
        }

        // Buckets 0..3 (loud burst) should be near 1.0
        for (i in 0..3) {
            assertTrue("Expected loud burst at bucket $i, got ${env.peaks[i]}", env.peaks[i] > 0.85f)
        }
        // Buckets 4..7 and 12..15 (silence) should be near 0.0
        for (i in listOf(4, 5, 6, 7, 12, 13, 14, 15)) {
            assertTrue("Expected silence at bucket $i, got ${env.peaks[i]}", env.peaks[i] < 0.05f)
        }
        // Buckets 8..11 (half-amplitude burst) should be clearly above silence and below loud burst
        for (i in 8..11) {
            assertTrue("Expected medium burst at bucket $i, got ${env.peaks[i]}", env.peaks[i] in 0.4f..0.85f)
        }

        // Helper methods
        assertEquals(env.peaks[0], env.peakAtMs(100L), 1e-6f)
        assertEquals(env.peaks[4], env.peakAtMs(1_100L), 1e-6f)
        val slice = env.sliceRange(1_000L, 2_000L)
        assertEquals(4, slice.size)
        slice.forEach { assertTrue(it < 0.05f) }
    }

    @Test
    fun parsesWavWithExtraChunksBeforeData() {
        val file = File(tempFolder.root, "with_junk_chunk.wav")
        val sampleRate = 16_000
        val totalSamples = sampleRate // 1 second
        val pcmBytes = ByteArray(totalSamples * 2)
        val bb = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until totalSamples) {
            val s = (sin(2.0 * PI * 440.0 * i / sampleRate) * 16_000).roundToInt().toShort()
            bb.putShort(s)
        }

        // Odd-sized JUNK chunk (13 bytes + 1 pad byte) between fmt and data
        val junkPayload = ByteArray(13) { 0x42 }
        val dataSize = pcmBytes.size
        val riffPayloadSize = 4 + (8 + 16) + (8 + 13 + 1) + (8 + dataSize)

        FileOutputStream(file).use { fos ->
            val hdr = ByteBuffer.allocate(4 + 4 + 4 + 24 + 8 + 14 + 8).order(ByteOrder.LITTLE_ENDIAN)
            hdr.put("RIFF".toByteArray(Charsets.US_ASCII))
            hdr.putInt(riffPayloadSize)
            hdr.put("WAVE".toByteArray(Charsets.US_ASCII))
            hdr.put("fmt ".toByteArray(Charsets.US_ASCII))
            hdr.putInt(16)
            hdr.putShort(1) // PCM
            hdr.putShort(1) // mono
            hdr.putInt(sampleRate)
            hdr.putInt(sampleRate * 2)
            hdr.putShort(2)
            hdr.putShort(16)
            hdr.put("JUNK".toByteArray(Charsets.US_ASCII))
            hdr.putInt(junkPayload.size)
            hdr.put(junkPayload)
            hdr.put(0) // word-alignment pad byte
            hdr.put("data".toByteArray(Charsets.US_ASCII))
            hdr.putInt(dataSize)
            fos.write(hdr.array())
            fos.write(pcmBytes)
        }

        val env = WaveformPeakExtractor.extractFromFile(file, bucketMs = 250)
        assertFalse(env.isEmpty)
        assertEquals(1_000L, env.durationMs)
        assertEquals(4, env.peaks.size)
        env.peaks.forEach { assertTrue("Expected tone peak > 0.8, got $it", it > 0.8f) }
    }

    @Test
    fun cachesByPathMtimeAndLengthAndInvalidatesOnChange() {
        val file = File(tempFolder.root, "cached.wav")
        writeSyntheticWav(file, durationSec = 2, amplitudeForSecond = { 16_000 })

        val first = WaveformPeakExtractor.extractFromFile(file, bucketMs = 250)
        val second = WaveformPeakExtractor.extractFromFile(file, bucketMs = 250)

        assertSame("Expected cached WaveformEnvelope instance", first, second)
        assertSame("Expected identical cached peaks array", first.peaks, second.peaks)

        // Different bucketMs should produce a separate entry
        val otherBucket = WaveformPeakExtractor.extractFromFile(file, bucketMs = 500)
        assertEquals(4, otherBucket.peaks.size)
        assertNotSame(first, otherBucket)

        // Modifying mtime invalidates cache
        val newMtime = file.lastModified() + 5_000L
        assertTrue(file.setLastModified(newMtime))
        val afterMtimeChange = WaveformPeakExtractor.extractFromFile(file, bucketMs = 250)
        assertNotSame("Expected re-extraction after mtime change", first, afterMtimeChange)
        assertEquals(first, afterMtimeChange)

        // Modifying size/content invalidates cache
        writeSyntheticWav(file, durationSec = 3, amplitudeForSecond = { 16_000 })
        val afterSizeChange = WaveformPeakExtractor.extractFromFile(file, bucketMs = 250)
        assertNotSame("Expected re-extraction after file resize", afterMtimeChange, afterSizeChange)
        assertEquals(12, afterSizeChange.peaks.size)
    }

    @Test
    fun returnsEmptySafelyForMissingNullOrCorruptFiles() = runTest {
        assertEquals(WaveformEnvelope.EMPTY, WaveformPeakExtractor.extract(null))
        assertEquals(WaveformEnvelope.EMPTY, WaveformPeakExtractor.extract(""))
        assertEquals(WaveformEnvelope.EMPTY, WaveformPeakExtractor.extract("   "))

        val missing = File(tempFolder.root, "does_not_exist.wav")
        assertEquals(WaveformEnvelope.EMPTY, WaveformPeakExtractor.extract(missing.absolutePath))
        assertEquals(WaveformEnvelope.EMPTY, WaveformPeakExtractor.extractFromFile(missing))

        // Directory instead of file
        assertEquals(WaveformEnvelope.EMPTY, WaveformPeakExtractor.extractFromFile(tempFolder.root))

        // Too small / truncated file
        val tiny = File(tempFolder.root, "tiny.wav").apply { writeBytes(ByteArray(12)) }
        assertEquals(WaveformEnvelope.EMPTY, WaveformPeakExtractor.extractFromFile(tiny))

        // Corrupt non-RIFF file
        val corrupt = File(tempFolder.root, "corrupt.wav").apply {
            writeBytes("NOT_A_WAV_FILE_AT_ALL_012345678901234567890123456789".toByteArray())
        }
        assertEquals(WaveformEnvelope.EMPTY, WaveformPeakExtractor.extractFromFile(corrupt))
        assertEquals(WaveformEnvelope.EMPTY, WaveformPeakExtractor.extract(corrupt.absolutePath))
    }

    @Test
    fun streamsLargeSyntheticWavWithBoundedBuffer() = runTest {
        assertTrue(
            "Streaming read buffer must stay bounded (<= 32 KiB)",
            WaveformPeakExtractor.BUFFER_BYTES <= 32_768,
        )

        // 60-second 16 kHz mono WAV (~1.92 MB, >115x BUFFER_BYTES)
        val file = File(tempFolder.root, "long_60s.wav")
        writeSyntheticWav(
            file = file,
            durationSec = 60,
            amplitudeForSecond = { sec -> if (sec % 2 == 0) 18_000 else 0 },
        )
        assertTrue(file.length() > WaveformPeakExtractor.BUFFER_BYTES * 100L)

        val env = WaveformPeakExtractor.extract(file.absolutePath, bucketMs = 250)

        assertFalse(env.isEmpty)
        assertEquals(60_000L, env.durationMs)
        assertEquals(240, env.peaks.size)

        env.peaks.forEach { p ->
            assertTrue("Peak $p out of [0, 1]", p in 0f..1f)
        }
        // Even seconds (buckets 0..3, 8..11, ...) are loud; odd seconds (4..7, 12..15, ...) are silent
        assertTrue(env.peaks[0] > 0.85f)
        assertTrue(env.peaks[4] < 0.05f)
        assertTrue(env.peaks[232] > 0.85f)
        assertTrue(env.peaks[239] < 0.05f)
    }

    @Test
    fun handlesAllSilenceWavWithoutNaN() {
        val file = File(tempFolder.root, "silence.wav")
        writeSyntheticWav(file, durationSec = 2, amplitudeForSecond = { 0 })

        val env = WaveformPeakExtractor.extractFromFile(file, bucketMs = 250)
        assertFalse(env.isEmpty)
        assertEquals(8, env.peaks.size)
        env.peaks.forEach { p ->
            assertEquals(0f, p, 0f)
        }
    }

    @Test
    fun evictsLeastRecentlyUsedEntriesBeyondCacheLimit() {
        for (i in 0 until 20) {
            val file = File(tempFolder.root, "lru_$i.wav")
            writeSyntheticWav(file, durationSec = 1, amplitudeForSecond = { 12_000 })
            WaveformPeakExtractor.extractFromFile(file, bucketMs = 250)
        }
        assertTrue("Cache size should be bounded to <= 16", WaveformPeakExtractor.cacheSize() <= 16)
    }

    private fun writeSyntheticWav(
        file: File,
        durationSec: Int,
        sampleRate: Int = 16_000,
        amplitudeForSecond: (Int) -> Int,
    ) {
        val oneSec = ShortArray(sampleRate)
        WavWriter(file, sampleRate = sampleRate, channels = 1, bitsPerSample = 16).use { writer ->
            for (sec in 0 until durationSec) {
                val amp = amplitudeForSecond(sec)
                if (amp == 0) {
                    oneSec.fill(0)
                } else {
                    for (i in 0 until sampleRate) {
                        oneSec[i] = (sin(2.0 * PI * 440.0 * i / sampleRate) * amp).roundToInt().toShort()
                    }
                }
                writer.writeSamples(oneSec)
            }
        }
    }
}
