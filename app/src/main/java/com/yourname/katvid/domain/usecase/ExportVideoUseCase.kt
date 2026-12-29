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
import com.yourname.katvid.domain.model.isOutOfSpace
import com.yourname.katvid.domain.repository.ExportStorage
import com.yourname.katvid.domain.repository.VideoExporter
import com.yourname.katvid.domain.repository.VideoRepository
import com.yourname.katvid.domain.repository.VideoSaver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow

/**
 * Runs one export: check permission → read the video → check space → export → save.
 *
 * Cancelling the flow stops the export. The temporary file is always deleted: after saving,
 * on failure and on Cancel.
 */
class ExportVideoUseCase(
    private val repository: VideoRepository,
    private val exporter: VideoExporter,
    private val saver: VideoSaver,
    private val storage: ExportStorage,
    private val estimateOutputSize: EstimateOutputSizeUseCase,
) {
    operator fun invoke(
        videoUri: String,
        startMs: Long,
        endMs: Long,
        qualityName: String,
    ): Flow<ExportProgress> = channelFlow {
        if (saver.needsPermission()) {
            send(ExportProgress.NeedsPermission)
            return@channelFlow
        }
        send(ExportProgress.Preparing)
        storage.clearTempFiles()

        val info = when (val result = repository.loadVideoInfo(videoUri)) {
            is VideoLoadResult.Success -> result.info
            is VideoLoadResult.Failure -> {
                val error = if (result.error == VideoError.OPEN_FAILED) ExportError.OPEN_FAILED else ExportError.UNSUPPORTED
                send(ExportProgress.Failed(error))
                return@channelFlow
            }
        }

        val request = createRequest(videoUri, startMs, endMs, qualityName, info)
        val estimate = estimateOutputSize(info, request.quality, request.endMs - request.startMs)
        val missingBytes = storage.missingSpaceFor(estimate)
        if (missingBytes != null) {
            send(ExportProgress.Failed(ExportError.LOW_STORAGE, missingBytes))
            return@channelFlow
        }

        val last = try {
            ExportProgress.Done(exportAndSave(request), info.sizeBytes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val error = when {
                e is ExportFailure -> e.error
                e.isOutOfSpace() -> ExportError.LOW_STORAGE
                else -> ExportError.EXPORT_FAILED
            }
            ExportProgress.Failed(error, if (error == ExportError.LOW_STORAGE) estimate * 2 else 0L)
        }
        send(last)
    }

    private fun createRequest(
        videoUri: String,
        startMs: Long,
        endMs: Long,
        qualityName: String,
        info: VideoInfo,
    ): ExportRequest {
        val end = endMs.coerceIn(1L, info.durationMs)
        return ExportRequest(
            sourceUri = videoUri,
            startMs = startMs.coerceIn(0L, end - 1),
            endMs = end,
            info = info,
            quality = Quality.fromName(qualityName)?.takeIf { it.isAvailableFor(info) } ?: Quality.ORIGINAL,
        )
    }

    private suspend fun ProducerScope<ExportProgress>.exportAndSave(request: ExportRequest): SavedVideo {
        val tempFile = storage.createTempFile()
        try {
            send(ExportProgress.Exporting(0))
            // A skipped percentage does not matter, so never make the exporter wait.
            exporter.export(request, tempFile) { percent -> trySend(ExportProgress.Exporting(percent)) }
            send(ExportProgress.Saving)
            return saver.save(tempFile)
        } finally {
            tempFile.delete()
        }
    }
}
