package com.yourname.katvid.feature.settings

import com.yourname.katvid.domain.model.AppLanguage

data class SettingsState(val language: AppLanguage)

sealed interface SettingsIntent {
    /** The language may have been changed in the phone's settings. */
    data object ScreenStarted : SettingsIntent
    data class LanguageSelected(val language: AppLanguage) : SettingsIntent
}

sealed interface SettingsEffect {
    data object RecreateScreen : SettingsEffect
}
