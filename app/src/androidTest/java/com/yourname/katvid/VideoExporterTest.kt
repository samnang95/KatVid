package com.yourname.katvid

import android.media.MediaFormat
import android.os.Build
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yourname.katvid.di.AppContainer
import com.yourname.katvid.domain.model.ExportRequest
import com.yourname.katvid.domain.model.Quality
import com.yourname.katvid.domain.model.VideoInfo
import com.yourname.katvid.domain.model.VideoLoadResult
import java.io.File
import kotlin.math.abs
import kotlin.math.min
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Runs real exports on the device and checks the finished files. */
@RunWith(AndroidJUnit4::class)
class VideoExporterTest {

    private val context = TestVideos.context
    private val container = AppContainer(context)
    private val output = File(context.cacheDir, "exporter_test.mp4")

    @After
    fun cleanUp() {
        output.delete()
        TestVideos.deleteCopies()
    }

    private fun load(name: String): VideoInfo = runBlocking {
        val result = container.videoRepository.loadVideoInfo(TestVideos.copyToCache(name).toString())
        assumeTrue("This device cannot decode $name", result is VideoLoadResult.Success)
        (result as VideoLoadResult.Success).info
    }

    private fun export(name: String, startMs: Long, endMs: Long, quality: Quality): VideoInfo = runBlocking {
        val info = load(name)
        val request = ExportRequest(TestVideos.copyToCache(name).toString(), startMs, endMs, info, quality)
        withTimeout(60_000) { container.videoExporter.export(request, output) {} }
        (container.videoRepository.loadVideoInfo(output.toUri().toString()) as VideoLoadResult.Success).info
    }

    @Test
    fun trimsAndShrinksToH264AndAac() {
        val result = export(TestVideos.LANDSCAPE, 1_000, 3_000, Quality.P480)

        val tracks = TestVideos.tracks(output.toUri())
        assertEquals(MediaFormat.MIMETYPE_VIDEO_AVC, tracks.ofType("video/")?.getString(MediaFormat.KEY_MIME))
        assertEquals(MediaFormat.MIMETYPE_AUDIO_AAC, tracks.ofType("audio/")?.getString(MediaFormat.KEY_MIME))
        assertEquals(480, min(result.width, result.height))
        assertTrue("Length was ${result.durationMs} ms", abs(result.durationMs - 2_000) < 200)
    }

    @Test
    fun originalKeepsTheSize() {
        val result = export(TestVideos.LANDSCAPE, 0, 2_000, Quality.ORIGINAL)
        assertEquals(1280 to 720, result.width to result.height)
    }

    @Test
    fun silentVideoExportsWithoutAudio() {
        val result = export(TestVideos.SILENT, 0, 2_000, Quality.P480)
        assertEquals(false, result.hasAudio)
        assertNull(TestVideos.tracks(output.toUri()).ofType("audio/"))
    }

    @Test
    fun hdrVideoBecomesNormalH264() {
        assumeTrue("HDR conversion needs Android 10+", Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        export(TestVideos.HDR, 0, 2_000, Quality.P480)

        val video = TestVideos.tracks(output.toUri()).ofType("video/")
        assertNotNull(video)
        assertEquals(MediaFormat.MIMETYPE_VIDEO_AVC, video!!.getString(MediaFormat.KEY_MIME))
        val transfer = if (video.containsKey(MediaFormat.KEY_COLOR_TRANSFER)) {
            video.getInteger(MediaFormat.KEY_COLOR_TRANSFER)
        } else {
            MediaFormat.COLOR_TRANSFER_SDR_VIDEO
        }
        assertEquals(MediaFormat.COLOR_TRANSFER_SDR_VIDEO, transfer)
    }
}
