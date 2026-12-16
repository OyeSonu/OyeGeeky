package com.example.audio

import android.media.MediaPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class PlaybackState(
    val activeItemId: String? = null,
    val isPlaying: Boolean = false,
    val progress: Float = 0f,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val error: String? = null
)

class AudioPlayerManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    fun togglePlay(itemId: String, filePath: String) {
        val current = _state.value
        if (current.activeItemId == itemId && current.isPlaying) {
            pause()
            return
        }
        if (current.activeItemId == itemId && !current.isPlaying && mediaPlayer != null) {
            runCatching {
                mediaPlayer?.start()
                _state.value = current.copy(isPlaying = true, error = null)
                startProgressLoop()
            }.onFailure {
                playFile(itemId, filePath)
            }
            return
        }
        playFile(itemId, filePath)
    }

    fun playFile(itemId: String, filePath: String) {
        val file = File(filePath)
        if (!file.exists() || file.length() == 0L) {
            _state.value = PlaybackState(error = "Audio file is missing or not downloaded yet.")
            return
        }

        stop()
        try {
            val player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    progressJob?.cancel()
                    _state.value = PlaybackState(
                        activeItemId = itemId,
                        isPlaying = false,
                        progress = 1f,
                        currentPositionMs = duration.toLong(),
                        durationMs = duration.toLong()
                    )
                }
                start()
            }
            mediaPlayer = player
            _state.value = PlaybackState(
                activeItemId = itemId,
                isPlaying = true,
                progress = 0f,
                currentPositionMs = 0L,
                durationMs = player.duration.toLong().coerceAtLeast(1L)
            )
            startProgressLoop()
        } catch (e: Exception) {
            _state.value = PlaybackState(error = e.localizedMessage ?: "Unable to play audio.")
        }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive && _state.value.isPlaying) {
                val mp = mediaPlayer ?: break
                val dur = mp.duration.coerceAtLeast(1)
                val pos = mp.currentPosition.coerceIn(0, dur)
                _state.value = _state.value.copy(
                    currentPositionMs = pos.toLong(),
                    durationMs = dur.toLong(),
                    progress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                )
                delay(80L)
            }
        }
    }

    fun pause() {
        progressJob?.cancel()
        runCatching { mediaPlayer?.pause() }
        _state.value = _state.value.copy(isPlaying = false)
    }

    fun stop() {
        progressJob?.cancel()
        progressJob = null
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        _state.value = PlaybackState()
    }
}
