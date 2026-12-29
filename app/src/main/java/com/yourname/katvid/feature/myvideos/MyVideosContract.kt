package com.yourname.katvid.feature.myvideos

import com.yourname.katvid.domain.model.ExportedVideo
import com.yourname.katvid.domain.model.VideoThumbnail

data class MyVideosState(
    val isLoading: Boolean = true,
    /** Android 8–9 only. */
    val needsPermission: Boolean = false,
    val videos: List<ExportedVideo> = emptyList(),
    /** By video uri. Missing while loading. */
    val thumbnails: Map<String, VideoThumbnail> = emptyMap(),
)

sealed interface MyVideosIntent {
    /** The screen came to the front, so the list may have changed. */
    data object ScreenStarted : MyVideosIntent
    data object AllowClicked : MyVideosIntent
    data class PlayClicked(val uri: String) : MyVideosIntent
    data class ShareClicked(val uri: String) : MyVideosIntent
}

sealed interface MyVideosEffect {
    data object RequestStoragePermission : MyVideosEffect
    data class PlayVideo(val uri: String) : MyVideosEffect
    data class ShareVideo(val uri: String) : MyVideosEffect
}
