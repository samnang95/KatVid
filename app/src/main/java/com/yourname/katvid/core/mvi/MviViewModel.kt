package com.yourname.katvid.core.mvi

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

/**
 * Base for every screen's ViewModel. Data only moves one way:
 *
 *   screen --Intent--> ViewModel --State--> screen
 *                               --Effect--> screen (one time only)
 *
 * - [State]: everything the screen shows.
 * - [Intent]: something the user did.
 * - [Effect]: something that happens once, such as opening another screen.
 */
abstract class MviViewModel<State : Any, Intent : Any, Effect : Any>(initialState: State) : ViewModel() {

    private val _state = MutableStateFlow(initialState)
    val state: StateFlow<State> = _state.asStateFlow()

    protected val currentState: State get() = _state.value

    // A channel keeps effects while the screen is away (rotation, background), then delivers them once.
    private val _effects = Channel<Effect>(Channel.BUFFERED)
    val effects: Flow<Effect> = _effects.receiveAsFlow()

    /** The only way for a screen to talk to its ViewModel. */
    abstract fun onIntent(intent: Intent)

    protected fun setState(reduce: State.() -> State) = _state.update(reduce)

    protected fun sendEffect(effect: Effect) {
        _effects.trySend(effect)
    }
}
