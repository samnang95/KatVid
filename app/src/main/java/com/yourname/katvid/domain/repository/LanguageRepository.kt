package com.yourname.katvid.domain.repository

import com.yourname.katvid.domain.model.AppLanguage

interface LanguageRepository {
    fun current(): AppLanguage

    /** Returns true if the screen must be rebuilt to show the new language. */
    fun select(language: AppLanguage): Boolean
}
