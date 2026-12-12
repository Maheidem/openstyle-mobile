package com.openstyle.mobile.audio

import com.openstyle.mobile.asr.WavReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream

class WavWriterTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun writesValid16kMonoWavReadableByWavReader() {
        val file = File(tempFolder.root, "sample.wav")
        val oneSec = ShortArray(16_000) { i -> if (i % 2 == 0) 16384 else -16384 }

        WavWriter(file).use { writer ->
            writer.writeSamples(oneSec)
            writer.patchHeaderSizes()
            assertEquals(1000L, writer.durationMs)
        }

        val info = WavReader.parseHeader(file)
        assertEquals(16_000, info.sampleRate)
        assertEquals(1, info.channels)
        assertEquals(16, info.bitsPerSample)
        assertEquals(1000L, info.durationMs)

        val slice = WavReader.readSliceAsFloat(file, info, 0L, 500L)
        assertEquals(8_000, slice.size)
        assertTrue(slice[0] > 0.45f)
    }

    @Test
    fun repairsTruncatedWavHeaderAfterSimulatedCrash() {
        val file = File(tempFolder.root, "crashed.wav")
        // Write 44-byte zero-size header + 0.5 seconds of PCM16 without closing/patching
        FileOutputStream(file).use { fos ->
            fos.write(WavWriter.buildHeader(0L))
            fos.write(ByteArray(16_000)) // 8000 samples = 500 ms
        }

        val recoveredMs = WavWriter.repairHeaderIfTruncated(file)
        assertEquals(500L, recoveredMs)

        val info = WavReader.parseHeader(file)
        assertEquals(500L, info.durationMs)
        assertEquals(16_000L, info.dataSizeBytes)
    }
}
