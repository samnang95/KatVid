package com.yourname.katvid.data

/**
 * Guesses the exported file size from bitrate × length.
 * It is only an estimate: encoders use fewer bits for simple scenes and more for busy ones.
 */
object SizeEstimator {

    /** MP4 adds a little extra data (headers and index), about 2%. */
    private const val CONTAINER_OVERHEAD = 1.02

    fun estimateBytes(info: VideoInfo, quality: Quality, lengthMs: Long): Long {
        if (lengthMs <= 0L) return 0L
        val spec = OutputSpec.create(info, quality)
        val bitsPerSecond = spec.videoBitrate.toLong() + spec.audioBitrate.toLong()
        val bytes = bitsPerSecond * lengthMs / 8_000.0
        return (bytes * CONTAINER_OVERHEAD).toLong()
    }
}
