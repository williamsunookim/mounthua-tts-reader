package com.mounthua.ttsreader.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mounthua.ttsreader.data.LlmProvider
import com.mounthua.ttsreader.data.TtsEngineMode
import com.mounthua.ttsreader.ui.theme.IosHairlineDivider
import com.mounthua.ttsreader.ui.theme.IosInsetSection
import com.mounthua.ttsreader.ui.theme.IosLargeTitleHeader
import com.mounthua.ttsreader.ui.theme.IosSegmentedControl
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsState()
    val chatGptSession by viewModel.chatGptSession.collectAsState()
    val isSigningIn by viewModel.isSigningInChatGpt.collectAsState()
    val chatGptStatus by viewModel.chatGptStatusMessage.collectAsState()
    val apiTestResult by viewModel.apiTestResult.collectAsState()
    val homeGpuTestResult by viewModel.homeGpuTestResult.collectAsState()
    val isTestingApi by viewModel.isTestingApi.collectAsState()
    val cacheSizeBytes by viewModel.cacheSizeBytes.collectAsState()
    val context = LocalContext.current

    var showGeminiKey by remember { mutableStateOf(false) }
    var showOpenAiKey by remember { mutableStateOf(false) }
    var showAdvancedOAuth by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        IosLargeTitleHeader(
            title = "설정",
            subtitle = "ChatGPT 로그인 · 음성 일관성 잠금 · S23 Ultra 최적화"
        )

        // 1. LLM 화자·성격 분석 엔진 (ChatGPT OAuth vs Gemini API)
        IosInsetSection(
            header = "화자 · 성격 분석 LLM (1화 단위 지연 호출)",
            footer = "1,000화 .txt를 불러와도 AI는 즉시 호출되지 않습니다. 지금 읽는 딱 1화만 분석해 SQLite DB에 영구 저장하며, 다시 열 때는 LLM을 재호출하지 않습니다.",
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IosSegmentedControl(
                    options = listOf(
                        LlmProvider.CHATGPT_OAUTH to "ChatGPT 로그인",
                        LlmProvider.GEMINI_API to "Gemini API 키"
                    ),
                    selected = settings.llmProvider,
                    onSelect = { provider -> viewModel.updateSettings { it.copy(llmProvider = provider) } }
                )

                if (settings.llmProvider == LlmProvider.CHATGPT_OAUTH) {
                    if (chatGptSession.isSignedIn) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = chatGptSession.userName.ifBlank { "ChatGPT 연결됨" },
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (chatGptSession.userEmail.isNotBlank()) {
                                    Text(
                                        text = chatGptSession.userEmail,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            TextButton(onClick = { viewModel.signOutChatGpt() }) {
                                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("로그아웃", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    } else {
                        Button(
                            onClick = { viewModel.signInWithChatGpt(context) },
                            enabled = !isSigningIn,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.onSurface,
                                contentColor = MaterialTheme.colorScheme.surface
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                        ) {
                            if (isSigningIn) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.surface
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("로그인 진행 중...", fontWeight = FontWeight.SemiBold)
                            } else {
                                Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("ChatGPT로 로그인 (구독 플랜 사용)", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        TextButton(onClick = {
                            if (isSigningIn) viewModel.cancelChatGptSignIn()
                            viewModel.signInWithChatGpt(context, chooseBrowser = true)
                        }) {
                            Text(if (isSigningIn) "다른 브라우저로 다시 시도" else "브라우저 선택해서 로그인")
                        }
                        if (isSigningIn) {
                            TextButton(
                                onClick = { viewModel.cancelChatGptSignIn() },
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text("로그인 취소")
                            }
                        }
                    }

                    val keyMode = settings.openAiApiKey.isNotBlank()
                    val usage by viewModel.lastUsage.collectAsState()
                    val account = chatGptSession.clientId to chatGptSession.subject
                    var models by remember(account, keyMode, chatGptSession.isSignedIn) {
                        mutableStateOf(emptyList<com.mounthua.ttsreader.tts.PlanModel>())
                    }
                    var refresh by remember { mutableStateOf(0) }
                    var loading by remember { mutableStateOf(false) }
                    var issue by remember { mutableStateOf<String?>(null) }
                    androidx.compose.runtime.LaunchedEffect(account, keyMode, chatGptSession.isSignedIn, refresh) {
                        issue = null
                        if (!keyMode && chatGptSession.isSignedIn) {
                            loading = true
                            try {
                                models = viewModel.loadPlanModels()
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                issue = e.message ?: "목록을 불러오지 못했습니다."
                            } finally {
                                loading = false
                            }
                        }
                    }
                    val selected = models.firstOrNull { it.id == settings.chatGptModel }
                    if (keyMode) {
                        Text("OpenAI API 키 사용 · ChatGPT 구독과 별도 과금")
                        OutlinedTextField(
                            value = settings.apiKeyModel,
                            onValueChange = { v -> viewModel.updateSettings { it.copy(apiKeyModel = v) } },
                            label = { Text("Responses API 모델 ID") },
                            singleLine = true, modifier = Modifier.fillMaxWidth()
                        )
                    } else if (chatGptSession.isSignedIn) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("대사 분석 · ChatGPT 플랜", modifier = Modifier.weight(1f))
                            TextButton(enabled = !loading, onClick = { refresh++ }) {
                                Text(if (loading) "조회 중…" else "목록 새로고침")
                            }
                        }
                        issue?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        if (models.isNotEmpty()) {
                            var expanded by remember { mutableStateOf(false) }
                            androidx.compose.foundation.layout.Box {
                                androidx.compose.material3.OutlinedButton(
                                    onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()
                                ) { Text(selected?.name ?: "계정에서 사용할 모델 선택 ▾") }
                                androidx.compose.material3.DropdownMenu(
                                    expanded = expanded, onDismissRequest = { expanded = false }
                                ) {
                                    models.forEach { model ->
                                        androidx.compose.material3.DropdownMenuItem(
                                            text = { Text(model.name) },
                                            onClick = {
                                                viewModel.updateSettings { it.copy(chatGptModel = model.id) }
                                                expanded = false
                                            }
                                        )
                                    }
                                }
                            }
                            if (selected == null && settings.chatGptModel.isNotBlank()) {
                                Text("이전 모델 ${settings.chatGptModel}이 목록에 없습니다. 새 모델을 선택하세요.")
                            }
                        }
                    } else {
                        Text("로그인하면 계정에서 선택할 수 있는 분석 모델을 불러옵니다.")
                    }
                    if (chatGptSession.isSignedIn || keyMode) {
                        usage?.let { Text(it, fontSize = 13.sp) }
                        val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
                        TextButton(onClick = {
                            uriHandler.openUri(if (keyMode) "https://platform.openai.com/usage" else "https://chatgpt.com/settings/usage")
                        }) {
                            Text(if (keyMode) "OpenAI API 사용량 보기 ↗" else "ChatGPT 잔여량 및 앱 한도 확인 ↗")
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextButton(
                            onClick = { viewModel.testChatGptConnection() },
                            enabled = !isTestingApi && (if (keyMode) settings.apiKeyModel.isNotBlank() else selected != null),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Text("연결 테스트", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.secondary)
                        }
                        TextButton(
                            onClick = { showAdvancedOAuth = !showAdvancedOAuth },
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Text(if (showAdvancedOAuth) "고급 숨기기" else "고급(Client ID / API 키)")
                        }
                    }

                    if (showAdvancedOAuth) {
                        OutlinedTextField(
                            value = settings.chatGptCustomClientId,
                            onValueChange = { v -> viewModel.updateSettings { it.copy(chatGptCustomClientId = v) } },
                            label = { Text("커스텀 OAuth Client ID (선택, oaiapp_...)") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings.openAiApiKey,
                            onValueChange = { v -> viewModel.updateSettings { it.copy(openAiApiKey = v) } },
                            label = { Text("OpenAI API Key (선택, OAuth 대신 직접 사용)") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            visualTransformation = if (showOpenAiKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showOpenAiKey = !showOpenAiKey }) {
                                    Icon(
                                        if (showOpenAiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = "보기 전환"
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    chatGptStatus?.let { msg ->
                        Text(
                            text = msg,
                            fontSize = 12.sp,
                            color = if (isSigningIn) MaterialTheme.colorScheme.primary
                            else if (msg.startsWith("연결") || msg.startsWith("로그인 완료")) {
                                MaterialTheme.colorScheme.tertiary
                            } else MaterialTheme.colorScheme.error
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = settings.geminiApiKey,
                        onValueChange = { key -> viewModel.updateSettings { it.copy(geminiApiKey = key) } },
                        label = { Text("Gemini API Key (aistudio.google.com)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        visualTransformation = if (showGeminiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showGeminiKey = !showGeminiKey }) {
                                Icon(
                                    if (showGeminiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "키 보기 전환"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("gemini-2.5-flash", "gemini-2.5-flash-lite").forEach { model ->
                            FilterChip(
                                selected = settings.analysisModel == model,
                                onClick = { viewModel.updateSettings { it.copy(analysisModel = model) } },
                                label = { Text(model, fontSize = 12.sp) }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = { viewModel.testGeminiConnection() },
                            enabled = !isTestingApi && settings.geminiApiKey.isNotBlank()
                        ) {
                            Text("Gemini 연결 테스트", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.secondary)
                        }
                        apiTestResult?.let { msg ->
                            Text(
                                text = msg,
                                fontSize = 12.sp,
                                color = if (msg.startsWith("연결 성공")) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            IosHairlineDivider()
            IosSwitchRow(
                title = "화 열 때 자동 AI 분석",
                subtitle = "끄면 낭독실의 [1화 분석] 버튼을 누른 화에만 LLM이 개입합니다.",
                checked = settings.autoAnalyzeOnOpen,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(autoAnalyzeOnOpen = v) } }
            )
        }

        // 2. LLM TTS & 음성 일관성 잠금 (Voice Consistency Lock)
        IosInsetSection(
            header = "음성 합성 (LLM TTS) 및 음색 일관성 잠금",
            footer = "LLM TTS는 매번 결과가 조금씩 달라질 수 있어, [음색 일관성 잠금]을 켜면 ① 캐릭터별 고정 seed + ② 낮은 temperature + ③ 불변 성우 규격 카드 + ④ 영구 오디오 볼트 캐시로 1,000화 내내 같은 인물 음색을 최대한 고정합니다.",
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IosSegmentedControl(
                    options = listOf(
                        TtsEngineMode.SUPERTONIC to "로컬",
                        TtsEngineMode.HOME_GPU to "집 GPU",
                        TtsEngineMode.GEMINI_TTS to "Gemini",
                        TtsEngineMode.OPENAI_TTS to "OpenAI",
                        TtsEngineMode.ANDROID_TTS to "기기"
                    ),
                    selected = settings.engineMode,
                    onSelect = { mode -> viewModel.updateSettings { it.copy(engineMode = mode) } }
                )

                if (settings.engineMode == TtsEngineMode.HOME_GPU) {
                    Text("집 PC GPU · Qwen3-TTS 한국어 감정 연기", fontWeight = FontWeight.SemiBold)
                    Text(
                        "집 PC에서 gpu_tts_server\\start_server.bat 실행 후 표시된 주소(예: http://192.168.0.10:8088)를 입력하세요. 집 밖에서는 자동으로 로컬/기기 TTS로 전환됩니다.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = settings.homeGpuUrl,
                        onValueChange = { u -> viewModel.updateSettings { it.copy(homeGpuUrl = u) } },
                        label = { Text("집 GPU 서버 주소 (http://IP:8088)") },
                        placeholder = { Text("http://192.168.0.10:8088") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = { viewModel.testHomeGpuConnection() },
                            enabled = !isTestingApi && settings.homeGpuUrl.isNotBlank()
                        ) {
                            Text("집 GPU 연결 테스트", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.secondary)
                        }
                        homeGpuTestResult?.let { msg ->
                            Text(
                                text = msg,
                                fontSize = 12.sp,
                                color = if (msg.startsWith("연결 성공")) MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                if (settings.engineMode == TtsEngineMode.SUPERTONIC) {
                    val local = viewModel.localSpeech
                    val state by local.install.collectAsState()
                    val uri = androidx.compose.ui.platform.LocalUriHandler.current
                    Text("Supertonic 2 · 한국어", fontWeight = FontWeight.SemiBold)
                    Text("기기에서 10가지 음색을 인물별로 고정합니다. 음성 합성에는 API 키가 필요 없습니다. 화자 분석은 별도입니다.", fontSize = 13.sp)
                    when {
                        state.ready -> Text("설치 완료 · 오프라인 재생 가능")
                        state.percent != null -> {
                            Text("모델 다운로드 중 · ${state.percent}%")
                            TextButton(onClick = { local.cancel() }) { Text("다운로드 취소") }
                        }
                        else -> {
                            Text("Wi-Fi 권장 · 설치 전에는 자동 전환 설정에 따라 기기 TTS를 사용합니다.", fontSize = 12.sp)
                            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                            TextButton(onClick = { uri.openUri(com.mounthua.ttsreader.tts.MODEL_LICENSE) }) {
                                Text("Supertonic OpenRAIL 이용 조건 및 사용 제한 ↗")
                            }
                            Button(onClick = { local.download() }) { Text("조건에 동의하고 설치 · 267 MB") }
                        }
                    }
                    IosSwitchRow(
                        title = "감정 대사만 Gemini 사용",
                        subtitle = "분노·슬픔·긴박 대사만 Google에 전송합니다. API 키가 있으면 요금이 발생할 수 있습니다.",
                        checked = settings.geminiDrama,
                        onCheckedChange = { v -> viewModel.updateSettings { it.copy(geminiDrama = v) } }
                    )
                }

                if (settings.engineMode == TtsEngineMode.GEMINI_TTS ||
                    (settings.engineMode == TtsEngineMode.SUPERTONIC && settings.geminiDrama)) {
                    if (settings.llmProvider == LlmProvider.CHATGPT_OAUTH) {
                        OutlinedTextField(
                            value = settings.geminiApiKey,
                            onValueChange = { key -> viewModel.updateSettings { it.copy(geminiApiKey = key) } },
                            label = { Text("Gemini TTS용 API Key") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            visualTransformation = if (showGeminiKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showGeminiKey = !showGeminiKey }) {
                                    Icon(
                                        if (showGeminiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = "보기"
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("gemini-3.8-flash-tts", "gemini-3.8-flash-lite-tts").forEach { model ->
                            FilterChip(
                                selected = settings.ttsModel == model,
                                onClick = { viewModel.updateSettings { it.copy(ttsModel = model) } },
                                label = { Text(model.removePrefix("gemini-"), fontSize = 11.sp) }
                            )
                        }
                    }
                } else if (settings.engineMode == TtsEngineMode.OPENAI_TTS) {
                    Text(
                        text = "모델: ${settings.openAiTtsModel} (ChatGPT 로그인 토큰 또는 OpenAI API 키 사용)",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            IosHairlineDivider()
            IosSwitchRow(
                title = "음색 일관성 잠금 (고정 Seed + 규격 카드)",
                subtitle = "켜면 캐릭터별 고정 시드와 저온 디코딩으로 같은 인물 목소리 흔들림을 최소화합니다.",
                checked = settings.lockVoiceConsistency,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(lockVoiceConsistency = v) } }
            )

            IosHairlineDivider()
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("TTS 온도 (Temperature)", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text(
                        text = "${"%.2f".format(settings.ttsTemperature)} (${if (settings.ttsTemperature <= 0.25f) "일관성 우선" else "연기 변화 풍부"})",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = settings.ttsTemperature,
                    onValueChange = { v -> viewModel.updateSettings { it.copy(ttsTemperature = v) } },
                    valueRange = 0.0f..0.8f
                )
            }

            IosHairlineDivider()
            IosSwitchRow(
                title = "한 화 전체 음성 생성 후 재생",
                subtitle = "켜면 현재 화의 모든 문장을 먼저 생성해 이어폰 청취 시 문장 간 대기 시간(0초) 없이 재생하며, 재생 중 다음 화 음성도 미리 생성합니다. (로컬·집 GPU·기기 TTS 적용)",
                checked = settings.preRenderWholeChapter,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(preRenderWholeChapter = v) } }
            )

            IosHairlineDivider()
            IosSwitchRow(
                title = "오류·한도 초과 시 기기 TTS 자동 전환",
                subtitle = "API 한도 초과나 오프라인에서도 재생이 끊기지 않습니다.",
                checked = settings.autoFallbackToAndroid,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(autoFallbackToAndroid = v) } }
            )

            IosHairlineDivider()
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("미리 생성 (Prefetch)", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text("${settings.prefetchCount}문장", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Slider(
                    value = settings.prefetchCount.toFloat(),
                    onValueChange = { v -> viewModel.updateSettings { it.copy(prefetchCount = v.roundToInt()) } },
                    valueRange = 1f..4f,
                    steps = 2
                )
            }
        }

        // 3. 갤럭시 S23 Ultra 최적화
        IosInsetSection(
            header = "갤럭시 S23 Ultra 백그라운드 최적화",
            footer = "배터리 사용량을 '제한 없음'으로 설정하면 화면이 꺼져도 One UI 절전으로 재생이 멈추지 않습니다.",
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            IosNavigationRow(
                title = "배터리 최적화 해제",
                value = "제한 없음 권장",
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        )
                    }
                }
            )
            IosHairlineDivider()
            IosNavigationRow(
                title = "삼성 / 구글 기기 TTS 음성 설정",
                value = "한국어 음성팩",
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent("com.android.settings.TTS_SETTINGS").apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        )
                    }
                }
            )
        }

        // 4. 화면 및 영구 오디오 볼트 관리
        IosInsetSection(
            header = "화면 및 영구 오디오 볼트",
            footer = "생성된 음성은 영구 볼트(최대 600 MB)에 저장되어 재재생·일시정지 시 100% 동일한 음성이 즉시 재생됩니다.",
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            IosSwitchRow(
                title = "다크 모드 (OLED 순수 블랙)",
                subtitle = "끄면 iOS 라이트 그룹 테마로 전환됩니다.",
                checked = settings.darkTheme,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(darkTheme = v) } }
            )
            IosHairlineDivider()
            val cacheMb = cacheSizeBytes / (1024.0 * 1024.0)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("영구 오디오 볼트 용량", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text(
                        text = "${"%.1f".format(cacheMb)} MB / 600 MB",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = { viewModel.clearAudioCache() }) {
                    Text("볼트 비우기", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun IosSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun IosNavigationRow(
    title: String,
    value: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Text(value, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(4.dp))
        Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(20.dp)
        )
    }
}
