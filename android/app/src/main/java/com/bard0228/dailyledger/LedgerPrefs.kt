package com.bard0228.dailyledger

import android.content.Context

object LedgerPrefs {
    private const val PREF_NAME = "daily_ledger_prefs"
    private const val KEY_WEB_APP_URL = "web_app_url"
    private const val KEY_API_TOKEN = "api_token"
    private const val KEY_PERSISTENT_NOTIF = "persistent_notif"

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

    fun saveConfig(context: Context, webAppUrl: String, apiToken: String, persistentNotif: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_WEB_APP_URL, webAppUrl.trim())
            .putString(KEY_API_TOKEN, apiToken.trim())
            .putBoolean(KEY_PERSISTENT_NOTIF, persistentNotif)
            .apply()
    }

    fun isConfigured(context: Context): Boolean {
        return getWebAppUrl(context).startsWith("https://") && getApiToken(context).isNotEmpty()
    }
}
