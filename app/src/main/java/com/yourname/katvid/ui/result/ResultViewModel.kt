package com.yourname.katvid.ui.result

import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.toRoute
import com.yourname.katvid.navigation.ResultRoute
import kotlin.math.abs
import kotlin.math.roundToInt

/** What the Result screen shows. */
data class ResultUiState(
    val outputUri: Uri,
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

/**
 * The Result screen's data comes from the navigation route, which Android saves for us,
 * so it survives rotation and the app being closed in the background.
 */
class ResultViewModel(savedState: SavedStateHandle) : ViewModel() {

    private val route = savedState.toRoute<ResultRoute>()

    val uiState = ResultUiState(
        outputUri = route.outputUri.toUri(),
        originalBytes = route.originalBytes,
        newBytes = route.newBytes,
    )

    companion object {
        val Factory = viewModelFactory {
            initializer { ResultViewModel(createSavedStateHandle()) }
        }
    }
}
