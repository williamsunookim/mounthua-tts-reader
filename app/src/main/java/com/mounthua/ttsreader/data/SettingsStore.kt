package com.mounthua.ttsreader.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

class SettingsStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _chatGptSession = MutableStateFlow(loadChatGptSession())
    val chatGptSession: StateFlow<ChatGptAuthSession> = _chatGptSession.asStateFlow()

    val current: AppSettings get() = _settings.value
    val currentChatGptSession: ChatGptAuthSession get() = _chatGptSession.value

    private fun loadSettings(): AppSettings {
        val rawEngine = prefs.getString(KEY_ENGINE_MODE, TtsEngineMode.HOME_GPU.name)
            ?: TtsEngineMode.HOME_GPU.name
        // Only ANDROID_TTS stays ANDROID_TTS; any legacy removed modes migrate cleanly to HOME_GPU
        val engineMode = if (rawEngine == TtsEngineMode.ANDROID_TTS.name) {
            TtsEngineMode.ANDROID_TTS
        } else {
            TtsEngineMode.HOME_GPU
        }
        return AppSettings(
            chatGptModel = prefs.getString(KEY_CHATGPT_MODEL, "").orEmpty(),
            apiKeyModel = prefs.getString("api_key_model", "").orEmpty(),
            chatGptCustomClientId = prefs.getString(KEY_CHATGPT_CUSTOM_CLIENT_ID, "") ?: "",
            openAiApiKey = prefs.getString(KEY_OPENAI_API_KEY, "") ?: "",
            engineMode = engineMode,
            useFish = prefs.getBoolean("use_fish", true),
            homeGpuUrl = prefs.getString("home_gpu_url", "").orEmpty(),
            lockVoiceConsistency = prefs.getBoolean(KEY_LOCK_VOICE_CONSISTENCY, true),
            playbackSpeed = prefs.getFloat(KEY_PLAYBACK_SPEED, 1.0f).coerceIn(0.6f, 2.0f),
            prefetchCount = prefs.getInt(KEY_PREFETCH_COUNT, 2).coerceIn(1, 5),
            autoAnalyzeOnOpen = prefs.getBoolean(KEY_AUTO_ANALYZE, true),
            darkTheme = prefs.getBoolean(KEY_DARK_THEME, true)
        )
    }

    private fun loadChatGptSession(): ChatGptAuthSession {
        var hostId = prefs.getString(KEY_OAUTH_HOST_ID, "") ?: ""
        if (!hostId.startsWith("urn:")) {
            hostId = "urn:uuid:" + hostId.ifBlank { UUID.randomUUID().toString() }
            prefs.edit().putString(KEY_OAUTH_HOST_ID, hostId).apply()
        }
        return ChatGptAuthSession(
            accessToken = prefs.getString(KEY_OAUTH_ACCESS_TOKEN, "") ?: "",
            refreshToken = prefs.getString(KEY_OAUTH_REFRESH_TOKEN, "") ?: "",
            expiresAtEpochSec = prefs.getLong(KEY_OAUTH_EXPIRES_AT, 0L),
            clientId = prefs.getString(KEY_OAUTH_CLIENT_ID, "") ?: "",
            userEmail = prefs.getString(KEY_OAUTH_USER_EMAIL, "") ?: "",
            userName = prefs.getString(KEY_OAUTH_USER_NAME, "") ?: "",
            subject = prefs.getString("oauth_subject", "").orEmpty(),
            hostId = hostId
        )
    }

    fun update(transform: (AppSettings) -> AppSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        prefs.edit()
            .putString(KEY_CHATGPT_MODEL, updated.chatGptModel.trim())
            .putString("api_key_model", updated.apiKeyModel.trim())
            .putString(KEY_CHATGPT_CUSTOM_CLIENT_ID, updated.chatGptCustomClientId.trim())
            .putString(KEY_OPENAI_API_KEY, updated.openAiApiKey.trim())
            .putBoolean("use_fish", updated.useFish)
            .putString("home_gpu_url", updated.homeGpuUrl.trim().trimEnd('/'))
            .putString(KEY_ENGINE_MODE, updated.engineMode.name)
            .putBoolean(KEY_LOCK_VOICE_CONSISTENCY, updated.lockVoiceConsistency)
            .putFloat(KEY_PLAYBACK_SPEED, updated.playbackSpeed)
            .putInt(KEY_PREFETCH_COUNT, updated.prefetchCount)
            .putBoolean(KEY_AUTO_ANALYZE, updated.autoAnalyzeOnOpen)
            .putBoolean(KEY_DARK_THEME, updated.darkTheme)
            .apply()
    }

    fun saveChatGptSession(session: ChatGptAuthSession) {
        _chatGptSession.value = session
        prefs.edit()
            .putString("oauth_subject", session.subject)
            .putString(KEY_OAUTH_ACCESS_TOKEN, session.accessToken)
            .putString(KEY_OAUTH_REFRESH_TOKEN, session.refreshToken)
            .putLong(KEY_OAUTH_EXPIRES_AT, session.expiresAtEpochSec)
            .putString(KEY_OAUTH_CLIENT_ID, session.clientId)
            .putString(KEY_OAUTH_USER_EMAIL, session.userEmail)
            .putString(KEY_OAUTH_USER_NAME, session.userName)
            .putString(KEY_OAUTH_HOST_ID, session.hostId)
            .apply()
    }

    fun clearChatGptSession() {
        val hostId = _chatGptSession.value.hostId
        val clientId = _chatGptSession.value.clientId
        saveChatGptSession(ChatGptAuthSession(clientId = clientId, hostId = hostId))
    }

    companion object {
        private const val PREFS_NAME = "mounthua_tts_settings"
        private const val KEY_CHATGPT_MODEL = "chatgpt_model"
        private const val KEY_CHATGPT_CUSTOM_CLIENT_ID = "chatgpt_custom_client_id"
        private const val KEY_OPENAI_API_KEY = "openai_api_key"
        private const val KEY_ENGINE_MODE = "engine_mode"
        private const val KEY_LOCK_VOICE_CONSISTENCY = "lock_voice_consistency"
        private const val KEY_PLAYBACK_SPEED = "playback_speed"
        private const val KEY_PREFETCH_COUNT = "prefetch_count"
        private const val KEY_AUTO_ANALYZE = "auto_analyze"
        private const val KEY_DARK_THEME = "dark_theme"

        private const val KEY_OAUTH_ACCESS_TOKEN = "oauth_access_token"
        private const val KEY_OAUTH_REFRESH_TOKEN = "oauth_refresh_token"
        private const val KEY_OAUTH_EXPIRES_AT = "oauth_expires_at"
        private const val KEY_OAUTH_CLIENT_ID = "oauth_client_id"
        private const val KEY_OAUTH_USER_EMAIL = "oauth_user_email"
        private const val KEY_OAUTH_USER_NAME = "oauth_user_name"
        private const val KEY_OAUTH_HOST_ID = "oauth_host_id"
    }
}
