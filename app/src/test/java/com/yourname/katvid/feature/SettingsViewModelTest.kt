package com.yourname.katvid.feature

import com.yourname.katvid.domain.model.AppLanguage
import com.yourname.katvid.domain.repository.LanguageRepository
import com.yourname.katvid.feature.settings.SettingsIntent
import com.yourname.katvid.feature.settings.SettingsViewModel
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsViewModelTest {

    private var saved = AppLanguage.SYSTEM

    private val viewModel = SettingsViewModel(
        object : LanguageRepository {
            override fun current() = saved
            override fun select(language: AppLanguage): Boolean {
                saved = language
                return true
            }
        },
    )

    @Test
    fun `choosing a language saves and shows it`() {
        viewModel.onIntent(SettingsIntent.LanguageSelected(AppLanguage.KHMER))
        assertEquals(AppLanguage.KHMER, saved)
        assertEquals(AppLanguage.KHMER, viewModel.state.value.language)
    }

    @Test
    fun `language tags are read back`() {
        assertEquals(AppLanguage.KHMER, AppLanguage.fromTag("km-KH"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("en"))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag(null))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag("fr"))
    }
}
