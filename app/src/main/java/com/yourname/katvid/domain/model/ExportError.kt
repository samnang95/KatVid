package com.yourname.katvid.domain.model

/** Why an export did not finish. */
enum class ExportError {
    /** Not enough free space for the temporary file or the saved video. */
    LOW_STORAGE,

    /** The phone's encoder cannot make H.264 at this size or bitrate. */
    ENCODER,

    /** The phone cannot decode the source video. */
    UNSUPPORTED,

    /** The source video can no longer be read. */
    OPEN_FAILED,

    /** Copying into Movies/KatVid failed. */
    SAVE_FAILED,

    /** Any other export problem. */
    EXPORT_FAILED,
}

/** Thrown by [VideoExporter] and [MediaStoreSaver] with a reason we can show to the user. */
class ExportFailure(val error: ExportError, cause: Throwable? = null) : Exception(error.name, cause)

/** True if this error (or anything that caused it) means the disk is full. */
internal fun Throwable.isOutOfSpace(): Boolean {
    var current: Throwable? = this
    while (current != null) {
        val message = current.message.orEmpty()
        if ("ENOSPC" in message || "No space left" in message) return true
        current = current.cause
    }
    return false
}
