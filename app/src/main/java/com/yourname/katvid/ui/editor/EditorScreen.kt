package com.yourname.katvid.ui.editor

import android.graphics.Bitmap
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.ContentFrame
import com.yourname.katvid.R
import com.yourname.katvid.data.Quality
import com.yourname.katvid.data.VideoError
import com.yourname.katvid.data.VideoInfo
import com.yourname.katvid.navigation.ExportRoute
import com.yourname.katvid.util.Formatters

/**
 * The Editor: video preview, trim bar, quality choice and size estimate.
 */
@Composable
fun EditorScreen(
    onBack: () -> Unit,
    onExport: (ExportRoute) -> Unit,
    viewModel: EditorViewModel = viewModel(factory = EditorViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val thumbnails by viewModel.thumbnails.collectAsStateWithLifecycle()

    // Stop playing when the app goes to the background (home button, phone call, etc.).
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.pause() }

    EditorContent(
        state = state,
        thumbnails = thumbnails,
        player = viewModel.player,
        onBack = onBack,
        onTogglePlay = viewModel::togglePlayPause,
        onDragStarted = viewModel::onTrimDragStarted,
        onStartChanged = viewModel::onStartChanged,
        onEndChanged = viewModel::onEndChanged,
        onDragEnded = viewModel::onTrimDragEnded,
        onSeek = viewModel::seekTo,
        onQualitySelected = viewModel::onQualitySelected,
        onExportClick = { viewModel.exportRoute()?.let(onExport) },
    )
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorContent(
    state: EditorUiState,
    thumbnails: List<Bitmap?>,
    player: Player,
    onBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onDragStarted: () -> Unit,
    onStartChanged: (Long) -> Unit,
    onEndChanged: (Long) -> Unit,
    onDragEnded: () -> Unit,
    onSeek: (Long) -> Unit,
    onQualitySelected: (Quality) -> Unit,
    onExportClick: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.editor_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
        bottomBar = {
            if (state.info != null && state.error == null) {
                Surface(tonalElevation = 3.dp) {
                    Button(
                        onClick = onExportClick,
                        enabled = state.canExport,
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .height(52.dp),
                    ) {
                        Text(stringResource(R.string.export_button), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val info = state.info
            when {
                state.error != null -> ErrorMessage(error = state.error, onChooseAnother = onBack)
                state.isLoading || info == null -> Loading()
                else -> EditorBody(
                    state = state,
                    info = info,
                    thumbnails = thumbnails,
                    player = player,
                    onTogglePlay = onTogglePlay,
                    onDragStarted = onDragStarted,
                    onStartChanged = onStartChanged,
                    onEndChanged = onEndChanged,
                    onDragEnded = onDragEnded,
                    onSeek = onSeek,
                    onQualitySelected = onQualitySelected,
                )
            }
        }
    }
}

/** Portrait: preview on top, controls below. Landscape: preview left, controls right. */
@Composable
private fun EditorBody(
    state: EditorUiState,
    info: VideoInfo,
    thumbnails: List<Bitmap?>,
    player: Player,
    onTogglePlay: () -> Unit,
    onDragStarted: () -> Unit,
    onStartChanged: (Long) -> Unit,
    onEndChanged: (Long) -> Unit,
    onDragEnded: () -> Unit,
    onSeek: (Long) -> Unit,
    onQualitySelected: (Quality) -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        val controls: @Composable (Modifier) -> Unit = { modifier ->
            Column(
                modifier = modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                TrimSection(state, info, thumbnails, onDragStarted, onStartChanged, onEndChanged, onDragEnded, onSeek)
                QualitySection(state.quality, info, onQualitySelected)
                EstimateCard(state.estimatedBytes)
                if (!info.hasAudio) NoAudioNote()
            }
        }

        if (landscape) {
            Row(Modifier.fillMaxSize()) {
                VideoPreview(
                    player = player,
                    isPlaying = state.isPlaying,
                    onTogglePlay = onTogglePlay,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                controls(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        } else {
            // Keep the preview from taking more than ~45% of the screen (tall phone videos).
            val previewHeight = minOf(maxWidth * (info.height / info.width.toFloat()), maxHeight * 0.45f)
            Column(Modifier.fillMaxSize()) {
                VideoPreview(
                    player = player,
                    isPlaying = state.isPlaying,
                    onTogglePlay = onTogglePlay,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(previewHeight),
                )
                controls(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            }
        }
    }
}

/** Shows the video. Tap anywhere on it, or the round button, to play or pause. */
@OptIn(UnstableApi::class)
@Composable
private fun VideoPreview(
    player: Player,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(if (isPlaying) R.string.action_pause else R.string.action_play)
    Box(
        modifier = modifier
            .background(Color.Black)
            .clickable(onClickLabel = label, onClick = onTogglePlay),
        contentAlignment = Alignment.Center,
    ) {
        ContentFrame(
            player = player,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
        )
        FilledIconButton(
            onClick = onTogglePlay,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp)
                .size(48.dp),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = Color.Black.copy(alpha = 0.55f),
                contentColor = Color.White,
            ),
        ) {
            Icon(
                painter = painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                contentDescription = label,
            )
        }
    }
}

@Composable
private fun TrimSection(
    state: EditorUiState,
    info: VideoInfo,
    thumbnails: List<Bitmap?>,
    onDragStarted: () -> Unit,
    onStartChanged: (Long) -> Unit,
    onEndChanged: (Long) -> Unit,
    onDragEnded: () -> Unit,
    onSeek: (Long) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TrimBar(
            durationMs = info.durationMs,
            startMs = state.startMs,
            endMs = state.endMs,
            positionMs = state.positionMs,
            minLengthMs = state.minLengthMs,
            thumbnails = thumbnails,
            startLabel = stringResource(R.string.trim_start_handle),
            endLabel = stringResource(R.string.trim_end_handle),
            onDragStarted = onDragStarted,
            onStartChanged = onStartChanged,
            onEndChanged = onEndChanged,
            onDragEnded = onDragEnded,
            onSeek = onSeek,
        )
        Row(Modifier.fillMaxWidth()) {
            TimeValue(stringResource(R.string.trim_start), Formatters.duration(state.startMs), Modifier.weight(1f))
            TimeValue(
                stringResource(R.string.trim_length),
                Formatters.duration(state.lengthMs),
                Modifier.weight(1f),
                emphasized = true,
            )
            TimeValue(stringResource(R.string.trim_end), Formatters.duration(state.endMs), Modifier.weight(1f))
        }
    }
}

@Composable
private fun TimeValue(label: String, value: String, modifier: Modifier = Modifier, emphasized: Boolean = false) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = if (emphasized) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
            color = if (emphasized) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun QualitySection(
    selected: Quality,
    info: VideoInfo,
    onQualitySelected: (Quality) -> Unit,
) {
    val options = Quality.entries
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.quality_title), style = MaterialTheme.typography.titleMedium)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, quality ->
                SegmentedButton(
                    selected = quality == selected,
                    onClick = { onQualitySelected(quality) },
                    enabled = quality.isAvailableFor(info),
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                    label = { Text(qualityLabel(quality), maxLines = 1) },
                )
            }
        }
        Text(
            text = stringResource(R.string.original_resolution, info.width, info.height),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (options.any { !it.isAvailableFor(info) }) {
            Text(
                text = stringResource(R.string.quality_no_upscale),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun qualityLabel(quality: Quality): String = when (quality) {
    Quality.ORIGINAL -> stringResource(R.string.quality_original)
    Quality.P1080 -> stringResource(R.string.quality_1080p)
    Quality.P720 -> stringResource(R.string.quality_720p)
    Quality.P480 -> stringResource(R.string.quality_480p)
}

@Composable
private fun EstimateCard(estimatedBytes: Long) {
    val context = LocalContext.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.estimated_size_label),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.estimated_size_value, Formatters.fileSize(context, estimatedBytes)),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    painter = painterResource(R.drawable.ic_info),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(14.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.estimate_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun NoAudioNote() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_volume_off),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onTertiaryContainer,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = stringResource(R.string.no_audio_note),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
        )
    }
}

@Composable
private fun Loading() {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.loading_video), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun ErrorMessage(error: VideoError, onChooseAnother: () -> Unit) {
    val message = when (error) {
        VideoError.OPEN_FAILED -> R.string.error_open_video
        VideoError.NO_VIDEO_TRACK -> R.string.error_no_video_track
        VideoError.UNSUPPORTED -> R.string.error_unsupported_video
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.error_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(message),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.widthIn(max = 420.dp),
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onChooseAnother) {
            Text(stringResource(R.string.action_choose_another))
        }
    }
}
