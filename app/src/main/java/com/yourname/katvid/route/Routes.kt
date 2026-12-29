package com.yourname.katvid.route

import kotlinx.serialization.Serializable

/**
 * Every screen in KatVid and the data it needs.
 * Navigation saves these automatically, so they survive rotation and process death.
 */

@Serializable
data object HomeRoute

@Serializable
data object MyVideosRoute

@Serializable
data object SettingsRoute

/** [videoUri] is the content:// address the Photo Picker gave us. */
@Serializable
data class EditorRoute(val videoUri: String)

/** What to export: the source video, the trim range and the chosen quality name. */
@Serializable
data class ExportRoute(
    val videoUri: String,
    val startMs: Long,
    val endMs: Long,
    val quality: String,
)

/** The saved file and the before/after sizes to show. */
@Serializable
data class ResultRoute(
    val outputUri: String,
    val originalBytes: Long,
    val newBytes: Long,
)
