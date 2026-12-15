package com.mounthua.ttsreader.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.mounthua.ttsreader.auth.ChatGptOAuthManager
import com.mounthua.ttsreader.data.ChapterContent
import com.mounthua.ttsreader.data.CharacterProfile
import com.mounthua.ttsreader.data.DialogueSegment
import com.mounthua.ttsreader.data.LlmProvider
import com.mounthua.ttsreader.data.LocalSpeakerHeuristic
import com.mounthua.ttsreader.data.MountHuaPresets
import com.mounthua.ttsreader.data.NovelBook
import com.mounthua.ttsreader.data.NovelDatabase
import com.mounthua.ttsreader.data.NovelTextParser
import com.mounthua.ttsreader.data.SegmentType
import com.mounthua.ttsreader.data.SettingsStore
import com.mounthua.ttsreader.data.TtsEngineMode
import com.mounthua.ttsreader.tts.GeminiDialogueAnalyzer
import com.mounthua.ttsreader.tts.HybridTtsEngine
import com.mounthua.ttsreader.tts.OpenAiDialogueAnalyzer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class SleepTimerOption(val label: String, val minutes: Int?) {
    OFF("꺼짐", null),
    MIN_15("15분", 15),
    MIN_30("30분", 30),
    MIN_60("60분", 60),
    END_OF_CHAPTER("이 화 끝나면 정지", -1)
}

data class PlaybackUiState(
    val book: NovelBook? = null,
    val chapter: ChapterContent? = null,
    val segments: List<DialogueSegment> = emptyList(),
    val currentSegmentIndex: Int = 0,
    val isPlaying: Boolean = false,
    val isSynthesizing: Boolean = false,
    val isPreparingChapterAudio: Boolean = false,
    val chapterAudioProgressDone: Int = 0,
    val chapterAudioProgressTotal: Int = 0,
    val isAnalyzingChapter: Boolean = false,
    val analysisProgress: String = "",
    val nextChapterPrefetchStatus: String? = null,
    val activeEngineUsed: TtsEngineMode? = null,
    val statusNotice: String? = null,
    val errorMessage: String? = null,
    val sleepTimerOption: SleepTimerOption = SleepTimerOption.OFF,
    val sleepRemainingSeconds: Int? = null,
    val currentPositionMs: Long = 0L,
    val currentDurationMs: Long = 0L
) {
    val currentSegment: DialogueSegment?
        get() = segments.getOrNull(currentSegmentIndex)
}

