package com.yourname.katvid.core.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.yourname.katvid.R

/** Hands a saved video to other apps. */
object VideoIntents {

    private const val MIME_MP4 = "video/mp4"

    /** Opens the video in the phone's video player. */
    fun play(context: Context, uri: Uri) {
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, MIME_MP4)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startSafely(context, intent)
    }

    /** Opens the Android share sheet. */
    fun share(context: Context, uri: Uri) {
        val send = Intent(Intent.ACTION_SEND)
            .setType(MIME_MP4)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startSafely(context, Intent.createChooser(send, context.getString(R.string.share_chooser_title)))
    }

    private fun startSafely(context: Context, intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, R.string.error_no_app, Toast.LENGTH_SHORT).show()
        }
    }
}
