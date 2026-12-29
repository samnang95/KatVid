package com.yourname.katvid.domain.model

/** A video KatVid saved earlier in Movies/KatVid. */
data class ExportedVideo(
    val uri: String,
    val name: String,
    val sizeBytes: Long,
    val durationMs: Long,
)
