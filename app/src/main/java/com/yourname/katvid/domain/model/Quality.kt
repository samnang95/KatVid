package com.yourname.katvid.domain.model

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Output quality choices. [shortSide] is the target size of the video's smaller side
 * (null = keep the original). [targetBitrate] is the video bitrate we aim for at 30 fps.
 */
enum class Quality(val shortSide: Int?, val targetBitrate: Int) {
    ORIGINAL(shortSide = null, targetBitrate = 0),
    P1080(shortSide = 1080, targetBitrate = 6_000_000),
    P720(shortSide = 720, targetBitrate = 3_000_000),
    P480(shortSide = 480, targetBitrate = 1_200_000);

    /** A quality is only allowed if it does not make the video bigger than the original. */
    fun isAvailableFor(info: VideoInfo): Boolean = shortSide == null || shortSide <= info.shortSide

    companion object {
        /** A good starting choice: 720p if possible, otherwise the next smaller, otherwise Original. */
        fun defaultFor(info: VideoInfo): Quality =
            listOf(P720, P480).firstOrNull { it.isAvailableFor(info) } ?: ORIGINAL

        fun fromName(name: String?): Quality? = entries.firstOrNull { it.name == name }
    }
}

/** The exact size and bitrates the export will use. Shared by the size estimate and the exporter. */
data class OutputSpec(
    val width: Int,
    val height: Int,
    val videoBitrate: Int,
    /** 0 when the video has no sound. */
    val audioBitrate: Int,
) {
    companion object {
        const val AUDIO_BITRATE = 128_000
        private const val MIN_VIDEO_BITRATE = 500_000
        private const val MAX_VIDEO_BITRATE = 40_000_000

        fun create(info: VideoInfo, quality: Quality): OutputSpec {
            val audioBitrate = if (info.hasAudio) AUDIO_BITRATE else 0
            val sourceVideoBitrate = sourceVideoBitrate(info)

            // Never upscale: if the quality is bigger than the video, treat it as Original.
            val target = quality.shortSide?.takeIf { it < info.shortSide }
            return if (target == null) {
                OutputSpec(
                    width = even(info.width),
                    height = even(info.height),
                    videoBitrate = sourceVideoBitrate.coerceIn(MIN_VIDEO_BITRATE, MAX_VIDEO_BITRATE),
                    audioBitrate = audioBitrate,
                )
            } else {
                val scale = target / info.shortSide.toFloat()
                // Smooth high-frame-rate video (e.g. 60 fps) needs more bits to look as good.
                val fpsFactor = if (info.frameRate > 40f) 1.5f else 1f
                val wanted = (quality.targetBitrate * fpsFactor).roundToInt()
                OutputSpec(
                    width = even((info.width * scale).roundToInt()),
                    height = even((info.height * scale).roundToInt()),
                    // Compressing should never make the bitrate higher than the source.
                    videoBitrate = max(MIN_VIDEO_BITRATE, min(wanted, sourceVideoBitrate)),
                    audioBitrate = audioBitrate,
                )
            }
        }

        /** Best guess of the original video-only bitrate. */
        private fun sourceVideoBitrate(info: VideoInfo): Int {
            val total = if (info.bitrate > 0) {
                info.bitrate.toLong()
            } else if (info.sizeBytes > 0 && info.durationMs > 0) {
                info.sizeBytes * 8_000 / info.durationMs
            } else {
                Quality.P1080.targetBitrate.toLong()
            }
            val audio = if (info.hasAudio) AUDIO_BITRATE else 0
            return (total - audio).coerceIn(MIN_VIDEO_BITRATE.toLong(), Int.MAX_VALUE.toLong()).toInt()
        }

        /** Video encoders need even width and height. */
        private fun even(value: Int): Int = max(2, value - value % 2)
    }
}
