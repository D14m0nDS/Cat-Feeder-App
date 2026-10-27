package com.antoan.catfeeder

import android.content.Context

object ApiServer {
    const val EMULATOR = "http://10.0.2.2:8002/"
    const val LAPTOP = "http://192.168.1.2:8002/"

    private const val PREFS = "cat_feeder"
    private const val KEY_BASE_URL = "api_base_url"
    private val baseUrlPattern = Regex("^https?://[^\\s/]+(?::\\d+)?/$")

    fun current(context: Context): String {
        return preferences(context).getString(KEY_BASE_URL, null) ?: BuildConfig.API_BASE_URL
    }

    fun save(context: Context, baseUrl: String) {
        preferences(context).edit()
            .putString(KEY_BASE_URL, baseUrl)
            .apply()
    }

    fun normalize(value: String): String? {
        var url = value.trim()
        if (url.isEmpty()) {
            return null
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            url = "http://$url"
        }
        if (!url.endsWith("/")) {
            url += "/"
        }
        if (!baseUrlPattern.matches(url)) {
            return null
        }
        return url
    }

    private fun preferences(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
