package com.yourname.katvid.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.core.graphics.scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Reads facts and thumbnails from a video. All work runs off the main thread. */
class VideoRepository(context: Context) {

    private val appContext = context.applicationContext

    suspend fun loadVideoInfo(uri: Uri): VideoLoadResult = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            try {
                retriever.setDataSource(appContext, uri)
            } catch (e: RuntimeException) {
                return@withContext VideoLoadResult.Failure(VideoError.OPEN_FAILED)
            }

            fun meta(key: Int): String? = retriever.extractMetadata(key)

            if (meta(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) != "yes") {
                return@withContext VideoLoadResult.Failure(VideoError.NO_VIDEO_TRACK)
            }

            val durationMs = meta(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val codedWidth = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val codedHeight = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rotation = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (durationMs <= 0L || codedWidth <= 0 || codedHeight <= 0) {
                return@withContext VideoLoadResult.Failure(VideoError.OPEN_FAILED)
            }

            val tracks = readTracks(uri)
            val videoMime = tracks?.videoMime
            if (videoMime != null && !hasDecoder(videoMime, codedWidth, codedHeight)) {
                return@withContext VideoLoadResult.Failure(VideoError.UNSUPPORTED)
            }

            val sideways = rotation == 90 || rotation == 270
            val info = VideoInfo(
                durationMs = durationMs,
                width = if (sideways) codedHeight else codedWidth,
                height = if (sideways) codedWidth else codedHeight,
                sizeBytes = querySize(uri),
                bitrate = meta(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() ?: 0,
                hasAudio = tracks?.hasAudio
                    ?: (meta(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"),
                frameRate = tracks?.frameRate ?: DEFAULT_FRAME_RATE,
            )
            VideoLoadResult.Success(info)
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Makes [count] evenly spaced thumbnails, each about [heightPx] tall.
     * Emits (index, bitmap) as each one is ready so the trim bar fills in gradually.
     */
    fun thumbnails(
        uri: Uri,
        info: VideoInfo,
        count: Int,
        heightPx: Int,
    ): Flow<Pair<Int, Bitmap>> = flow {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(appContext, uri)
            val widthPx = (heightPx * info.width / info.height.toFloat()).roundToInt().coerceAtLeast(1)
            for (index in 0 until count) {
                currentCoroutineContext().ensureActive()
                val timeUs = ((index + 0.5) * info.durationMs / count * 1000).toLong()
                val frame = frameAt(retriever, timeUs, widthPx, heightPx) ?: continue
                emit(index to frame)
            }
        } catch (e: RuntimeException) {
            // Thumbnails are only decoration. If they fail, the trim bar shows plain tiles.
        } finally {
            runCatching { retriever.release() }
        }
    }.flowOn(Dispatchers.IO)

    private fun frameAt(
        retriever: MediaMetadataRetriever,
        timeUs: Long,
        widthPx: Int,
        heightPx: Int,
    ): Bitmap? {
        val option = MediaMetadataRetriever.OPTION_CLOSEST_SYNC
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            retriever.getScaledFrameAtTime(timeUs, option, widthPx, heightPx)
        } else {
            val full = retriever.getFrameAtTime(timeUs, option) ?: return null
            val scaled = full.scale(widthPx, heightPx)
            if (scaled !== full) full.recycle()
            scaled
        }
    }

    private data class TrackFacts(val videoMime: String?, val hasAudio: Boolean, val frameRate: Float)

    /** Looks inside the file's tracks for the video format, frame rate and whether there is sound. */
    private fun readTracks(uri: Uri): TrackFacts? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(appContext, uri, null)
            var videoMime: String? = null
            var hasAudio = false
            var frameRate = DEFAULT_FRAME_RATE
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                when {
                    mime.startsWith("video/") && videoMime == null -> {
                        videoMime = mime
                        if (format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                            frameRate = runCatching { format.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }
                                .recoverCatching { format.getFloat(MediaFormat.KEY_FRAME_RATE) }
                                .getOrDefault(DEFAULT_FRAME_RATE)
                        }
                    }
                    mime.startsWith("audio/") -> hasAudio = true
                }
            }
            TrackFacts(videoMime, hasAudio, frameRate.takeIf { it > 0f } ?: DEFAULT_FRAME_RATE)
        } catch (e: Exception) {
            null
        } finally {
            extractor.release()
        }
    }

    /** True if the phone has a video decoder for this format at this size (either way round). */
    private fun hasDecoder(mime: String, width: Int, height: Int): Boolean {
        val codecs = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        return codecs.any { codec ->
            if (codec.isEncoder) return@any false
            val type = codec.supportedTypes.firstOrNull { it.equals(mime, ignoreCase = true) }
                ?: return@any false
            val video = runCatching { codec.getCapabilitiesForType(type).videoCapabilities }.getOrNull()
                ?: return@any true
            video.isSizeSupported(width, height) || video.isSizeSupported(height, width)
        }
    }

    /** File size in bytes, or 0 if unknown. */
    private fun querySize(uri: Uri): Long {
        val resolver = appContext.contentResolver
        val fromQuery = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                val column = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (column >= 0 && cursor.moveToFirst() && !cursor.isNull(column)) cursor.getLong(column) else null
            }
        }.getOrNull()
        if (fromQuery != null && fromQuery > 0) return fromQuery

        return runCatching {
            resolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
        }.getOrNull()?.takeIf { it > 0 } ?: 0L
    }

    private companion object {
        const val DEFAULT_FRAME_RATE = 30f
    }
}
