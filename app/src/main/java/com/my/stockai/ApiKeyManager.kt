package com.my.stockai

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

enum class AiProvider {
    GROQ, GEMINI
}

/**
 * 사용자의 API 키를 하드웨어 기반 AES-256으로 암호화하여 안전하게 로컬에 저장하는 매니저
 */
class ApiKeyManager(context: Context) {

    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs = EncryptedSharedPreferences.create(
        context,
        "secure_stock_ai_prefs",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun saveApiKey(provider: AiProvider, key: String) {
        prefs.edit().putString("API_KEY_${provider.name}", key.trim()).apply()
    }

    fun getApiKey(provider: AiProvider): String {
        return prefs.getString("API_KEY_${provider.name}", "") ?: ""
    }

    fun setSelectedProvider(provider: AiProvider) {
        prefs.edit().putString("SELECTED_PROVIDER", provider.name).apply()
    }

    fun getSelectedProvider(): AiProvider {
        val saved = prefs.getString("SELECTED_PROVIDER", AiProvider.GROQ.name)
        return try {
            AiProvider.valueOf(saved ?: AiProvider.GROQ.name)
        } catch (e: Exception) {
            AiProvider.GROQ
        }
    }
}
