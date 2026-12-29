package com.yourname.katvid.domain.model

/** The language of the app. [tag] is empty when KatVid follows the phone. */
enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    ENGLISH("en"),
    KHMER("km");

    companion object {
        fun fromTag(tag: String?): AppLanguage =
            entries.firstOrNull { it != SYSTEM && tag?.substringBefore('-') == it.tag } ?: SYSTEM
    }
}
