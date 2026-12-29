package com.yourname.katvid.domain.usecase

import com.yourname.katvid.domain.model.ExportError
import com.yourname.katvid.domain.model.ExportFailure
import com.yourname.katvid.domain.model.ExportProgress
import com.yourname.katvid.domain.model.ExportRequest
import com.yourname.katvid.domain.model.Quality
import com.yourname.katvid.domain.model.SavedVideo
import com.yourname.katvid.domain.model.VideoError
import com.yourname.katvid.domain.model.VideoInfo
import com.yourname.katvid.domain.model.VideoLoadResult
import com.yourname.katvid.domain.model.VideoThumbnail
import com.yourname.katvid.domain.repository.ExportStorage
import com.yourname.katvid.domain.repository.VideoExporter
import com.yourname.katvid.domain.repository.VideoRepository
import com.yourname.katvid.domain.repository.VideoSaver
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

/** Runs on the computer: every phone part is replaced by a small fake. */
class ExportVideoUseCaseTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val info = VideoInfo(
        durationMs = 10_000,
        width = 1280,
        height = 720,
        sizeBytes = 5_000_000,
        bitrate = 4_000_000,
        hasAudio = true,
        frameRate = 30f,
    )

    private var loadResult: VideoLoadResult = VideoLoadResult.Success(info)
    private var permissionNeeded = false
    private var missingSpace: Long? = null
    private var onExport: suspend (onProgress: (Int) -> Unit) -> Unit = { it(50) }
    private var lastRequest: ExportRequest? = null
    private val tempFile by lazy { File(folder.root, "export.mp4") }

    private val useCase = ExportVideoUseCase(
        repository = object : VideoRepository {
            override suspend fun loadVideoInfo(videoUri: String) = loadResult
            override fun thumbnails(videoUri: String, info: VideoInfo, count: Int, heightPx: Int): Flow<VideoThumbnail> =
                emptyFlow()
        },
        exporter = object : VideoExporter {
            override suspend fun export(request: ExportRequest, outputFile: File, onProgress: (Int) -> Unit) {
                lastRequest = request
                outputFile.writeText("video")
                onExport(onProgress)
            }
        },
        saver = object : VideoSaver {
            override fun needsPermission() = permissionNeeded
            override suspend fun save(source: File) = SavedVideo("content://saved", source.length())
        },
        storage = object : ExportStorage {
            override fun createTempFile() = tempFile
            override fun clearTempFiles() = Unit
            override fun missingSpaceFor(estimatedBytes: Long) = missingSpace
        },
        estimateOutputSize = EstimateOutputSizeUseCase(),
    )

    private fun run(startMs: Long = 0, endMs: Long = 5_000, quality: String = "P480") = runBlocking {
        useCase("content://video", startMs, endMs, quality).toList()
    }

    @Test
    fun `reports every step in order and deletes the temporary file`() {
        assertEquals(
            listOf(
                ExportProgress.Preparing,
                ExportProgress.Exporting(0),
                ExportProgress.Exporting(50),
                ExportProgress.Saving,
                ExportProgress.Done(SavedVideo("content://saved", 5), originalBytes = 5_000_000),
            ),
            run(),
        )
        assertFalse(tempFile.exists())
    }

    @Test
    fun `stops first when permission is needed`() {
        permissionNeeded = true
        assertEquals(listOf(ExportProgress.NeedsPermission), run())
    }

    @Test
    fun `reports low storage before exporting`() {
        missingSpace = 123
        assertEquals(ExportProgress.Failed(ExportError.LOW_STORAGE, 123), run().last())
        assertEquals(null, lastRequest)
    }

    @Test
    fun `reports a video that cannot be read`() {
        loadResult = VideoLoadResult.Failure(VideoError.OPEN_FAILED)
        assertEquals(ExportProgress.Failed(ExportError.OPEN_FAILED), run().last())
        loadResult = VideoLoadResult.Failure(VideoError.UNSUPPORTED)
        assertEquals(ExportProgress.Failed(ExportError.UNSUPPORTED), run().last())
    }

    @Test
    fun `a failed export deletes the temporary file`() {
        onExport = { throw ExportFailure(ExportError.ENCODER) }
        assertEquals(ExportProgress.Failed(ExportError.ENCODER), run().last())
        assertFalse(tempFile.exists())
    }

    @Test
    fun `a full disk is reported as low storage`() {
        onExport = { throw IOException("write failed: ENOSPC") }
        assertEquals(ExportError.LOW_STORAGE, (run().last() as ExportProgress.Failed).error)
    }

    @Test
    fun `cancelling deletes the temporary file`() = runBlocking {
        onExport = { onProgress ->
            onProgress(10)
            awaitCancellation()
        }
        // first() cancels the flow at 10%, when the temporary file already exists.
        useCase("content://video", 0, 5_000, "P480").first {
            (it == ExportProgress.Exporting(10)).also { atTen -> if (atTen) assertTrue(tempFile.exists()) }
        }
        assertFalse(tempFile.exists())
    }

    @Test
    fun `keeps the trim inside the video and never upscales`() {
        run(startMs = -50, endMs = 99_000, quality = "P1080")
        val request = lastRequest!!
        assertEquals(0L to 10_000L, request.startMs to request.endMs)
        assertEquals(Quality.ORIGINAL, request.quality)
        assertTrue(request.info === info)
    }
}
