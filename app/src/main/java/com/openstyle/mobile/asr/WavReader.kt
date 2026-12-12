package com.openstyle.mobile.asr

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class WavInfo(
    val sampleRate: Int,
    val channels: Int,
    val bitsPerSample: Int,
    val dataOffsetBytes: Long,
    val dataSizeBytes: Long,
) {
    val bytesPerFrame: Int get() = channels * (bitsPerSample / 8)
    val totalSamples: Long get() = if (bytesPerFrame > 0) dataSizeBytes / bytesPerFrame else 0L
    val durationMs: Long get() = if (sampleRate > 0) (totalSamples * 1000L) / sampleRate else 0L
}

/**
 * Streaming RIFF/WAVE reader for 16 kHz PCM16 files.
 * Never loads a whole long-form WAV into heap at once.
 */
object WavReader {
    const val EXPECTED_SAMPLE_RATE = 16_000
    private const val SILENCE_DB = -100.0

    fun parseHeader(file: File): WavInfo {
        RandomAccessFile(file, "r").use { raf ->
            val fileLen = raf.length()
            if (fileLen < 44) {
                throw IllegalArgumentException("WAV file too small (${fileLen} bytes): ${file.name}")
            }

            val riffHeader = ByteArray(12)
            raf.readFully(riffHeader)
            val riffId = String(riffHeader, 0, 4, Charsets.US_ASCII)
            val waveId = String(riffHeader, 8, 4, Charsets.US_ASCII)
            if (riffId != "RIFF" || waveId != "WAVE") {
                throw IllegalArgumentException("Not a RIFF/WAVE file: ${file.name}")
            }

            var audioFormat = -1
            var channels = -1
            var sampleRate = -1
            var bitsPerSample = -1
            var dataOffset = -1L
            var dataSize = -1L

            val chunkHdr = ByteArray(8)
            while (raf.filePointer + 8 <= fileLen) {
                raf.readFully(chunkHdr)
                val chunkId = String(chunkHdr, 0, 4, Charsets.US_ASCII)
                val chunkSize = ByteBuffer.wrap(chunkHdr, 4, 4)
                    .order(ByteOrder.LITTLE_ENDIAN)
                    .int
                    .toLong() and 0xFFFFFFFFL

                val chunkPayloadPos = raf.filePointer
                when (chunkId) {
                    "fmt " -> {
                        if (chunkSize < 16 || chunkPayloadPos + 16 > fileLen) {
                            throw IllegalArgumentException("Truncated fmt chunk in ${file.name}")
                        }
                        val fmt = ByteArray(16)
                        raf.readFully(fmt)
                        val bb = ByteBuffer.wrap(fmt).order(ByteOrder.LITTLE_ENDIAN)
                        audioFormat = bb.short.toInt() and 0xFFFF
                        channels = bb.short.toInt() and 0xFFFF
                        sampleRate = bb.int
                        bb.int // byteRate
                        bb.short // blockAlign
                        bitsPerSample = bb.short.toInt() and 0xFFFF
                    }

                    "data" -> {
                        dataOffset = chunkPayloadPos
                        val remaining = (fileLen - chunkPayloadPos).coerceAtLeast(0L)
                        dataSize = if (chunkSize == 0L || chunkSize > remaining) remaining else chunkSize
                        break
                    }
                }

                // RIFF chunks are word-aligned (padded by 1 byte if chunkSize is odd).
                val paddedSize = chunkSize + (chunkSize and 1L)
                val nextPos = chunkPayloadPos + paddedSize
                if (nextPos <= chunkPayloadPos || nextPos > fileLen) break
                raf.seek(nextPos)
            }

            if (audioFormat != 1 || bitsPerSample != 16) {
                throw IllegalArgumentException(
                    "Only uncompressed PCM16 WAV is supported in Phase 0 (format=$audioFormat, bits=$bitsPerSample): ${file.name}",
                )
            }
            if (sampleRate != EXPECTED_SAMPLE_RATE) {
                throw IllegalArgumentException(
                    "Expected ${EXPECTED_SAMPLE_RATE} Hz WAV, got ${sampleRate} Hz: ${file.name}",
                )
            }
            if (channels !in 1..2) {
                throw IllegalArgumentException("Unsupported channel count ($channels): ${file.name}")
            }
            if (dataOffset < 0 || dataSize <= 0) {
                throw IllegalArgumentException("Missing data chunk in ${file.name}")
            }

            return WavInfo(
                sampleRate = sampleRate,
                channels = channels,
                bitsPerSample = bitsPerSample,
                dataOffsetBytes = dataOffset,
                dataSizeBytes = dataSize,
            )
        }
    }

