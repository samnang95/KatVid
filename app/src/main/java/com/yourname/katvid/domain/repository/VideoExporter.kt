package com.yourname.katvid.domain.repository

import com.yourname.katvid.domain.model.ExportFailure
import com.yourname.katvid.domain.model.ExportRequest
import java.io.File

/** Trims and compresses a video. */
interface VideoExporter {
    /**
     * Writes an MP4 to [outputFile] and reports 0–100 to [onProgress].
     * Cancelling the coroutine stops the work.
     *
     * @throws ExportFailure if the export fails.
     */
    suspend fun export(request: ExportRequest, outputFile: File, onProgress: (Int) -> Unit)
}
