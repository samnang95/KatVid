package com.yourname.katvid.domain.usecase

import com.yourname.katvid.domain.model.OutputSpec
import com.yourname.katvid.domain.model.Quality
import com.yourname.katvid.domain.model.VideoInfo

/**
 * Guesses the exported file size from bitrate × length.
 * It is only an estimate: encoders use fewer bits for simple scenes and more for busy ones.
 */
class EstimateOutputSizeUseCase {

    operator fun invoke(info: VideoInfo, quality: Quality, lengthMs: Long): Long {
        if (lengthMs <= 0L) return 0L
        val spec = OutputSpec.create(info, quality)
        val bitsPerSecond = spec.videoBitrate.toLong() + spec.audioBitrate.toLong()
        val bytes = bitsPerSecond * lengthMs / 8_000.0
        return (bytes * CONTAINER_OVERHEAD).toLong()
    }

    private companion object {
        /** MP4 adds a little extra data (headers and index), about 2%. */
        const val CONTAINER_OVERHEAD = 1.02
    }
}
