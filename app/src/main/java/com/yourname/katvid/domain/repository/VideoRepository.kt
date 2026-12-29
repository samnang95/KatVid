package com.yourname.katvid.domain.repository

import com.yourname.katvid.domain.model.VideoInfo
import com.yourname.katvid.domain.model.VideoLoadResult
import com.yourname.katvid.domain.model.VideoThumbnail
import kotlinx.coroutines.flow.Flow

/** Reads facts and thumbnails from a video the user picked. */
interface VideoRepository {
    suspend fun loadVideoInfo(videoUri: String): VideoLoadResult

    fun thumbnails(videoUri: String, info: VideoInfo, count: Int, heightPx: Int): Flow<VideoThumbnail>
}
