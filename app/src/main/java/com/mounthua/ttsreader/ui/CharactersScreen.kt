package com.mounthua.ttsreader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mounthua.ttsreader.data.CharacterAgeGroup
import com.mounthua.ttsreader.data.CharacterGender
import com.mounthua.ttsreader.data.CharacterProfile
import com.mounthua.ttsreader.data.MountHuaPresets
import com.mounthua.ttsreader.tts.OpenAiTtsClient
import com.mounthua.ttsreader.ui.theme.IosHairlineDivider
import com.mounthua.ttsreader.ui.theme.IosLargeTitleHeader

@Composable
fun CharactersScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val charactersMap by viewModel.charactersMap.collectAsState()
    val previewStatus by viewModel.characterPreviewStatus.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var editingProfile by remember { mutableStateOf<CharacterProfile?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }

    val sortedList = remember(charactersMap, searchQuery) {
        charactersMap.values
            .filter {
                searchQuery.isBlank() ||
                    it.name.contains(searchQuery, ignoreCase = true) ||
                    it.personality.contains(searchQuery, ignoreCase = true)
            }
            .sortedWith(
                compareByDescending<CharacterProfile> { it.name == MountHuaPresets.NARRATOR_NAME }
                    .thenByDescending { it.name == "청명" }
                    .thenByDescending { it.isPreset }
                    .thenBy { it.name }
            )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            IosLargeTitleHeader(
                title = "인물 보이스",
                subtitle = "인물별 고정 시드(seed)와 성우 규격 카드로 음색 일관성 유지",
                trailing = {
                    Surface(
                        onClick = {
                            isCreatingNew = true
                            editingProfile = MountHuaPresets.createProfileForNewCharacter(
                                name = "",
                                gender = CharacterGender.MALE,
                                ageGroup = CharacterAgeGroup.ADULT,
                                personality = "",
                                existingProfiles = charactersMap.values
                            )
                        },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = "인물 추가",
                            tint = Color.White,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(20.dp)
                        )
                    }
                }
            )
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("이름 또는 성격 검색 (예: 청명, 차갑)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        previewStatus?.let { status ->
            item {
                Text(
                    text = status,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )
            }
        }

        item { Spacer(Modifier.height(8.dp)) }

        // iOS Contacts style inset grouped list
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Column {
                    sortedList.forEachIndexed { idx, profile ->
                        IosCharacterRow(
                            profile = profile,
                            onPreview = { viewModel.previewCharacter(profile) },
                            onEdit = {
                                isCreatingNew = false
                                editingProfile = profile
                            }
                        )
                        if (idx < sortedList.lastIndex) {
                            IosHairlineDivider(insetStart = true)
                        }
                    }
                }
            }
        }
    }

    editingProfile?.let { profile ->
        CharacterEditDialog(
            initial = profile,
            isNew = isCreatingNew,
            onDismiss = { editingProfile = null },
            onPreview = { draft -> viewModel.previewCharacter(draft) },
            onSave = { updated ->
                viewModel.saveCharacter(updated)
                editingProfile = null
            },
            onDelete = if (!isCreatingNew && profile.name != MountHuaPresets.NARRATOR_NAME) {
                {
                    viewModel.deleteCharacter(profile.name)
                    editingProfile = null
                }
            } else null
        )
    }
}