class NovelPlaybackManager(
    private val appContext: Context,
    private val database: NovelDatabase,
    private val settingsStore: SettingsStore,
    private val chatGptOAuthManager: ChatGptOAuthManager,
    private val openAiAnalyzer: OpenAiDialogueAnalyzer,
    private val geminiAnalyzer: GeminiDialogueAnalyzer,
    private val ttsEngine: HybridTtsEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val _characters = MutableStateFlow<Map<String, CharacterProfile>>(emptyMap())
    val characters: StateFlow<Map<String, CharacterProfile>> = _characters.asStateFlow()

    private var exoPlayer: ExoPlayer? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var playerReadyDeferred: CompletableDeferred<ExoPlayer>? = null

    private var activeLoadJob: Job? = null
    private var openChapterJob: Job? = null
    private var prepareChapterAudioJob: Job? = null
    private var analyzeJob: Job? = null
    private var nextChapterAnalyzeJob: Job? = null
    private var nextChapterAudioJob: Job? = null
    private var prefetchingChapterKey: Pair<Long, Int>? = null
    private var prefetchingAudioChapterKey: Pair<Long, Int>? = null
    private var sleepTimerJob: Job? = null
    private var progressTickerJob: Job? = null

    private var loadedChapterId: Long = -1L
    private var loadedSegmentIndex: Int = -1
    private var loadedFileKey: String = ""
    private var isPreviewPlaying: Boolean = false

    @Volatile
    private var desiredPlaying: Boolean = false

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPreviewPlaying) return
            _state.update { it.copy(isPlaying = isPlaying) }
            if (!isPlaying && !desiredPlaying) {
                saveProgressNow()
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (isPreviewPlaying) return
            // Handles audio focus loss or becoming noisy (Bluetooth disconnect)
            if (!playWhenReady && (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS ||
                    reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY)
            ) {
                desiredPlaying = false
                activeLoadJob?.cancel()
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isSynthesizing = false,
                        statusNotice = if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY) {
                            "이어폰 연결 해제로 일시정지됨"
                        } else {
                            "다른 오디오 재생으로 일시정지됨"
                        }
                    )
                }
                saveProgressNow()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                if (isPreviewPlaying) {
                    isPreviewPlaying = false
                    return
                }
                if (desiredPlaying) {
                    onCurrentSegmentCompleted()
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            isPreviewPlaying = false
            desiredPlaying = false
            _state.update {
                it.copy(
                    isPlaying = false,
                    isSynthesizing = false,
                    errorMessage = "오디오 재생 오류: ${error.localizedMessage ?: error.errorCodeName}"
                )
            }
        }
    }

    init {
        reloadCharacters()
        startProgressTicker()
    }

    fun reloadCharacters() {
        scope.launch {
            val all = withContext(Dispatchers.IO) { database.getAllCharacters() }
            _characters.value = all.associateBy { it.name }
        }
    }

    fun getCharacterProfile(name: String): CharacterProfile {
        val map = _characters.value
        return map[name]
            ?: map[MountHuaPresets.NARRATOR_NAME]
            ?: MountHuaPresets.defaultCharacters.first()
    }

    internal fun attachExoPlayer(player: ExoPlayer) {
        exoPlayer?.removeListener(playerListener)
        exoPlayer = player
        player.addListener(playerListener)
        player.playbackParameters = PlaybackParameters(settingsStore.current.playbackSpeed)
        playerReadyDeferred?.complete(player)
    }

    internal fun detachExoPlayer() {
        saveProgressNow()
        exoPlayer?.removeListener(playerListener)
        exoPlayer = null
    }

    private suspend fun ensureServiceAndPlayer(): ExoPlayer {
        exoPlayer?.let { return it }

        val deferred = playerReadyDeferred ?: CompletableDeferred<ExoPlayer>().also {
            playerReadyDeferred = it
        }

        if (controllerFuture == null) {
            val token = SessionToken(
                appContext,
                ComponentName(appContext, NovelPlaybackService::class.java)
            )
            val future = MediaController.Builder(appContext, token).buildAsync()
            controllerFuture = future
            future.addListener({
                // Connecting controller ensures MediaSessionService is started and bound
                runCatching { future.get() }
            }, ContextCompat.getMainExecutor(appContext))
        }

        return deferred.await()
    }

    /**
     * Opens a book at a specific chapter & segment without auto-playing (unless [autoPlay] is true).
     */
    fun openChapter(
        bookId: Long,
        chapterIndex: Int,
        segmentIndex: Int = 0,
        positionMs: Long = 0L,
        autoPlay: Boolean = false
    ) {
        pause()
        openChapterJob?.cancel()
        prepareChapterAudioJob?.cancel()
        prepareChapterAudioJob = null
        analyzeJob?.cancel()
        nextChapterAudioJob?.cancel()
        nextChapterAudioJob = null
        prefetchingAudioChapterKey = null

        val targetKey = bookId to chapterIndex
        val joiningPrefetch = prefetchingChapterKey == targetKey && nextChapterAnalyzeJob?.isActive == true
        if (!joiningPrefetch) {
            nextChapterAnalyzeJob?.cancel()
            nextChapterAnalyzeJob = null
            prefetchingChapterKey = null
        }

        openChapterJob = scope.launch {
            if (joiningPrefetch) {
                val (bookPreview, chapterPreview) = withContext(Dispatchers.IO) {
                    database.getBook(bookId) to database.getChapter(bookId, chapterIndex)
                }
                if (bookPreview != null && chapterPreview != null) {
                    val existingSegs = withContext(Dispatchers.IO) { database.getSegments(chapterPreview.id) }
                    _state.update {
                        it.copy(
                            book = bookPreview,
                            chapter = chapterPreview,
                            segments = existingSegs,
                            currentSegmentIndex = segmentIndex.coerceIn(0, (existingSegs.size - 1).coerceAtLeast(0)),
                            isPlaying = false,
                            isSynthesizing = false,
                            isAnalyzingChapter = true,
                            analysisProgress = "미리 분석하던 다음 화 마무리 중...",
                            nextChapterPrefetchStatus = null,
                            errorMessage = null,
                            statusNotice = null
                        )
                    }
                }
                nextChapterAnalyzeJob?.join()
            }

            val (book, chapter, loadedSegments) = withContext(Dispatchers.IO) {
                val b = database.getBook(bookId)
                val ch = database.getChapter(bookId, chapterIndex)
                if (b == null || ch == null) return@withContext Triple(null, null, emptyList<DialogueSegment>())

                var segs = database.getSegments(ch.id)
                if (segs.isEmpty()) {
                    val rawSegs = NovelTextParser.splitChapterIntoSegments(ch.rawText)
                    val chars = database.getAllCharacters()
                    segs = LocalSpeakerHeuristic.attributeSpeakers(ch.id, rawSegs, chars)
                    database.saveSegments(ch.id, segs, markAnalyzed = false)
                }
                Triple(b, ch, segs)
            }

            if (book == null || chapter == null) {
                _state.update {
                    it.copy(
                        isAnalyzingChapter = false,
                        analysisProgress = "",
                        errorMessage = "화를 불러올 수 없습니다."
                    )
                }
                return@launch
            }

            val clampedIndex = segmentIndex.coerceIn(0, (loadedSegments.size - 1).coerceAtLeast(0))
            loadedChapterId = -1L
            loadedSegmentIndex = -1
            loadedFileKey = ""

            _state.update {
                it.copy(
                    book = book,
                    chapter = chapter,
                    segments = loadedSegments,
                    currentSegmentIndex = clampedIndex,
                    isPlaying = false,
                    isSynthesizing = false,
                    isAnalyzingChapter = false,
                    analysisProgress = "",
                    nextChapterPrefetchStatus = null,
                    errorMessage = null,
                    statusNotice = null,
                    currentPositionMs = positionMs,
                    currentDurationMs = 0L
                )
            }

            withContext(Dispatchers.IO) {
                database.updateReadingProgress(book.id, chapter.chapterIndex, clampedIndex, positionMs)
            }

            val settings = settingsStore.current
            if (!chapter.isAnalyzed && canRunAutoAnalysis(settings)) {
                analyzeCurrentChapter(resumePlayAfter = autoPlay)
            } else {
                if (autoPlay && loadedSegments.isNotEmpty()) {
                    if (shouldPreRenderChapter(settings)) {
                        prepareCurrentChapterAudio(
                            startSegmentIndex = clampedIndex,
                            initialPositionMs = positionMs,
                            autoPlayWhenDone = true
                        )
                    } else {
                        playSegmentAt(clampedIndex, initialPositionMs = positionMs)
                    }
                } else {
                    scheduleNextChapterAnalysis(delayMs = 1500L)
                }
            }
        }
    }

    /**
     * Lazy single-chapter LLM analysis: ONLY the active chapter is analyzed on demand,
     * then permanently cached in SQLite so 1,000-chapter novels never burn quota upfront.
     */
    fun analyzeCurrentChapter(forceReanalyze: Boolean = false, resumePlayAfter: Boolean = false) {
        val current = _state.value
        val chapter = current.chapter ?: return
        val segments = current.segments
        if (segments.isEmpty()) return

        val settings = settingsStore.current
        if (chapter.isAnalyzed && !forceReanalyze) {
            if (resumePlayAfter) playSegmentAt(current.currentSegmentIndex)
            return
        }

        val providerLabel = if (settings.llmProvider == LlmProvider.CHATGPT_OAUTH) "ChatGPT" else "Gemini"

        if (settings.llmProvider == LlmProvider.GEMINI_API && settings.geminiApiKey.isBlank()) {
            _state.update {
                it.copy(statusNotice = "설정에서 Gemini API 키를 입력하거나 ChatGPT로 로그인해 주세요.")
            }
            if (resumePlayAfter) playSegmentAt(current.currentSegmentIndex)
            return
        }
        if (settings.llmProvider == LlmProvider.CHATGPT_OAUTH &&
            !settingsStore.currentChatGptSession.isSignedIn &&
            settings.openAiApiKey.isBlank()
        ) {
            _state.update {
                it.copy(statusNotice = "설정에서 'ChatGPT로 로그인'을 완료하면 현재 화의 화자·성격을 AI가 분석합니다.")
            }
            if (resumePlayAfter) playSegmentAt(current.currentSegmentIndex)
            return
        }

        analyzeJob?.cancel()
        analyzeJob = scope.launch {
            _state.update {
                it.copy(
                    isAnalyzingChapter = true,
                    analysisProgress = "${providerLabel}가 현재 1화만 화자·성격 분석 중... (0/${segments.size})",
                    errorMessage = null
                )
            }

            try {
                val existingChars = withContext(Dispatchers.IO) { database.getAllCharacters() }
                val result = runLlmAnalysis(
                    chapter = chapter,
                    settings = settings,
                    segments = segments,
                    existingCharacters = existingChars,
                    onProgress = { done, total ->
                        _state.update {
                            it.copy(analysisProgress = "$providerLabel 화자·감정 분석 중... ($done/$total)")
                        }
                    }
                )

                withContext(Dispatchers.IO) {
                    for (newChar in result.newlyDiscoveredCharacters) {
                        database.upsertCharacter(newChar)
                    }
                    database.saveSegments(chapter.id, result.segments, markAnalyzed = true, memo = result.memo)
                }

                reloadCharacters()
                val updatedChapter = chapter.copy(isAnalyzed = true)
                val newNotice = if (result.newlyDiscoveredCharacters.isNotEmpty()) {
                    val names = result.newlyDiscoveredCharacters.joinToString(", ") { it.name }
                    "$providerLabel 분석 완료 · DB 영구 저장 · 새 인물: $names"
                } else {
                    "$providerLabel 1화 분석 완료 · DB 영구 저장됨"
                }

                loadedFileKey = ""
                _state.update {
                    it.copy(
                        chapter = updatedChapter,
                        segments = result.segments,
                        isAnalyzingChapter = false,
                        analysisProgress = "",
                        statusNotice = newNotice
                    )
                }

                if (resumePlayAfter) {
                    if (shouldPreRenderChapter(settingsStore.current)) {
                        prepareCurrentChapterAudio(
                            startSegmentIndex = _state.value.currentSegmentIndex,
                            initialPositionMs = _state.value.currentPositionMs,
                            autoPlayWhenDone = true
                        )
                    } else {
                        playSegmentAt(_state.value.currentSegmentIndex)
                    }
                } else {
                    scheduleNextChapterAnalysis(delayMs = if (desiredPlaying || _state.value.isPlaying) 0L else 1200L)
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isAnalyzingChapter = false,
                        analysisProgress = "",
                        errorMessage = "$providerLabel 화자 분석 실패 (기본 화자로 재생 가능): ${e.message}"
                    )
                }
                if (resumePlayAfter) {
                    playSegmentAt(_state.value.currentSegmentIndex)
                }
            }
        }
    }

    private fun canRunAutoAnalysis(settings: com.mounthua.ttsreader.data.AppSettings): Boolean {
        if (!settings.autoAnalyzeOnOpen) return false
        return when (settings.llmProvider) {
            LlmProvider.CHATGPT_OAUTH ->
                settingsStore.currentChatGptSession.isSignedIn || settings.openAiApiKey.isNotBlank()
            LlmProvider.GEMINI_API ->
                settings.geminiApiKey.isNotBlank()
        }
    }

    private suspend fun runLlmAnalysis(
        chapter: ChapterContent,
        settings: com.mounthua.ttsreader.data.AppSettings,
        segments: List<DialogueSegment>,
        existingCharacters: List<CharacterProfile>,
        onProgress: (completed: Int, total: Int) -> Unit
    ): com.mounthua.ttsreader.tts.AnalysisResult {
        return when (settings.llmProvider) {
            LlmProvider.CHATGPT_OAUTH -> {
                val token = if (settings.openAiApiKey.isNotBlank()) {
                    settings.openAiApiKey
                } else {
                    chatGptOAuthManager.getValidAccessToken()
                }
                if (settings.openAiApiKey.isBlank()) {
                    check(openAiAnalyzer.catalog(token).any { it.id == settings.chatGptModel }) {
                        "설정에서 현재 계정으로 사용할 분석 모델을 선택해 주세요."
                    }
                }
                openAiAnalyzer.analyzeChapter(
                    previousScene = withContext(Dispatchers.IO) { database.previousScene(chapter) },
                    bearerToken = token,
                    model = if (settings.openAiApiKey.isNotBlank()) settings.apiKeyModel else settings.chatGptModel,
                    segments = segments,
                    existingCharacters = existingCharacters,
                    onProgress = onProgress
                )
            }

            LlmProvider.GEMINI_API -> {
                geminiAnalyzer.analyzeChapter(
                    apiKey = settings.geminiApiKey,
                    model = settings.analysisModel,
                    segments = segments,
                    existingCharacters = existingCharacters,
                    onProgress = onProgress
                )
            }
        }
    }

    /**
     * While the user is actively reading/playing the current chapter, silently pre-analyze
     * the next chapter (chapterIndex + 1) in the background so chapter transition is seamless.
     */
    private fun scheduleNextChapterAnalysis(delayMs: Long = 0L) {
        val current = _state.value
        val book = current.book ?: return
        val chapter = current.chapter ?: return
        val settings = settingsStore.current

        if (analyzeJob?.isActive == true) return

        val nextIndex = chapter.chapterIndex + 1
        if (nextIndex >= book.totalChapters) {
            _state.update { it.copy(nextChapterPrefetchStatus = null) }
            return
        }

        // If LLM auto-analysis is disabled or unavailable, still pre-synthesize next chapter's local/free audio
        if (!canRunAutoAnalysis(settings)) {
            scheduleNextChapterAudioPrefetch(
                bookId = book.id,
                nextChapterIndex = nextIndex,
                currentChapterIndex = chapter.chapterIndex
            )
            return
        }

        val targetKey = book.id to nextIndex
        if (prefetchingChapterKey == targetKey && nextChapterAnalyzeJob?.isActive == true) {
            return
        }

        nextChapterAnalyzeJob?.cancel()
        prefetchingChapterKey = targetKey

        nextChapterAnalyzeJob = scope.launch {
            try {
                if (delayMs > 0L) {
                    delay(delayMs)
                }
                val nextChapter = withContext(Dispatchers.IO) {
                    database.getChapter(book.id, nextIndex)
                } ?: return@launch

                if (nextChapter.isAnalyzed) {
                    if (_state.value.book?.id == book.id && _state.value.chapter?.chapterIndex == chapter.chapterIndex) {
                        _state.update { it.copy(nextChapterPrefetchStatus = "다음 화 분석 완료") }
                    }
                    scheduleNextChapterAudioPrefetch(
                        bookId = book.id,
                        nextChapterIndex = nextIndex,
                        currentChapterIndex = chapter.chapterIndex
                    )
                    return@launch
                }

                val nextSegments = withContext(Dispatchers.IO) {
                    var segs = database.getSegments(nextChapter.id)
                    if (segs.isEmpty()) {
                        val rawSegs = NovelTextParser.splitChapterIntoSegments(nextChapter.rawText)
                        val chars = database.getAllCharacters()
                        segs = LocalSpeakerHeuristic.attributeSpeakers(nextChapter.id, rawSegs, chars)
                        database.saveSegments(nextChapter.id, segs, markAnalyzed = false)
                    }
                    segs
                }
                if (nextSegments.isEmpty()) return@launch

                val providerLabel = if (settings.llmProvider == LlmProvider.CHATGPT_OAUTH) "ChatGPT" else "Gemini"
                if (_state.value.book?.id == book.id && _state.value.chapter?.chapterIndex == chapter.chapterIndex) {
                    _state.update {
                        it.copy(nextChapterPrefetchStatus = "다음 화 $providerLabel 분석 중... (0/${nextSegments.size})")
                    }
                }

                val existingChars = withContext(Dispatchers.IO) { database.getAllCharacters() }
                val result = runLlmAnalysis(
                    chapter = nextChapter,
                    settings = settings,
                    segments = nextSegments,
                    existingCharacters = existingChars,
                    onProgress = { done, total ->
                        val activeBookId = _state.value.book?.id
                        val activeIdx = _state.value.chapter?.chapterIndex
                        if (activeBookId == book.id && activeIdx == chapter.chapterIndex) {
                            _state.update {
                                it.copy(nextChapterPrefetchStatus = "다음 화 $providerLabel 분석 중... ($done/$total)")
                            }
                        } else if (activeBookId == book.id && activeIdx == nextIndex) {
                            _state.update {
                                it.copy(analysisProgress = "미리 분석하던 다음 화 마무리 중... ($done/$total)")
                            }
                        }
                    }
                )

                withContext(Dispatchers.IO) {
                    for (newChar in result.newlyDiscoveredCharacters) {
                        database.upsertCharacter(newChar)
                    }
                    database.saveSegments(nextChapter.id, result.segments, markAnalyzed = true, memo = result.memo)
                }

                reloadCharacters()
                if (_state.value.book?.id == book.id && _state.value.chapter?.chapterIndex == chapter.chapterIndex) {
                    _state.update { it.copy(nextChapterPrefetchStatus = "다음 화 분석 완료") }
                    scheduleNextChapterAudioPrefetch(
                        bookId = book.id,
                        nextChapterIndex = nextIndex,
                        currentChapterIndex = chapter.chapterIndex
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                // Silent failure so background prefetch never interrupts current chapter playback
                if (_state.value.book?.id == book.id && _state.value.chapter?.chapterIndex == chapter.chapterIndex) {
                    _state.update { it.copy(nextChapterPrefetchStatus = null) }
                }
            } finally {
                if (prefetchingChapterKey == targetKey) {
                    prefetchingChapterKey = null
                }
            }
        }
    }

    /**
     * Sequentially pre-synthesizes the next chapter's audio into the persistent WAV vault
     * while the current chapter is being read, yielding whenever the active chapter needs TTS.
     */
    private fun scheduleNextChapterAudioPrefetch(
        bookId: Long,
        nextChapterIndex: Int,
        currentChapterIndex: Int
    ) {
        val targetKey = bookId to nextChapterIndex
        if (prefetchingAudioChapterKey == targetKey && nextChapterAudioJob?.isActive == true) {
            return
        }

        val initialSettings = settingsStore.current
        // For local Supertonic, skip until the local model is installed
        if (initialSettings.engineMode == TtsEngineMode.SUPERTONIC && !ttsEngine.local.install.value.ready) {
            return
        }
        // For Home GPU, skip if no server URL is configured
        if (initialSettings.engineMode == TtsEngineMode.HOME_GPU && initialSettings.homeGpuUrl.isBlank()) {
            return
        }

        nextChapterAudioJob?.cancel()
        prefetchingAudioChapterKey = targetKey

        nextChapterAudioJob = scope.launch {
            try {
                // Brief initial yield so the active chapter's own lookahead gets first priority
                delay(1200L)

                val nextChapter = withContext(Dispatchers.IO) {
                    database.getChapter(bookId, nextChapterIndex)
                } ?: return@launch

                val nextSegments = withContext(Dispatchers.IO) {
                    var segs = database.getSegments(nextChapter.id)
                    if (segs.isEmpty()) {
                        val rawSegs = NovelTextParser.splitChapterIntoSegments(nextChapter.rawText)
                        val chars = database.getAllCharacters()
                        segs = LocalSpeakerHeuristic.attributeSpeakers(nextChapter.id, rawSegs, chars)
                        database.saveSegments(nextChapter.id, segs, markAnalyzed = false)
                    }
                    segs
                }
                if (nextSegments.isEmpty()) return@launch

                // Local & Home GPU engines are free -> pre-synthesize entire next chapter.
                // Paid cloud TTS engines -> pre-synthesize only first 2 lines to avoid unnecessary spend.
                val maxToSynthesize = when (initialSettings.engineMode) {
                    TtsEngineMode.SUPERTONIC,
                    TtsEngineMode.ANDROID_TTS,
                    TtsEngineMode.HOME_GPU -> nextSegments.size
                    TtsEngineMode.GEMINI_TTS,
                    TtsEngineMode.OPENAI_TTS -> 2.coerceAtMost(nextSegments.size)
                }

                for (i in 0 until maxToSynthesize) {
                    if (!isActive) return@launch
                    val stateNow = _state.value
                    if (stateNow.book?.id != bookId || stateNow.chapter?.chapterIndex != currentChapterIndex) {
                        return@launch
                    }

                    // Yield while foreground playback is actively synthesizing a line
                    while (isActive && _state.value.isSynthesizing) {
                        delay(400L)
                    }

                    val liveSettings = settingsStore.current
                    if (liveSettings.engineMode != initialSettings.engineMode) {
                        return@launch
                    }

                    _state.update {
                        if (it.book?.id == bookId && it.chapter?.chapterIndex == currentChapterIndex) {
                            it.copy(nextChapterPrefetchStatus = "다음 화 음성 준비 중... (${i + 1}/$maxToSynthesize)")
                        } else it
                    }

                    val seg = nextSegments[i]
                    val profile = getCharacterProfile(seg.speakerName)
                    val outcome = ttsEngine.synthesize(
                        segment = seg,
                        profile = profile,
                        settings = liveSettings,
                        forceRegenerate = false
                    )
                    // Stop background prefetch if Home GPU fell back (e.g., user left home Wi-Fi)
                    if (liveSettings.engineMode == TtsEngineMode.HOME_GPU && outcome.usedEngine != TtsEngineMode.HOME_GPU) {
                        return@launch
                    }

                    // Gentle pacing so CPU/GPU stays responsive for current chapter controls
                    delay(180L)
                }

                _state.update {
                    if (it.book?.id == bookId && it.chapter?.chapterIndex == currentChapterIndex) {
                        it.copy(nextChapterPrefetchStatus = "다음 화 음성 준비 완료")
                    } else it
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                // Silent failure — never disturb active chapter playback
            } finally {
                if (prefetchingAudioChapterKey == targetKey) {
                    prefetchingAudioChapterKey = null
                }
            }
        }
    }

    private fun shouldPreRenderChapter(settings: com.mounthua.ttsreader.data.AppSettings): Boolean {
        if (!settings.preRenderWholeChapter) return false
        return when (settings.engineMode) {
            TtsEngineMode.SUPERTONIC -> ttsEngine.local.install.value.ready
            TtsEngineMode.HOME_GPU -> settings.homeGpuUrl.isNotBlank()
            TtsEngineMode.ANDROID_TTS -> true
            TtsEngineMode.GEMINI_TTS,
            TtsEngineMode.OPENAI_TTS -> false
        }
    }

    /**
     * Generates all remaining uncached audio segments of the current chapter before starting
     * gapless playback so earbud listening has 0ms silence between sentences.
     */
    fun prepareCurrentChapterAudio(
        startSegmentIndex: Int = _state.value.currentSegmentIndex,
        initialPositionMs: Long = 0L,
        autoPlayWhenDone: Boolean = true
    ) {
        val current = _state.value
        val chapter = current.chapter ?: return
        val segments = current.segments
        if (segments.isEmpty()) return

        val clampedStart = startSegmentIndex.coerceIn(0, segments.lastIndex)
        val settings = settingsStore.current

        // Give the current chapter exclusive GPU/CPU priority while preparing
        nextChapterAudioJob?.cancel()
        nextChapterAudioJob = null
        prefetchingAudioChapterKey = null
        prepareChapterAudioJob?.cancel()
        activeLoadJob?.cancel()
        exoPlayer?.pause()

        prepareChapterAudioJob = scope.launch {
            try {
                val totalToPrepare = segments.size - clampedStart
                var doneCount = 0
                val uncachedIndices = withContext(Dispatchers.IO) {
                    val missing = mutableListOf<Int>()
                    for (idx in clampedStart until segments.size) {
                        val seg = segments[idx]
                        val profile = getCharacterProfile(seg.speakerName)
                        if (ttsEngine.isCached(seg, profile, settings)) {
                            doneCount++
                        } else {
                            missing.add(idx)
                        }
                    }
                    missing
                }

                // Already 100% cached in persistent vault -> instant 0ms playback!
                if (uncachedIndices.isEmpty()) {
                    _state.update {
                        it.copy(
                            isPreparingChapterAudio = false,
                            chapterAudioProgressDone = totalToPrepare,
                            chapterAudioProgressTotal = totalToPrepare
                        )
                    }
                    if (autoPlayWhenDone) {
                        playSegmentAt(clampedStart, initialPositionMs = initialPositionMs)
                    }
                    return@launch
                }

                _state.update {
                    it.copy(
                        currentSegmentIndex = clampedStart,
                        isPlaying = false,
                        isSynthesizing = false,
                        isPreparingChapterAudio = true,
                        chapterAudioProgressDone = doneCount,
                        chapterAudioProgressTotal = totalToPrepare,
                        errorMessage = null
                    )
                }

                for (idx in uncachedIndices) {
                    if (!isActive) return@launch
                    val liveSettings = settingsStore.current
                    if (_state.value.chapter?.id != chapter.id) return@launch

                    val seg = segments[idx]
                    val profile = getCharacterProfile(seg.speakerName)
                    val outcome = ttsEngine.synthesize(
                        segment = seg,
                        profile = profile,
                        settings = liveSettings,
                        forceRegenerate = false
                    )
                    doneCount++
                    _state.update {
                        it.copy(
                            chapterAudioProgressDone = doneCount,
                            chapterAudioProgressTotal = totalToPrepare,
                            activeEngineUsed = outcome.usedEngine,
                            statusNotice = outcome.fallbackReason ?: it.statusNotice
                        )
                    }

                    // If Home GPU is unreachable and fell back to local/device TTS, avoid hanging on remote timeouts
                    if (liveSettings.engineMode == TtsEngineMode.HOME_GPU && outcome.usedEngine != TtsEngineMode.HOME_GPU) {
                        break
                    }
                }

                _state.update {
                    it.copy(
                        isPreparingChapterAudio = false,
                        statusNotice = "현재 화 음성 전체 생성 완료 · 무끊김 재생"
                    )
                }

                if (autoPlayWhenDone && _state.value.chapter?.id == chapter.id) {
                    playSegmentAt(clampedStart, initialPositionMs = initialPositionMs)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isPreparingChapterAudio = false,
                        errorMessage = "현재 화 음성 생성 실패: ${e.message}"
                    )
                }
            } finally {
                if (prepareChapterAudioJob === coroutineContext[Job]) {
                    prepareChapterAudioJob = null
                }
            }
        }
    }

    fun playNowWhilePreparing() {
        val current = _state.value
        val startIdx = current.currentSegmentIndex
        prepareChapterAudioJob?.cancel()
        prepareChapterAudioJob = null
        _state.update { it.copy(isPreparingChapterAudio = false) }
        playSegmentAt(startIdx, initialPositionMs = current.currentPositionMs)
    }

    fun cancelChapterAudioPreparation() {
        prepareChapterAudioJob?.cancel()
        prepareChapterAudioJob = null
        desiredPlaying = false
        _state.update {
            it.copy(
                isPreparingChapterAudio = false,
                isPlaying = false,
                isSynthesizing = false,
                statusNotice = "음성 일괄 생성 중지됨 (생성된 문장은 영구 저장됨)"
            )
        }
    }

    /**
     * Toggles play/pause cleanly — guaranteed instant pause even mid-sentence or mid-synthesis.
     */
    fun togglePlayPause() {
        val current = _state.value
        if (current.isPreparingChapterAudio) {
            cancelChapterAudioPreparation()
        } else if (desiredPlaying || current.isPlaying || current.isSynthesizing) {
            pause()
        } else {
            play()
        }
    }

    fun play() {
        val current = _state.value
        if (current.segments.isEmpty()) return

        desiredPlaying = true
        isPreviewPlaying = false
        _state.update { it.copy(errorMessage = null) }

        val player = exoPlayer
        val chapter = current.chapter
        val segIdx = current.currentSegmentIndex
        val expectedKey = currentSegmentSignature(chapter?.id ?: -1L, segIdx)

        // Fast-path exact-millisecond resume if this exact segment is already loaded in ExoPlayer
        if (player != null &&
            loadedChapterId == chapter?.id &&
            loadedSegmentIndex == segIdx &&
            loadedFileKey == expectedKey &&
            player.playbackState != Player.STATE_IDLE &&
            player.playbackState != Player.STATE_ENDED
        ) {
            player.playbackParameters = PlaybackParameters(settingsStore.current.playbackSpeed)
            player.play()
            _state.update { it.copy(isPlaying = true, isSynthesizing = false) }
            triggerLookaheadPrefetch(segIdx + 1)
            scheduleNextChapterAnalysis()
            return
        }

        if (shouldPreRenderChapter(settingsStore.current)) {
            prepareCurrentChapterAudio(
                startSegmentIndex = segIdx,
                initialPositionMs = current.currentPositionMs,
                autoPlayWhenDone = true
            )
            return
        }

        playSegmentAt(segIdx, initialPositionMs = current.currentPositionMs)
    }

    fun pause() {
        desiredPlaying = false
        prepareChapterAudioJob?.cancel()
        prepareChapterAudioJob = null
        activeLoadJob?.cancel()
        activeLoadJob = null
        exoPlayer?.pause()
        _state.update {
            it.copy(
                isPlaying = false,
                isSynthesizing = false,
                isPreparingChapterAudio = false
            )
        }
        saveProgressNow()
    }

    fun playSegmentAt(index: Int, initialPositionMs: Long = 0L, forceRegenerate: Boolean = false) {
        val current = _state.value
        val chapter = current.chapter ?: return
        if (index !in current.segments.indices) return

        desiredPlaying = true
        isPreviewPlaying = false
        prepareChapterAudioJob?.cancel()
        prepareChapterAudioJob = null
        activeLoadJob?.cancel()

        // Pause currently playing audio right away so switching lines feels snappy
        exoPlayer?.pause()

        _state.update {
            it.copy(
                currentSegmentIndex = index,
                isSynthesizing = true,
                isPlaying = false,
                isPreparingChapterAudio = false,
                errorMessage = null
            )
        }

        val segment = current.segments[index]
        val profile = getCharacterProfile(segment.speakerName)
        val settings = settingsStore.current
        val bookTitle = current.book?.title ?: "화산귀환"

        activeLoadJob = scope.launch {
            try {
                val player = ensureServiceAndPlayer()
                val outcome = ttsEngine.synthesize(
                    segment = segment,
                    profile = profile,
                    settings = settings,
                    forceRegenerate = forceRegenerate
                )

                // User may have tapped Pause while synthesis was in progress
                if (!desiredPlaying || !isActive) {
                    _state.update { it.copy(isSynthesizing = false, isPlaying = false) }
                    return@launch
                }

                val subtitle = buildString {
                    append(profile.name)
                    if (segment.emotion.isNotBlank()) {
                        append(" · ")
                        append(segment.emotion)
                    }
                    append(" | ")
                    append(chapter.title)
                }

                val mediaItem = MediaItem.Builder()
                    .setUri(Uri.fromFile(outcome.audioFile))
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(subtitle)
                            .setArtist(bookTitle)
                            .setAlbumTitle(chapter.title)
                            .build()
                    )
                    .build()

                loadedChapterId = chapter.id
                loadedSegmentIndex = index
                loadedFileKey = currentSegmentSignature(chapter.id, index)

                player.playbackParameters = PlaybackParameters(settingsStore.current.playbackSpeed)
                player.setMediaItem(mediaItem)
                player.prepare()
                if (initialPositionMs > 0L) {
                    player.seekTo(initialPositionMs)
                }
                player.play()

                _state.update {
                    it.copy(
                        isSynthesizing = false,
                        isPlaying = true,
                        activeEngineUsed = outcome.usedEngine,
                        statusNotice = outcome.fallbackReason ?: it.statusNotice
                    )
                }

                saveProgressNow()
                triggerLookaheadPrefetch(index + 1)
                scheduleNextChapterAnalysis()
            } catch (e: Exception) {
                if (!isActive) return@launch
                desiredPlaying = false
                _state.update {
                    it.copy(
                        isSynthesizing = false,
                        isPlaying = false,
                        errorMessage = e.message ?: "음성 합성에 실패했습니다."
                    )
                }
            }
        }
    }

    fun nextSegment() {
        val current = _state.value
        val nextIdx = current.currentSegmentIndex + 1
        if (nextIdx < current.segments.size) {
            playSegmentAt(nextIdx)
        } else {
            nextChapter(autoPlay = desiredPlaying || current.isPlaying)
        }
    }

    fun previousSegment() {
        val current = _state.value
        val player = exoPlayer
        // If > 3 seconds into current line, restart line; otherwise jump to previous line
        if (player != null && player.currentPosition > 3000L && loadedSegmentIndex == current.currentSegmentIndex) {
            player.seekTo(0L)
            return
        }
        val prevIdx = current.currentSegmentIndex - 1
        if (prevIdx >= 0) {
            playSegmentAt(prevIdx)
        } else {
            previousChapter(autoPlay = desiredPlaying || current.isPlaying)
        }
    }

    fun nextChapter(autoPlay: Boolean = false) {
        val book = _state.value.book ?: return
        val currentChapter = _state.value.chapter ?: return
        val next = currentChapter.chapterIndex + 1
        if (next < book.totalChapters) {
            openChapter(book.id, next, segmentIndex = 0, positionMs = 0L, autoPlay = autoPlay)
        } else {
            pause()
            _state.update { it.copy(statusNotice = "마지막 화까지 모두 낭독했습니다.") }
        }
    }

    fun previousChapter(autoPlay: Boolean = false) {
        val book = _state.value.book ?: return
        val currentChapter = _state.value.chapter ?: return
        val prev = currentChapter.chapterIndex - 1
        if (prev >= 0) {
            openChapter(book.id, prev, segmentIndex = 0, positionMs = 0L, autoPlay = autoPlay)
        }
    }

    fun updatePlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.6f, 2.0f)
        settingsStore.update { it.copy(playbackSpeed = clamped) }
        exoPlayer?.playbackParameters = PlaybackParameters(clamped)
    }

    fun setSleepTimer(option: SleepTimerOption) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null

        val minutes = option.minutes
        if (minutes == null) {
            _state.update { it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepRemainingSeconds = null) }
            return
        }
        if (minutes == -1) {
            _state.update {
                it.copy(
                    sleepTimerOption = SleepTimerOption.END_OF_CHAPTER,
                    sleepRemainingSeconds = null,
                    statusNotice = "현재 화가 끝나면 자동 정지됩니다."
                )
            }
            return
        }

        var remaining = minutes * 60
        _state.update {
            it.copy(
                sleepTimerOption = option,
                sleepRemainingSeconds = remaining,
                statusNotice = "${minutes}분 후 자동 정지 예약됨"
            )
        }
        sleepTimerJob = scope.launch {
            while (remaining > 0 && isActive) {
                delay(1000L)
                remaining--
                _state.update { it.copy(sleepRemainingSeconds = remaining) }
            }
            if (isActive) {
                pause()
                _state.update {
                    it.copy(
                        sleepTimerOption = SleepTimerOption.OFF,
                        sleepRemainingSeconds = null,
                        statusNotice = "취침 타이머로 재생이 일시정지되었습니다."
                    )
                }
            }
        }
    }

    /**
     * Synthesizes and plays a short voice sample for the Character Voices screen.
     */
    fun previewCharacterVoice(profile: CharacterProfile, onStatus: (String) -> Unit) {
        pause()
        scope.launch {
            onStatus("${profile.name} 목소리 생성 중...")
            try {
                val sampleLine = sampleLineFor(profile)
                val dummySegment = DialogueSegment(
                    chapterId = -999L,
                    segmentIndex = 0,
                    text = sampleLine,
                    segmentType = if (profile.name == MountHuaPresets.NARRATOR_NAME) {
                        SegmentType.NARRATION
                    } else {
                        SegmentType.DIALOGUE
                    },
                    speakerName = profile.name,
                    emotion = "대표 성격 톤"
                )
                val outcome = ttsEngine.synthesize(dummySegment, profile, settingsStore.current)
                val player = ensureServiceAndPlayer()
                isPreviewPlaying = true
                loadedChapterId = -1L
                loadedSegmentIndex = -1
                loadedFileKey = ""

                val item = MediaItem.Builder()
                    .setUri(Uri.fromFile(outcome.audioFile))
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle("${profile.name} 목소리 미리듣기")
                            .setArtist("화산낭독")
                            .build()
                    )
                    .build()
                player.playbackParameters = PlaybackParameters(settingsStore.current.playbackSpeed)
                player.setMediaItem(item)
                player.prepare()
                player.play()

                val engineLabel = when (outcome.usedEngine) {
                    TtsEngineMode.SUPERTONIC -> "Supertonic"
                    TtsEngineMode.HOME_GPU -> "집 GPU (Qwen3)"
                    TtsEngineMode.GEMINI_TTS -> "Gemini AI"
                    TtsEngineMode.OPENAI_TTS -> "OpenAI TTS"
                    TtsEngineMode.ANDROID_TTS -> "기기 TTS"
                }
                onStatus("${profile.name} 미리듣기 재생 중 ($engineLabel)")
            } catch (e: Exception) {
                isPreviewPlaying = false
                onStatus("미리듣기 실패: ${e.message}")
            }
        }
    }

    fun dismissNotice() {
        _state.update { it.copy(statusNotice = null, errorMessage = null) }
    }

    private fun onCurrentSegmentCompleted() {
        val current = _state.value
        val nextIdx = current.currentSegmentIndex + 1
        if (nextIdx < current.segments.size) {
            playSegmentAt(nextIdx)
        } else {
            // Reached end of chapter
            if (current.sleepTimerOption == SleepTimerOption.END_OF_CHAPTER) {
                desiredPlaying = false
                _state.update {
                    it.copy(
                        isPlaying = false,
                        sleepTimerOption = SleepTimerOption.OFF,
                        statusNotice = "현재 화가 끝나 자동 정지되었습니다."
                    )
                }
                return
            }
            nextChapter(autoPlay = true)
        }
    }

    private fun triggerLookaheadPrefetch(startIndex: Int) {
        val current = _state.value
        val settings = settingsStore.current
        if (startIndex >= current.segments.size) return
        ttsEngine.prefetch(
            segments = current.segments,
            startIndex = startIndex,
            count = settings.prefetchCount,
            characterLookup = { name -> getCharacterProfile(name) },
            settings = settings
        )
    }

    private fun currentSegmentSignature(chapterId: Long, segmentIndex: Int): String {
        val settings = settingsStore.current
        val seg = _state.value.segments.getOrNull(segmentIndex)
        val speaker = seg?.speakerName.orEmpty()
        val profile = getCharacterProfile(speaker)
        return "$chapterId|$segmentIndex|${settings.homeGpuUrl}|${ttsEngine.local.install.value.ready}|${settings.engineMode}|${settings.geminiDrama}|${settings.geminiApiKey.isNotBlank()}|${settings.ttsModel}|${settings.openAiTtsModel}|${settings.lockVoiceConsistency}|${profile.geminiVoice}|${profile.openaiVoice}|${profile.voiceSeed}|${profile.androidPitch}|${profile.androidRate}|${seg?.emotion}|${seg?.actingNote}|$speaker|${profile.actingPrompt}"
    }

    private fun saveProgressNow() {
        val current = _state.value
        val book = current.book ?: return
        val chapter = current.chapter ?: return
        val pos = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: current.currentPositionMs
        scope.launch(Dispatchers.IO) {
            database.updateReadingProgress(
                bookId = book.id,
                chapterIndex = chapter.chapterIndex,
                segmentIndex = current.currentSegmentIndex,
                positionMs = pos
            )
        }
    }

    private fun startProgressTicker() {
        progressTickerJob?.cancel()
        progressTickerJob = scope.launch {
            while (isActive) {
                val p = exoPlayer
                if (p != null && p.isPlaying && !isPreviewPlaying) {
                    val pos = p.currentPosition.coerceAtLeast(0L)
                    val dur = p.duration.coerceAtLeast(0L)
                    _state.update {
                        it.copy(currentPositionMs = pos, currentDurationMs = dur)
                    }
                }
                delay(400L)
            }
        }
    }

    private fun sampleLineFor(profile: CharacterProfile): String = when (profile.name) {
        MountHuaPresets.NARRATOR_NAME -> "이른 새벽, 화산의 연무장에 차가운 산안개가 낮게 깔리고 매화 향기가 은은히 퍼져 나갔다."
        "청명" -> "어이, 사형들! 화산의 매화가 얼마나 매서운지 오늘 제대로 보여 주지!"
        "백천" -> "청명아, 제발 소란 좀 피우지 말고 사형의 체면도 생각해 다오."
        "유이설" -> "시끄럽다. 검이나 뽑아."
        "윤종" -> "걸아, 제발 진정해라. 이러다 또 장문인께 혼난다니까."
        "조걸" -> "크하하! 오늘은 내가 꼭 청명이 코를 납작하게 눌러 주고 말 테다!"
        "현종" -> "허허, 화산에 다시 봄이 오는 소리가 들리는구나."
        "현영" -> "돈이 아깝지 않을 만큼 우리 제자들이 아주 기특하구먼요!"
        "당소소" -> "사천당가의 이름에 먹칠할 수는 없죠! 제가 앞장서겠습니다."
        "혜연" -> "아미타불. 시주님, 부디 마음을 가라앉히시옵소서."
        "장일소" -> "후후, 재미있군. 과연 화산의 검이 어디까지 닿을 수 있을지 볼까?"
        else -> "안녕하세요, ${profile.name}의 목소리 테스트입니다. 화산귀환을 함께 읽어 드리겠습니다."
    }

    fun release() {
        saveProgressNow()
        activeLoadJob?.cancel()
        openChapterJob?.cancel()
        prepareChapterAudioJob?.cancel()
        analyzeJob?.cancel()
        nextChapterAnalyzeJob?.cancel()
        nextChapterAudioJob?.cancel()
        sleepTimerJob?.cancel()
        progressTickerJob?.cancel()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
    }
}
