package com.maya.sentinel.data

import android.content.Context
import android.content.SharedPreferences

class MayaPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("maya_sentinel_prefs", Context.MODE_PRIVATE)

    var deviceUrl: String
        get() = prefs.getString(KEY_DEVICE_URL, DEFAULT_DEVICE_URL) ?: DEFAULT_DEVICE_URL
        set(value) {
            val normalized = normalizeUrl(value)
            prefs.edit().putString(KEY_DEVICE_URL, normalized).apply()
        }

    var cloudId: String
        get() = prefs.getString(KEY_CLOUD_ID, DEFAULT_CLOUD_ID) ?: DEFAULT_CLOUD_ID
        set(value) {
            val trimmed = value.trim()
            if (trimmed.length >= 4) {
                prefs.edit().putString(KEY_CLOUD_ID, trimmed).apply()
            }
        }

    var lastDiscoveredIp: String
        get() = prefs.getString(KEY_LAST_IP, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_IP, value.trim()).apply()

    var geminiApiKey: String
        get() = prefs.getString(KEY_GEMINI_API_KEY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_GEMINI_API_KEY, value.trim()).apply()

    var geminiModel: String
        get() = prefs.getString(KEY_GEMINI_MODEL, DEFAULT_GEMINI_MODEL) ?: DEFAULT_GEMINI_MODEL
        set(value) {
            val trimmed = value.trim()
            if (trimmed.isNotEmpty()) {
                prefs.edit().putString(KEY_GEMINI_MODEL, trimmed).apply()
            }
        }

    var ttsEnabled: Boolean
        get() = prefs.getBoolean(KEY_TTS_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_TTS_ENABLED, value).apply()

    var automationRulesJson: String
        get() = prefs.getString(KEY_AUTO_RULES, "") ?: ""
        set(value) = prefs.edit().putString(KEY_AUTO_RULES, value).apply()

    var themeMode: AppThemeMode
        get() = AppThemeMode.fromId(prefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.id))
        set(value) = prefs.edit().putString(KEY_THEME_MODE, value.id).apply()

    var autoCheckUpdates: Boolean
        get() = prefs.getBoolean(KEY_AUTO_CHECK_UPDATES, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_CHECK_UPDATES, value).apply()

    var lastUpdateCheckMs: Long
        get() = prefs.getLong(KEY_LAST_UPDATE_CHECK_MS, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_UPDATE_CHECK_MS, value).apply()

    var skippedUpdateTag: String
        get() = prefs.getString(KEY_SKIPPED_UPDATE_TAG, "") ?: ""
        set(value) = prefs.edit().putString(KEY_SKIPPED_UPDATE_TAG, value.trim()).apply()

    companion object {
        const val DEFAULT_DEVICE_URL = "http://maya.local"
        const val DEFAULT_CLOUD_ID = "maya-sentinel-7788"
        const val DEFAULT_GEMINI_MODEL = "gemini-2.5-flash"
        private const val KEY_DEVICE_URL = "device_url"
        private const val KEY_CLOUD_ID = "cloud_id"
        private const val KEY_LAST_IP = "last_ip"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        private const val KEY_GEMINI_MODEL = "gemini_model"
        private const val KEY_TTS_ENABLED = "tts_enabled"
        private const val KEY_AUTO_RULES = "automation_rules_json"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_AUTO_CHECK_UPDATES = "auto_check_updates"
        private const val KEY_LAST_UPDATE_CHECK_MS = "last_update_check_ms"
        private const val KEY_SKIPPED_UPDATE_TAG = "skipped_update_tag"

        fun normalizeUrl(raw: String): String {
            var u = raw.trim().trimEnd('/')
            if (u.isEmpty()) return DEFAULT_DEVICE_URL
            if (!u.startsWith("http://") && !u.startsWith("https://")) {
                u = "http://$u"
            }
            return u
        }
    }
}
