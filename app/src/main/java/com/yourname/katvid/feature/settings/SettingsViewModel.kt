package com.yourname.katvid.feature.settings

import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.yourname.katvid.core.mvi.MviViewModel
import com.yourname.katvid.di.appContainer
import com.yourname.katvid.domain.repository.LanguageRepository

class SettingsViewModel(
    private val languages: LanguageRepository,
) : MviViewModel<SettingsState, SettingsIntent, SettingsEffect>(SettingsState(languages.current())) {

    override fun onIntent(intent: SettingsIntent) {
        when (intent) {
            SettingsIntent.ScreenStarted -> setState { copy(language = languages.current()) }
            is SettingsIntent.LanguageSelected -> {
                val mustRecreate = languages.select(intent.language)
                setState { copy(language = intent.language) }
                if (mustRecreate) sendEffect(SettingsEffect.RecreateScreen)
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { SettingsViewModel(appContainer.languages) }
        }
    }
}
