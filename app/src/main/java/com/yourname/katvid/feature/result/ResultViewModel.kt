package com.yourname.katvid.feature.result

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.toRoute
import com.yourname.katvid.core.mvi.MviViewModel
import com.yourname.katvid.core.navigation.ResultRoute

/**
 * The Result screen's data comes from the navigation route, which Android saves for us,
 * so it survives rotation and the app being closed in the background.
 */
class ResultViewModel(route: ResultRoute) : MviViewModel<ResultState, ResultIntent, ResultEffect>(
    ResultState(route.outputUri, route.originalBytes, route.newBytes),
) {
    constructor(savedState: SavedStateHandle) : this(savedState.toRoute<ResultRoute>())

    override fun onIntent(intent: ResultIntent) = when (intent) {
        ResultIntent.PlayClicked -> sendEffect(ResultEffect.PlayVideo(currentState.outputUri))
        ResultIntent.ShareClicked -> sendEffect(ResultEffect.ShareVideo(currentState.outputUri))
        ResultIntent.EditAnotherClicked -> sendEffect(ResultEffect.OpenHome)
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { ResultViewModel(createSavedStateHandle()) }
        }
    }
}
