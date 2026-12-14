package com.mounthua.ttsreader

import android.app.Application
import com.mounthua.ttsreader.data.NovelDatabase
import com.mounthua.ttsreader.data.SettingsStore
import com.mounthua.ttsreader.playback.NovelPlaybackManager
import com.mounthua.ttsreader.tts.AndroidTtsSynthesizer
import com.mounthua.ttsreader.tts.AudioCacheManager
import com.mounthua.ttsreader.tts.GeminiDialogueAnalyzer
import com.mounthua.ttsreader.tts.GeminiTtsClient
import com.mounthua.ttsreader.tts.HybridTtsEngine

class MountHuaApp : Application() {

    lateinit var database: NovelDatabase
        private set
    lateinit var settingsStore: SettingsStore
        private set
    lateinit var audioCache: AudioCacheManager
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
        audioCache = AudioCacheManager(cacheDir)
        dialogueAnalyzer = GeminiDialogueAnalyzer()
        val geminiTts = GeminiTtsClient(audioCache)
        val androidTts = AndroidTtsSynthesizer(this, audioCache)
        hybridTtsEngine = HybridTtsEngine(geminiTts, androidTts, audioCache)
        playbackManager = NovelPlaybackManager(
            appContext = this,
            database = database,
            settingsStore = settingsStore,
            dialogueAnalyzer = dialogueAnalyzer,
            ttsEngine = hybridTtsEngine
        )
    }

    override fun onTerminate() {
        playbackManager.release()
        hybridTtsEngine.release()
        super.onTerminate()
    }
}
