package com.yourname.katvid.domain.model

import com.yourname.katvid.domain.usecase.EstimateOutputSizeUseCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OutputSpecTest {

    private fun video(
        width: Int = 1920,
        height: Int = 1080,
        bitrate: Int = 20_000_000,
        hasAudio: Boolean = true,
        frameRate: Float = 30f,
        sizeBytes: Long = 25_000_000,
    ) = VideoInfo(
        durationMs = 10_000,
        width = width,
        height = height,
        sizeBytes = sizeBytes,
        bitrate = bitrate,
        hasAudio = hasAudio,
        frameRate = frameRate,
    )

    @Test
    fun `qualities bigger than the video are not available`() {
        val info = video(width = 1280, height = 720)
        assertFalse(Quality.P1080.isAvailableFor(info))
        assertTrue(Quality.P720.isAvailableFor(info))
        assertTrue(Quality.P480.isAvailableFor(info))
        assertTrue(Quality.ORIGINAL.isAvailableFor(info))
    }

    @Test
    fun `default quality is the best one that fits`() {
        assertEquals(Quality.P720, Quality.defaultFor(video()))
        assertEquals(Quality.P480, Quality.defaultFor(video(width = 854, height = 480)))
        assertEquals(Quality.ORIGINAL, Quality.defaultFor(video(width = 426, height = 240)))
    }

    @Test
    fun `never upscales`() {
        val spec = OutputSpec.create(video(width = 640, height = 360), Quality.P1080)
        assertEquals(640, spec.width)
        assertEquals(360, spec.height)
    }

    @Test
    fun `scales landscape and portrait by the short side`() {
        val landscape = OutputSpec.create(video(), Quality.P720)
        assertEquals(1280 to 720, landscape.width to landscape.height)

        val portrait = OutputSpec.create(video(width = 1080, height = 1920), Quality.P720)
        assertEquals(720 to 1280, portrait.width to portrait.height)
    }

    @Test
    fun `output size is always even`() {
        val original = OutputSpec.create(video(width = 1281, height = 721), Quality.ORIGINAL)
        assertEquals(1280 to 720, original.width to original.height)

        val scaled = OutputSpec.create(video(), Quality.P480) // 853.3 wide before rounding
        assertEquals(0, scaled.width % 2)
        assertEquals(480, scaled.height)
    }

    @Test
    fun `bitrate is never higher than the source`() {
        val spec = OutputSpec.create(video(bitrate = 2_000_000), Quality.P720)
        assertEquals(2_000_000 - OutputSpec.AUDIO_BITRATE, spec.videoBitrate)
    }

    @Test
    fun `high frame rate gets more bits`() {
        val normal = OutputSpec.create(video(), Quality.P720)
        val smooth = OutputSpec.create(video(frameRate = 60f), Quality.P720)
        assertEquals(normal.videoBitrate * 3 / 2, smooth.videoBitrate)
    }

    @Test
    fun `unknown bitrate is worked out from the file size`() {
        // 2,500,000 bytes over 10 s = 2,000,000 bits per second.
        val spec = OutputSpec.create(video(bitrate = 0, sizeBytes = 2_500_000, hasAudio = false), Quality.ORIGINAL)
        assertEquals(2_000_000, spec.videoBitrate)
    }

    @Test
    fun `silent video has no audio bitrate`() {
        assertEquals(0, OutputSpec.create(video(hasAudio = false), Quality.P720).audioBitrate)
    }

    @Test
    fun `size estimate is bitrate times length plus overhead`() {
        // (3,000,000 + 128,000) bits x 10 s / 8 = 3,910,000 bytes, plus 2%.
        assertEquals(3_988_200L, EstimateOutputSizeUseCase()(video(), Quality.P720, 10_000))
        assertEquals(0L, EstimateOutputSizeUseCase()(video(), Quality.P720, 0))
    }
}