@Composable
private fun IosCharacterRow(
    profile: CharacterProfile,
    onPreview: () -> Unit,
    onEdit: () -> Unit
) {
    val accent = Color(profile.colorHex)
    val voiceInfo = remember(profile.geminiVoice) {
        MountHuaPresets.geminiVoices.firstOrNull { it.name == profile.geminiVoice }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = profile.name.take(1),
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = accent
            )
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = profile.name,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${profile.geminiVoice}${voiceInfo?.let { " · ${it.traitKo}" } ?: ""}",
                    fontSize = 12.sp,
                    color = accent,
                    fontWeight = FontWeight.Medium
                )
            }
            Text(
                text = profile.personality.ifBlank { "성격 설명 없음" },
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "OpenAI: ${profile.openaiVoice} · 시드 #${profile.voiceSeed} · 기기 피치 ${"%.2f".format(profile.androidPitch)}",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
            )
        }

        IconButton(onClick = onPreview, modifier = Modifier.size(36.dp)) {
            Icon(
                Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = "미리듣기",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }

        Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = "편집",
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CharacterEditDialog(
    initial: CharacterProfile,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onPreview: (CharacterProfile) -> Unit,
    onSave: (CharacterProfile) -> Unit,
    onDelete: (() -> Unit)?
) {
    var name by remember { mutableStateOf(initial.name) }
    var gender by remember { mutableStateOf(initial.gender) }
    var personality by remember { mutableStateOf(initial.personality) }
    var actingPrompt by remember { mutableStateOf(initial.actingPrompt) }
    var geminiVoice by remember { mutableStateOf(initial.geminiVoice) }
    var openaiVoice by remember { mutableStateOf(initial.openaiVoice) }
    var voiceSeedText by remember { mutableStateOf(initial.voiceSeed.toString()) }
    var pitch by remember { mutableFloatStateOf(initial.androidPitch) }
    var rate by remember { mutableFloatStateOf(initial.androidRate) }
    var geminiDropdown by remember { mutableStateOf(false) }
    var openaiDropdown by remember { mutableStateOf(false) }

    fun buildDraft(): CharacterProfile = initial.copy(
        name = name.trim(),
        gender = gender,
        personality = personality.trim(),
        actingPrompt = actingPrompt.trim(),
        geminiVoice = geminiVoice,
        openaiVoice = openaiVoice,
        voiceSeed = voiceSeedText.toIntOrNull() ?: initial.voiceSeed,
        androidPitch = pitch,
        androidRate = rate
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "새 인물 보이스" else "${initial.name} 보이스 설정", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isNew) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("인물 이름") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        CharacterGender.MALE to "남성",
                        CharacterGender.FEMALE to "여성",
                        CharacterGender.UNKNOWN to "미지정"
                    ).forEach { (g, label) ->
                        FilterChip(
                            selected = gender == g,
                            onClick = { gender = g },
                            label = { Text(label) }
                        )
                    }
                }

                ExposedDropdownMenuBox(
                    expanded = geminiDropdown,
                    onExpandedChange = { geminiDropdown = it }
                ) {
                    val selectedInfo = MountHuaPresets.geminiVoices.firstOrNull { it.name == geminiVoice }
                    OutlinedTextField(
                        value = "$geminiVoice (${selectedInfo?.traitKo ?: ""})",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Gemini AI 보이스 (30종)") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = geminiDropdown) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = geminiDropdown,
                        onDismissRequest = { geminiDropdown = false }
                    ) {
                        MountHuaPresets.geminiVoices.forEach { info ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text("${info.name} · ${info.traitKo}", fontWeight = FontWeight.SemiBold)
                                        Text(
                                            info.descriptionKo,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                onClick = {
                                    geminiVoice = info.name
                                    geminiDropdown = false
                                }
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(
                    expanded = openaiDropdown,
                    onExpandedChange = { openaiDropdown = it }
                ) {
                    val selectedDesc = OpenAiTtsClient.openAiVoices.firstOrNull { it.first == openaiVoice }?.second ?: ""
                    OutlinedTextField(
                        value = "$openaiVoice ($selectedDesc)",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("OpenAI TTS 보이스") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = openaiDropdown) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = openaiDropdown,
                        onDismissRequest = { openaiDropdown = false }
                    ) {
                        OpenAiTtsClient.openAiVoices.forEach { (vName, desc) ->
                            DropdownMenuItem(
                                text = { Text("$vName · $desc") },
                                onClick = {
                                    openaiVoice = vName
                                    openaiDropdown = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = voiceSeedText,
                    onValueChange = { voiceSeedText = it.filter { ch -> ch.isDigit() }.take(7) },
                    label = { Text("고정 음성 시드 (Voice Seed)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = personality,
                    onValueChange = { personality = it },
                    label = { Text("인물 성격") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 2
                )

                OutlinedTextField(
                    value = actingPrompt,
                    onValueChange = { actingPrompt = it },
                    label = { Text("불변 성우 규격 카드 (고정 음색 지시)") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3
                )

                Text("기기 TTS 음높이: ${"%.2f".format(pitch)}", fontSize = 12.sp)
                Slider(value = pitch, onValueChange = { pitch = it }, valueRange = 0.65f..1.45f)

                Text("기기 TTS 말속도: ${"%.2f".format(rate)}", fontSize = 12.sp)
                Slider(value = rate, onValueChange = { rate = it }, valueRange = 0.75f..1.35f)

                TextButton(
                    onClick = {
                        val draft = buildDraft()
                        if (draft.name.isNotBlank()) onPreview(draft)
                    }
                ) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("현재 설정으로 미리듣기")
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(buildDraft()) }, enabled = name.isNotBlank()) {
                Text("저장")
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("삭제", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("취소") }
            }
        }
    )
}
