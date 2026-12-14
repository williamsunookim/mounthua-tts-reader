package com.mounthua.ttsreader.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mounthua.ttsreader.data.CharacterProfile
import com.mounthua.ttsreader.data.DialogueSegment
import com.mounthua.ttsreader.data.MountHuaPresets
import com.mounthua.ttsreader.data.SegmentType
import com.mounthua.ttsreader.data.TtsEngineMode
import com.mounthua.ttsreader.playback.SleepTimerOption

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ReaderScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.playbackState.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val characters by viewModel.charactersMap.collectAsState()
    val libraryState by viewModel.libraryState.collectAsState()

    val listState = rememberLazyListState()
    var showChaptersSheet by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var speakerEditSegment by remember { mutableStateOf<DialogueSegment?>(null) }

    // Smoothly scroll to the active sentence as playback progresses
    LaunchedEffect(state.currentSegmentIndex, state.chapter?.id) {
        if (state.segments.isNotEmpty() && state.currentSegmentIndex in state.segments.indices) {
            val visibleIndices = listState.layoutInfo.visibleItemsInfo.map { it.index }
            if (state.currentSegmentIndex !in visibleIndices || visibleIndices.lastOrNull() == state.currentSegmentIndex) {
                listState.animateScrollToItem((state.currentSegmentIndex - 1).coerceAtLeast(0))
            }
        }
    }

    if (state.book == null || state.chapter == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "열려 있는 소설이 없습니다",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "서재 탭에서 화산귀환 .txt 파일을 불러오거나 체험 샘플을 선택해 주세요.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = { viewModel.selectTab(MainTab.LIBRARY) }) {
                    Text("서재로 이동")
                }
            }
        }
        return
    }

    val chapter = state.chapter!!
    val book = state.book!!

    Column(modifier = modifier.fillMaxSize()) {
        // Top Header Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        viewModel.refreshChapterSummaries(book.id)
                        showChaptersSheet = true
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.List, contentDescription = "화 목록")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = chapter.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${book.title} · ${chapter.chapterIndex + 1}/${book.totalChapters}화",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { showSleepTimerDialog = true }) {
                        Icon(
                            Icons.Rounded.Bedtime,
                            contentDescription = "취침 타이머",
                            tint = if (state.sleepTimerOption != SleepTimerOption.OFF) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }

                // Quick action chips: AI Speaker Analysis & Engine Toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssistChip(
                        onClick = {
                            viewModel.playbackManager.analyzeCurrentChapterWithGemini(forceReanalyze = true)
                        },
                        enabled = !state.isAnalyzingChapter,
                        label = {
                            Text(
                                text = when {
                                    state.isAnalyzingChapter -> "AI 분석 중..."
                                    chapter.isAnalyzed -> "AI 화자 분석 완료"
                                    else -> "Gemini 화자 분석"
                                },
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        leadingIcon = {
                            if (state.isAnalyzingChapter) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else if (chapter.isAnalyzed) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = Color(0xFF56B881)
                                )
                            } else {
                                Icon(
                                    Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    )

                    AssistChip(
                        onClick = { viewModel.toggleEngineQuick() },
                        label = {
                            Text(
                                text = if (settings.engineMode == TtsEngineMode.GEMINI_TTS) {
                                    "음성: Gemini AI"
                                } else {
                                    "음성: 기기 TTS"
                                },
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = if (settings.engineMode == TtsEngineMode.GEMINI_TTS) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            }
                        )
                    )

                    state.sleepRemainingSeconds?.let { sec ->
                        val min = sec / 60
                        val s = sec % 60
                        Text(
                            text = "%d:%02d".format(min, s),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Analysis / Status / Error Banner
        val bannerText = when {
            state.isAnalyzingChapter -> state.analysisProgress
            state.errorMessage != null -> state.errorMessage
            state.statusNotice != null -> state.statusNotice
            else -> null
        }
        if (bannerText != null) {
            val isError = state.errorMessage != null
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (isError) MaterialTheme.colorScheme.error.copy(alpha = 0.18f)
                        else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                    )
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = bannerText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (!state.isAnalyzingChapter) {
                    IconButton(
                        onClick = { viewModel.playbackManager.dismissNotice() },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "닫기", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Novel Text Segments List
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(
                items = state.segments,
                key = { _, seg -> "${seg.chapterId}_${seg.segmentIndex}" }
            ) { idx, segment ->
                val isActive = idx == state.currentSegmentIndex
                val profile = characters[segment.speakerName]
                    ?: characters[MountHuaPresets.NARRATOR_NAME]
                    ?: MountHuaPresets.defaultCharacters.first()

                SegmentCard(
                    segment = segment,
                    profile = profile,
                    isActive = isActive,
                    isPlaying = isActive && state.isPlaying,
                    onClick = { viewModel.playbackManager.playSegmentAt(idx) },
                    onLongClick = { speakerEditSegment = segment }
                )
            }
            item {
                Spacer(Modifier.height(12.dp))
            }
        }

        // Bottom Audiobook Control Deck
        PlayerControlDeck(
            bookTotalChapters = book.totalChapters,
            chapterIndex = chapter.chapterIndex,
            segmentIndex = state.currentSegmentIndex,
            totalSegments = state.segments.size,
            currentSegment = state.currentSegment,
            currentProfile = state.currentSegment?.let { seg ->
                characters[seg.speakerName] ?: MountHuaPresets.defaultCharacters.first()
            },
            isPlaying = state.isPlaying,
            isSynthesizing = state.isSynthesizing,
            activeEngineUsed = state.activeEngineUsed,
            playbackSpeed = settings.playbackSpeed,
            positionMs = state.currentPositionMs,
            durationMs = state.currentDurationMs,
            onTogglePlayPause = { viewModel.playbackManager.togglePlayPause() },
            onPrevSegment = { viewModel.playbackManager.previousSegment() },
            onNextSegment = { viewModel.playbackManager.nextSegment() },
            onPrevChapter = { viewModel.playbackManager.previousChapter(autoPlay = state.isPlaying) },
            onNextChapter = { viewModel.playbackManager.nextChapter(autoPlay = state.isPlaying) },
            onCycleSpeed = {
                val speeds = listOf(0.8f, 0.9f, 1.0f, 1.1f, 1.2f, 1.4f, 1.6f)
                val nextIdx = (speeds.indexOfFirst { kotlin.math.abs(it - settings.playbackSpeed) < 0.05f } + 1) % speeds.size
                viewModel.playbackManager.updatePlaybackSpeed(speeds[nextIdx])
            }
        )
    }

    // Chapter List Bottom Sheet
    if (showChaptersSheet) {
        var chapterQuery by remember { mutableStateOf("") }
        val filtered = remember(libraryState.chapterSummaries, chapterQuery) {
            if (chapterQuery.isBlank()) libraryState.chapterSummaries
            else libraryState.chapterSummaries.filter {
                it.title.contains(chapterQuery, ignoreCase = true) ||
                    "${it.chapterIndex + 1}".contains(chapterQuery)
            }
        }

        ModalBottomSheet(onDismissRequest = { showChaptersSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Text(
                    text = "화 목록 (${libraryState.chapterSummaries.size}화)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = chapterQuery,
                    onValueChange = { chapterQuery = it },
                    placeholder = { Text("화 번호나 제목 검색 (예: 150)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier.height(420.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(filtered, key = { it.id }) { summary ->
                        val isCurrent = summary.chapterIndex == chapter.chapterIndex
                        Surface(
                            onClick = {
                                showChaptersSheet = false
                                viewModel.openChapter(summary.chapterIndex, autoPlay = false)
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isCurrent) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                Color.Transparent
                            }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = summary.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (summary.isAnalyzed) {
                                    Text(
                                        text = "AI",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF56B881),
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(start = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Sleep Timer Dialog
    if (showSleepTimerDialog) {
        AlertDialog(
            onDismissRequest = { showSleepTimerDialog = false },
            title = { Text("취침 타이머") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SleepTimerOption.entries.forEach { option ->
                        val selected = state.sleepTimerOption == option
                        Surface(
                            onClick = {
                                viewModel.setSleepTimer(option)
                                showSleepTimerDialog = false
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = option.label,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepTimerDialog = false }) { Text("닫기") }
            }
        )
    }

    // Long-press manual speaker override sheet
    speakerEditSegment?.let { seg ->
        val allChars = remember(characters) { characters.values.sortedByDescending { it.isPreset } }
        ModalBottomSheet(onDismissRequest = { speakerEditSegment = null }) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(
                    text = "화자 직접 변경",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = seg.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
                LazyColumn(modifier = Modifier.height(340.dp)) {
                    items(allChars, key = { it.name }) { ch ->
                        Surface(
                            onClick = {
                                viewModel.reassignSegmentSpeaker(seg.segmentIndex, ch.name)
                                speakerEditSegment = null
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (ch.name == seg.speakerName) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else Color.Transparent
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(Color(ch.colorHex))
                                )
                                Text(ch.name, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = ch.geminiVoice,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SegmentCard(
    segment: DialogueSegment,
    profile: CharacterProfile,
    isActive: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val accent = Color(profile.colorHex)
    val bgColor = when {
        isActive -> accent.copy(alpha = 0.18f)
        segment.segmentType == SegmentType.DIALOGUE -> MaterialTheme.colorScheme.surface
        segment.segmentType == SegmentType.THOUGHT -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        else -> Color.Transparent
    }

    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bgColor)
            .then(
                if (isActive) Modifier.border(1.5.dp, accent, shape) else Modifier
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 14.dp, vertical = 11.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (segment.segmentType != SegmentType.NARRATION || isActive) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Text(
                        text = segment.speakerName,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                    if (segment.segmentType == SegmentType.THOUGHT) {
                        Text(
                            text = "속마음",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (segment.emotion.isNotBlank()) {
                        Text(
                            text = "· ${segment.emotion}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isPlaying) {
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "낭독 중",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Text(
                text = segment.text,
                style = MaterialTheme.typography.bodyLarge.copy(
                    lineHeight = 26.sp,
                    fontStyle = if (segment.segmentType == SegmentType.THOUGHT) FontStyle.Italic else FontStyle.Normal,
                    fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun PlayerControlDeck(
    bookTotalChapters: Int,
    chapterIndex: Int,
    segmentIndex: Int,
    totalSegments: Int,
    currentSegment: DialogueSegment?,
    currentProfile: CharacterProfile?,
    isPlaying: Boolean,
    isSynthesizing: Boolean,
    activeEngineUsed: TtsEngineMode?,
    playbackSpeed: Float,
    positionMs: Long,
    durationMs: Long,
    onTogglePlayPause: () -> Unit,
    onPrevSegment: () -> Unit,
    onNextSegment: () -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onCycleSpeed: () -> Unit
) {
    val chapterProgress = if (totalSegments > 0) {
        (segmentIndex + 1).toFloat() / totalSegments.toFloat()
    } else 0f

    val lineProgress = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
        shadowElevation = 10.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LinearProgressIndicator(
                progress = { if (durationMs > 0L) lineProgress else chapterProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    val accent = Color(currentProfile?.colorHex ?: 0xFFE04F73)
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Text(
                        text = buildString {
                            append(currentSegment?.speakerName ?: "준비됨")
                            if (!currentSegment?.emotion.isNullOrBlank()) {
                                append(" · ")
                                append(currentSegment?.emotion)
                            }
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = "${segmentIndex + 1}/$totalSegments",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.width(8.dp))

                Surface(
                    onClick = onCycleSpeed,
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(Icons.Rounded.Speed, contentDescription = "배속", modifier = Modifier.size(14.dp))
                        Text(
                            text = "${"%.1f".format(playbackSpeed)}x",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                TextButton(
                    onClick = onPrevChapter,
                    enabled = chapterIndex > 0,
                    contentPadding = PaddingValues(horizontal = 6.dp)
                ) {
                    Text("이전화", style = MaterialTheme.typography.labelMedium)
                }

                IconButton(onClick = onPrevSegment) {
                    Icon(
                        Icons.Rounded.SkipPrevious,
                        contentDescription = "이전 문장",
                        modifier = Modifier.size(30.dp)
                    )
                }

                FilledIconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier.size(58.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    if (isSynthesizing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(26.dp),
                            strokeWidth = 3.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "일시정지" else "재생",
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                IconButton(onClick = onNextSegment) {
                    Icon(
                        Icons.Rounded.SkipNext,
                        contentDescription = "다음 문장",
                        modifier = Modifier.size(30.dp)
                    )
                }

                TextButton(
                    onClick = onNextChapter,
                    enabled = chapterIndex < bookTotalChapters - 1,
                    contentPadding = PaddingValues(horizontal = 6.dp)
                ) {
                    Text("다음화", style = MaterialTheme.typography.labelMedium)
                }
            }

            if (activeEngineUsed != null) {
                Text(
                    text = if (activeEngineUsed == TtsEngineMode.GEMINI_TTS) {
                        "실제 출력: Gemini AI 연기 보이스 (${currentProfile?.geminiVoice ?: "Charon"}) · 길게 눌러 화자 수정"
                    } else {
                        "실제 출력: 안드로이드 기기 TTS (피치 ${"%.2f".format(currentProfile?.androidPitch ?: 1f)}) · 길게 눌러 화자 수정"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        }
    }
}
