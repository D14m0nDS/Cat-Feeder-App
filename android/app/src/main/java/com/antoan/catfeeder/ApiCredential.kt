package com.antoan.catfeeder

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

object ApiCredential {
    private const val FILE_NAME = "cat_feeder_api_key"
    private const val KEY_NAME = "api_key"

    fun hasKey(context: Context): Boolean = read(context).isNotEmpty()

    fun read(context: Context): String {
        return preferences(context).getString(KEY_NAME, "").orEmpty()
    }

    fun save(context: Context, apiKey: String) {
        preferences(context).edit().putString(KEY_NAME, apiKey.trim()).apply()
    }

    private fun preferences(context: Context): SharedPreferences {
        val appContext = context.applicationContext
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            appContext,
            FILE_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }
}
