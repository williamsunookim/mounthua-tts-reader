package com.mounthua.ttsreader.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.mounthua.ttsreader.data.TtsEngineMode
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsState()
    val apiTestResult by viewModel.apiTestResult.collectAsState()
    val isTestingApi by viewModel.isTestingApi.collectAsState()
    val cacheSizeBytes by viewModel.cacheSizeBytes.collectAsState()
    val context = LocalContext.current

    var showApiKey by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "설정",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        // 1. Gemini API Connection
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Gemini API 연결", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = "Google AI Studio(aistudio.google.com)에서 발급받은 Gemini API 키를 입력하면 화자·성격 분석과 Gemini 연기 TTS를 사용할 수 있습니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = settings.geminiApiKey,
                    onValueChange = { key -> viewModel.updateSettings { it.copy(geminiApiKey = key) } },
                    label = { Text("Gemini API Key") },
                    singleLine = true,
                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showApiKey = !showApiKey }) {
                            Icon(
                                if (showApiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "키 보기 전환"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { viewModel.testGeminiConnection() },
                        enabled = !isTestingApi && settings.geminiApiKey.isNotBlank(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (isTestingApi) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                        }
                        Text("API 연결 테스트")
                    }
                    apiTestResult?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (msg.startsWith("연결 성공")) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2. Hybrid TTS & Gemini Models
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("음성 합성 & AI 모델", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                Text("기본 TTS 엔진", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.engineMode == TtsEngineMode.GEMINI_TTS,
                        onClick = { viewModel.updateSettings { it.copy(engineMode = TtsEngineMode.GEMINI_TTS) } },
                        label = { Text("Gemini AI 보이스 (고품질)") }
                    )
                    FilterChip(
                        selected = settings.engineMode == TtsEngineMode.ANDROID_TTS,
                        onClick = { viewModel.updateSettings { it.copy(engineMode = TtsEngineMode.ANDROID_TTS) } },
                        label = { Text("안드로이드 기기 TTS (무료)") }
                    )
                }

                SettingSwitchRow(
                    title = "오류·한도 초과 시 기기 TTS 자동 전환",
                    subtitle = "Gemini 요청 한도(429)나 오프라인 상태에서도 재생이 멈추지 않도록 자동 폴백합니다.",
                    checked = settings.autoFallbackToAndroid,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(autoFallbackToAndroid = v) } }
                )

                SettingSwitchRow(
                    title = "화 열 때 자동 AI 화자 분석",
                    subtitle = "아직 분석되지 않은 화를 열면 자동으로 Gemini가 인물과 감정을 분석합니다.",
                    checked = settings.autoAnalyzeOnOpen,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(autoAnalyzeOnOpen = v) } }
                )

                Text("화자 분석 모델", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("gemini-2.5-flash", "gemini-2.5-flash-lite").forEach { model ->
                        FilterChip(
                            selected = settings.analysisModel == model,
                            onClick = { viewModel.updateSettings { it.copy(analysisModel = model) } },
                            label = { Text(model) }
                        )
                    }
                }

                Text("Gemini TTS 모델", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("gemini-2.5-flash-preview-tts", "gemini-2.5-pro-preview-tts").forEach { model ->
                        FilterChip(
                            selected = settings.ttsModel == model,
                            onClick = { viewModel.updateSettings { it.copy(ttsModel = model) } },
                            label = { Text(model.removePrefix("gemini-2.5-")) }
                        )
                    }
                }

                Text(
                    text = "미리 생성(Prefetch) 문장 수: ${settings.prefetchCount}문장",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = settings.prefetchCount.toFloat(),
                    onValueChange = { v -> viewModel.updateSettings { it.copy(prefetchCount = v.roundToInt()) } },
                    valueRange = 1f..4f,
                    steps = 2
                )
            }
        }

        // 3. Galaxy S23 Ultra Background & TTS Optimization
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("갤럭시 S23 Ultra 최적화", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = "화면이 꺼진 상태에서도 One UI 절전으로 재생이 끊기지 않도록 배터리 사용량을 '제한 없음'으로 설정해 두면 더욱 안정적입니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                )
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("배터리 최적화")
                    }

                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent("com.android.settings.TTS_SETTINGS").apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                )
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("기기 TTS 설정")
                    }
                }
            }
        }

        // 4. Display & Audio Cache
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SettingSwitchRow(
                    title = "다크 모드 (AMOLED 추천)",
                    subtitle = "끄면 따뜻한 한지 톤 라이트 테마로 전환됩니다.",
                    checked = settings.darkTheme,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(darkTheme = v) } }
                )

                val cacheMb = cacheSizeBytes / (1024.0 * 1024.0)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("생성된 음성 캐시", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "${"%.1f".format(cacheMb)} MB 사용 중 (최대 250 MB 자동 관리)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = { viewModel.clearAudioCache() },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("비우기")
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
