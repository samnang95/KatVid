package com.yourname.katvid.ui.editor

import android.app.Application
import android.graphics.Bitmap
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.navigation.toRoute
import com.yourname.katvid.data.Quality
import com.yourname.katvid.data.SizeEstimator
import com.yourname.katvid.data.VideoError
import com.yourname.katvid.data.VideoInfo
import com.yourname.katvid.data.VideoLoadResult
import com.yourname.katvid.data.VideoRepository
import com.yourname.katvid.navigation.EditorRoute
import com.yourname.katvid.navigation.ExportRoute
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Everything the Editor screen shows. */
data class EditorUiState(
    val isLoading: Boolean = true,
    val error: VideoError? = null,
    val info: VideoInfo? = null,
    val startMs: Long = 0L,
    val endMs: Long = 0L,
    val positionMs: Long = 0L,
    val isPlaying: Boolean = false,
    val quality: Quality = Quality.ORIGINAL,
    val estimatedBytes: Long = 0L,
) {
    val lengthMs: Long get() = endMs - startMs

    /** The shortest clip allowed: 1 second, or the whole video if it is shorter. */
    val minLengthMs: Long get() = minOf(MIN_TRIM_MS, info?.durationMs ?: MIN_TRIM_MS)

    val canExport: Boolean get() = info != null && error == null && lengthMs >= minLengthMs

    companion object {
        const val MIN_TRIM_MS = 1_000L
    }
}

/**
 * Holds the Editor's state and the video player.
 *
 * Because a ViewModel lives through screen rotation, the player keeps playing from the same
 * spot when the phone turns. The trim range and quality are also kept in [SavedStateHandle],
 * so they come back even if Android closes the app in the background.
 * The player is released in [onCleared], when the user leaves the Editor.
 */
