package com.yourname.katvid.ui.export

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.toRoute
import com.yourname.katvid.data.ExportError
import com.yourname.katvid.data.ExportFailure
import com.yourname.katvid.data.ExportRequest
import com.yourname.katvid.data.MediaStoreSaver
import com.yourname.katvid.data.Quality
import com.yourname.katvid.data.SizeEstimator
import com.yourname.katvid.data.StorageChecker
import com.yourname.katvid.data.VideoError
import com.yourname.katvid.data.VideoExporter
import com.yourname.katvid.data.VideoLoadResult
import com.yourname.katvid.data.VideoRepository
import com.yourname.katvid.data.isOutOfSpace
import com.yourname.katvid.navigation.ExportRoute
import com.yourname.katvid.navigation.ResultRoute
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/** What the Export screen shows. */
sealed interface ExportUiState {
    /** Android 8–9 only: we must ask for storage permission before saving. */
    data object NeedsPermission : ExportUiState
    data object PermissionDenied : ExportUiState
    data object Preparing : ExportUiState
    data class Exporting(val percent: Int) : ExportUiState
    data object Saving : ExportUiState
    data class Done(val result: ResultRoute) : ExportUiState
    data object Cancelled : ExportUiState
    data class Failed(val error: ExportError, val neededBytes: Long = 0L) : ExportUiState

    /** True while work is running (used to keep the screen on and to make Back cancel). */
    val isWorking: Boolean get() = this is Preparing || this is Exporting || this is Saving
}

/**
 * Runs one export: check permission and space → Transformer → copy into Movies/KatVid.
 *
 * The ViewModel survives rotation, so the export keeps going when the phone turns.
 * The temporary file in the app cache is always deleted: after saving, on failure, on Cancel,
 * and when the user leaves the screen.
 */
class ExportViewModel(
    application: Application,
    savedState: SavedStateHandle,
) : AndroidViewModel(application) {

    private val route = savedState.toRoute<ExportRoute>()
    private val repository = VideoRepository(application)
    private val exporter = VideoExporter(application)
    private val saver = MediaStoreSaver(application)
    private val storage = StorageChecker(application)
    private val tempDir = File(application.cacheDir, TEMP_DIR_NAME)

    private val _uiState = MutableStateFlow<ExportUiState>(ExportUiState.Preparing)
    val uiState: StateFlow<ExportUiState> = _uiState.asStateFlow()

    private var exportJob: Job? = null

    init {
        if (needsStoragePermission()) {
            _uiState.value = ExportUiState.NeedsPermission
        } else {
            start()
        }
    }

    fun onPermissionResult(granted: Boolean) {
        if (granted) start() else _uiState.value = ExportUiState.PermissionDenied
    }

    /** Starts (or restarts after a failure or Cancel). */
    fun start() {
        if (exportJob?.isActive == true) return
        if (needsStoragePermission()) {
            _uiState.value = ExportUiState.NeedsPermission
            return
        }
        exportJob = viewModelScope.launch { runExport() }
    }

    fun cancel() {
        if (!_uiState.value.isWorking) return
        exportJob?.cancel()
        exportJob = null
        _uiState.value = ExportUiState.Cancelled
    }

    private suspend fun runExport() {
        _uiState.value = ExportUiState.Preparing
        clearTempFiles()

        val info = when (val result = repository.loadVideoInfo(route.videoUri.toUri())) {
            is VideoLoadResult.Success -> result.info
            is VideoLoadResult.Failure -> {
                val error = if (result.error == VideoError.OPEN_FAILED) ExportError.OPEN_FAILED else ExportError.UNSUPPORTED
                _uiState.value = ExportUiState.Failed(error)
                return
            }
        }

        val end = route.endMs.coerceIn(1L, info.durationMs)
        val start = route.startMs.coerceIn(0L, end - 1)
        val quality = Quality.fromName(route.quality)?.takeIf { it.isAvailableFor(info) } ?: Quality.ORIGINAL

        val estimate = SizeEstimator.estimateBytes(info, quality, end - start)
        storage.missingSpaceFor(estimate)?.let { needed ->
            _uiState.value = ExportUiState.Failed(ExportError.LOW_STORAGE, needed)
            return
        }

        if (!tempDir.exists()) tempDir.mkdirs()
        val tempFile = File(tempDir, "export_${System.currentTimeMillis()}.mp4")
        try {
            _uiState.value = ExportUiState.Exporting(0)
            exporter.export(
                request = ExportRequest(route.videoUri.toUri(), start, end, info, quality),
                outputFile = tempFile,
                onProgress = { percent -> _uiState.value = ExportUiState.Exporting(percent) },
            )

            _uiState.value = ExportUiState.Saving
            val saved = saver.save(tempFile)

            _uiState.value = ExportUiState.Done(
                ResultRoute(
                    outputUri = saved.uri.toString(),
                    originalBytes = info.sizeBytes,
                    newBytes = saved.sizeBytes,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: ExportFailure) {
            _uiState.value = ExportUiState.Failed(e.error, if (e.error == ExportError.LOW_STORAGE) estimate * 2 else 0L)
        } catch (e: Exception) {
            val error = if (e.isOutOfSpace()) ExportError.LOW_STORAGE else ExportError.EXPORT_FAILED
            _uiState.value = ExportUiState.Failed(error, if (error == ExportError.LOW_STORAGE) estimate * 2 else 0L)
        } finally {
            // Runs on success, failure and Cancel.
            tempFile.delete()
        }
    }

    /** Removes leftovers, for example if the app was closed in the middle of an earlier export. */
    private fun clearTempFiles() {
        tempDir.listFiles()?.forEach { it.delete() }
    }

    private fun needsStoragePermission(): Boolean =
        Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(
                getApplication(),
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) != PackageManager.PERMISSION_GRANTED

    override fun onCleared() {
        // Leaving the screen stops the export. viewModelScope is cancelled right after this,
        // which also deletes the temporary file; clearing the folder is a second safety net.
        exportJob?.cancel()
        clearTempFiles()
        super.onCleared()
    }

    companion object {
        private const val TEMP_DIR_NAME = "export"

        val Factory = viewModelFactory {
            initializer {
                ExportViewModel(
                    application = checkNotNull(this[APPLICATION_KEY]),
                    savedState = createSavedStateHandle(),
                )
            }
        }
    }
}
