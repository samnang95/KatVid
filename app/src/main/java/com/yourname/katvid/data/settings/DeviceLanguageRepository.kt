package com.yourname.katvid.data.settings

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.core.content.edit
import com.yourname.katvid.domain.model.AppLanguage
import com.yourname.katvid.domain.repository.LanguageRepository

/**
 * Android 13+ has a per-app language setting, so we use it.
 * Older versions do not: KatVid remembers the choice and applies it with [localized].
 */
class DeviceLanguageRepository(context: Context) : LanguageRepository {

    private val appContext = context.applicationContext

    override fun current(): AppLanguage =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val locales = appContext.getSystemService(LocaleManager::class.java).applicationLocales
            AppLanguage.fromTag(if (locales.isEmpty) null else locales[0].toLanguageTag())
        } else {
            AppLanguage.fromTag(preferences(appContext).getString(KEY, null))
        }

    override fun select(language: AppLanguage): Boolean {
        if (language == current()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Android rebuilds the screen by itself.
            appContext.getSystemService(LocaleManager::class.java).applicationLocales =
                LocaleList.forLanguageTags(language.tag)
            return false
        }
        preferences(appContext).edit { putString(KEY, language.tag) }
        return true
    }

    companion object {
        private const val KEY = "language"

        private fun preferences(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

        /** The context an Activity should use so its texts are in the chosen language. */
        fun localized(context: Context): Context {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return context
            val tag = preferences(context).getString(KEY, null)
            if (tag.isNullOrEmpty()) return context
            val configuration = Configuration(context.resources.configuration)
            configuration.setLocales(LocaleList.forLanguageTags(tag))
            return context.createConfigurationContext(configuration)
        }
    }
}
