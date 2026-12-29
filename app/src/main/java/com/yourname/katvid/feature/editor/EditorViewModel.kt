package com.yourname.katvid.feature.editor

import android.graphics.Bitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.navigation.toRoute
import com.yourname.katvid.core.mvi.MviViewModel
import com.yourname.katvid.core.navigation.EditorRoute
import com.yourname.katvid.core.navigation.ExportRoute
import com.yourname.katvid.di.appContainer
import com.yourname.katvid.domain.model.Quality
import com.yourname.katvid.domain.model.VideoError
import com.yourname.katvid.domain.model.VideoInfo
import com.yourname.katvid.domain.model.VideoLoadResult
import com.yourname.katvid.domain.usecase.EstimateOutputSizeUseCase
import com.yourname.katvid.domain.usecase.GetThumbnailsUseCase
import com.yourname.katvid.domain.usecase.LoadVideoInfoUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Holds the Editor's state and the video player.
 *
 * Because a ViewModel lives through screen rotation, the player keeps playing from the same
 * spot when the phone turns. The trim range and quality are also kept in [SavedStateHandle],
 * so they come back even if Android closes the app in the background.
 * The player is released in [onCleared], when the user leaves the Editor.
 */
class EditorViewModel(
    private val savedState: SavedStateHandle,
    val player: ExoPlayer,
    private val loadVideoInfo: LoadVideoInfoUseCase,
    private val getThumbnails: GetThumbnailsUseCase,
    private val estimateOutputSize: EstimateOutputSizeUseCase,
) : MviViewModel<EditorState, EditorIntent, EditorEffect>(EditorState()) {

    private val videoUri = savedState.toRoute<EditorRoute>().videoUri

    private var positionJob: Job? = null
    private var thumbnailJob: Job? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            setState { copy(isPlaying = isPlaying) }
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
            setState { copy(error = reason, isPlaying = false) }
        }
    }

    init {
        player.addListener(playerListener)
        loadVideo()
    }

    private fun loadVideo() {
        viewModelScope.launch {
            when (val result = loadVideoInfo(videoUri)) {
                is VideoLoadResult.Failure -> setState {
                    copy(isLoading = false, error = result.error)
                }
                is VideoLoadResult.Success -> onVideoLoaded(result.info)
            }
        }
    }

    private fun onVideoLoaded(info: VideoInfo) {
        val duration = info.durationMs
        val minLength = minOf(EditorState.MIN_TRIM_MS, duration)

        // Restore a previous trim and quality if Android recreated the app.
        val end = (savedState.get<Long>(KEY_END) ?: duration).coerceIn(minLength, duration)
        val start = (savedState.get<Long>(KEY_START) ?: 0L).coerceIn(0L, end - minLength)
        val quality = Quality.fromName(savedState.get<String>(KEY_QUALITY))
            ?.takeIf { it.isAvailableFor(info) }
            ?: Quality.defaultFor(info)

        setState {
            copy(
                isLoading = false,
                info = info,
                startMs = start,
                endMs = end,
                positionMs = start,
                quality = quality,
                estimatedBytes = estimateOutputSize(info, quality, end - start),
            )
        }

        player.setMediaItem(MediaItem.fromUri(videoUri))
        player.prepare()
        player.seekTo(start)
        loadThumbnails(info)
    }

    private fun loadThumbnails(info: VideoInfo) {
        thumbnailJob?.cancel()
        setState { copy(thumbnails = List(THUMBNAIL_COUNT) { null }) }
        thumbnailJob = viewModelScope.launch {
            getThumbnails(videoUri, info, THUMBNAIL_COUNT, THUMBNAIL_HEIGHT_PX)
                .map { it.index to Bitmap.createBitmap(it.pixels, it.width, it.height, Bitmap.Config.ARGB_8888) }
                .flowOn(Dispatchers.Default)
                .collect { (index, bitmap) ->
                    setState { copy(thumbnails = thumbnails.toMutableList().also { it[index] = bitmap }) }
                }
        }
    }

    override fun onIntent(intent: EditorIntent) {
        when (intent) {
            EditorIntent.BackClicked -> sendEffect(EditorEffect.GoBack)
            EditorIntent.PlayPauseClicked -> togglePlayPause()
            EditorIntent.ScreenStopped, EditorIntent.TrimDragStarted -> player.pause()
            is EditorIntent.StartChanged -> onStartChanged(intent.ms)
            is EditorIntent.EndChanged -> onEndChanged(intent.ms)
            EditorIntent.TrimDragEnded -> onTrimDragEnded()
            is EditorIntent.SeekTo -> seekTo(intent.ms)
            is EditorIntent.QualitySelected -> onQualitySelected(intent.quality)
            EditorIntent.ExportClicked -> openExport()
        }
    }

    private fun togglePlayPause() {
        val state = currentState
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

    private fun onStartChanged(newStartMs: Long) {
        val state = currentState
        val start = newStartMs.coerceIn(0L, state.endMs - state.minLengthMs)
        if (start == state.startMs) return
        savedState[KEY_START] = start
        player.seekTo(start)
        updateTrim(start = start, end = state.endMs, position = start)
    }

    private fun onEndChanged(newEndMs: Long) {
        val state = currentState
        val duration = state.info?.durationMs ?: return
        val end = newEndMs.coerceIn(state.startMs + state.minLengthMs, duration)
        if (end == state.endMs) return
        savedState[KEY_END] = end
        player.seekTo(end)
        updateTrim(start = state.startMs, end = end, position = end)
    }

    /** After dragging, park the playhead at the start so Play begins there. */
    private fun onTrimDragEnded() {
        val start = currentState.startMs
        player.seekTo(start)
        setState { copy(positionMs = start) }
    }

    /** Tapping the trim bar moves the playhead (kept inside the selected part). */
    private fun seekTo(positionMs: Long) {
        val state = currentState
        val position = positionMs.coerceIn(state.startMs, state.endMs)
        player.seekTo(position)
        setState { copy(positionMs = position) }
    }

    private fun onQualitySelected(quality: Quality) {
        val info = currentState.info ?: return
        if (!quality.isAvailableFor(info)) return
        savedState[KEY_QUALITY] = quality.name
        setState {
            copy(
                quality = quality,
                estimatedBytes = estimateOutputSize(info, quality, lengthMs),
            )
        }
    }

    /** Pauses playback and opens the Export screen, if export is possible. */
    private fun openExport() {
        val state = currentState
        if (!state.canExport) return
        player.pause()
        val route = ExportRoute(
            videoUri = videoUri,
            startMs = state.startMs,
            endMs = state.endMs,
            quality = state.quality.name,
        )
        sendEffect(EditorEffect.OpenExport(route))
    }

    private fun updateTrim(start: Long, end: Long, position: Long) {
        setState {
            val info = info ?: return@setState this
            copy(
                startMs = start,
                endMs = end,
                positionMs = position,
                estimatedBytes = estimateOutputSize(info, quality, end - start),
            )
        }
    }

    /** While playing, moves the playhead and stops at the trim end. */
    private fun startPositionUpdates() {
        positionJob?.cancel()
        positionJob = viewModelScope.launch {
            while (isActive) {
                val state = currentState
                val position = player.currentPosition
                if (position >= state.endMs) {
                    player.pause()
                    player.seekTo(state.startMs)
                    setState { copy(positionMs = state.startMs) }
                    break
                }
                setState { copy(positionMs = position) }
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
                    savedState = createSavedStateHandle(),
                    player = appContainer.createPlayer(),
                    loadVideoInfo = appContainer.loadVideoInfo,
                    getThumbnails = appContainer.getThumbnails,
                    estimateOutputSize = appContainer.estimateOutputSize,
                )
            }
        }
    }
}
