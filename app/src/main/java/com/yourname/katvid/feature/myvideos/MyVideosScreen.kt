package com.yourname.katvid.feature.myvideos

import android.Manifest
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yourname.katvid.R
import com.yourname.katvid.core.mvi.CollectEffects
import com.yourname.katvid.core.util.Formatters
import com.yourname.katvid.core.util.VideoIntents
import com.yourname.katvid.domain.model.ExportedVideo
import com.yourname.katvid.domain.model.VideoThumbnail

@Composable
fun MyVideosScreen(viewModel: MyVideosViewModel = viewModel(factory = MyVideosViewModel.Factory)) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { viewModel.onIntent(MyVideosIntent.ScreenStarted) }

    CollectEffects(viewModel.effects) { effect ->
        when (effect) {
            MyVideosEffect.RequestStoragePermission ->
                permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            is MyVideosEffect.PlayVideo -> VideoIntents.play(context, effect.uri.toUri())
            is MyVideosEffect.ShareVideo -> VideoIntents.share(context, effect.uri.toUri())
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onIntent(MyVideosIntent.ScreenStarted) }

    MyVideosContent(state = state, onIntent = viewModel::onIntent)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MyVideosContent(state: MyVideosState, onIntent: (MyVideosIntent) -> Unit) {
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.tab_my_videos)) }) }) { innerPadding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
        when {
            state.isLoading -> Box(modifier, contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            state.needsPermission -> Message(stringResource(R.string.my_videos_permission), modifier) {
                Button(onClick = { onIntent(MyVideosIntent.AllowClicked) }) {
                    Text(stringResource(R.string.action_allow))
                }
            }
            state.videos.isEmpty() -> Message(stringResource(R.string.my_videos_empty), modifier)
            else -> LazyColumn(
                modifier = modifier,
                contentPadding = PaddingValues(vertical = 8.dp),
            ) {
                items(state.videos, key = { it.uri }) { video ->
                    VideoRow(video, state.thumbnails[video.uri], onIntent)
                }
            }
        }
    }
}

@Composable
private fun Message(text: String, modifier: Modifier, action: @Composable () -> Unit = {}) {
    Column(
        modifier = modifier.padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_video_library),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(56.dp),
        )
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        action()
    }
}

/** Tap the row to play. */
@Composable
private fun VideoRow(video: ExportedVideo, thumbnail: VideoThumbnail?, onIntent: (MyVideosIntent) -> Unit) {
    val context = LocalContext.current
    val image = remember(thumbnail) {
        thumbnail?.let {
            Bitmap.createBitmap(it.pixels, it.width, it.height, Bitmap.Config.ARGB_8888).asImageBitmap()
        }
    }
    Row(
        modifier = Modifier
            .clickable(onClickLabel = stringResource(R.string.action_play)) {
                onIntent(MyVideosIntent.PlayClicked(video.uri))
            }
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            if (image != null) {
                Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Column(Modifier.weight(1f)) {
            Text(video.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            Text(
                text = "${Formatters.duration(video.durationMs)} · ${Formatters.fileSize(context, video.sizeBytes)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = { onIntent(MyVideosIntent.ShareClicked(video.uri)) }) {
            Icon(painterResource(R.drawable.ic_share), contentDescription = stringResource(R.string.action_share))
        }
    }
}
