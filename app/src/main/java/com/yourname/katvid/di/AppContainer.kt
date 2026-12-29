package com.yourname.katvid.di

import android.content.Context
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.media3.common.AudioAttributes
import androidx.media3.exoplayer.ExoPlayer
import com.yourname.katvid.KatVidApplication
import com.yourname.katvid.data.export.Media3VideoExporter
import com.yourname.katvid.data.settings.DeviceLanguageRepository
import com.yourname.katvid.data.storage.DeviceExportStorage
import com.yourname.katvid.data.storage.MediaStoreExportedVideos
import com.yourname.katvid.data.storage.MediaStoreVideoSaver
import com.yourname.katvid.data.video.VideoRepositoryImpl
import com.yourname.katvid.domain.repository.ExportStorage
import com.yourname.katvid.domain.repository.ExportedVideosRepository
import com.yourname.katvid.domain.repository.LanguageRepository
import com.yourname.katvid.domain.repository.VideoExporter
import com.yourname.katvid.domain.repository.VideoRepository
import com.yourname.katvid.domain.repository.VideoSaver
import com.yourname.katvid.domain.usecase.EstimateOutputSizeUseCase
import com.yourname.katvid.domain.usecase.ExportVideoUseCase
import com.yourname.katvid.domain.usecase.GetThumbnailsUseCase
import com.yourname.katvid.domain.usecase.LoadVideoInfoUseCase

/** Creates the app's objects and connects domain interfaces to their data classes. */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    // Data
    val videoRepository: VideoRepository by lazy { VideoRepositoryImpl(appContext) }
    val videoExporter: VideoExporter by lazy { Media3VideoExporter(appContext) }
    private val videoSaver: VideoSaver by lazy { MediaStoreVideoSaver(appContext) }
    private val exportStorage: ExportStorage by lazy { DeviceExportStorage(appContext) }

    val exportedVideos: ExportedVideosRepository by lazy { MediaStoreExportedVideos(appContext) }
    val languages: LanguageRepository by lazy { DeviceLanguageRepository(appContext) }

    // Domain
    val loadVideoInfo by lazy { LoadVideoInfoUseCase(videoRepository) }
    val getThumbnails by lazy { GetThumbnailsUseCase(videoRepository) }
    val estimateOutputSize by lazy { EstimateOutputSizeUseCase() }
    val exportVideo by lazy {
        ExportVideoUseCase(videoRepository, videoExporter, videoSaver, exportStorage, estimateOutputSize)
    }

    /** A new player each time. The caller must release it. */
    fun createPlayer(): ExoPlayer = ExoPlayer.Builder(appContext).build().apply {
        // Pause other audio while previewing, and pause if headphones are unplugged.
        setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus = */ true)
        setHandleAudioBecomingNoisy(true)
    }
}

/** Lets ViewModel factories reach the container. */
val CreationExtras.appContainer: AppContainer
    get() = (checkNotNull(this[APPLICATION_KEY]) as KatVidApplication).container
