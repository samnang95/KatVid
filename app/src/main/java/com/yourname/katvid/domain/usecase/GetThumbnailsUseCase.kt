package com.yourname.katvid.domain.usecase

import com.yourname.katvid.domain.model.VideoInfo
import com.yourname.katvid.domain.model.VideoThumbnail
import com.yourname.katvid.domain.repository.VideoRepository
import kotlinx.coroutines.flow.Flow

class GetThumbnailsUseCase(private val repository: VideoRepository) {
    operator fun invoke(videoUri: String, info: VideoInfo, count: Int, heightPx: Int): Flow<VideoThumbnail> =
        repository.thumbnails(videoUri, info, count, heightPx)
}
