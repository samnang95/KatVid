package com.yourname.katvid.feature.home

/** Home has nothing that changes. */
data object HomeState

sealed interface HomeIntent {
    data object SelectVideoClicked : HomeIntent

    /** [uri] is null when the user closes the picker without choosing. */
    data class VideoPicked(val uri: String?) : HomeIntent
}

sealed interface HomeEffect {
    data object OpenVideoPicker : HomeEffect
    data class OpenEditor(val videoUri: String) : HomeEffect
}
