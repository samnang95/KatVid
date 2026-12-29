package com.yourname.katvid.feature.result

import kotlin.math.abs
import kotlin.math.roundToInt

/** What the Result screen shows. */
data class ResultState(
    val outputUri: String,
    /** 0 when the original size could not be read. */
    val originalBytes: Long,
    val newBytes: Long,
) {
    /** How much smaller (positive) or larger (negative) the new file is, in %. Null if unknown. */
    val savedPercent: Int?
        get() = if (originalBytes > 0L) {
            ((originalBytes - newBytes) * 100.0 / originalBytes).roundToInt()
        } else {
            null
        }

    val changePercent: Int? get() = savedPercent?.let { abs(it) }
}

sealed interface ResultIntent {
    data object PlayClicked : ResultIntent
    data object ShareClicked : ResultIntent
    data object EditAnotherClicked : ResultIntent
}

sealed interface ResultEffect {
    data class PlayVideo(val uri: String) : ResultEffect
    data class ShareVideo(val uri: String) : ResultEffect
    data object OpenHome : ResultEffect
}
