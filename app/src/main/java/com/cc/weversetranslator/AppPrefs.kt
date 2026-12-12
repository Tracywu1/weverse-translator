package com.cc.weversetranslator

import android.content.Context
import android.content.SharedPreferences
import java.util.UUID

object AppPrefs {
    private const val PREFS = "translator_settings_v2"
    private const val KEY_HOST_ID = "host_id"
    private const val KEY_CLIENT_ID = "client_id"
    private const val KEY_SUBJECT = "subject"
    private const val KEY_EMAIL = "email"
    private const val KEY_ID_TOKEN = "id_token"
    private const val KEY_ACCESS_TOKEN = "access_token"
    private const val KEY_REFRESH_TOKEN = "refresh_token"
    private const val KEY_SCOPE = "scope"
    private const val KEY_EXPIRES_IN = "expires_in"
    private const val KEY_SAVED_AT = "saved_at"
    private const val KEY_MODEL = "model"
    private const val KEY_MODEL_NAME = "model_name"
    const val KEY_PROVIDER = "provider"
    const val KEY_GEMINI_API_KEY = "gemini_api_key"
    private const val KEY_GEMINI_MODEL = "gemini_model"
    private const val KEY_GEMINI_MODEL_NAME = "gemini_model_name"
    const val KEY_TRANSLATION_ENABLED = "translation_enabled"

    const val PROVIDER_CHATGPT = "chatgpt"
    const val PROVIDER_GEMINI = "gemini"

