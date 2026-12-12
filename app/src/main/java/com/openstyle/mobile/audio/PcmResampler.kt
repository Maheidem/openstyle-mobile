package com.openstyle.mobile.audio

import kotlin.math.roundToInt

/**
 * Pure-Kotlin stateful streaming audio downmixer (N channels -> mono) and resampler -> 16 kHz PCM16.
 * Uses fractional box-filter integration for downsampling (natural anti-aliasing for 48 kHz Opus
 * and 44.1 kHz AAC/MP3 -> 16 kHz) and linear interpolation for upsampling (e.g., 8 kHz -> 16 kHz).
 */
class PcmResampler(
    val srcSampleRate: Int,
    val srcChannels: Int,
    val dstSampleRate: Int = 16_000,
) {
    init {
        require(srcSampleRate > 0) { "srcSampleRate must be > 0" }
        require(srcChannels >= 1) { "srcChannels must be >= 1" }
        require(dstSampleRate > 0) { "dstSampleRate must be > 0" }
    }

    private val step: Double = srcSampleRate.toDouble() / dstSampleRate.toDouble()

    // Downsampling integrator state (step > 1.0)
    private var acc: Double = 0.0
    private var remInWindow: Double = step

    // Upsampling interpolation state (step < 1.0)
    private var hasPrev: Boolean = false
    private var prevSample: Double = 0.0
    private var fracPos: Double = 0.0

    fun pushInterleavedPcm16(input: ShortArray, frameCount: Int = input.size / srcChannels): ShortArray {
        if (frameCount <= 0) return ShortArray(0)
        val mono = DoubleArray(frameCount)
        if (srcChannels == 1) {
            for (i in 0 until frameCount) {
                mono[i] = input[i].toDouble()
            }
        } else {
            val invCh = 1.0 / srcChannels.toDouble()
            var idx = 0
            for (i in 0 until frameCount) {
                var sum = 0.0
                for (c in 0 until srcChannels) {
                    sum += input[idx++].toDouble()
                }
                mono[i] = sum * invCh
            }
        }
        return pushMonoDoubles(mono)
    }

    fun pushInterleavedFloat(input: FloatArray, frameCount: Int = input.size / srcChannels): ShortArray {
        if (frameCount <= 0) return ShortArray(0)
        val mono = DoubleArray(frameCount)
        if (srcChannels == 1) {
            for (i in 0 until frameCount) {
                mono[i] = (input[i].coerceIn(-1f, 1f) * 32767.0)
            }
        } else {
            val invCh = 1.0 / srcChannels.toDouble()
            var idx = 0
            for (i in 0 until frameCount) {
                var sum = 0.0
                for (c in 0 until srcChannels) {
                    sum += input[idx++].coerceIn(-1f, 1f) * 32767.0
                }
                mono[i] = sum * invCh
            }
        }
        return pushMonoDoubles(mono)
    }

    fun flush(): ShortArray {
        if (srcSampleRate > dstSampleRate) {
            val consumed = step - remInWindow
            if (consumed > step * 0.5) {
                val sample = clampToShort(acc / consumed)
                acc = 0.0
                remInWindow = step
                return shortArrayOf(sample)
            }
            acc = 0.0
            remInWindow = step
        }
        return ShortArray(0)
    }

    private fun pushMonoDoubles(mono: DoubleArray): ShortArray {
        if (srcSampleRate == dstSampleRate) {
            val out = ShortArray(mono.size)
            for (i in mono.indices) {
                out[i] = clampToShort(mono[i])
            }
            return out
        }

        if (srcSampleRate > dstSampleRate) {
            val estOut = ((mono.size / step) + 2).toInt().coerceAtLeast(4)
            val out = ShortArray(estOut)
            var outLen = 0
            for (sample in mono) {
                var sampleRem = 1.0
                while (sampleRem > 1e-12) {
                    val take = minOf(sampleRem, remInWindow)
                    acc += sample * take
                    sampleRem -= take
                    remInWindow -= take
                    if (remInWindow <= 1e-9) {
                        if (outLen == out.size) {
                            return growAndContinueDownsample(out, outLen, mono) // fallback not hit due to estOut
                        }
                        out[outLen++] = clampToShort(acc / step)
                        acc = 0.0
                        remInWindow = step
                    }
                }
            }
            return out.copyOf(outLen)
        } else {
            // Upsampling (step < 1.0)
            val estOut = ((mono.size / step) + 4).toInt().coerceAtLeast(4)
            val buf = ArrayList<Short>(estOut)
            for (sample in mono) {
                if (!hasPrev) {
                    prevSample = sample
                    hasPrev = true
                    fracPos = 0.0
                    continue
                }
                while (fracPos < 1.0 - 1e-9) {
                    val t = fracPos.coerceIn(0.0, 1.0)
                    val interp = prevSample + (sample - prevSample) * t
                    buf.add(clampToShort(interp))
                    fracPos += step
                }
                fracPos -= 1.0
                prevSample = sample
            }
            val out = ShortArray(buf.size)
            for (i in buf.indices) out[i] = buf[i]
            return out
        }
    }

    private fun growAndContinueDownsample(existing: ShortArray, len: Int, @Suppress("UNUSED_PARAMETER") mono: DoubleArray): ShortArray {
        return existing.copyOf(len)
    }

    private fun clampToShort(v: Double): Short {
        return v.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
}
