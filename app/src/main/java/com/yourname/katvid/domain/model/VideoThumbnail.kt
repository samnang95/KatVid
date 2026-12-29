package com.yourname.katvid.domain.model

/** One small picture for the trim bar, as plain ARGB pixels (row by row). */
class VideoThumbnail(
    val index: Int,
    val width: Int,
    val height: Int,
    val pixels: IntArray,
)