class EditorViewModel(
    application: Application,
    private val savedState: SavedStateHandle,
) : AndroidViewModel(application) {

    private val videoUri = savedState.toRoute<EditorRoute>().videoUri
    private val repository = VideoRepository(application)

    val player: ExoPlayer = ExoPlayer.Builder(application).build().apply {
        // Pause other audio while previewing, and pause if headphones are unplugged.
        setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus = */ true)
        setHandleAudioBecomingNoisy(true)
        repeatMode = Player.REPEAT_MODE_OFF
        playWhenReady = false
    }

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private val _thumbnails = MutableStateFlow<List<Bitmap?>>(emptyList())
    val thumbnails: StateFlow<List<Bitmap?>> = _thumbnails.asStateFlow()

    private var positionJob: Job? = null
    private var thumbnailJob: Job? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) startPositionUpdates() else positionJob?.cancel()
        }

        override fun onPlayerError(error: PlaybackException) {
            val reason = when (error.errorCode) {
                PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
                PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
                PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
                -> VideoError.UNSUPPORTED
                else -> VideoError.OPEN_FAILED
            }
            _uiState.update { it.copy(error = reason, isPlaying = false) }
        }
    }

    init {
        player.addListener(playerListener)
        loadVideo()
    }

    private fun loadVideo() {
        viewModelScope.launch {
            when (val result = repository.loadVideoInfo(videoUri.toUri())) {
                is VideoLoadResult.Failure -> _uiState.update {
                    it.copy(isLoading = false, error = result.error)
                }
                is VideoLoadResult.Success -> onVideoLoaded(result.info)
            }
        }
    }

    private fun onVideoLoaded(info: VideoInfo) {
        val duration = info.durationMs
        val minLength = minOf(EditorUiState.MIN_TRIM_MS, duration)

        // Restore a previous trim and quality if Android recreated the app.
        val end = (savedState.get<Long>(KEY_END) ?: duration).coerceIn(minLength, duration)
        val start = (savedState.get<Long>(KEY_START) ?: 0L).coerceIn(0L, end - minLength)
        val quality = Quality.fromName(savedState.get<String>(KEY_QUALITY))
            ?.takeIf { it.isAvailableFor(info) }
            ?: Quality.defaultFor(info)

        _uiState.update {
            it.copy(
                isLoading = false,
                info = info,
                startMs = start,
                endMs = end,
                positionMs = start,
                quality = quality,
                estimatedBytes = SizeEstimator.estimateBytes(info, quality, end - start),
            )
        }

        player.setMediaItem(MediaItem.fromUri(videoUri))
        player.prepare()
        player.seekTo(start)
        loadThumbnails(info)
    }

    private fun loadThumbnails(info: VideoInfo) {
        thumbnailJob?.cancel()
        _thumbnails.value = List(THUMBNAIL_COUNT) { null }
        thumbnailJob = viewModelScope.launch {
            repository.thumbnails(videoUri.toUri(), info, THUMBNAIL_COUNT, THUMBNAIL_HEIGHT_PX)
                .collect { (index, bitmap) ->
                    _thumbnails.update { list -> list.toMutableList().also { it[index] = bitmap } }
                }
        }
    }

    fun togglePlayPause() {
        val state = _uiState.value
        if (state.info == null || state.error != null) return
        if (player.isPlaying) {
            player.pause()
        } else {
            // Always play inside the selected part. Start again from the beginning if we are
            // outside it or at its end.
            val position = player.currentPosition
            if (position < state.startMs || position >= state.endMs - END_TOLERANCE_MS) {
                player.seekTo(state.startMs)
            }
            player.play()
        }
    }

    fun pause() {
        player.pause()
    }

    /** Called when the user starts dragging a trim handle. */
    fun onTrimDragStarted() {
        player.pause()
    }

    fun onStartChanged(newStartMs: Long) {
        val state = _uiState.value
        val start = newStartMs.coerceIn(0L, state.endMs - state.minLengthMs)
        if (start == state.startMs) return
        savedState[KEY_START] = start
        player.seekTo(start)
        updateTrim(start = start, end = state.endMs, position = start)
    }

    fun onEndChanged(newEndMs: Long) {
        val state = _uiState.value
        val duration = state.info?.durationMs ?: return
        val end = newEndMs.coerceIn(state.startMs + state.minLengthMs, duration)
        if (end == state.endMs) return
        savedState[KEY_END] = end
        player.seekTo(end)
        updateTrim(start = state.startMs, end = end, position = end)
    }

    /** After dragging, park the playhead at the start so Play begins there. */
    fun onTrimDragEnded() {
        val start = _uiState.value.startMs
        player.seekTo(start)
        _uiState.update { it.copy(positionMs = start) }
    }

    /** Tapping the trim bar moves the playhead (kept inside the selected part). */
    fun seekTo(positionMs: Long) {
        val state = _uiState.value
        val position = positionMs.coerceIn(state.startMs, state.endMs)
        player.seekTo(position)
        _uiState.update { it.copy(positionMs = position) }
    }

    fun onQualitySelected(quality: Quality) {
        val info = _uiState.value.info ?: return
        if (!quality.isAvailableFor(info)) return
        savedState[KEY_QUALITY] = quality.name
        _uiState.update {
            it.copy(
                quality = quality,
                estimatedBytes = SizeEstimator.estimateBytes(info, quality, it.lengthMs),
            )
        }
    }

    /** Pauses playback and returns where to go next, or null if export is not possible yet. */
    fun exportRoute(): ExportRoute? {
        val state = _uiState.value
        if (!state.canExport) return null
        player.pause()
        return ExportRoute(
            videoUri = videoUri,
            startMs = state.startMs,
            endMs = state.endMs,
            quality = state.quality.name,
        )
    }

    private fun updateTrim(start: Long, end: Long, position: Long) {
        _uiState.update {
            val info = it.info ?: return@update it
            it.copy(
                startMs = start,
                endMs = end,
                positionMs = position,
                estimatedBytes = SizeEstimator.estimateBytes(info, it.quality, end - start),
            )
        }
    }

    /** While playing, moves the playhead and stops at the trim end. */
    private fun startPositionUpdates() {
        positionJob?.cancel()
        positionJob = viewModelScope.launch {
            while (isActive) {
                val state = _uiState.value
                val position = player.currentPosition
                if (position >= state.endMs) {
                    player.pause()
                    player.seekTo(state.startMs)
                    _uiState.update { it.copy(positionMs = state.startMs) }
                    break
                }
                _uiState.update { it.copy(positionMs = position) }
                delay(POSITION_UPDATE_MS)
            }
        }
    }

    override fun onCleared() {
        positionJob?.cancel()
        thumbnailJob?.cancel()
        player.removeListener(playerListener)
        player.release()
        super.onCleared()
    }

    companion object {
        private const val KEY_START = "trim_start_ms"
        private const val KEY_END = "trim_end_ms"
        private const val KEY_QUALITY = "quality"
        private const val THUMBNAIL_COUNT = 8
        private const val THUMBNAIL_HEIGHT_PX = 160
        private const val POSITION_UPDATE_MS = 33L
        private const val END_TOLERANCE_MS = 100L

        val Factory = viewModelFactory {
            initializer {
                EditorViewModel(
                    application = checkNotNull(this[APPLICATION_KEY]),
                    savedState = createSavedStateHandle(),
                )
            }
        }
    }
}
