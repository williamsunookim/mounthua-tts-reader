package com.mounthua.ttsreader.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.mounthua.ttsreader.ui.theme.IosHairlineDivider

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
    var actionSegment by remember { mutableStateOf<DialogueSegment?>(null) }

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
                .padding(28.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "열려 있는 소설이 없습니다",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "서재 탭에서 .txt 파일을 불러오거나 체험 샘플을 선택해 주세요.",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = { viewModel.selectTab(MainTab.LIBRARY) }) {
                    Text("서재로 이동", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        return
    }

    val chapter = state.chapter!!
    val book = state.book!!

    Column(modifier = modifier.fillMaxSize()) {
        // Apple Books style compact translucent navigation bar
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            tonalElevation = 0.dp
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        viewModel.refreshChapterSummaries(book.id)
                        showChaptersSheet = true
                    }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.List,
                            contentDescription = "화 목록",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = chapter.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${chapter.chapterIndex + 1} / ${book.totalChapters}화 · ${book.title}",
                            fontSize = 11.sp,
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
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }

                // Minimalist iOS pill strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = { viewModel.playbackManager.analyzeCurrentChapter(forceReanalyze = true) },
                        enabled = !state.isAnalyzingChapter,
                        shape = CircleShape,
                        color = if (chapter.isAnalyzed) {
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (state.isAnalyzingChapter) {
                                CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 2.dp)
                            } else if (chapter.isAnalyzed) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(14.dp)
                                )
                            } else {
                                Icon(
                                    Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Text(
                                text = when {
                                    state.isAnalyzingChapter -> "분석 중..."
                                    chapter.isAnalyzed -> "GPT 완료"
                                    else -> "GPT 분석"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // Dedicated Audio Generation / Stop button (independent of Play/Pause!)
                    Surface(
                        onClick = {
                            if (state.isGeneratingChapterAudio) {
                                viewModel.playbackManager.stopChapterAudioGeneration()
                            } else {
                                viewModel.playbackManager.startChapterAudioGeneration()
                            }
                        },
                        shape = CircleShape,
                        color = if (state.isGeneratingChapterAudio) {
                            MaterialTheme.colorScheme.error.copy(alpha = 0.18f)
                        } else {
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (state.isGeneratingChapterAudio) Icons.Rounded.Stop else Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = if (state.isGeneratingChapterAudio) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (state.isGeneratingChapterAudio) "생성 중지" else "음성 생성",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (state.isGeneratingChapterAudio) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                            )
                        }
                    }

                    // Manual engine toggle ONLY (Home GPU Qwen3 <-> Device TTS)
                    Surface(
                        onClick = { viewModel.toggleEngineManual() },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    ) {
                        val engineText = when (settings.engineMode) {
                            TtsEngineMode.HOME_GPU -> "집 GPU"
                            TtsEngineMode.ANDROID_TTS -> "기기 TTS"
                        }
                        Text(
                            text = engineText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    Spacer(Modifier.weight(1f))

                    state.nextChapterPrefetchStatus?.let { prefetchLabel ->
                        Text(
                            text = prefetchLabel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (prefetchLabel.contains("완료")) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    state.sleepRemainingSeconds?.let { sec ->
                        Text(
                            text = "%d:%02d".format(sec / 60, sec % 60),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                IosHairlineDivider(insetStart = false)
            }
        }

        // Persistent background chapter audio generation progress banner (runs independently of Play/Pause & app exit)
        if (state.isGeneratingChapterAudio) {
            val total = state.chapterAudioProgressTotal.coerceAtLeast(1)
            val done = state.chapterAudioProgressDone.coerceIn(0, total)
            val ratio = done.toFloat() / total.toFloat()
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                tonalElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${state.generatingChapterTitle} 음성 생성 중 ($done/$total)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            onClick = { viewModel.playbackManager.stopChapterAudioGeneration() },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "생성 중지",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { ratio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = MaterialTheme.colorScheme.secondary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Text(
                        text = "재생·일시정지하거나 앱을 나가도 중지를 누르기 전까지 백그라운드에서 계속 생성됩니다.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Subtle status/error toast strip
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
                        if (isError) MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                        else MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)
                    )
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = bannerText,
                    fontSize = 12.sp,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (!state.isAnalyzingChapter) {
                    IconButton(
                        onClick = { viewModel.playbackManager.dismissNotice() },
                        modifier = Modifier.size(22.dp)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "닫기", modifier = Modifier.size(15.dp))
                    }
                }
            }
        }

        // Apple Books clean reading canvas
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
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

                IosSegmentRow(
                    segment = segment,
                    profile = profile,
                    isActive = isActive,
                    isPlaying = isActive && state.isPlaying,
                    onClick = { viewModel.playbackManager.playSegmentAt(idx) },
                    onLongClick = { actionSegment = segment }
                )
            }
            item { Spacer(Modifier.height(16.dp)) }
        }

        // Apple Podcasts / Music style Bottom Control Deck
        IosPlayerDeck(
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

    // Chapter List Sheet
    if (showChaptersSheet) {
        var chapterQuery by remember { mutableStateOf("") }
        val filtered = remember(libraryState.chapterSummaries, chapterQuery) {
            if (chapterQuery.isBlank()) libraryState.chapterSummaries
            else libraryState.chapterSummaries.filter {
                it.title.contains(chapterQuery, ignoreCase = true) ||
                    "${it.chapterIndex + 1}".contains(chapterQuery)
            }
        }

        ModalBottomSheet(
            onDismissRequest = { showChaptersSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            ) {
                Text(
                    text = "목차 (${libraryState.chapterSummaries.size}화)",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = chapterQuery,
                    onValueChange = { chapterQuery = it },
                    placeholder = { Text("화 번호 또는 제목 검색 (예: 512)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                LazyColumn(modifier = Modifier.height(420.dp)) {
                    items(filtered, key = { it.id }) { summary ->
                        val isCurrent = summary.chapterIndex == chapter.chapterIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    else Color.Transparent
                                )
                                .combinedClickable(
                                    onClick = {
                                        showChaptersSheet = false
                                        viewModel.openChapter(summary.chapterIndex, autoPlay = false)
                                    }
                                )
                                .padding(horizontal = 12.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = summary.title,
                                fontSize = 15.sp,
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (summary.isAnalyzed) {
                                Text(
                                    text = "AI 완료",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }
                        IosHairlineDivider(insetStart = false)
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    // Sleep Timer Dialog
    if (showSleepTimerDialog) {
        AlertDialog(
            onDismissRequest = { showSleepTimerDialog = false },
            title = { Text("취침 타이머", fontWeight = FontWeight.Bold) },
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
                            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = option.label,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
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

    // Long-press iOS Action Sheet: Re-record single take OR Reassign speaker
    actionSegment?.let { seg ->
        val allChars = remember(characters) { characters.values.sortedByDescending { it.isPreset } }
        ModalBottomSheet(
            onDismissRequest = { actionSegment = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("문장 옵션", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = seg.text,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                // Re-take single segment (invalidates only this line's vault audio)
                Surface(
                    onClick = {
                        actionSegment = null
                        viewModel.regenerateSegmentAudio(seg.segmentIndex)
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "이 문장만 다시 녹음 (재생성)",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "영구 캐시에 저장된 이 문장 음성만 새로 생성합니다",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Text(
                    text = "화자 직접 변경",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )

                LazyColumn(modifier = Modifier.height(280.dp)) {
                    items(allChars, key = { it.name }) { ch ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (ch.name == seg.speakerName) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    else Color.Transparent
                                )
                                .combinedClickable(
                                    onClick = {
                                        viewModel.reassignSegmentSpeaker(seg.segmentIndex, ch.name)
                                        actionSegment = null
                                    }
                                )
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(ch.colorHex))
                            )
                            Text(ch.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = "seed #${ch.voiceSeed}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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
private fun IosSegmentRow(
    segment: DialogueSegment,
    profile: CharacterProfile,
    isActive: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val accent = Color(profile.colorHex)
    val bgColor = when {
        isActive -> accent.copy(alpha = 0.14f)
        segment.segmentType == SegmentType.DIALOGUE -> MaterialTheme.colorScheme.surface
        else -> Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (isActive || segment.segmentType == SegmentType.DIALOGUE) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(if (isActive) 42.dp else 26.dp)
                    .clip(CircleShape)
                    .background(if (isActive) accent else accent.copy(alpha = 0.5f))
            )
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (segment.segmentType != SegmentType.NARRATION || isActive) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = segment.speakerName,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                    if (segment.segmentType == SegmentType.THOUGHT) {
                        Text("속마음", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (segment.emotion.isNotBlank()) {
                        Text(
                            text = "· ${segment.emotion}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isPlaying) {
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "● 낭독 중",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accent
                        )
                    }
                }
            }

            Text(
                text = segment.text,
                fontSize = 16.5.sp,
                lineHeight = 27.sp,
                fontStyle = if (segment.segmentType == SegmentType.THOUGHT) FontStyle.Italic else FontStyle.Normal,
                fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun IosPlayerDeck(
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
    val chapterProgress = if (totalSegments > 0) (segmentIndex + 1).toFloat() / totalSegments.toFloat() else 0f
    val lineProgress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
        tonalElevation = 0.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            IosHairlineDivider(insetStart = false)
            LinearProgressIndicator(
                progress = { if (durationMs > 0L) lineProgress else chapterProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val accent = Color(currentProfile?.colorHex ?: 0xFFFF375F)
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = buildString {
                            append(currentSegment?.speakerName ?: "대기 중")
                            if (!currentSegment?.emotion.isNullOrBlank()) {
                                append(" · ")
                                append(currentSegment?.emotion)
                            }
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${segmentIndex + 1} / $totalSegments",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(10.dp))
                    Surface(
                        onClick = onCycleSpeed,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = "${"%.1f".format(playbackSpeed)}x",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    TextButton(
                        onClick = onPrevChapter,
                        enabled = chapterIndex > 0
                    ) {
                        Text("이전화", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }

                    IconButton(onClick = onPrevSegment, modifier = Modifier.size(44.dp)) {
                        Icon(
                            Icons.Rounded.SkipPrevious,
                            contentDescription = "이전 문장",
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    Surface(
                        onClick = onTogglePlayPause,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isSynthesizing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.5.dp,
                                    color = Color.White
                                )
                            } else {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "일시정지" else "재생",
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                    }

                    IconButton(onClick = onNextSegment, modifier = Modifier.size(44.dp)) {
                        Icon(
                            Icons.Rounded.SkipNext,
                            contentDescription = "다음 문장",
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    TextButton(
                        onClick = onNextChapter,
                        enabled = chapterIndex < bookTotalChapters - 1
                    ) {
                        Text("다음화", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }

                activeEngineUsed?.let { used ->
                    val desc = when (used) {
                        TtsEngineMode.HOME_GPU ->
                            "집 GPU (Qwen3-TTS · 감정 연기 · seed ${currentProfile?.voiceSeed}) · 길게 눌러 재녹음/화자변경"
                        TtsEngineMode.ANDROID_TTS ->
                            "기기 TTS (수동 모드 · 피치 ${"%.2f".format(currentProfile?.androidPitch ?: 1f)}) · 길게 눌러 화자변경"
                    }
                    Text(
                        text = desc,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
            }
        }
    }
}
