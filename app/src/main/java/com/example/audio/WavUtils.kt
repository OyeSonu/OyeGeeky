package com.example.audio

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt

data class AcousticMetrics(
    val durationMs: Long,
    val rmsEnergy: Float,
    val estimatedPitchMultiplier: Float,
    val waveformBars: List<Float>
)

object WavUtils {
    fun ensurePlayableAudioFile(
        rawBytes: ByteArray,
        mimeType: String,
        targetBaseFile: File
    ): File {
        val isWav = rawBytes.size >= 12 &&
            rawBytes[0] == 'R'.code.toByte() &&
            rawBytes[1] == 'I'.code.toByte() &&
            rawBytes[2] == 'F'.code.toByte() &&
            rawBytes[3] == 'F'.code.toByte()

        val isMp3 = mimeType.contains("mpeg", ignoreCase = true) ||
            mimeType.contains("mp3", ignoreCase = true) ||
            (rawBytes.size >= 3 && rawBytes[0] == 'I'.code.toByte() && rawBytes[1] == 'D'.code.toByte() && rawBytes[2] == '3'.code.toByte()) ||
            (rawBytes.size >= 2 && (rawBytes[0].toInt() and 0xFF) == 0xFF && (rawBytes[1].toInt() and 0xE0) == 0xE0)

        if (isMp3) {
            val mp3File = File(targetBaseFile.parentFile, "${targetBaseFile.nameWithoutExtension}.mp3")
            mp3File.writeBytes(rawBytes)
            return mp3File
        }

        val wavFile = File(targetBaseFile.parentFile, "${targetBaseFile.nameWithoutExtension}.wav")
        if (isWav) {
            wavFile.writeBytes(rawBytes)
            return wavFile
        }

        // Gemini audio/L16 or audio/pcm returns raw 16-bit mono PCM (often rate=24000).
        val sampleRate = Regex("rate=(\\d+)").find(mimeType)?.groupValues?.get(1)?.toIntOrNull() ?: 24000
        val wavBytes = wrapPcmAsWav(pcmBytes = rawBytes, sampleRate = sampleRate, channels = 1, bitsPerSample = 16)
        wavFile.writeBytes(wavBytes)
        return wavFile
    }

    fun wrapPcmAsWav(
        pcmBytes: ByteArray,
        sampleRate: Int = 16000,
        channels: Int = 1,
        bitsPerSample: Int = 16
    ): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val totalDataLen = pcmBytes.size
        val totalChunkSize = 36 + totalDataLen

        val out = ByteArrayOutputStream(44 + totalDataLen)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(totalChunkSize)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16) // PCM subchunk size
        header.putShort(1.toShort()) // PCM format
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort(blockAlign.toShort())
        header.putShort(bitsPerSample.toShort())
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(totalDataLen)

        out.write(header.array())
        out.write(pcmBytes)
        return out.toByteArray()
    }

    fun analyzeAudioFile(file: File): AcousticMetrics {
        val bytes = runCatching { file.readBytes() }.getOrNull()
        if (bytes == null || bytes.size <= 44) {
            return AcousticMetrics(
                durationMs = 0L,
                rmsEnergy = 0.25f,
                estimatedPitchMultiplier = 1.0f,
                waveformBars = List(28) { 0.2f }
            )
        }

        val isWav = bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte()
        val dataOffset = if (isWav) 44 else 0
        val sampleRate = if (isWav && bytes.size >= 28) {
            ByteBuffer.wrap(bytes, 24, 4).order(ByteOrder.LITTLE_ENDIAN).int.coerceIn(8000, 48000)
        } else {
            16000
        }

        val payloadLen = (bytes.size - dataOffset).coerceAtLeast(2)
        val sampleCount = payloadLen / 2
        val durationMs = ((sampleCount.toDouble() / sampleRate.toDouble()) * 1000.0).toLong().coerceAtLeast(300L)

        val buf = ByteBuffer.wrap(bytes, dataOffset, sampleCount * 2).order(ByteOrder.LITTLE_ENDIAN)
        var sumSq = 0.0
        var zeroCrossings = 0
        var prevSample = 0
        val step = (sampleCount / 4000).coerceAtLeast(1)
        var sampled = 0

        for (i in 0 until sampleCount step step) {
            val s = buf.getShort(i * 2).toInt()
            val norm = s / 32768.0
            sumSq += norm * norm
            if ((prevSample >= 0 && s < 0) || (prevSample < 0 && s >= 0)) {
                zeroCrossings++
            }
            prevSample = s
            sampled++
        }

        val rms = if (sampled > 0) sqrt(sumSq / sampled).toFloat().coerceIn(0.05f, 1f) else 0.2f
        val zcrRatio = if (sampled > 0) zeroCrossings.toFloat() / sampled else 0.1f
        val pitchMultiplier = (0.90f + (zcrRatio * 0.6f)).coerceIn(0.84f, 1.18f)

        val bars = extractWaveformBars(bytes, dataOffset, 28)
        return AcousticMetrics(
            durationMs = durationMs,
            rmsEnergy = rms,
            estimatedPitchMultiplier = pitchMultiplier,
            waveformBars = bars
        )
    }

    fun extractWaveformBars(bytes: ByteArray, offset: Int = 44, barCount: Int = 28): List<Float> {
        if (bytes.size <= offset + 4) return List(barCount) { 0.25f }
        val payload = bytes.size - offset
        val chunk = (payload / barCount).coerceAtLeast(2)
        return List(barCount) { index ->
            val start = offset + index * chunk
            val end = (start + chunk).coerceAtMost(bytes.size - 1)
            var peak = 0
            var i = start
            while (i < end) {
                val sample = ((bytes[i + 1].toInt() shl 8) or (bytes[i].toInt() and 0xFF)).toShort().toInt()
                val mag = abs(sample)
                if (mag > peak) peak = mag
                i += 4
            }
            (peak / 28000f).coerceIn(0.12f, 1.0f)
        }
    }
}
