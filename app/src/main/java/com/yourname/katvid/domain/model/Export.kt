package com.yourname.katvid.domain.model

/** What to export. */
data class ExportRequest(
    val sourceUri: String,
    val startMs: Long,
    val endMs: Long,
    val info: VideoInfo,
    val quality: Quality,
)

/** The finished video in Movies/KatVid. */
data class SavedVideo(val uri: String, val sizeBytes: Long)

/** Each step of an export, in order. The last one is Done, Failed or NeedsPermission. */
sealed interface ExportProgress {
    /** Android 8–9 only: ask for storage permission, then start again. */
    data object NeedsPermission : ExportProgress
    data object Preparing : ExportProgress
    data class Exporting(val percent: Int) : ExportProgress
    data object Saving : ExportProgress
    data class Done(val video: SavedVideo, val originalBytes: Long) : ExportProgress

    /** [neededBytes] is only set for [ExportError.LOW_STORAGE]. */
    data class Failed(val error: ExportError, val neededBytes: Long = 0L) : ExportProgress
}
