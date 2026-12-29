package com.yourname.katvid.feature.export

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.toRoute
import com.yourname.katvid.core.mvi.MviViewModel
import com.yourname.katvid.core.navigation.ExportRoute
import com.yourname.katvid.core.navigation.ResultRoute
import com.yourname.katvid.di.appContainer
import com.yourname.katvid.domain.model.ExportProgress
import com.yourname.katvid.domain.usecase.ExportVideoUseCase
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Shows the progress of one export. The work itself is in [ExportVideoUseCase].
 *
 * The ViewModel survives rotation, so the export keeps going when the phone turns.
 * Leaving the screen cancels it, which also deletes the temporary file.
 */
class ExportViewModel(
    private val route: ExportRoute,
    private val exportVideo: ExportVideoUseCase,
) : MviViewModel<ExportState, ExportIntent, ExportEffect>(ExportState.Preparing) {

    constructor(savedState: SavedStateHandle, exportVideo: ExportVideoUseCase) :
        this(savedState.toRoute<ExportRoute>(), exportVideo)

    private var exportJob: Job? = null

    init {
        start()
    }

    override fun onIntent(intent: ExportIntent) {
        when (intent) {
            ExportIntent.CancelClicked -> cancel()
            ExportIntent.RetryClicked -> start()
            ExportIntent.BackToEditorClicked -> sendEffect(ExportEffect.BackToEditor)
            ExportIntent.AllowPermissionClicked -> sendEffect(ExportEffect.RequestStoragePermission)
            is ExportIntent.PermissionResult ->
                if (intent.granted) start() else setState { ExportState.PermissionDenied }
        }
    }

    private fun start() {
        if (exportJob?.isActive == true) return
        exportJob = viewModelScope.launch {
            exportVideo(route.videoUri, route.startMs, route.endMs, route.quality).collect(::onProgress)
        }
    }

    private fun cancel() {
        if (!currentState.isWorking) return
        exportJob?.cancel()
        exportJob = null
        setState { ExportState.Cancelled }
    }

    private fun onProgress(progress: ExportProgress) {
        setState {
            when (progress) {
                ExportProgress.NeedsPermission -> ExportState.NeedsPermission
                ExportProgress.Preparing -> ExportState.Preparing
                is ExportProgress.Exporting -> ExportState.Exporting(progress.percent)
                ExportProgress.Saving -> ExportState.Saving
                is ExportProgress.Done -> ExportState.Done
                is ExportProgress.Failed -> ExportState.Failed(progress.error, progress.neededBytes)
            }
        }
        if (progress is ExportProgress.Done) {
            val result = ResultRoute(
                outputUri = progress.video.uri,
                originalBytes = progress.originalBytes,
                newBytes = progress.video.sizeBytes,
            )
            sendEffect(ExportEffect.OpenResult(result))
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { ExportViewModel(createSavedStateHandle(), appContainer.exportVideo) }
        }
    }
}
