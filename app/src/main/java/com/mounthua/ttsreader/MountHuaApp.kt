package com.mounthua.ttsreader

import android.app.Application
import com.mounthua.ttsreader.auth.ChatGptOAuthManager
import com.mounthua.ttsreader.data.NovelDatabase
import com.mounthua.ttsreader.data.SettingsStore
import com.mounthua.ttsreader.playback.NovelPlaybackManager
import com.mounthua.ttsreader.tts.AndroidTtsSynthesizer
import com.mounthua.ttsreader.tts.AudioCacheManager
import com.mounthua.ttsreader.tts.GeminiDialogueAnalyzer
import com.mounthua.ttsreader.tts.GeminiTtsClient
import com.mounthua.ttsreader.tts.HomeGpuTtsClient
import com.mounthua.ttsreader.tts.HybridTtsEngine
import com.mounthua.ttsreader.tts.OpenAiDialogueAnalyzer
import com.mounthua.ttsreader.tts.OpenAiTtsClient

class MountHuaApp : Application() {

    lateinit var database: NovelDatabase
        private set
    lateinit var settingsStore: SettingsStore
        private set
    lateinit var audioCache: AudioCacheManager
        private set
    lateinit var chatGptOAuthManager: ChatGptOAuthManager
        private set
    lateinit var openAiDialogueAnalyzer: OpenAiDialogueAnalyzer
        private set
    lateinit var dialogueAnalyzer: GeminiDialogueAnalyzer
        private set
    lateinit var hybridTtsEngine: HybridTtsEngine
        private set
    lateinit var playbackManager: NovelPlaybackManager
        private set

    override fun onCreate() {
        super.onCreate()
        database = NovelDatabase(this).also { it.ensurePresetCharacters() }
        settingsStore = SettingsStore(this)
        // Store generated LLM TTS audio in persistent filesDir vault so replay/pause never loses voice consistency
        audioCache = AudioCacheManager(filesDir)
        chatGptOAuthManager = ChatGptOAuthManager(settingsStore)
        openAiDialogueAnalyzer = OpenAiDialogueAnalyzer()
        dialogueAnalyzer = GeminiDialogueAnalyzer()

        val geminiTts = GeminiTtsClient(audioCache)
        val openAiTts = OpenAiTtsClient(audioCache)
        val homeGpuTts = HomeGpuTtsClient(audioCache)
        val androidTts = AndroidTtsSynthesizer(this, audioCache)
        hybridTtsEngine = HybridTtsEngine(
            local = com.mounthua.ttsreader.tts.LocalSpeech(this, audioCache),
            geminiTtsClient = geminiTts,
            openAiTtsClient = openAiTts,
            homeGpuTtsClient = homeGpuTts,
            chatGptOAuthManager = chatGptOAuthManager,
            androidTts = androidTts,
            cache = audioCache
        )
        playbackManager = NovelPlaybackManager(
            appContext = this,
            database = database,
            settingsStore = settingsStore,
            chatGptOAuthManager = chatGptOAuthManager,
            openAiAnalyzer = openAiDialogueAnalyzer,
            geminiAnalyzer = dialogueAnalyzer,
            ttsEngine = hybridTtsEngine
        )
    }

    override fun onTerminate() {
        playbackManager.release()
        hybridTtsEngine.release()
        super.onTerminate()
    }
}
