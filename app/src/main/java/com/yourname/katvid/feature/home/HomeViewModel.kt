package com.yourname.katvid.feature.home

import com.yourname.katvid.core.mvi.MviViewModel

class HomeViewModel : MviViewModel<HomeState, HomeIntent, HomeEffect>(HomeState) {

    override fun onIntent(intent: HomeIntent) {
        when (intent) {
            HomeIntent.SelectVideoClicked -> sendEffect(HomeEffect.OpenVideoPicker)
            is HomeIntent.VideoPicked -> intent.uri?.let { sendEffect(HomeEffect.OpenEditor(it)) }
        }
    }
}
