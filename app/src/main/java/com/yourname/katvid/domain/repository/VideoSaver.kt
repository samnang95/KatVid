package com.yourname.katvid.domain.repository

import com.yourname.katvid.domain.model.ExportFailure
import com.yourname.katvid.domain.model.SavedVideo
import java.io.File

/** Puts a finished video where other apps can see it. */
interface VideoSaver {
    /** True if the user must allow storage access first (Android 8–9 only). */
    fun needsPermission(): Boolean

    /** @throws ExportFailure if the video cannot be saved. */
    suspend fun save(source: File): SavedVideo
}
