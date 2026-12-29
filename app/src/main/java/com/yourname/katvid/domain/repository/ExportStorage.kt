package com.yourname.katvid.domain.repository

import java.io.File

/** Temporary files and free space for exports. */
interface ExportStorage {
    fun createTempFile(): File

    /** Removes leftovers, for example if the app was closed in the middle of an export. */
    fun clearTempFiles()

    /** The number of bytes needed if there is not enough space, or null if all is fine. */
    fun missingSpaceFor(estimatedBytes: Long): Long?
}
