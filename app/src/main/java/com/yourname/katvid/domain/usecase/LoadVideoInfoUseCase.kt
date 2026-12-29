package com.yourname.katvid.domain.usecase

import com.yourname.katvid.domain.model.VideoLoadResult
import com.yourname.katvid.domain.repository.VideoRepository

class LoadVideoInfoUseCase(private val repository: VideoRepository) {
    suspend operator fun invoke(videoUri: String): VideoLoadResult = repository.loadVideoInfo(videoUri)
}
