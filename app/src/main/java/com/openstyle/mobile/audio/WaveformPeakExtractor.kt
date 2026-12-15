package com.openstyle.mobile.audio

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Normalized fixed-bucket peak envelope extracted from a local PCM16 WAV file.
 * Every value in [peaks] is guaranteed to lie in [0f, 1f].
 */
data class WaveformEnvelope(
    val bucketMs: Int,
    val durationMs: Long,
    val peaks: FloatArray,
) {
    val isEmpty: Boolean
        get() = peaks.isEmpty()

    /**
     * Returns the normalized peak amplitude at [ms], or 0f if the envelope is empty.
     */
    fun peakAtMs(ms: Long): Float {
        if (peaks.isEmpty() || bucketMs <= 0) return 0f
        val idx = (ms.coerceAtLeast(0L) / bucketMs).toInt().coerceIn(0, peaks.lastIndex)
        return peaks[idx]
    }

    /**
     * Returns the slice of bucket peaks covering [startMs, endMs).
     */
    fun sliceRange(startMs: Long, endMs: Long): FloatArray {
        if (peaks.isEmpty() || bucketMs <= 0 || endMs <= startMs) return FloatArray(0)
        val rawStartIdx = (startMs.coerceAtLeast(0L) / bucketMs).toInt()
        if (rawStartIdx >= peaks.size) return FloatArray(0)
        val endIdxExclusive = ((endMs.coerceAtLeast(startMs) + bucketMs - 1L) / bucketMs)
            .toInt()
            .coerceIn(rawStartIdx + 1, peaks.size)
        return peaks.copyOfRange(rawStartIdx, endIdxExclusive)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is WaveformEnvelope) return false
        return bucketMs == other.bucketMs &&
            durationMs == other.durationMs &&
            peaks.contentEquals(other.peaks)
    }

    override fun hashCode(): Int {
        var result = bucketMs
        result = 31 * result + durationMs.hashCode()
        result = 31 * result + peaks.contentHashCode()
        return result
    }

    companion object {
        val EMPTY = WaveformEnvelope(
            bucketMs = WaveformPeakExtractor.DEFAULT_BUCKET_MS,
            durationMs = 0L,
            peaks = FloatArray(0),
        )
    }
}

/**
 * Streaming WAV peak envelope extractor with O(1) read-buffer memory and an in-memory LRU cache.
 *
 * Reads PCM16 RIFF/WAVE files in fixed-size [BUFFER_BYTES] chunks so multi-hour recordings
 * never allocate the full audio buffer on the heap.
 */
object WaveformPeakExtractor {
    /** 4 bars per second — crisp speech cadence on both short clips and multi-hour recordings. */
    const val DEFAULT_BUCKET_MS = 250

    /** Fixed streaming read buffer ceiling (16 KiB, O(1) RAM regardless of file duration). */
    const val BUFFER_BYTES = 16_384

    private const val MAX_CACHE_ENTRIES = 16
    private const val SILENCE_EPSILON = 1e-6f

    private data class CacheKey(
        val absolutePath: String,
        val lastModified: Long,
        val length: Long,
        val bucketMs: Int,
    )

    private data class Pcm16Header(
        val sampleRate: Int,
        val channels: Int,
        val dataOffsetBytes: Long,
        val dataSizeBytes: Long,
    ) {
        val bytesPerFrame: Int get() = channels * 2
        val totalFrames: Long get() = if (bytesPerFrame > 0) dataSizeBytes / bytesPerFrame else 0L
        val durationMs: Long get() = if (sampleRate > 0) (totalFrames * 1000L) / sampleRate else 0L
    }

