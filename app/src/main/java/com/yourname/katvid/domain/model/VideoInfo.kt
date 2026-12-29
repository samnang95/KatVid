package com.yourname.katvid.domain.model

import kotlin.math.min

/**
 * Facts about the picked video.
 * [width] and [height] are as the video is shown on screen (rotation already applied).
 */
data class VideoInfo(
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    /** Total bitrate in bits per second, or 0 when the file does not say. */
    val bitrate: Int,
    val hasAudio: Boolean,
    val frameRate: Float,
) {
    /** The smaller side. "720p" means this side is 720 pixels. */
    val shortSide: Int get() = min(width, height)
}

/** Why a video cannot be used. */
enum class VideoError {
    /** The file could not be read (damaged, deleted, or not a real video). */
    OPEN_FAILED,

    /** The file has no video track, for example an audio-only file. */
    NO_VIDEO_TRACK,

    /** This phone has no decoder for this video format or size. */
    UNSUPPORTED,
}

sealed interface VideoLoadResult {
    data class Success(val info: VideoInfo) : VideoLoadResult
    data class Failure(val error: VideoError) : VideoLoadResult
}
