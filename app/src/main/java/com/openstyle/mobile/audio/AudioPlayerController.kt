package com.openstyle.mobile.audio

import android.media.MediaPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class PlaybackState(
    val isReady: Boolean = false,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1.0f,
    val loadedPath: String? = null,
)

class AudioPlayerController(
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private var player: MediaPlayer? = null
    private var tickerJob: Job? = null

    fun prepare(audioPath: String?) {
        if (audioPath.isNullOrBlank()) {
            release()
            return
        }
        if (_state.value.loadedPath == audioPath && player != null) return
        val file = File(audioPath)
        if (!file.exists() || file.length() <= WavWriter.HEADER_BYTES) {
            release()
            return
        }
        release()
        try {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    stopTicker()
                    _state.update { st ->
                        st.copy(isPlaying = false, positionMs = st.durationMs)
                    }
                }
            }
            player = mp
            _state.value = PlaybackState(
                isReady = true,
                isPlaying = false,
                positionMs = 0L,
                durationMs = mp.duration.toLong().coerceAtLeast(0L),
                speed = 1.0f,
                loadedPath = audioPath,
            )
        } catch (_: Throwable) {
            release()
        }
    }

    fun togglePlayPause() {
        val mp = player ?: return
        if (mp.isPlaying) {
            mp.pause()
            stopTicker()
            _state.update { it.copy(isPlaying = false, positionMs = mp.currentPosition.toLong()) }
        } else {
            runCatching {
                mp.playbackParams = mp.playbackParams.setSpeed(_state.value.speed)
            }
            mp.start()
            _state.update { it.copy(isPlaying = true) }
            startTicker()
        }
    }

    fun seekTo(ms: Long) {
        val mp = player ?: return
        val clamped = ms.coerceIn(0L, _state.value.durationMs.coerceAtLeast(0L))
        runCatching { mp.seekTo(clamped.toInt()) }
        _state.update { it.copy(positionMs = clamped) }
    }

    fun skipBy(deltaMs: Long) {
        val target = (_state.value.positionMs + deltaMs).coerceIn(0L, _state.value.durationMs.coerceAtLeast(0L))
        seekTo(target)
    }

    fun cycleSpeed() {
        val next = when {
            _state.value.speed < 1.1f -> 1.25f
            _state.value.speed < 1.4f -> 1.5f
            _state.value.speed < 1.8f -> 2.0f
            else -> 1.0f
        }
        _state.update { it.copy(speed = next) }
        val mp = player ?: return
        if (mp.isPlaying) {
            runCatching { mp.playbackParams = mp.playbackParams.setSpeed(next) }
        }
    }

    companion object {
        fun formatSpeed(speed: Float): String = when {
            speed in 1.20f..1.30f -> "1.25×"
            speed in 1.45f..1.55f -> "1.5×"
            speed >= 1.95f -> "2×"
            else -> "1×"
        }
    }

    fun release() {
        stopTicker()
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        _state.value = PlaybackState()
    }

    private fun startTicker() {
        stopTicker()
        tickerJob = scope.launch(Dispatchers.Main) {
            while (isActive) {
                val mp = player ?: break
                if (!mp.isPlaying) break
                _state.update { it.copy(positionMs = mp.currentPosition.toLong()) }
                delay(40L)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }
}
