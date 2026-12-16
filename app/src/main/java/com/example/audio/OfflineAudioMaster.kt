package com.example.audio

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Pure-Kotlin 16-bit mono PCM mastering processor tailored for Android on-device TTS.
 * Removes DC click & sub-80Hz rumble, balances warm body with crisp consonant clarity
 * (avoiding heavy low-pass muffling or metallic harmonic distortion), applies soft-knee
 * peak protection, and normalizes creator-ready loudness.
 */
object OfflineAudioMaster {

    fun enhanceWavFile(
        wavFile: File,
        warmthBoost: Float = 0.12f,
        deHarshAmount: Float = 0.08f
    ) {
        if (!wavFile.exists() || wavFile.length() <= 64L) return
        val bytes = runCatching { wavFile.readBytes() }.getOrNull() ?: return
        if (bytes.size <= 44 ||
            bytes[0] != 'R'.code.toByte() ||
            bytes[1] != 'I'.code.toByte() ||
            bytes[2] != 'F'.code.toByte() ||
            bytes[3] != 'F'.code.toByte()
        ) {
            return
        }

        val headerBuf = ByteBuffer.wrap(bytes, 0, min(bytes.size, 64)).order(ByteOrder.LITTLE_ENDIAN)
        val channels = headerBuf.getShort(22).toInt().coerceIn(1, 2)
        val sampleRate = headerBuf.getInt(24).coerceIn(8000, 48000)
        val bitsPerSample = headerBuf.getShort(34).toInt()
        if (bitsPerSample != 16 || channels != 1) {
            return
        }

        var pos = 12
        var dataOffset = -1
        var dataSize = 0
        while (pos + 8 <= bytes.size) {
            val chunkId = String(bytes, pos, 4, Charsets.US_ASCII)
            val chunkSize = ByteBuffer.wrap(bytes, pos + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
            if (chunkId == "data" && chunkSize > 0) {
                dataOffset = pos + 8
                dataSize = min(chunkSize, bytes.size - dataOffset)
                break
            }
            val step = 8 + max(0, chunkSize) + (chunkSize and 1)
            if (step <= 8) break
            pos += step
        }
        if (dataOffset < 0 || dataSize <= 64) return

        val sampleCount = dataSize / 2
        val pcmIn = ByteBuffer.wrap(bytes, dataOffset, sampleCount * 2).order(ByteOrder.LITTLE_ENDIAN)
        val samples = FloatArray(sampleCount)
        var mean = 0.0
        for (i in 0 until sampleCount) {
            val v = pcmIn.getShort(i * 2) / 32768f
            samples[i] = v
            mean += v
        }
        mean /= sampleCount.toDouble()

        val dc = mean.toFloat()
        val warm = warmthBoost.coerceIn(0f, 0.22f)
        val presence = deHarshAmount.coerceIn(0f, 0.14f)

        var hpState = 0f
        var lowBodyState = 0f
        var prevClean = 0f
        var sumSq = 0.0
        var peak = 0.001f

        val mastered = FloatArray(sampleCount)
        for (i in 0 until sampleCount) {
            val centered = samples[i] - dc
            // Gentle ~75Hz rumble filter
            hpState += 0.02f * (centered - hpState)
            val clean = centered - hpState

            // Warm ~190Hz vocal body without smearing high-frequency consonants
            lowBodyState += 0.05f * (clean - lowBodyState)
            val crispDetail = presence * (clean - prevClean)
            prevClean = clean

            val sculpted = clean + warm * lowBodyState + crispDetail
            mastered[i] = sculpted

            val a = abs(sculpted)
            if (a > peak) peak = a
            sumSq += (sculpted * sculpted).toDouble()
        }

        val rms = sqrt(sumSq / sampleCount).toFloat().coerceAtLeast(0.002f)
        val targetGain = min(0.86f / peak, 0.21f / rms).coerceIn(0.85f, 3.0f)

        val fadeInSamples = min(sampleCount / 4, (sampleRate * 0.015f).toInt())
        val fadeOutSamples = min(sampleCount / 4, (sampleRate * 0.025f).toInt())

        val outBytes = bytes.copyOf()
        val pcmOut = ByteBuffer.wrap(outBytes, dataOffset, sampleCount * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until sampleCount) {
            var v = mastered[i] * targetGain
            // Soft limiter only above 0.80f so normal speech stays linear and natural
            val absV = abs(v)
            if (absV > 0.80f) {
                val excess = absV - 0.80f
                val limited = 0.80f + 0.16f * tanh(excess / 0.16f)
                v = if (v >= 0f) limited else -limited
            }
            if (i < fadeInSamples && fadeInSamples > 0) {
                v *= i.toFloat() / fadeInSamples.toFloat()
            }
            val fromEnd = sampleCount - 1 - i
            if (fromEnd < fadeOutSamples && fadeOutSamples > 0) {
                v *= fromEnd.toFloat() / fadeOutSamples.toFloat()
            }
            val clamped = (v * 32767f).coerceIn(-32767f, 32767f).toInt().toShort()
            pcmOut.putShort(i * 2, clamped)
        }

        runCatching { wavFile.writeBytes(outBytes) }
    }
}