    private val cacheLock = Any()
    private val cache = object : LinkedHashMap<CacheKey, WaveformEnvelope>(
        MAX_CACHE_ENTRIES + 1,
        0.75f,
        true,
    ) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<CacheKey, WaveformEnvelope>?): Boolean {
            return size > MAX_CACHE_ENTRIES
        }
    }

    /**
     * Extracts a normalized [WaveformEnvelope] for [audioPath] on [Dispatchers.IO].
     * Returns [WaveformEnvelope.EMPTY] safely if [audioPath] is null, missing, or unreadable.
     */
    suspend fun extract(
        audioPath: String?,
        bucketMs: Int = DEFAULT_BUCKET_MS,
    ): WaveformEnvelope {
        if (audioPath.isNullOrBlank()) return WaveformEnvelope.EMPTY
        return withContext(Dispatchers.IO) {
            extractFromFile(File(audioPath), bucketMs)
        }
    }

    /**
     * Pure non-suspend streaming extraction for JVM tests and background callers.
     * Uses the in-memory LRU cache keyed by (path, mtime, length, bucketMs).
     */
    fun extractFromFile(
        file: File,
        bucketMs: Int = DEFAULT_BUCKET_MS,
    ): WaveformEnvelope {
        val safeBucketMs = bucketMs.coerceAtLeast(1)
        if (!file.exists() || !file.isFile || !file.canRead()) {
            return WaveformEnvelope.EMPTY
        }

        val key = CacheKey(
            absolutePath = file.absolutePath,
            lastModified = file.lastModified(),
            length = file.length(),
            bucketMs = safeBucketMs,
        )

        synchronized(cacheLock) {
            cache[key]?.let { return it }
        }

        val extracted = runCatching {
            streamEnvelope(file, safeBucketMs)
        }.getOrNull() ?: return WaveformEnvelope.EMPTY

        if (extracted.isEmpty) {
            return WaveformEnvelope.EMPTY
        }

        synchronized(cacheLock) {
            cache[key] = extracted
        }
        return extracted
    }

    /** Clears all cached envelopes (intended for unit tests and memory trimming). */
    fun clearCache() {
        synchronized(cacheLock) {
            cache.clear()
        }
    }

    internal fun cacheSize(): Int = synchronized(cacheLock) { cache.size }

    private fun streamEnvelope(file: File, bucketMs: Int): WaveformEnvelope {
        RandomAccessFile(file, "r").use { raf ->
            val header = parsePcm16Header(raf) ?: return WaveformEnvelope.EMPTY
            val totalFrames = header.totalFrames
            if (totalFrames <= 0L) return WaveformEnvelope.EMPTY

            val framesPerBucket = max(1L, (header.sampleRate.toLong() * bucketMs) / 1000L)
            val bucketCountLong = (totalFrames + framesPerBucket - 1L) / framesPerBucket
            if (bucketCountLong <= 0L || bucketCountLong > Int.MAX_VALUE) {
                return WaveformEnvelope.EMPTY
            }
            val bucketCount = bucketCountLong.toInt()
            val rawRms = FloatArray(bucketCount)

            val bytesPerFrame = header.bytesPerFrame
            val bufferFrames = max(1, BUFFER_BYTES / bytesPerFrame)
            val buffer = ByteArray(bufferFrames * bytesPerFrame)

            raf.seek(header.dataOffsetBytes)

            var framesRemaining = totalFrames
            var bucketIdx = 0
            var framesInBucket = 0L
            var sumSq = 0.0

            while (framesRemaining > 0L && bucketIdx < bucketCount) {
                val framesToRead = min(bufferFrames.toLong(), framesRemaining).toInt()
                val bytesToRead = framesToRead * bytesPerFrame
                val bytesRead = readUpTo(raf, buffer, bytesToRead)
                if (bytesRead < bytesPerFrame) break

                val actualFrames = bytesRead / bytesPerFrame
                var offset = 0
                if (header.channels == 1) {
                    for (i in 0 until actualFrames) {
                        val lo = buffer[offset].toInt() and 0xFF
                        val hi = buffer[offset + 1].toInt()
                        val sample = ((hi shl 8) or lo) / 32768.0
                        sumSq += sample * sample
                        offset += 2

                        framesInBucket++
                        if (framesInBucket == framesPerBucket) {
                            rawRms[bucketIdx++] = sqrt(sumSq / framesInBucket).toFloat()
                            framesInBucket = 0L
                            sumSq = 0.0
                            if (bucketIdx >= bucketCount) break
                        }
                    }
                } else {
                    for (i in 0 until actualFrames) {
                        val lLo = buffer[offset].toInt() and 0xFF
                        val lHi = buffer[offset + 1].toInt()
                        val rLo = buffer[offset + 2].toInt() and 0xFF
                        val rHi = buffer[offset + 3].toInt()
                        val left = ((lHi shl 8) or lLo) / 32768.0
                        val right = ((rHi shl 8) or rLo) / 32768.0
                        val sample = (left + right) * 0.5
                        sumSq += sample * sample
                        offset += 4

                        framesInBucket++
                        if (framesInBucket == framesPerBucket) {
                            rawRms[bucketIdx++] = sqrt(sumSq / framesInBucket).toFloat()
                            framesInBucket = 0L
                            sumSq = 0.0
                            if (bucketIdx >= bucketCount) break
                        }
                    }
                }

                framesRemaining -= actualFrames
            }

            if (framesInBucket > 0L && bucketIdx < bucketCount) {
                rawRms[bucketIdx] = sqrt(sumSq / framesInBucket).toFloat()
            }

            val normalized = normalizePeaks(rawRms)
            return WaveformEnvelope(
                bucketMs = bucketMs,
                durationMs = header.durationMs,
                peaks = normalized,
            )
        }
    }

    /**
     * Normalizes raw RMS values into [0f, 1f] using the 98th percentile (falling back to max
     * for mostly-silent recordings with sparse bursts) followed by a sqrt perceptual curve so
     * normal speech reads richly while silences remain low.
     */
    private fun normalizePeaks(rawRms: FloatArray): FloatArray {
        if (rawRms.isEmpty()) return FloatArray(0)

        val sorted = rawRms.copyOf()
        sorted.sort()
        val maxVal = sorted[sorted.lastIndex]
        if (maxVal <= SILENCE_EPSILON) {
            return FloatArray(rawRms.size)
        }

        val p98Idx = ((sorted.size - 1) * 0.98).toInt().coerceIn(0, sorted.lastIndex)
        val p98 = sorted[p98Idx]
        val reference = if (p98 > SILENCE_EPSILON) p98 else maxVal

        val out = FloatArray(rawRms.size)
        for (i in rawRms.indices) {
            val linear = (rawRms[i] / reference).coerceIn(0f, 1f)
            out[i] = sqrt(linear).coerceIn(0f, 1f)
        }
        return out
    }

    private fun parsePcm16Header(raf: RandomAccessFile): Pcm16Header? {
        val fileLen = raf.length()
        if (fileLen < 44L) return null

        val riffHeader = ByteArray(12)
        raf.readFully(riffHeader)
        val riffId = String(riffHeader, 0, 4, Charsets.US_ASCII)
        val waveId = String(riffHeader, 8, 4, Charsets.US_ASCII)
        if (riffId != "RIFF" || waveId != "WAVE") return null

        var audioFormat = -1
        var channels = -1
        var sampleRate = -1
        var bitsPerSample = -1
        var dataOffset = -1L
        var dataSize = -1L

        val chunkHdr = ByteArray(8)
        while (raf.filePointer + 8L <= fileLen) {
            raf.readFully(chunkHdr)
            val chunkId = String(chunkHdr, 0, 4, Charsets.US_ASCII)
            val chunkSize = ByteBuffer.wrap(chunkHdr, 4, 4)
                .order(ByteOrder.LITTLE_ENDIAN)
                .int
                .toLong() and 0xFFFFFFFFL

            val chunkPayloadPos = raf.filePointer
            when (chunkId) {
                "fmt " -> {
                    if (chunkSize < 16L || chunkPayloadPos + 16L > fileLen) return null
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

        if (audioFormat != 1 || bitsPerSample != 16) return null
        if (sampleRate <= 0 || channels !in 1..2) return null
        if (dataOffset < 0L || dataSize <= 0L) return null

        return Pcm16Header(
            sampleRate = sampleRate,
            channels = channels,
            dataOffsetBytes = dataOffset,
            dataSizeBytes = dataSize,
        )
    }

    private fun readUpTo(raf: RandomAccessFile, buf: ByteArray, length: Int): Int {
        var total = 0
        while (total < length) {
            val n = raf.read(buf, total, length - total)
            if (n <= 0) break
            total += n
        }
        return total
    }
}
