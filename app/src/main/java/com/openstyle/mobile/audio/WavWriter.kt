package com.openstyle.mobile.audio

import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Streaming RIFF/WAVE writer for 16 kHz mono PCM16 audio.
 * Supports periodic header patching so live recordings survive abrupt process kills.
 */
class WavWriter(
    val file: File,
    val sampleRate: Int = 16_000,
    val channels: Int = 1,
    val bitsPerSample: Int = 16,
) : Closeable {
    private val fos: FileOutputStream
    private val out: BufferedOutputStream
    private var byteBuf = ByteArray(8192)
    private var totalDataBytes: Long = 0L
    private var closed = false

    val durationMs: Long
        get() {
            val bytesPerFrame = channels * (bitsPerSample / 8)
            val totalSamples = if (bytesPerFrame > 0) totalDataBytes / bytesPerFrame else 0L
            return if (sampleRate > 0) (totalSamples * 1000L) / sampleRate else 0L
        }

    init {
        file.parentFile?.mkdirs()
        fos = FileOutputStream(file, false)
        out = BufferedOutputStream(fos, 32 * 1024)
        out.write(buildHeader(0L, sampleRate, channels, bitsPerSample))
        out.flush()
    }

    fun writeSamples(samples: ShortArray, count: Int = samples.size) {
        if (closed || count <= 0) return
        val needed = count * 2
        if (byteBuf.size < needed) {
            byteBuf = ByteArray(needed)
        }
        var b = 0
        for (i in 0 until count) {
            val v = samples[i].toInt()
            byteBuf[b++] = (v and 0xFF).toByte()
            byteBuf[b++] = ((v ushr 8) and 0xFF).toByte()
        }
        out.write(byteBuf, 0, needed)
        totalDataBytes += needed
    }

    fun writeRawPcm16Bytes(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size) {
        if (closed || length <= 0) return
        out.write(bytes, offset, length)
        totalDataBytes += length
    }

    fun patchHeaderSizes() {
        if (closed) return
        out.flush()
        fos.fd.sync()
        patchSizesOnDisk(file, totalDataBytes)
    }

    override fun close() {
        if (closed) return
        closed = true
        try {
            out.flush()
            out.close()
        } finally {
            patchSizesOnDisk(file, totalDataBytes)
        }
    }

    companion object {
        const val HEADER_BYTES = 44

        fun buildHeader(
            dataSizeBytes: Long,
            sampleRate: Int = 16_000,
            channels: Int = 1,
            bitsPerSample: Int = 16,
        ): ByteArray {
            val byteRate = sampleRate * channels * (bitsPerSample / 8)
            val blockAlign = channels * (bitsPerSample / 8)
            val clampedData = dataSizeBytes.coerceIn(0L, 0x7FFF_FFFFL - 36L).toInt()
            val riffSize = 36 + clampedData

            val bb = ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN)
            bb.put("RIFF".toByteArray(Charsets.US_ASCII))
            bb.putInt(riffSize)
            bb.put("WAVE".toByteArray(Charsets.US_ASCII))
            bb.put("fmt ".toByteArray(Charsets.US_ASCII))
            bb.putInt(16) // PCM fmt chunk size
            bb.putShort(1) // PCM format
            bb.putShort(channels.toShort())
            bb.putInt(sampleRate)
            bb.putInt(byteRate)
            bb.putShort(blockAlign.toShort())
            bb.putShort(bitsPerSample.toShort())
            bb.put("data".toByteArray(Charsets.US_ASCII))
            bb.putInt(clampedData)
            return bb.array()
        }

        private fun patchSizesOnDisk(file: File, dataBytes: Long) {
            if (!file.exists() || file.length() < HEADER_BYTES) return
            val clampedData = dataBytes.coerceIn(0L, 0x7FFF_FFFFL - 36L).toInt()
            val riffSize = 36 + clampedData
            val intBuf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
            RandomAccessFile(file, "rw").use { raf ->
                intBuf.putInt(0, riffSize)
                raf.seek(4)
                raf.write(intBuf.array())

                intBuf.putInt(0, clampedData)
                raf.seek(40)
                raf.write(intBuf.array())
            }
        }

        /**
         * Repairs an unclosed 16 kHz mono PCM16 WAV header after a crash/kill.
         * Returns the recovered duration in milliseconds.
         */
        fun repairHeaderIfTruncated(file: File, sampleRate: Int = 16_000): Long {
            if (!file.exists() || file.length() < HEADER_BYTES) return 0L
            val rawDataBytes = ((file.length() - HEADER_BYTES) / 2L) * 2L
            patchSizesOnDisk(file, rawDataBytes)
            val totalSamples = rawDataBytes / 2L
            return (totalSamples * 1000L) / sampleRate
        }
    }
}
