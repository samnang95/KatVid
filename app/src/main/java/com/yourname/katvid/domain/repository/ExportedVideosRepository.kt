package com.yourname.katvid.domain.repository

import com.yourname.katvid.domain.model.ExportedVideo
import com.yourname.katvid.domain.model.VideoThumbnail

/** The videos in Movies/KatVid. */
interface ExportedVideosRepository {
    /** True if the user must allow storage access first (Android 8–9 only). */
    fun needsPermission(): Boolean

    /** Newest first. */
    suspend fun list(): List<ExportedVideo>

    /** One small picture of the video, or null if it cannot be read. */
    suspend fun thumbnail(uri: String): VideoThumbnail?
}
