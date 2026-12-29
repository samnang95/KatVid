package com.yourname.katvid.feature.editor

import android.graphics.Bitmap
import com.yourname.katvid.core.navigation.ExportRoute
import com.yourname.katvid.domain.model.Quality
import com.yourname.katvid.domain.model.VideoError
import com.yourname.katvid.domain.model.VideoInfo

/** Everything the Editor screen shows. */
data class EditorState(
    val isLoading: Boolean = true,
    val error: VideoError? = null,
    val info: VideoInfo? = null,
    val startMs: Long = 0L,
    val endMs: Long = 0L,
    val positionMs: Long = 0L,
    val isPlaying: Boolean = false,
    val quality: Quality = Quality.ORIGINAL,
    val estimatedBytes: Long = 0L,
    /** Null items are still loading. */
    val thumbnails: List<Bitmap?> = emptyList(),
) {
    val lengthMs: Long get() = endMs - startMs

    /** The shortest clip allowed: 1 second, or the whole video if it is shorter. */
    val minLengthMs: Long get() = minOf(MIN_TRIM_MS, info?.durationMs ?: MIN_TRIM_MS)

    val canExport: Boolean get() = info != null && error == null && lengthMs >= minLengthMs

    companion object {
        const val MIN_TRIM_MS = 1_000L
    }
}

sealed interface EditorIntent {
    data object BackClicked : EditorIntent
    data object PlayPauseClicked : EditorIntent

    /** The app went to the background. */
    data object ScreenStopped : EditorIntent
    data object TrimDragStarted : EditorIntent
    data class StartChanged(val ms: Long) : EditorIntent
    data class EndChanged(val ms: Long) : EditorIntent
    data object TrimDragEnded : EditorIntent
    data class SeekTo(val ms: Long) : EditorIntent
    data class QualitySelected(val quality: Quality) : EditorIntent
    data object ExportClicked : EditorIntent
}

sealed interface EditorEffect {
    data object GoBack : EditorEffect
    data class OpenExport(val route: ExportRoute) : EditorEffect
}
