package com.yourname.katvid.core.util

import android.content.Context
import android.text.format.Formatter
import java.util.Locale

/** Small helpers that turn numbers into text people can read. */
object Formatters {

    /**
     * Formats milliseconds as "m:ss.t" (or "h:mm:ss.t" for long videos).
     * Example: 75_400 ms -> "1:15.4".
     */
    fun duration(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val tenths = (safe % 1000) / 100
        val totalSeconds = safe / 1000
        val seconds = totalSeconds % 60
        val minutes = (totalSeconds / 60) % 60
        val hours = totalSeconds / 3600
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d.%d", hours, minutes, seconds, tenths)
        } else {
            String.format(Locale.US, "%d:%02d.%d", minutes, seconds, tenths)
        }
    }

    /** Formats a byte count using the phone's language, e.g. "12 MB". */
    fun fileSize(context: Context, bytes: Long): String =
        Formatter.formatShortFileSize(context, bytes.coerceAtLeast(0L))
}
