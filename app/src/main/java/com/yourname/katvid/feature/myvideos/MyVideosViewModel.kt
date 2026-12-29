package com.yourname.katvid.feature.myvideos

import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.yourname.katvid.core.mvi.MviViewModel
import com.yourname.katvid.di.appContainer
import com.yourname.katvid.domain.repository.ExportedVideosRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class MyVideosViewModel(
    private val repository: ExportedVideosRepository,
) : MviViewModel<MyVideosState, MyVideosIntent, MyVideosEffect>(MyVideosState()) {

    private var loadJob: Job? = null

    override fun onIntent(intent: MyVideosIntent) {
        when (intent) {
            MyVideosIntent.ScreenStarted -> load()
            MyVideosIntent.AllowClicked -> sendEffect(MyVideosEffect.RequestStoragePermission)
            is MyVideosIntent.PlayClicked -> sendEffect(MyVideosEffect.PlayVideo(intent.uri))
            is MyVideosIntent.ShareClicked -> sendEffect(MyVideosEffect.ShareVideo(intent.uri))
        }
    }

    private fun load() {
        loadJob?.cancel()
        if (repository.needsPermission()) {
            setState { copy(isLoading = false, needsPermission = true) }
            return
        }
        loadJob = viewModelScope.launch {
            val videos = repository.list()
            setState { copy(isLoading = false, needsPermission = false, videos = videos) }
            videos.filterNot { it.uri in currentState.thumbnails }.forEach { video ->
                val thumbnail = repository.thumbnail(video.uri) ?: return@forEach
                setState { copy(thumbnails = thumbnails + (video.uri to thumbnail)) }
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { MyVideosViewModel(appContainer.exportedVideos) }
        }
    }
}
