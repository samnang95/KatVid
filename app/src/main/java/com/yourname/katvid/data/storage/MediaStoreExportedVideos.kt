package com.yourname.katvid.data.storage

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.core.graphics.scale
import androidx.core.net.toUri
import com.yourname.katvid.domain.model.ExportedVideo
import com.yourname.katvid.domain.model.VideoThumbnail
import com.yourname.katvid.domain.repository.ExportedVideosRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lists the videos in Movies/KatVid.
 *
 * On Android 10+ no permission is needed, but Android then only shows the videos this install
 * of KatVid saved itself. Android 8 and 9 need the storage permission.
 */
class MediaStoreExportedVideos(context: Context) : ExportedVideosRepository {

    private val appContext = context.applicationContext

    override fun needsPermission(): Boolean =
        Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) != PackageManager.PERMISSION_GRANTED

    @Suppress("DEPRECATION") // DATA is the only folder column on Android 8–9.
    override suspend fun list(): List<ExportedVideo> = withContext(Dispatchers.IO) {
        val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val columns = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DURATION,
        )
        val (selection, folder) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ?" to "Movies/KatVid/%"
        } else {
            "${MediaStore.Video.Media.DATA} LIKE ?" to "%/Movies/KatVid/%"
        }
        val order = "${MediaStore.Video.Media.DATE_ADDED} DESC"
        runCatching {
            appContext.contentResolver.query(collection, columns, selection, arrayOf(folder), order)?.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(
                            ExportedVideo(
                                uri = ContentUris.withAppendedId(collection, cursor.getLong(0)).toString(),
                                name = cursor.getString(1).orEmpty(),
                                sizeBytes = cursor.getLong(2),
                                durationMs = cursor.getLong(3),
                            ),
                        )
                    }
                }
            }
        }.getOrNull().orEmpty()
    }

    override suspend fun thumbnail(uri: String): VideoThumbnail? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(appContext, uri.toUri())
            retriever.getFrameAtTime(0)?.let { frame ->
                val width = (THUMBNAIL_HEIGHT_PX * frame.width / frame.height).coerceAtLeast(1)
                val small: Bitmap = frame.scale(width, THUMBNAIL_HEIGHT_PX)
                val pixels = IntArray(small.width * small.height)
                small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
                VideoThumbnail(0, small.width, small.height, pixels)
            }
        } catch (e: RuntimeException) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private companion object {
        const val THUMBNAIL_HEIGHT_PX = 160
    }
}
