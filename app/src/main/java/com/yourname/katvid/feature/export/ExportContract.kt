package com.yourname.katvid.feature.export

import com.yourname.katvid.core.navigation.ResultRoute
import com.yourname.katvid.domain.model.ExportError

/** What the Export screen shows. */
sealed interface ExportState {
    /** Android 8–9 only: we must ask for storage permission before saving. */
    data object NeedsPermission : ExportState
    data object PermissionDenied : ExportState
    data object Preparing : ExportState
    data class Exporting(val percent: Int) : ExportState
    data object Saving : ExportState
    data object Done : ExportState
    data object Cancelled : ExportState
    data class Failed(val error: ExportError, val neededBytes: Long = 0L) : ExportState

    /** True while work is running (used to keep the screen on and to make Back cancel). */
    val isWorking: Boolean get() = this is Preparing || this is Exporting || this is Saving
}

sealed interface ExportIntent {
    data object CancelClicked : ExportIntent
    data object RetryClicked : ExportIntent
    data object BackToEditorClicked : ExportIntent
    data object AllowPermissionClicked : ExportIntent
    data class PermissionResult(val granted: Boolean) : ExportIntent
}

sealed interface ExportEffect {
    data object RequestStoragePermission : ExportEffect
    data object BackToEditor : ExportEffect
    data class OpenResult(val route: ResultRoute) : ExportEffect
}
