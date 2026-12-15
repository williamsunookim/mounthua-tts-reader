package com.mounthua.ttsreader.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mounthua.ttsreader.MountHuaApp
import com.mounthua.ttsreader.data.AppSettings
import com.mounthua.ttsreader.data.ChapterSummary
import com.mounthua.ttsreader.data.CharacterProfile
import com.mounthua.ttsreader.data.ChatGptAuthSession
import com.mounthua.ttsreader.data.LlmProvider
import com.mounthua.ttsreader.data.NovelBook
import com.mounthua.ttsreader.data.NovelTextParser
import com.mounthua.ttsreader.data.ParsedChapter
import com.mounthua.ttsreader.data.SampleMountHuaText
import com.mounthua.ttsreader.data.TtsEngineMode
import com.mounthua.ttsreader.playback.PlaybackUiState
import com.mounthua.ttsreader.playback.SleepTimerOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class MainTab(val label: String) {
    LIBRARY("서재"),
    READER("지금 낭독"),
    CHARACTERS("인물"),
    SETTINGS("설정")
}

data class LibraryUiState(
    val books: List<NovelBook> = emptyList(),
    val isImporting: Boolean = false,
    val importStatus: String = "",
    val chapterSummaries: List<ChapterSummary> = emptyList()
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MountHuaApp
    private val db = app.database
    private val settingsStore = app.settingsStore
    val playbackManager = app.playbackManager

    val localSpeech = app.hybridTtsEngine.local
    val settings: StateFlow<AppSettings> = settingsStore.settings
    val chatGptSession: StateFlow<ChatGptAuthSession> = settingsStore.chatGptSession
    val playbackState: StateFlow<PlaybackUiState> = playbackManager.state
    val charactersMap: StateFlow<Map<String, CharacterProfile>> = playbackManager.characters

    private val _selectedTab = MutableStateFlow(MainTab.LIBRARY)
    val selectedTab: StateFlow<MainTab> = _selectedTab.asStateFlow()

    private val _libraryState = MutableStateFlow(LibraryUiState())
    val libraryState: StateFlow<LibraryUiState> = _libraryState.asStateFlow()

    private val _apiTestResult = MutableStateFlow<String?>(null)
    val apiTestResult: StateFlow<String?> = _apiTestResult.asStateFlow()

    private val _homeGpuTestResult = MutableStateFlow<String?>(null)
    val homeGpuTestResult: StateFlow<String?> = _homeGpuTestResult.asStateFlow()

    private val _isTestingApi = MutableStateFlow(false)
    val isTestingApi: StateFlow<Boolean> = _isTestingApi.asStateFlow()

    private val _isSigningInChatGpt = MutableStateFlow(false)
    val isSigningInChatGpt: StateFlow<Boolean> = _isSigningInChatGpt.asStateFlow()

    private val _chatGptStatusMessage = MutableStateFlow<String?>(null)
    val chatGptStatusMessage: StateFlow<String?> = _chatGptStatusMessage.asStateFlow()

    private val _cacheSizeBytes = MutableStateFlow(0L)
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()

    private val _characterPreviewStatus = MutableStateFlow<String?>(null)
    val characterPreviewStatus: StateFlow<String?> = _characterPreviewStatus.asStateFlow()

    init {
        refreshBooks()
        refreshCacheSize()
    }

    fun selectTab(tab: MainTab) {
        _selectedTab.value = tab
        if (tab == MainTab.LIBRARY) {
            refreshBooks()
        } else if (tab == MainTab.SETTINGS) {
            refreshCacheSize()
        }
    }

    fun refreshBooks() {
        viewModelScope.launch {
            val books = withContext(Dispatchers.IO) { db.getAllBooks() }
            _libraryState.update { it.copy(books = books) }
        }
    }

    fun refreshChapterSummaries(bookId: Long) {
        viewModelScope.launch {
            val chapters = withContext(Dispatchers.IO) { db.getChapterSummaries(bookId) }
            _libraryState.update { it.copy(chapterSummaries = chapters) }
        }
    }

    fun importTxtUri(uri: Uri) {
        if (_libraryState.value.isImporting) return
        viewModelScope.launch {
            _libraryState.update {
                it.copy(isImporting = true, importStatus = "인코딩 분석 및 화 분할 중 (LLM 호출 0회)...")
            }
            try {
                val displayName = resolveDisplayName(uri)
                    .removeSuffix(".txt")
                    .removeSuffix(".TXT")
                    .ifBlank { "화산귀환" }

                val bookId = withContext(Dispatchers.IO) {
                    val newBookId = db.createBook(displayName)
                    val batch = mutableListOf<ParsedChapter>()
                    var count = 0

                    val stream = app.contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("선택한 파일을 열 수 없습니다.")

                    stream.use { input ->
                        count = NovelTextParser.parseStream(input) { parsedChapter ->
                            batch.add(parsedChapter)
                            if (batch.size >= 50) {
                                db.insertChaptersBatch(newBookId, batch)
                                val currentCount = parsedChapter.chapterIndex + 1
                                batch.clear()
                                _libraryState.update {
                                    it.copy(importStatus = "불러오는 중... (${currentCount}화 처리 완료)")
                                }
                            }
                        }
                    }

                    if (batch.isNotEmpty()) {
                        db.insertChaptersBatch(newBookId, batch)
                        batch.clear()
                    }
                    if (count == 0) {
                        db.deleteBook(newBookId)
                        throw IllegalStateException("텍스트 파일에 읽을 본문이 없습니다.")
                    }
                    db.updateBookTotalChapters(newBookId, count)
                    newBookId
                }

                refreshBooks()
                _libraryState.update { it.copy(isImporting = false, importStatus = "") }
                openBook(bookId, autoPlay = false)
            } catch (e: Exception) {
                _libraryState.update {
                    it.copy(
                        isImporting = false,
                        importStatus = "가져오기 실패: ${e.message}"
                    )
                }
            }
        }
    }

    fun importSampleNovel() {
        if (_libraryState.value.isImporting) return
        viewModelScope.launch {
            _libraryState.update { it.copy(isImporting = true, importStatus = "체험 샘플 생성 중...") }
            val bookId = withContext(Dispatchers.IO) {
                val existing = db.getAllBooks().firstOrNull { it.title == SampleMountHuaText.TITLE }
                if (existing != null) return@withContext existing.id

                val newBookId = db.createBook(SampleMountHuaText.TITLE)
                val chapters = NovelTextParser.parseString(SampleMountHuaText.CONTENT)
                db.insertChaptersBatch(newBookId, chapters)
                db.updateBookTotalChapters(newBookId, chapters.size)
                newBookId
            }
            refreshBooks()
            _libraryState.update { it.copy(isImporting = false, importStatus = "") }
            openBook(bookId, autoPlay = false)
        }
    }

    fun openBook(bookId: Long, autoPlay: Boolean = false) {
        viewModelScope.launch {
            val book = withContext(Dispatchers.IO) { db.getBook(bookId) } ?: return@launch
            refreshChapterSummaries(bookId)
            playbackManager.openChapter(
                bookId = book.id,
                chapterIndex = book.lastChapterIndex,
                segmentIndex = book.lastSegmentIndex,
                positionMs = book.lastPositionMs,
                autoPlay = autoPlay
            )
            _selectedTab.value = MainTab.READER
        }
    }

    fun openChapter(chapterIndex: Int, autoPlay: Boolean = false) {
        val book = playbackState.value.book ?: return
        playbackManager.openChapter(
            bookId = book.id,
            chapterIndex = chapterIndex,
            segmentIndex = 0,
            positionMs = 0L,
            autoPlay = autoPlay
        )
    }

    fun deleteBook(bookId: Long) {
        viewModelScope.launch {
            if (playbackState.value.book?.id == bookId) {
                playbackManager.pause()
            }
            withContext(Dispatchers.IO) { db.deleteBook(bookId) }
            refreshBooks()
        }
    }

    fun reassignSegmentSpeaker(segmentIndex: Int, newSpeakerName: String) {
        val state = playbackState.value
        val chapter = state.chapter ?: return
        val updated = state.segments.map { seg ->
            if (seg.segmentIndex == segmentIndex) seg.copy(speakerName = newSpeakerName, speakerLocked = true, actingNote = "") else seg
        }
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                db.saveSegments(chapter.id, updated, markAnalyzed = chapter.isAnalyzed)
            }
            playbackManager.openChapter(
                bookId = chapter.bookId,
                chapterIndex = chapter.chapterIndex,
                segmentIndex = state.currentSegmentIndex,
                positionMs = 0L,
                autoPlay = false
            )
        }
    }

    fun regenerateSegmentAudio(segmentIndex: Int) {
        playbackManager.playSegmentAt(segmentIndex, initialPositionMs = 0L, forceRegenerate = true)
    }

    fun saveCharacter(profile: CharacterProfile) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { db.upsertCharacter(profile) }
            playbackManager.reloadCharacters()
        }
    }

    fun deleteCharacter(name: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { db.deleteCharacter(name) }
            playbackManager.reloadCharacters()
        }
    }

    fun previewCharacter(profile: CharacterProfile) {
        playbackManager.previewCharacterVoice(profile) { msg ->
            _characterPreviewStatus.value = msg
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        settingsStore.update(transform)
    }

    fun cycleEngineQuick() {
        val next = when (settings.value.engineMode) {
            TtsEngineMode.SUPERTONIC -> TtsEngineMode.HOME_GPU
            TtsEngineMode.HOME_GPU -> TtsEngineMode.GEMINI_TTS
            TtsEngineMode.GEMINI_TTS -> TtsEngineMode.OPENAI_TTS
            TtsEngineMode.OPENAI_TTS -> TtsEngineMode.ANDROID_TTS
            TtsEngineMode.ANDROID_TTS -> TtsEngineMode.SUPERTONIC
        }
        settingsStore.update { it.copy(engineMode = next) }
    }

    fun setSleepTimer(option: SleepTimerOption) {
        playbackManager.setSleepTimer(option)
    }

    private var signInJob: kotlinx.coroutines.Job? = null

    fun signInWithChatGpt(activityContext: Context, chooseBrowser: Boolean = false) {
        if (_isSigningInChatGpt.value) return
        signInJob = viewModelScope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            _isSigningInChatGpt.value = true
            _chatGptStatusMessage.value = "브라우저에서 ChatGPT 로그인을 완료해 주세요..."
            val service = android.content.Intent(app, com.mounthua.ttsreader.auth.LoginService::class.java)
            val job = coroutineContext[kotlinx.coroutines.Job]!!
            val result = try {
                app.startForegroundService(service)
                app.chatGptOAuthManager.signIn(activityContext, chooseBrowser) { message ->
                    if (job.isActive) _chatGptStatusMessage.value = message
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                if (signInJob === job) {
                    app.stopService(service)
                    _isSigningInChatGpt.value = false
                }
            }
            _chatGptStatusMessage.value = result.fold(
                onSuccess = { session ->
                    settingsStore.update { it.copy(llmProvider = LlmProvider.CHATGPT_OAUTH) }
                    val label = session.userEmail.ifBlank { session.userName.ifBlank { "ChatGPT 계정" } }
                    "연결 완료: $label"
                },
                onFailure = { "로그인 실패: ${it.message}" }
            )
        }
        signInJob?.start()
    }

    fun cancelChatGptSignIn() {
        signInJob?.cancel()
        app.chatGptOAuthManager.cancelPendingSignIn()
        _isSigningInChatGpt.value = false
        _chatGptStatusMessage.value = "로그인이 취소되었습니다."
    }

    fun signOutChatGpt() {
        cancelChatGptSignIn()
        app.chatGptOAuthManager.signOut()
        app.openAiDialogueAnalyzer.lastUsage.value = null
        _chatGptStatusMessage.value = "ChatGPT 로그아웃 완료"
    }

    val lastUsage = app.openAiDialogueAnalyzer.lastUsage.asStateFlow()

    suspend fun loadPlanModels(): List<com.mounthua.ttsreader.tts.PlanModel> {
        val token = app.chatGptOAuthManager.getValidAccessToken()
        return app.openAiDialogueAnalyzer.catalog(token)
    }

    fun testChatGptConnection() {
        val current = settings.value
        viewModelScope.launch {
            _isTestingApi.value = true
            _chatGptStatusMessage.value = null
            try {
                val token = if (current.openAiApiKey.isNotBlank()) {
                    current.openAiApiKey
                } else {
                    app.chatGptOAuthManager.getValidAccessToken()
                }
                val model = if (current.openAiApiKey.isNotBlank()) current.apiKeyModel else current.chatGptModel
                val result = app.openAiDialogueAnalyzer.testConnection(token, model)
                _chatGptStatusMessage.value = result.fold(
                    onSuccess = { "연결 성공 · $model" },
                    onFailure = { "연결 실패: ${it.message}" }
                )
            } catch (e: Exception) {
                _chatGptStatusMessage.value = "연결 실패: ${e.message}"
            }
            _isTestingApi.value = false
        }
    }

    fun testHomeGpuConnection() {
        val url = settings.value.homeGpuUrl
        viewModelScope.launch {
            _isTestingApi.value = true
            _homeGpuTestResult.value = "연결 확인 중..."
            val result = app.hybridTtsEngine.homeGpuTtsClient.testConnection(url)
            _homeGpuTestResult.value = result.fold(
                onSuccess = { it },
                onFailure = { "연결 실패: ${it.message}" }
            )
            _isTestingApi.value = false
        }
    }

    fun testGeminiConnection() {
        val current = settings.value
        viewModelScope.launch {
            _isTestingApi.value = true
            _apiTestResult.value = null
            val result = app.dialogueAnalyzer.testConnection(
                apiKey = current.geminiApiKey,
                model = current.analysisModel
            )
            _apiTestResult.value = result.fold(
                onSuccess = { "연결 성공: $it" },
                onFailure = { "연결 실패: ${it.message}" }
            )
            _isTestingApi.value = false
        }
    }

    fun refreshCacheSize() {
        viewModelScope.launch {
            _cacheSizeBytes.value = withContext(Dispatchers.IO) { app.audioCache.totalSizeBytes() }
        }
    }

    fun clearAudioCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { app.audioCache.clearAll() }
            refreshCacheSize()
        }
    }

    private fun resolveDisplayName(uri: Uri): String {
        app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val name = c.getString(0)
                if (!name.isNullOrBlank()) return name
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "화산귀환"
    }
}
