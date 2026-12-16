package com.example.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.abs

data class RecordingState(
    val isRecording: Boolean = false,
    val elapsedMs: Long = 0L,
    val liveAmplitudes: List<Float> = List(24) { 0.12f },
    val lastRecordedFile: File? = null,
    val errorMessage: String? = null
)

class VoiceRecorderManager(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var audioRecord: AudioRecord? = null
    private var recordJob: Job? = null
    private val pcmBuffer = ByteArrayOutputStream()

    private val _state = MutableStateFlow(RecordingState())
    val state: StateFlow<RecordingState> = _state.asStateFlow()

    private val sampleRate = 16000
    private val channelConfig = AudioFormat.CHANNEL_IN_MONO
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT

    @SuppressLint("MissingPermission")
    fun startRecording() {
        if (_state.value.isRecording) return

        val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
        if (minBuf <= 0) {
            _state.value = _state.value.copy(errorMessage = "Microphone audio format not supported on this device.")
            return
        }

        try {
            val recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                channelConfig,
                audioFormat,
                minBuf * 2
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                _state.value = _state.value.copy(errorMessage = "Could not initialize microphone.")
                return
            }

            pcmBuffer.reset()
            audioRecord = recorder
            recorder.startRecording()

            val startedAt = System.currentTimeMillis()
            _state.value = RecordingState(
                isRecording = true,
                elapsedMs = 0L,
                liveAmplitudes = List(24) { 0.14f }
            )

            recordJob = scope.launch {
                val readChunk = ByteArray(minBuf)
                val history = ArrayDeque<Float>(24)
                repeat(24) { history.add(0.14f) }

                while (isActive && _state.value.isRecording) {
                    val read = recorder.read(readChunk, 0, readChunk.size)
                    if (read > 0) {
                        synchronized(pcmBuffer) {
                            pcmBuffer.write(readChunk, 0, read)
                        }
                        var peak = 0
                        var i = 0
                        while (i + 1 < read) {
                            val sample = ((readChunk[i + 1].toInt() shl 8) or (readChunk[i].toInt() and 0xFF)).toShort().toInt()
                            val mag = abs(sample)
                            if (mag > peak) peak = mag
                            i += 4
                        }
                        val norm = (peak / 24000f).coerceIn(0.12f, 1.0f)
                        if (history.size >= 24) history.removeFirst()
                        history.addLast(norm)

                        _state.value = _state.value.copy(
                            elapsedMs = System.currentTimeMillis() - startedAt,
                            liveAmplitudes = history.toList()
                        )
                    }
                }
            }
        } catch (e: SecurityException) {
            _state.value = _state.value.copy(errorMessage = "Microphone permission is required to record your voice.")
        } catch (e: Exception) {
            _state.value = _state.value.copy(errorMessage = e.localizedMessage ?: "Recording failed.")
        }
    }

    fun stopRecording(): File? {
        if (!_state.value.isRecording) return _state.value.lastRecordedFile

        _state.value = _state.value.copy(isRecording = false)
        recordJob?.cancel()
        recordJob = null

        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null

        val rawPcm = synchronized(pcmBuffer) { pcmBuffer.toByteArray() }
        if (rawPcm.size < sampleRate) {
            _state.value = _state.value.copy(
                errorMessage = "Recording too short. Speak for at least 2 seconds for accurate cloning."
            )
            return null
        }

        val clonesDir = File(context.filesDir, "voice_clones").apply { mkdirs() }
        val outFile = File(clonesDir, "clone_sample_${System.currentTimeMillis()}.wav")
        val wavBytes = WavUtils.wrapPcmAsWav(rawPcm, sampleRate = sampleRate, channels = 1, bitsPerSample = 16)
        outFile.writeBytes(wavBytes)

        _state.value = _state.value.copy(lastRecordedFile = outFile, errorMessage = null)
        return outFile
    }

    fun clearRecording() {
        _state.value = RecordingState()
    }

    fun release() {
        recordJob?.cancel()
        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null
    }
}
