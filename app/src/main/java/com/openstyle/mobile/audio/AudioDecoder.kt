package com.openstyle.mobile.audio

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Zero-FFmpeg streaming audio decoder using Android native MediaExtractor + MediaCodec.
 * Decodes .opus/.ogg (WhatsApp/Telegram), .m4a/.aac, .mp3, .flac, and .wav into 16 kHz mono PCM16 WAV.
 */
object AudioDecoder {
    private const val TARGET_SAMPLE_RATE = 16_000
    private const val TIMEOUT_US = 10_000L

    suspend fun decodeToWav16kMono(
        sourceFile: File,
        destWavFile: File,
        onDecodedDurationMs: ((Long) -> Unit)? = null,
    ): Long = withContext(Dispatchers.IO) {
        if (!sourceFile.exists() || sourceFile.length() == 0L) {
            throw IOException("Arquivo de áudio não encontrado ou vazio: ${sourceFile.name}")
        }

        // Fast path for uncompressed PCM16 WAV files (any sample rate / 1..2 channels)
        tryDecodePcm16WavFastPath(sourceFile, destWavFile, onDecodedDurationMs)?.let { return@withContext it }

        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var wavWriter: WavWriter? = null

        try {
            FileInputStream(sourceFile).use { fis ->
                extractor.setDataSource(fis.fd)
            }

            var audioTrackIndex = -1
            var inputFormat: MediaFormat? = null
            var mime = ""
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val trackMime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (trackMime.startsWith("audio/")) {
                    audioTrackIndex = i
                    inputFormat = fmt
                    mime = trackMime
                    break
                }
            }
            if (audioTrackIndex < 0 || inputFormat == null) {
                throw IOException("Nenhuma trilha de áudio encontrada em ${sourceFile.name}")
            }

            extractor.selectTrack(audioTrackIndex)
            var currentSampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var currentChannels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var currentPcmEncoding = if (inputFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                inputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
            } else {
                AudioFormat.ENCODING_PCM_16BIT
            }

            inputFormat.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            wavWriter = WavWriter(destWavFile, sampleRate = TARGET_SAMPLE_RATE, channels = 1, bitsPerSample = 16)
            var resampler = PcmResampler(currentSampleRate, currentChannels, TARGET_SAMPLE_RATE)
            val bufferInfo = MediaCodec.BufferInfo()
            var sawInputEos = false
            var sawOutputEos = false
            var lastProgressMs = 0L

            while (!sawOutputEos) {
                currentCoroutineContext().ensureActive()

                if (!sawInputEos) {
                    val inIdx = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(
                                    inIdx,
                                    0,
                                    0,
                                    0L,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                )
                                sawInputEos = true
                            } else {
                                val ptsUs = extractor.sampleTime.coerceAtLeast(0L)
                                codec.queueInputBuffer(inIdx, 0, sampleSize, ptsUs, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                when {
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val slice = outBuf.slice().order(ByteOrder.LITTLE_ENDIAN)
                            val resampled = if (currentPcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                                val floatCount = bufferInfo.size / 4
                                val floats = FloatArray(floatCount)
                                slice.asFloatBuffer().get(floats)
                                val frames = floatCount / currentChannels.coerceAtLeast(1)
                                resampler.pushInterleavedFloat(floats, frames)
                            } else {
                                val shortCount = bufferInfo.size / 2
                                val shorts = ShortArray(shortCount)
                                slice.asShortBuffer().get(shorts)
                                val frames = shortCount / currentChannels.coerceAtLeast(1)
                                resampler.pushInterleavedPcm16(shorts, frames)
                            }
                            if (resampled.isNotEmpty()) {
                                wavWriter.writeSamples(resampled)
                                val dur = wavWriter.durationMs
                                if (dur - lastProgressMs >= 1000L) {
                                    lastProgressMs = dur
                                    onDecodedDurationMs?.invoke(dur)
                                }
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            sawOutputEos = true
                        }
                    }

                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        val newRate = if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        } else {
                            currentSampleRate
                        }
                        val newCh = if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        } else {
                            currentChannels
                        }
                        val newEnc = if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        } else {
                            AudioFormat.ENCODING_PCM_16BIT
                        }
                        if (newRate != currentSampleRate || newCh != currentChannels) {
                            currentSampleRate = newRate
                            currentChannels = newCh
                            resampler = PcmResampler(currentSampleRate, currentChannels, TARGET_SAMPLE_RATE)
                        }
                        currentPcmEncoding = newEnc
                    }
                }
            }

            val tail = resampler.flush()
            if (tail.isNotEmpty()) {
                wavWriter.writeSamples(tail)
            }
            val finalDurationMs = wavWriter.durationMs
            wavWriter.close()
            wavWriter = null

            if (finalDurationMs <= 0L || !destWavFile.exists() || destWavFile.length() <= WavWriter.HEADER_BYTES) {
                throw IOException("Não foi possível decodificar áudio válido de ${sourceFile.name}")
            }
            onDecodedDurationMs?.invoke(finalDurationMs)
            return@withContext finalDurationMs
        } finally {
            runCatching { wavWriter?.close() }
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private suspend fun tryDecodePcm16WavFastPath(
        sourceFile: File,
        destWavFile: File,
        onDecodedDurationMs: ((Long) -> Unit)?,
    ): Long? {
        if (sourceFile.length() < 44L) return null
        return try {
            RandomAccessFile(sourceFile, "r").use { raf ->
                val riff = ByteArray(12)
                raf.readFully(riff)
                if (String(riff, 0, 4, Charsets.US_ASCII) != "RIFF" ||
                    String(riff, 8, 4, Charsets.US_ASCII) != "WAVE"
                ) {
                    return null
                }

                var audioFormat = -1
                var channels = -1
                var sampleRate = -1
                var bitsPerSample = -1
                var dataOffset = -1L
                var dataSize = -1L
                val fileLen = raf.length()
                val hdr = ByteArray(8)

                while (raf.filePointer + 8 <= fileLen) {
                    raf.readFully(hdr)
                    val id = String(hdr, 0, 4, Charsets.US_ASCII)
                    val size = ByteBuffer.wrap(hdr, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
                    val pos = raf.filePointer
                    when (id) {
                        "fmt " -> {
                            if (size < 16 || pos + 16 > fileLen) return null
                            val fmt = ByteArray(16)
                            raf.readFully(fmt)
                            val bb = ByteBuffer.wrap(fmt).order(ByteOrder.LITTLE_ENDIAN)
                            audioFormat = bb.short.toInt() and 0xFFFF
                            channels = bb.short.toInt() and 0xFFFF
                            sampleRate = bb.int
                            bb.int
                            bb.short
                            bitsPerSample = bb.short.toInt() and 0xFFFF
                        }
                        "data" -> {
                            dataOffset = pos
                            val rem = (fileLen - pos).coerceAtLeast(0L)
                            dataSize = if (size == 0L || size > rem) rem else size
                            break
                        }
                    }
                    val next = pos + size + (size and 1L)
                    if (next <= pos || next > fileLen) break
                    raf.seek(next)
                }

                if (audioFormat != 1 || bitsPerSample != 16 || sampleRate <= 0 || channels !in 1..8 || dataOffset < 0 || dataSize <= 0) {
                    return null
                }

                val bytesPerFrame = channels * 2
                val totalFrames = dataSize / bytesPerFrame
                raf.seek(dataOffset)

                WavWriter(destWavFile, sampleRate = TARGET_SAMPLE_RATE, channels = 1, bitsPerSample = 16).use { writer ->
                    val resampler = PcmResampler(sampleRate, channels, TARGET_SAMPLE_RATE)
                    val framesPerBlock = 4096
                    val byteBuf = ByteArray(framesPerBlock * bytesPerFrame)
                    val shortBuf = ShortArray(framesPerBlock * channels)
                    var remainingFrames = totalFrames

                    while (remainingFrames > 0L) {
                        currentCoroutineContext().ensureActive()
                        val toReadFrames = minOf(framesPerBlock.toLong(), remainingFrames).toInt()
                        val toReadBytes = toReadFrames * bytesPerFrame
                        raf.readFully(byteBuf, 0, toReadBytes)

                        if (sampleRate == TARGET_SAMPLE_RATE && channels == 1) {
                            writer.writeRawPcm16Bytes(byteBuf, 0, toReadBytes)
                        } else {
                            ByteBuffer.wrap(byteBuf, 0, toReadBytes)
                                .order(ByteOrder.LITTLE_ENDIAN)
                                .asShortBuffer()
                                .get(shortBuf, 0, toReadFrames * channels)
                            val out = resampler.pushInterleavedPcm16(shortBuf, toReadFrames)
                            if (out.isNotEmpty()) writer.writeSamples(out)
                        }
                        remainingFrames -= toReadFrames
                    }
                    val tail = resampler.flush()
                    if (tail.isNotEmpty()) writer.writeSamples(tail)
                    val dur = writer.durationMs
                    onDecodedDurationMs?.invoke(dur)
                    dur
                }
            }
        } catch (_: Throwable) {
            null
        }
    }
}
