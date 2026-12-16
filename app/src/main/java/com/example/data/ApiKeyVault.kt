package com.example.data

import android.content.Context
import androidx.core.content.edit

class ApiKeyVault(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "swaralab_api_vault",
        Context.MODE_PRIVATE
    )

    fun saveKey(configId: String, apiKey: String) {
        prefs.edit { putString("key_$configId", apiKey.trim()) }
    }

    fun getKey(configId: String): String {
        return prefs.getString("key_$configId", "").orEmpty()
    }

    fun hasKey(configId: String): Boolean {
        return getKey(configId).isNotBlank()
    }

    fun deleteKey(configId: String) {
        prefs.edit { remove("key_$configId") }
    }
}
