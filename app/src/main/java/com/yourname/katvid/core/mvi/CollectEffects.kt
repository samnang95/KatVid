package com.yourname.katvid.core.mvi

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/** Handles a ViewModel's one-time effects while the screen is visible. */
@Composable
fun <Effect : Any> CollectEffects(effects: Flow<Effect>, onEffect: (Effect) -> Unit) {
    val latestOnEffect by rememberUpdatedState(onEffect)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(effects, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // Main.immediate handles an effect right away, so none is lost if the screen stops.
            withContext(Dispatchers.Main.immediate) {
                effects.collect { latestOnEffect(it) }
            }
        }
    }
}
