package com.yourname.katvid

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.core.net.toUri
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/** The small generated clips in androidTest/assets. */
object TestVideos {
    /** 1280x720 H.264 with AAC sound, 4 seconds. */
    const val LANDSCAPE = "landscape_720p.mp4"

    /** 1280x720 H.264, no sound, 4 seconds. */
    const val SILENT = "silent_720p.mp4"

    /** 1280x720 HDR (HLG, 10-bit H.265), 2 seconds. */
    const val HDR = "hdr_hlg_720p.mp4"

    val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    /** Copies a clip into the app's cache and returns its address. */
    fun copyToCache(name: String): Uri {
        val target = File(File(context.cacheDir, "test_videos").apply { mkdirs() }, name)
        InstrumentationRegistry.getInstrumentation().context.assets.open(name).use { input ->
            target.outputStream().use { input.copyTo(it) }
        }
        return target.toUri()
    }

    fun deleteCopies() {
        File(context.cacheDir, "test_videos").deleteRecursively()
    }

    /** Reads the track formats of a finished video. */
    fun tracks(uri: Uri): List<MediaFormat> {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            List(extractor.trackCount) { extractor.getTrackFormat(it) }
        } finally {
            extractor.release()
        }
    }
}

fun List<MediaFormat>.ofType(prefix: String): MediaFormat? =
    firstOrNull { it.getString(MediaFormat.KEY_MIME).orEmpty().startsWith(prefix) }