    fun hostId(context: Context): String {
        val prefs = prefs(context)
        val existing = prefs.getString(KEY_HOST_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val created = "urn:uuid:${UUID.randomUUID()}"
        prefs.edit().putString(KEY_HOST_ID, created).apply()
        return created
    }

    fun provider(context: Context): String {
        val saved = prefs(context).getString(KEY_PROVIDER, PROVIDER_CHATGPT)
        return if (saved == PROVIDER_GEMINI) PROVIDER_GEMINI else PROVIDER_CHATGPT
    }

    fun isGeminiSelected(context: Context): Boolean = provider(context) == PROVIDER_GEMINI

    fun setProvider(context: Context, provider: String) {
        val normalized = if (provider == PROVIDER_GEMINI) PROVIDER_GEMINI else PROVIDER_CHATGPT
        prefs(context).edit().putString(KEY_PROVIDER, normalized).apply()
    }

    fun clientId(context: Context) = prefs(context).getString(KEY_CLIENT_ID, "").orEmpty()
    fun subject(context: Context) = prefs(context).getString(KEY_SUBJECT, "").orEmpty()
    fun email(context: Context) = prefs(context).getString(KEY_EMAIL, "").orEmpty()
    fun idToken(context: Context) = prefs(context).getString(KEY_ID_TOKEN, "").orEmpty()
    fun accessToken(context: Context) = prefs(context).getString(KEY_ACCESS_TOKEN, "").orEmpty()
    fun refreshToken(context: Context) = prefs(context).getString(KEY_REFRESH_TOKEN, "").orEmpty()
    fun scopes(context: Context) = prefs(context).getString(KEY_SCOPE, "").orEmpty()
    fun expiresIn(context: Context) = prefs(context).getLong(KEY_EXPIRES_IN, 0L)
    fun savedAt(context: Context) = prefs(context).getLong(KEY_SAVED_AT, 0L)
    fun model(context: Context) = prefs(context).getString(KEY_MODEL, "").orEmpty()
    fun modelName(context: Context) = prefs(context).getString(KEY_MODEL_NAME, "").orEmpty()
    fun geminiApiKey(context: Context) = prefs(context).getString(KEY_GEMINI_API_KEY, "").orEmpty()
    fun geminiModel(context: Context) = prefs(context).getString(KEY_GEMINI_MODEL, "").orEmpty()
    fun geminiModelName(context: Context) = prefs(context).getString(KEY_GEMINI_MODEL_NAME, "").orEmpty()
    fun translationEnabled(context: Context) = prefs(context).getBoolean(KEY_TRANSLATION_ENABLED, true)

    fun setTranslationEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_TRANSLATION_ENABLED, enabled).apply()
    }

    fun registerListener(
        context: Context,
        listener: SharedPreferences.OnSharedPreferenceChangeListener
    ) {
        prefs(context).registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(
        context: Context,
        listener: SharedPreferences.OnSharedPreferenceChangeListener
    ) {
        prefs(context).unregisterOnSharedPreferenceChangeListener(listener)
    }

    fun hasPlanAccess(context: Context): Boolean =
        clientId(context).isNotBlank() &&
            refreshToken(context).isNotBlank() &&
            scopes(context).split(' ').contains("chatgpt.tokens.use.direct")

    fun hasGeminiAccess(context: Context): Boolean = geminiApiKey(context).isNotBlank()

    fun isProviderReady(context: Context): Boolean =
        if (isGeminiSelected(context)) hasGeminiAccess(context) else hasPlanAccess(context)

    fun saveTokens(
        context: Context,
        clientId: String,
        subject: String,
        email: String,
        idToken: String,
        accessToken: String,
        refreshToken: String,
        scope: String,
        expiresIn: Long
    ) {
        prefs(context).edit()
            .putString(KEY_CLIENT_ID, clientId)
            .putString(KEY_SUBJECT, subject)
            .putString(KEY_EMAIL, email)
            .putString(KEY_ID_TOKEN, idToken)
            .putString(KEY_ACCESS_TOKEN, accessToken)
            .putString(KEY_REFRESH_TOKEN, refreshToken)
            .putString(KEY_SCOPE, scope)
            .putLong(KEY_EXPIRES_IN, expiresIn)
            .putLong(KEY_SAVED_AT, System.currentTimeMillis())
            .apply()
    }

    fun updateRefreshedTokens(
        context: Context,
        accessToken: String,
        refreshToken: String,
        scope: String,
        expiresIn: Long,
        idToken: String? = null
    ) {
        prefs(context).edit()
            .putString(KEY_ACCESS_TOKEN, accessToken)
            .putString(KEY_REFRESH_TOKEN, refreshToken)
            .putString(KEY_SCOPE, scope)
            .putLong(KEY_EXPIRES_IN, expiresIn)
            .putLong(KEY_SAVED_AT, System.currentTimeMillis())
            .apply {
                if (!idToken.isNullOrBlank()) putString(KEY_ID_TOKEN, idToken)
            }
            .apply()
    }

    fun saveModel(context: Context, slug: String, displayName: String) {
        prefs(context).edit()
            .putString(KEY_MODEL, slug)
            .putString(KEY_MODEL_NAME, displayName)
            .apply()
    }

    fun clearModel(context: Context) {
        prefs(context).edit().remove(KEY_MODEL).remove(KEY_MODEL_NAME).apply()
    }

    fun saveGeminiApiKey(context: Context, apiKey: String) {
        val cleaned = apiKey.trim()
        prefs(context).edit()
            .putString(KEY_GEMINI_API_KEY, cleaned)
            .remove(KEY_GEMINI_MODEL)
            .remove(KEY_GEMINI_MODEL_NAME)
            .apply()
    }

    fun saveGeminiModel(context: Context, modelId: String, displayName: String) {
        prefs(context).edit()
            .putString(KEY_GEMINI_MODEL, modelId)
            .putString(KEY_GEMINI_MODEL_NAME, displayName)
            .apply()
    }

    fun clearGeminiModel(context: Context) {
        prefs(context).edit().remove(KEY_GEMINI_MODEL).remove(KEY_GEMINI_MODEL_NAME).apply()
    }

    fun clearGeminiCredentials(context: Context) {
        prefs(context).edit()
            .remove(KEY_GEMINI_API_KEY)
            .remove(KEY_GEMINI_MODEL)
            .remove(KEY_GEMINI_MODEL_NAME)
            .apply()
    }

    fun clearCredentials(context: Context) {
        prefs(context).edit()
            .remove(KEY_SUBJECT)
            .remove(KEY_EMAIL)
            .remove(KEY_ID_TOKEN)
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_REFRESH_TOKEN)
            .remove(KEY_SCOPE)
            .remove(KEY_EXPIRES_IN)
            .remove(KEY_SAVED_AT)
            .remove(KEY_MODEL)
            .remove(KEY_MODEL_NAME)
            .apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
