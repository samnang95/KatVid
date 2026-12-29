package com.yourname.katvid.feature.export

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yourname.katvid.R
import com.yourname.katvid.core.mvi.CollectEffects
import com.yourname.katvid.core.navigation.ResultRoute
import com.yourname.katvid.core.util.Formatters
import com.yourname.katvid.domain.model.ExportError

/**
 * Shows export progress with a Cancel button, then hands the saved file to the Result screen.
 */
@Composable
fun ExportScreen(
    onBackToEditor: () -> Unit,
    onFinished: (ResultRoute) -> Unit,
    viewModel: ExportViewModel = viewModel(factory = ExportViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> viewModel.onIntent(ExportIntent.PermissionResult(granted)) }

    CollectEffects(viewModel.effects) { effect ->
        when (effect) {
            ExportEffect.RequestStoragePermission ->
                permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            ExportEffect.BackToEditor -> onBackToEditor()
            is ExportEffect.OpenResult -> onFinished(effect.route)
        }
    }

    // Keep the screen awake while exporting so the phone does not go to sleep mid-way.
    val view = LocalView.current
    val working = state.isWorking
    DisposableEffect(working) {
        view.keepScreenOn = working
        onDispose { view.keepScreenOn = false }
    }

    // Back while exporting acts like Cancel. Otherwise it goes back to the Editor.
    BackHandler(enabled = working) { viewModel.onIntent(ExportIntent.CancelClicked) }

    ExportContent(state = state, onIntent = viewModel::onIntent)
}

@Composable
private fun ExportContent(state: ExportState, onIntent: (ExportIntent) -> Unit) {
    val onCancel = { onIntent(ExportIntent.CancelClicked) }
    val onRetry = { onIntent(ExportIntent.RetryClicked) }
    val onBackToEditor = { onIntent(ExportIntent.BackToEditorClicked) }
    val onRequestPermission = { onIntent(ExportIntent.AllowPermissionClicked) }

    Scaffold { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 420.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (state) {
                    ExportState.NeedsPermission -> Message(
                        title = stringResource(R.string.permission_storage_title),
                        body = stringResource(R.string.permission_storage_message),
                        primaryLabel = stringResource(R.string.action_allow),
                        onPrimary = onRequestPermission,
                        secondaryLabel = stringResource(R.string.action_back_to_editor),
                        onSecondary = onBackToEditor,
                    )

                    ExportState.PermissionDenied -> Message(
                        title = stringResource(R.string.permission_storage_title),
                        body = stringResource(R.string.permission_storage_denied),
                        primaryLabel = stringResource(R.string.action_try_again),
                        onPrimary = onRequestPermission,
                        secondaryLabel = stringResource(R.string.action_back_to_editor),
                        onSecondary = onBackToEditor,
                    )

                    ExportState.Preparing -> Working(
                        percent = null,
                        status = stringResource(R.string.export_preparing),
                        onCancel = onCancel,
                    )

                    is ExportState.Exporting -> Working(
                        percent = state.percent,
                        status = stringResource(R.string.exporting_message),
                        onCancel = onCancel,
                    )

                    ExportState.Saving, ExportState.Done -> Working(
                        percent = null,
                        status = stringResource(R.string.export_saving),
                        onCancel = if (state is ExportState.Saving) onCancel else null,
                    )

                    ExportState.Cancelled -> Message(
                        title = stringResource(R.string.export_cancelled_title),
                        body = stringResource(R.string.export_cancelled_message),
                        primaryLabel = stringResource(R.string.action_try_again),
                        onPrimary = onRetry,
                        secondaryLabel = stringResource(R.string.action_back_to_editor),
                        onSecondary = onBackToEditor,
                    )

                    is ExportState.Failed -> Message(
                        title = stringResource(R.string.export_failed_title),
                        body = errorMessage(state),
                        primaryLabel = stringResource(R.string.action_try_again),
                        onPrimary = onRetry,
                        secondaryLabel = stringResource(R.string.action_back_to_editor),
                        onSecondary = onBackToEditor,
                    )
                }
            }
        }
    }
}

/** Progress circle with the percentage in the middle, a status line and Cancel. */
@Composable
private fun Working(percent: Int?, status: String, onCancel: (() -> Unit)?) {
    Text(
        text = stringResource(R.string.exporting_title),
        style = MaterialTheme.typography.headlineSmall,
        textAlign = TextAlign.Center,
    )
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(160.dp)) {
        if (percent == null) {
            CircularProgressIndicator(modifier = Modifier.fillMaxSize(), strokeWidth = 8.dp)
        } else {
            CircularProgressIndicator(
                progress = { percent / 100f },
                modifier = Modifier.fillMaxSize(),
                strokeWidth = 8.dp,
            )
            Text(
                text = stringResource(R.string.export_progress_percent, percent),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
    Text(
        text = status,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
    if (onCancel != null) {
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.action_cancel))
        }
    }
}

@Composable
private fun Message(
    title: String,
    body: String,
    primaryLabel: String,
    onPrimary: () -> Unit,
    secondaryLabel: String,
    onSecondary: () -> Unit,
) {
    Text(text = title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    Text(
        text = body,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(8.dp))
    Button(onClick = onPrimary, modifier = Modifier.fillMaxWidth()) { Text(primaryLabel) }
    OutlinedButton(onClick = onSecondary, modifier = Modifier.fillMaxWidth()) { Text(secondaryLabel) }
}

@Composable
private fun errorMessage(state: ExportState.Failed): String {
    val context = LocalContext.current
    return when (state.error) {
        ExportError.LOW_STORAGE ->
            stringResource(R.string.error_low_storage, Formatters.fileSize(context, state.neededBytes))
        ExportError.ENCODER -> stringResource(R.string.error_encoder)
        ExportError.UNSUPPORTED -> stringResource(R.string.error_unsupported_video)
        ExportError.OPEN_FAILED -> stringResource(R.string.error_open_video)
        ExportError.SAVE_FAILED -> stringResource(R.string.error_save_failed)
        ExportError.EXPORT_FAILED -> stringResource(R.string.error_export_failed)
    }
}
