package com.antoan.catfeeder

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import java.util.Locale

object AppLanguage {
    const val ENGLISH = "en"
    const val BULGARIAN = "bg"

    private const val PREFS = "cat_feeder"
    private const val KEY_LANGUAGE = "language"
    private const val KEY_CHOSEN = "language_chosen"

    fun isChosen(context: Context): Boolean {
        return preferences(context).getBoolean(KEY_CHOSEN, false)
    }

    fun currentCode(context: Context): String {
        return preferences(context).getString(KEY_LANGUAGE, ENGLISH) ?: ENGLISH
    }

    fun save(context: Context, languageCode: String) {
        preferences(context).edit()
            .putString(KEY_LANGUAGE, languageCode)
            .putBoolean(KEY_CHOSEN, true)
            .apply()
    }

    fun wrap(context: Context): Context {
        val locale = Locale.forLanguageTag(currentCode(context))
        Locale.setDefault(locale)
        val config = Configuration(context.resources.configuration)
        config.setLocales(LocaleList(locale))
        return context.createConfigurationContext(config)
    }

    private fun preferences(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
