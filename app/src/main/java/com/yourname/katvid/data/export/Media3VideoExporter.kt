package com.yourname.katvid.data.export

import android.content.Context
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.AudioEncoderSettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.yourname.katvid.domain.model.ExportError
import com.yourname.katvid.domain.model.ExportFailure
import com.yourname.katvid.domain.model.ExportRequest
import com.yourname.katvid.domain.model.OutputSpec
import com.yourname.katvid.domain.model.isOutOfSpace
import com.yourname.katvid.domain.repository.VideoExporter
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Trims and compresses a video with Media3 Transformer into an MP4 file
 * with H.264 video and AAC audio. Everything runs on the phone.
 */
@OptIn(UnstableApi::class)
class Media3VideoExporter(context: Context) : VideoExporter {

    private val appContext = context.applicationContext

    /**
     * Writes the result to [outputFile]. Calls [onProgress] with 0–100 while working.
     * Cancelling the coroutine stops the export.
     * Throws [ExportFailure] if the export fails. The caller deletes [outputFile] afterwards on failure.
     */
    override suspend fun export(
        request: ExportRequest,
        outputFile: File,
        onProgress: (Int) -> Unit,
    ) = withContext(Dispatchers.Main) {
        // Transformer must be created and used on a thread with a Looper. The main thread is fine:
        // the heavy work happens on Transformer's own background threads.
        coroutineScope {
            val spec = OutputSpec.create(request.info, request.quality)
            val result = CompletableDeferred<Unit>()

            val transformer = buildTransformer(spec, request.info.hasAudio, object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    result.complete(Unit)
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException,
                ) {
                    result.completeExceptionally(ExportFailure(mapError(exportException), exportException))
                }
            })

            transformer.start(buildComposition(request), outputFile.absolutePath)

            val progressJob = launch {
                val holder = ProgressHolder()
                while (isActive) {
                    if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress(holder.progress)
                    }
                    delay(PROGRESS_POLL_MS)
                }
            }

            try {
                result.await()
                onProgress(100)
            } finally {
                progressJob.cancel()
                // If we are leaving because of Cancel (or a crash), stop Transformer too.
                if (!result.isCompleted) {
                    withContext(NonCancellable) { transformer.cancel() }
                }
            }
        }
    }

    private fun buildComposition(request: ExportRequest): Composition {
        val items = listOf(buildMediaItem(request))
        val sequence = if (request.info.hasAudio) {
            EditedMediaItemSequence.withAudioAndVideoFrom(items)
        } else {
            EditedMediaItemSequence.withVideoFrom(items)
        }
        return Composition.Builder(sequence)
            .apply {
                // HDR video must become normal (SDR) video. Otherwise Transformer ignores our H.264
                // choice and writes H.265 on phones that can encode HDR. Needs Android 10+.
                // Normal videos are not affected.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
                }
            }
            .build()
    }

    private fun buildMediaItem(request: ExportRequest): EditedMediaItem {
        val mediaItem = MediaItem.Builder()
            .setUri(request.sourceUri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(request.startMs)
                    .setEndPositionMs(request.endMs)
                    .build(),
            )
            .build()

        // Only resize when the user picked a smaller quality. Original keeps the size.
        // createForShortSide works the same for portrait and landscape videos.
        val resize = request.quality.shortSide?.takeIf { it < request.info.shortSide }
        val videoEffects = if (resize != null) listOf(Presentation.createForShortSide(resize)) else emptyList()

        return EditedMediaItem.Builder(mediaItem)
            .setEffects(Effects(/* audioProcessors = */ emptyList(), videoEffects))
            // A video with no sound simply gets no audio track.
            .setRemoveAudio(!request.info.hasAudio)
            .build()
    }

    private fun buildTransformer(
        spec: OutputSpec,
        hasAudio: Boolean,
        listener: Transformer.Listener,
    ): Transformer {
        val encoderFactory = DefaultEncoderFactory.Builder(appContext)
            .setRequestedVideoEncoderSettings(
                VideoEncoderSettings.Builder().setBitrate(spec.videoBitrate).build(),
            )
            .apply {
                if (hasAudio) {
                    setRequestedAudioEncoderSettings(
                        AudioEncoderSettings.Builder().setBitrate(spec.audioBitrate).build(),
                    )
                }
            }
            // If the phone cannot do the exact settings, let it pick the closest it supports.
            .setEnableFallback(true)
            .build()

        return Transformer.Builder(appContext)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setEncoderFactory(encoderFactory)
            .addListener(listener)
            .build()
    }

    private fun mapError(e: ExportException): ExportError {
        if (e.isOutOfSpace()) return ExportError.LOW_STORAGE
        return when (e.errorCode) {
            ExportException.ERROR_CODE_ENCODER_INIT_FAILED,
            ExportException.ERROR_CODE_ENCODING_FAILED,
            ExportException.ERROR_CODE_ENCODING_FORMAT_UNSUPPORTED,
            -> ExportError.ENCODER

            ExportException.ERROR_CODE_DECODER_INIT_FAILED,
            ExportException.ERROR_CODE_DECODING_FAILED,
            ExportException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            -> ExportError.UNSUPPORTED

            ExportException.ERROR_CODE_IO_FILE_NOT_FOUND,
            ExportException.ERROR_CODE_IO_NO_PERMISSION,
            ExportException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
            -> ExportError.OPEN_FAILED

            else -> ExportError.EXPORT_FAILED
        }
    }

    private companion object {
        const val PROGRESS_POLL_MS = 200L
    }
}
