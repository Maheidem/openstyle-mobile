package com.openstyle.mobile.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class PcmResamplerTest {
    @Test
    fun downsamples48kHzStereoTo16kHzMonoExact3To1() {
        val resampler = PcmResampler(srcSampleRate = 48_000, srcChannels = 2, dstSampleRate = 16_000)
        val totalFrames = 48_000 // 1.0 second
        val chunkFrames = 960 // 20 ms chunks
        val out = ArrayList<Short>(16_000)

        var frameOffset = 0
        while (frameOffset < totalFrames) {
            val n = minOf(chunkFrames, totalFrames - frameOffset)
            val interleaved = ShortArray(n * 2)
            for (i in 0 until n) {
                val t = (frameOffset + i).toDouble() / 48_000.0
                val sample = (sin(2.0 * PI * 440.0 * t) * 16_000.0).toInt().toShort()
                interleaved[i * 2] = sample
                interleaved[i * 2 + 1] = sample
            }
            val chunkOut = resampler.pushInterleavedPcm16(interleaved, n)
            for (s in chunkOut) out.add(s)
            frameOffset += n
        }
        for (s in resampler.flush()) out.add(s)

        assertEquals(16_000, out.size)
        val peak = out.maxOf { abs(it.toInt()) }
        assertTrue("Expected 440 Hz sine amplitude preserved (~16000), got $peak", peak in 15_000..16_500)
    }

    @Test
    fun downsamples44100HzTo16kHzWithAccurateDuration() {
        val resampler = PcmResampler(srcSampleRate = 44_100, srcChannels = 1, dstSampleRate = 16_000)
        val totalFrames = 44_100 // 1.0 second
        val input = ShortArray(totalFrames) { i ->
            val t = i.toDouble() / 44_100.0
            (sin(2.0 * PI * 300.0 * t) * 12_000.0).toInt().toShort()
        }
        val out = ArrayList<Short>()
        var offset = 0
        while (offset < totalFrames) {
            val n = minOf(1024, totalFrames - offset)
            val slice = input.copyOfRange(offset, offset + n)
            for (s in resampler.pushInterleavedPcm16(slice, n)) out.add(s)
            offset += n
        }
        for (s in resampler.flush()) out.add(s)

        assertTrue("Expected ~16000 output samples for 1s @ 44.1kHz, got ${out.size}", out.size in 15_998..16_002)
    }

    @Test
    fun upsamples8kHzTo16kHzCleanly() {
        val resampler = PcmResampler(srcSampleRate = 8_000, srcChannels = 1, dstSampleRate = 16_000)
        val input = ShortArray(8_000) { i ->
            (sin(2.0 * PI * 250.0 * (i / 8_000.0)) * 10_000.0).toInt().toShort()
        }
        val out = resampler.pushInterleavedPcm16(input, input.size)
        assertTrue("Expected ~16000 output samples for 1s @ 8kHz, got ${out.size}", out.size in 15_990..16_010)
    }
}
