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
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mounthua.ttsreader.data.TtsEngineMode
import com.mounthua.ttsreader.tts.PlanModel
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
    val homeGpuTestResult by viewModel.homeGpuTestResult.collectAsState()
    val isTestingApi by viewModel.isTestingApi.collectAsState()
    val cacheSizeBytes by viewModel.cacheSizeBytes.collectAsState()
    val usage by viewModel.lastUsage.collectAsState()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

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
            subtitle = "ChatGPT 화자 분석 · 집 GPU 음성"
        )

        // 1. ChatGPT 화자·성격 분석 LLM
        IosInsetSection(
            header = "화자 · 성격 분석 LLM (ChatGPT)",
            footer = "1,000화 .txt를 불러와도 AI는 즉시 호출되지 않습니다. 지금 읽는 화와 다음 1화만 분석해 SQLite DB에 영구 저장합니다.",
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
                var planModels by remember { mutableStateOf<List<PlanModel>>(emptyList()) }
                var loadingModels by remember { mutableStateOf(false) }
                var modelError by remember { mutableStateOf<String?>(null) }
                var reloadModels by remember { mutableIntStateOf(0) }
                val selected = planModels.firstOrNull { it.id == settings.chatGptModel }

                LaunchedEffect(chatGptSession.isSignedIn, chatGptSession.subject, keyMode, reloadModels) {
                    if (!chatGptSession.isSignedIn || keyMode) {
                        planModels = emptyList()
                        modelError = null
                        return@LaunchedEffect
                    }
                    loadingModels = true
                    modelError = null
                    runCatching { viewModel.loadPlanModels() }
                        .onSuccess { list ->
                            planModels = list
                            if (list.none { it.id == settings.chatGptModel }) {
                                viewModel.updateSettings { it.copy(chatGptModel = list.firstOrNull()?.id.orEmpty()) }
                            }
                        }
                        .onFailure {
                            planModels = emptyList()
                            modelError = it.message ?: "모델 목록을 불러오지 못했습니다."
                        }
                    loadingModels = false
                }

                if (keyMode) {
                    OutlinedTextField(
                        value = settings.apiKeyModel,
                        onValueChange = { v -> viewModel.updateSettings { it.copy(apiKeyModel = v) } },
                        label = { Text("OpenAI API 분석 모델") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (chatGptSession.isSignedIn) {
                    when {
                        loadingModels -> Text("계정에서 사용 가능한 분석 모델 불러오는 중...", fontSize = 13.sp)
                        modelError != null -> {
                            Text(modelError!!, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                            TextButton(onClick = { reloadModels++ }) { Text("모델 목록 다시 불러오기") }
                        }
                        else -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                planModels.take(4).forEach { model ->
                                    FilterChip(
                                        selected = settings.chatGptModel == model.id,
                                        onClick = { viewModel.updateSettings { it.copy(chatGptModel = model.id) } },
                                        label = { Text(model.name, fontSize = 12.sp) }
                                    )
                                }
                            }
                        }
                    }
                }

                if (chatGptSession.isSignedIn || keyMode) {
                    usage?.let { Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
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
            }

            IosHairlineDivider()
            IosSwitchRow(
                title = "화 열 때 자동 AI 분석",
                subtitle = "끄면 낭독실의 [GPT 분석] 버튼을 누른 화에만 ChatGPT가 개입합니다.",
                checked = settings.autoAnalyzeOnOpen,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(autoAnalyzeOnOpen = v) } }
            )
        }

        // 2. 음성 합성 엔진 (집 GPU 음성 / 수동 기기 TTS 전용)
        IosInsetSection(
            header = "음성 합성 (집 GPU 음성 · 수동 기기 TTS)",
            footer = "집 GPU 연결이 실패해도 기기 TTS로 자동 전환하지 않습니다. 오프라인 비상용으로 기기 TTS를 쓰고 싶을 때만 직접 전환해 주세요.",
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IosSegmentedControl(
                    options = listOf(
                        TtsEngineMode.HOME_GPU to "집 GPU",
                        TtsEngineMode.ANDROID_TTS to "기기 TTS (수동)"
                    ),
                    selected = settings.engineMode,
                    onSelect = { mode -> viewModel.updateSettings { it.copy(engineMode = mode) } }
                )

                if (settings.engineMode == TtsEngineMode.HOME_GPU) {
                    IosSegmentedControl(
                        options = listOf(true to "Fish S2 Pro", false to "Qwen3"),
                        selected = settings.useFish,
                        onSelect = { fish -> viewModel.updateSettings { it.copy(useFish = fish) } }
                    )
                    if (settings.useFish) {
                        Text("감정 연기 · PC에서 install_fish.bat을 한 번 실행하세요. 비상업적 이용 기준입니다.",
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        "집 3080/4060 Ti PC에서 gpu_tts_server\\start_server.bat 실행 후 표시된 주소(또는 Tailscale http://100.x.x.x:8088)를 입력하세요.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = settings.homeGpuUrl,
                        onValueChange = { u -> viewModel.updateSettings { it.copy(homeGpuUrl = u) } },
                        label = { Text("집 GPU 서버 주소 (http://IP:8088)") },
                        placeholder = { Text("http://100.x.x.x:8088") },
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
                } else {
                    Text(
                        "수동으로 기기 자체 TTS(삼성/구글 한국어 음성)를 선택한 상태입니다. 집 GPU 감정 연기를 쓰려면 위에서 [집 GPU]를 선택하세요.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            IosHairlineDivider()
            IosSwitchRow(
                title = "음색 일관성 잠금 (고정 Seed + 규격 카드)",
                subtitle = "켜면 캐릭터별 고정 시드와 불변 성우 규격 카드로 음색 흔들림을 최소화합니다.",
                checked = settings.lockVoiceConsistency,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(lockVoiceConsistency = v) } }
            )

            IosHairlineDivider()
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("재생 중 미리 생성 (Prefetch)", fontSize = 15.sp, fontWeight = FontWeight.Medium)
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

        // 3. 갤럭시 S23 Ultra 백그라운드 최적화
        IosInsetSection(
            header = "갤럭시 S23 Ultra 백그라운드 최적화",
            footer = "배터리 사용량을 '제한 없음'으로 설정하면 앱을 나가거나 화면이 꺼져도 음성 생성과 재생이 끊기지 않습니다.",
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
            footer = "생성된 음성은 영구 볼트(최대 600 MB)에 저장되어 일시정지·재개·다시 듣기 시 100% 동일한 음성이 즉시 재생됩니다.",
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
