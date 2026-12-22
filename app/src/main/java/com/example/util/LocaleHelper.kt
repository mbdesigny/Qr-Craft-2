package com.example.util

import android.content.Context
import android.content.res.Configuration
import com.example.data.AppLanguage
import java.util.Locale

object LocaleHelper {

    fun wrapContext(base: Context, language: AppLanguage): Context {
        val targetLocale = when (language) {
            AppLanguage.ARABIC -> Locale.forLanguageTag("ar")
            AppLanguage.ENGLISH -> Locale.forLanguageTag("en")
            AppLanguage.SYSTEM -> return base
        }

        val config = Configuration(base.resources.configuration)
        config.setLocale(targetLocale)
        config.setLayoutDirection(targetLocale)
        return base.createConfigurationContext(config)
    }
}
