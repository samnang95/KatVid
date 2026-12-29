package com.yourname.katvid.data.storage

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.yourname.katvid.domain.model.ExportError
import com.yourname.katvid.domain.model.ExportFailure
import com.yourname.katvid.domain.model.SavedVideo
import com.yourname.katvid.domain.model.isOutOfSpace
import com.yourname.katvid.domain.repository.VideoSaver
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Copies a finished MP4 into the shared Movies/KatVid folder so it shows up in Gallery.
 *
 * - Android 10+: uses MediaStore with RELATIVE_PATH. No permission needed.
 * - Android 8 and 9: MediaStore has no RELATIVE_PATH there, so we write the file into
 *   Movies/KatVid ourselves (needs WRITE_EXTERNAL_STORAGE) and then register it in MediaStore.
 *
 * If anything fails or is cancelled, the half-written file is removed.
 */
class MediaStoreVideoSaver(context: Context) : VideoSaver {

    private val appContext = context.applicationContext
    private val resolver get() = appContext.contentResolver

    override fun needsPermission(): Boolean =
        Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) != PackageManager.PERMISSION_GRANTED

    override suspend fun save(source: File): SavedVideo = withContext(Dispatchers.IO) {
        val name = "KatVid_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.mp4"
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) saveScoped(source, name) else saveLegacy(source, name)
        } catch (e: ExportFailure) {
            throw e
        } catch (e: IOException) {
            throw ExportFailure(if (e.isOutOfSpace()) ExportError.LOW_STORAGE else ExportError.SAVE_FAILED, e)
        } catch (e: SecurityException) {
            throw ExportFailure(ExportError.SAVE_FAILED, e)
        } catch (e: IllegalStateException) {
            throw ExportFailure(ExportError.SAVE_FAILED, e)
        } catch (e: IllegalArgumentException) {
            throw ExportFailure(ExportError.SAVE_FAILED, e)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private suspend fun saveScoped(source: File, name: String): SavedVideo {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, MIME_MP4)
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/$FOLDER")
            // Hidden from other apps until the copy is finished.
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: throw IOException("MediaStore insert failed")

        try {
            val out = resolver.openOutputStream(uri) ?: throw IOException("Cannot open output")
            out.use { output -> source.inputStream().use { input -> copy(input, output) } }

            val done = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
            return SavedVideo(uri.toString(), source.length())
        } catch (t: Throwable) {
            // Remove the unfinished entry (also on Cancel).
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    }

    @Suppress("DEPRECATION") // DATA and getExternalStoragePublicDirectory are the correct API on Android 8–9.
    private suspend fun saveLegacy(source: File, name: String): SavedVideo {
        val moviesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
        val folder = File(moviesDir, FOLDER)
        if (!folder.exists() && !folder.mkdirs()) throw IOException("Cannot create $folder")
        val target = File(folder, name)

        try {
            source.inputStream().use { input -> target.outputStream().use { output -> copy(input, output) } }

            val now = System.currentTimeMillis() / 1000
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DATA, target.absolutePath)
                put(MediaStore.Video.Media.DISPLAY_NAME, name)
                put(MediaStore.Video.Media.TITLE, name.removeSuffix(".mp4"))
                put(MediaStore.Video.Media.MIME_TYPE, MIME_MP4)
                put(MediaStore.Video.Media.SIZE, target.length())
                put(MediaStore.Video.Media.DATE_ADDED, now)
                put(MediaStore.Video.Media.DATE_MODIFIED, now)
            }
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("MediaStore insert failed")
            return SavedVideo(uri.toString(), target.length())
        } catch (t: Throwable) {
            target.delete()
            throw t
        }
    }

    /** Copies in chunks and stops quickly if the user cancels. */
    private suspend fun copy(input: InputStream, output: OutputStream) {
        val buffer = ByteArray(BUFFER_SIZE)
        while (true) {
            currentCoroutineContext().ensureActive()
            val read = input.read(buffer)
            if (read < 0) break
            output.write(buffer, 0, read)
        }
        output.flush()
    }

    private companion object {
        const val FOLDER = "KatVid"
        const val MIME_MP4 = "video/mp4"
        const val BUFFER_SIZE = 256 * 1024
    }
}
