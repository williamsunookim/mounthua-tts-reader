package com.mounthua.ttsreader.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    val current: AppSettings get() = _settings.value

    private fun load(): AppSettings {
        val engineName = prefs.getString(KEY_ENGINE_MODE, TtsEngineMode.GEMINI_TTS.name)
            ?: TtsEngineMode.GEMINI_TTS.name
        return AppSettings(
            geminiApiKey = prefs.getString(KEY_API_KEY, "") ?: "",
            engineMode = runCatching { TtsEngineMode.valueOf(engineName) }
                .getOrDefault(TtsEngineMode.GEMINI_TTS),
            autoFallbackToAndroid = prefs.getBoolean(KEY_AUTO_FALLBACK, true),
            analysisModel = prefs.getString(KEY_ANALYSIS_MODEL, "gemini-2.5-flash") ?: "gemini-2.5-flash",
            ttsModel = prefs.getString(KEY_TTS_MODEL, "gemini-2.5-flash-preview-tts")
                ?: "gemini-2.5-flash-preview-tts",
            playbackSpeed = prefs.getFloat(KEY_PLAYBACK_SPEED, 1.0f).coerceIn(0.6f, 2.0f),
            prefetchCount = prefs.getInt(KEY_PREFETCH_COUNT, 2).coerceIn(1, 5),
            autoAnalyzeOnOpen = prefs.getBoolean(KEY_AUTO_ANALYZE, true),
            darkTheme = prefs.getBoolean(KEY_DARK_THEME, true)
        )
    }

    fun update(transform: (AppSettings) -> AppSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        prefs.edit()
            .putString(KEY_API_KEY, updated.geminiApiKey.trim())
            .putString(KEY_ENGINE_MODE, updated.engineMode.name)
            .putBoolean(KEY_AUTO_FALLBACK, updated.autoFallbackToAndroid)
            .putString(KEY_ANALYSIS_MODEL, updated.analysisModel)
            .putString(KEY_TTS_MODEL, updated.ttsModel)
            .putFloat(KEY_PLAYBACK_SPEED, updated.playbackSpeed)
            .putInt(KEY_PREFETCH_COUNT, updated.prefetchCount)
            .putBoolean(KEY_AUTO_ANALYZE, updated.autoAnalyzeOnOpen)
            .putBoolean(KEY_DARK_THEME, updated.darkTheme)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "mounthua_tts_settings"
        private const val KEY_API_KEY = "gemini_api_key"
        private const val KEY_ENGINE_MODE = "engine_mode"
        private const val KEY_AUTO_FALLBACK = "auto_fallback"
        private const val KEY_ANALYSIS_MODEL = "analysis_model"
        private const val KEY_TTS_MODEL = "tts_model"
        private const val KEY_PLAYBACK_SPEED = "playback_speed"
        private const val KEY_PREFETCH_COUNT = "prefetch_count"
        private const val KEY_AUTO_ANALYZE = "auto_analyze"
        private const val KEY_DARK_THEME = "dark_theme"
    }
}
