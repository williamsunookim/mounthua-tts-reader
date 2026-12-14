package com.mounthua.ttsreader.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.mounthua.ttsreader.data.CharacterAgeGroup
import com.mounthua.ttsreader.data.CharacterGender
import com.mounthua.ttsreader.data.CharacterProfile
import com.mounthua.ttsreader.data.MountHuaPresets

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

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "인물별 보이스 (${charactersMap.size}명)",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Button(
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
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("인물 추가")
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("인물 이름 또는 성격 검색 (예: 청명, 차갑)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )

            previewStatus?.let { status ->
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(sortedList, key = { it.name }) { profile ->
                CharacterCard(
                    profile = profile,
                    onPreview = { viewModel.previewCharacter(profile) },
                    onEdit = {
                        isCreatingNew = false
                        editingProfile = profile
                    }
                )
            }
            item { Spacer(Modifier.height(16.dp)) }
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
private fun CharacterCard(
    profile: CharacterProfile,
    onPreview: () -> Unit,
    onEdit: () -> Unit
) {
    val accent = Color(profile.colorHex)
    val voiceInfo = remember(profile.geminiVoice) {
        MountHuaPresets.geminiVoices.firstOrNull { it.name == profile.geminiVoice }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = profile.name.take(1),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = accent.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "${profile.geminiVoice}${voiceInfo?.let { " · ${it.traitKo}" } ?: ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = profile.personality.ifBlank { "성격 설명 없음" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "기기 TTS: 피치 ${"%.2f".format(profile.androidPitch)} · 속도 ${"%.2f".format(profile.androidRate)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onPreview) {
                    Icon(
                        Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = "미리듣기",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onEdit) {
                    Icon(
                        Icons.Rounded.Edit,
                        contentDescription = "편집",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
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
    var pitch by remember { mutableFloatStateOf(initial.androidPitch) }
    var rate by remember { mutableFloatStateOf(initial.androidRate) }
    var voiceDropdownExpanded by remember { mutableStateOf(false) }

    fun buildDraft(): CharacterProfile = initial.copy(
        name = name.trim(),
        gender = gender,
        personality = personality.trim(),
        actingPrompt = actingPrompt.trim(),
        geminiVoice = geminiVoice,
        androidPitch = pitch,
        androidRate = rate
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "새 인물 보이스 추가" else "${initial.name} 보이스 설정") },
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
                    expanded = voiceDropdownExpanded,
                    onExpandedChange = { voiceDropdownExpanded = it }
                ) {
                    val selectedInfo = MountHuaPresets.geminiVoices.firstOrNull { it.name == geminiVoice }
                    OutlinedTextField(
                        value = "$geminiVoice (${selectedInfo?.traitKo ?: ""})",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Gemini AI 보이스 (30종)") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = voiceDropdownExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = voiceDropdownExpanded,
                        onDismissRequest = { voiceDropdownExpanded = false }
                    ) {
                        MountHuaPresets.geminiVoices.forEach { info ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text("${info.name} · ${info.traitKo}", fontWeight = FontWeight.SemiBold)
                                        Text(
                                            info.descriptionKo,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                onClick = {
                                    geminiVoice = info.name
                                    voiceDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = personality,
                    onValueChange = { personality = it },
                    label = { Text("성격 설명") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3
                )

                OutlinedTextField(
                    value = actingPrompt,
                    onValueChange = { actingPrompt = it },
                    label = { Text("Gemini 연기 디렉션 프롬프트") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3
                )

                Text(
                    text = "기기 TTS 음높이(Pitch): ${"%.2f".format(pitch)}",
                    style = MaterialTheme.typography.labelMedium
                )
                Slider(
                    value = pitch,
                    onValueChange = { pitch = it },
                    valueRange = 0.65f..1.45f
                )

                Text(
                    text = "기기 TTS 말하기 속도: ${"%.2f".format(rate)}",
                    style = MaterialTheme.typography.labelMedium
                )
                Slider(
                    value = rate,
                    onValueChange = { rate = it },
                    valueRange = 0.75f..1.35f
                )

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
            Button(
                onClick = { onSave(buildDraft()) },
                enabled = name.isNotBlank()
            ) {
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
                TextButton(onClick = onDismiss) {
                    Text("취소")
                }
            }
        }
    )
}
