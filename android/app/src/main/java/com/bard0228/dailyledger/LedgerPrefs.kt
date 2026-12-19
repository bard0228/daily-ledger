package com.bard0228.dailyledger

import android.content.Context

object LedgerPrefs {
    private const val PREF_NAME = "daily_ledger_prefs"
    private const val KEY_WEB_APP_URL = "web_app_url"
    private const val KEY_API_TOKEN = "api_token"
    private const val KEY_PERSISTENT_NOTIF = "persistent_notif"

    private const val KEY_AI_PROVIDER = "ai_provider"
    private const val KEY_GEMINI_API_KEY = "gemini_api_key"
    private const val KEY_GEMINI_MODEL = "gemini_model"
    private const val KEY_OPENROUTER_API_KEY = "openrouter_api_key"
    private const val KEY_THINKING_LEVEL = "thinking_level"
    private const val KEY_DESIRED_THINKING_LEVEL = "desired_thinking_level"

    const val PROVIDER_GEMINI = "gemini"
    const val PROVIDER_OPENROUTER = "openrouter"
    const val OPENROUTER_FREE_MODEL = "openrouter/free"
    const val DEFAULT_GEMINI_MODEL = "gemini-2.5-flash"

    fun getWebAppUrl(context: Context): String {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_WEB_APP_URL, "")?.trim() ?: ""
    }

    fun getApiToken(context: Context): String {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_API_TOKEN, "")?.trim() ?: ""
    }

    fun isPersistentNotificationEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_PERSISTENT_NOTIF, false)
    }

    fun getAiProvider(context: Context): String {
        val v = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_AI_PROVIDER, PROVIDER_GEMINI)?.trim()
        return if (v == PROVIDER_OPENROUTER) PROVIDER_OPENROUTER else PROVIDER_GEMINI
    }

    fun getGeminiApiKey(context: Context): String {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_GEMINI_API_KEY, "")?.trim() ?: ""
    }

    fun getGeminiModel(context: Context): String {
        val v = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_GEMINI_MODEL, DEFAULT_GEMINI_MODEL)?.trim() ?: ""
        return v.ifEmpty { DEFAULT_GEMINI_MODEL }
    }

    fun getOpenRouterApiKey(context: Context): String {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_OPENROUTER_API_KEY, "")?.trim() ?: ""
    }

    fun getThinkingLevel(context: Context): String {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_THINKING_LEVEL, ThinkingConfig.DEFAULT_TIER)
        return ThinkingConfig.normalizeTier(raw)
    }

    fun getDesiredThinkingLevel(context: Context): String {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_DESIRED_THINKING_LEVEL, null)
        return if (raw != null) {
            ThinkingConfig.normalizeTier(raw)
        } else {
            getThinkingLevel(context)
        }
    }

    fun getActiveAiApiKey(context: Context): String {
        return if (getAiProvider(context) == PROVIDER_OPENROUTER) {
            getOpenRouterApiKey(context)
        } else {
            getGeminiApiKey(context)
        }
    }

    fun isAiConfigured(context: Context): Boolean {
        return getActiveAiApiKey(context).isNotEmpty()
    }

    fun saveConfig(
        context: Context,
        webAppUrl: String,
        apiToken: String,
        persistentNotif: Boolean,
        aiProvider: String = getAiProvider(context),
        geminiApiKey: String = getGeminiApiKey(context),
        geminiModel: String = getGeminiModel(context),
        openRouterApiKey: String = getOpenRouterApiKey(context),
        thinkingLevel: String = getThinkingLevel(context),
        desiredThinkingLevel: String = thinkingLevel
    ) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_WEB_APP_URL, webAppUrl.trim())
            .putString(KEY_API_TOKEN, apiToken.trim())
            .putBoolean(KEY_PERSISTENT_NOTIF, persistentNotif)
            .putString(KEY_AI_PROVIDER, if (aiProvider == PROVIDER_OPENROUTER) PROVIDER_OPENROUTER else PROVIDER_GEMINI)
            .putString(KEY_GEMINI_API_KEY, geminiApiKey.trim())
            .putString(KEY_GEMINI_MODEL, geminiModel.trim().ifEmpty { DEFAULT_GEMINI_MODEL })
            .putString(KEY_OPENROUTER_API_KEY, openRouterApiKey.trim())
            .putString(KEY_THINKING_LEVEL, ThinkingConfig.normalizeTier(thinkingLevel))
            .putString(KEY_DESIRED_THINKING_LEVEL, ThinkingConfig.normalizeTier(desiredThinkingLevel))
            .apply()
    }

    fun isConfigured(context: Context): Boolean {
        return getWebAppUrl(context).startsWith("https://") && getApiToken(context).isNotEmpty()
    }
}
