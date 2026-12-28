package com.yourname.katvid.data

import android.content.Context
import android.os.Environment
import android.os.StatFs
import java.io.File

/**
 * Checks there is room before exporting.
 * We need space twice: once for the temporary file in the app cache, and once for the copy
 * in Movies/KatVid (the temporary file is deleted after copying).
 */
class StorageChecker(context: Context) {

    private val appContext = context.applicationContext

    /** Returns the number of bytes needed if there is not enough space, or null if all is fine. */
    fun missingSpaceFor(estimatedBytes: Long): Long? {
        // Estimates can be low, so add 25% plus a fixed safety margin.
        val needed = (estimatedBytes * 1.25).toLong() + SAFETY_MARGIN_BYTES
        val cacheFree = freeBytes(appContext.cacheDir)
        val sharedFree = freeBytes(Environment.getExternalStorageDirectory())

        // On most phones the shared storage lives on the same disk as the app's cache.
        val sameDisk = Environment.isExternalStorageEmulated()
        val enough = if (sameDisk) {
            minOf(cacheFree, sharedFree) >= needed * 2
        } else {
            cacheFree >= needed && sharedFree >= needed
        }
        return if (enough) null else if (sameDisk) needed * 2 else needed
    }

    private fun freeBytes(dir: File): Long =
        runCatching { StatFs(dir.absolutePath).availableBytes }.getOrDefault(Long.MAX_VALUE)

    private companion object {
        const val SAFETY_MARGIN_BYTES = 50L * 1024 * 1024
    }
}