    /**
     * Reads [startMs, endMs) from [file] as mono float32 samples in [-1.0, 1.0].
     */
    fun readSliceAsFloat(file: File, info: WavInfo, startMs: Long, endMs: Long): FloatArray {
        val startSample = ((startMs.coerceAtLeast(0L) * info.sampleRate) / 1000L)
            .coerceAtMost(info.totalSamples)
        val endSample = ((endMs.coerceAtLeast(startMs) * info.sampleRate) / 1000L)
            .coerceAtMost(info.totalSamples)
        val countSamples = (endSample - startSample).toInt()
        if (countSamples <= 0) return FloatArray(0)

        val byteCount = countSamples * info.bytesPerFrame
        val buf = ByteArray(byteCount)
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(info.dataOffsetBytes + startSample * info.bytesPerFrame)
            raf.readFully(buf)
        }

        val out = FloatArray(countSamples)
        val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)
        if (info.channels == 1) {
            for (i in 0 until countSamples) {
                out[i] = bb.short / 32768f
            }
        } else {
            for (i in 0 until countSamples) {
                val left = bb.short / 32768f
                val right = bb.short / 32768f
                out[i] = (left + right) * 0.5f
            }
        }
        return out
    }

    /**
     * Computes per-frame RMS in dBFS by streaming 1-second windows (constant small buffer).
     */
    fun computeFrameRmsDb(file: File, info: WavInfo, frameMs: Int = 20): DoubleArray {
        val frameSamples = max(1, (frameMs * info.sampleRate) / 1000)
        val totalSamples = info.totalSamples
        if (totalSamples <= 0L) return DoubleArray(0)

        val frameCount = ((totalSamples + frameSamples - 1L) / frameSamples).toInt()
        val rmsOut = DoubleArray(frameCount)

        // Read whole-frame batches (~1 second = 50 frames of 20 ms).
        val framesPerChunk = max(1, 1000 / frameMs)
        val samplesPerChunk = framesPerChunk * frameSamples
        val byteBuf = ByteArray(samplesPerChunk * info.bytesPerFrame)

        RandomAccessFile(file, "r").use { raf ->
            raf.seek(info.dataOffsetBytes)
            var frameIdx = 0
            var samplesRemaining = totalSamples
            while (samplesRemaining > 0L && frameIdx < frameCount) {
                val samplesToRead = min(samplesPerChunk.toLong(), samplesRemaining).toInt()
                val bytesToRead = samplesToRead * info.bytesPerFrame
                raf.readFully(byteBuf, 0, bytesToRead)
                val bb = ByteBuffer.wrap(byteBuf, 0, bytesToRead).order(ByteOrder.LITTLE_ENDIAN)

                var sampleOffset = 0
                while (sampleOffset < samplesToRead && frameIdx < frameCount) {
                    val thisFrameSamples = min(frameSamples, samplesToRead - sampleOffset)
                    var sumSq = 0.0
                    if (info.channels == 1) {
                        for (s in 0 until thisFrameSamples) {
                            val v = bb.short / 32768.0
                            sumSq += v * v
                        }
                    } else {
                        for (s in 0 until thisFrameSamples) {
                            val v = ((bb.short + bb.short) * 0.5) / 32768.0
                            sumSq += v * v
                        }
                    }
                    val rms = sqrt(sumSq / max(1, thisFrameSamples))
                    rmsOut[frameIdx++] = if (rms > 0.0) {
                        max(SILENCE_DB, 20.0 * log10(rms))
                    } else {
                        SILENCE_DB
                    }
                    sampleOffset += thisFrameSamples
                }
                samplesRemaining -= samplesToRead
            }
        }
        return rmsOut
    }
}
