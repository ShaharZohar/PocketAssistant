package com.example.pocketassistant.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pocketassistant.voice.VoiceManager
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSettingsDialog(
    currentIp: String,
    assistantName: String = DEFAULT_ASSISTANT_NAME,
    assistantPersona: String = DEFAULT_ASSISTANT_PERSONA,
    voiceManager: VoiceManager,
    selectedModel: String,
    availableModels: List<String>,
    isSyncingModels: Boolean,
    onSelectModel: (String) -> Unit,
    onSyncModels: () -> Unit,
    onSaveIdentity: (String, String) -> Unit = { _, _ -> },
    onDismiss: () -> Unit,
    onSaveIp: (String) -> Unit
) {
    val coroutineScope = rememberCoroutineScope()

    var tempIp by remember { mutableStateOf(currentIp) }
    var tempName by remember(assistantName) { mutableStateOf(assistantName) }
    var tempPersona by remember(assistantPersona) { mutableStateOf(assistantPersona) }
    val sttLanguage by voiceManager.sttLanguage.collectAsState()

    val availableVoices by voiceManager.availableVoices.collectAsState()
    val selectedVoice by voiceManager.selectedVoiceName.collectAsState()
    val currentRate by voiceManager.speechRate.collectAsState()
    val currentPitch by voiceManager.speechPitch.collectAsState()

    var tempRate by remember(currentRate) { mutableFloatStateOf(currentRate) }
    var tempPitch by remember(currentPitch) { mutableFloatStateOf(currentPitch) }
    var tempVoice by remember(selectedVoice) { mutableStateOf(selectedVoice) }
    var expandedVoiceMenu by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Assistant Settings", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // Section 0: Assistant Identity & Persona
                Text(
                    "🤖 Assistant Identity & Persona",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = tempName,
                    onValueChange = { tempName = it },
                    label = { Text("Assistant Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = tempPersona,
                    onValueChange = { tempPersona = it },
                    label = { Text("Specifications / Persona") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )
                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(14.dp))

                // Section 1: Mac Host Connection
                Text(
                    "🌐 Host Connection",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Tailscale: 100.99.93.43 • LAN: 192.168.68.105",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SuggestionChip(
                        onClick = { tempIp = "192.168.68.105" },
                        label = { Text("Wi-Fi LAN", fontSize = 11.sp) }
                    )
                    SuggestionChip(
                        onClick = { tempIp = "100.99.93.43" },
                        label = { Text("Tailscale", fontSize = 11.sp) }
                    )
                    SuggestionChip(
                        onClick = { tempIp = "127.0.0.1" },
                        label = { Text("ADB Reverse", fontSize = 11.sp) }
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = tempIp,
                    onValueChange = { tempIp = it },
                    label = { Text("Mac Host IP Address") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Section 2: Chat Model Selection
                Spacer(modifier = Modifier.height(18.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "🧠 Chat Model",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    IconButton(
                        onClick = onSyncModels,
                        modifier = Modifier.size(28.dp)
                    ) {
                        if (isSyncingModels) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = "Sync Models",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Choose which local model powers chat responses:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
                Spacer(modifier = Modifier.height(8.dp))

                availableModels.forEach { modelName ->
                    val isSelected = modelName == selectedModel
                    Surface(
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clickable { onSelectModel(modelName) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = { onSelectModel(modelName) }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = modelName,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 13.5.sp,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (isSelected) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        "Active",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Section 2b: Web Search & Google Grounding
                Spacer(modifier = Modifier.height(18.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "🌐 Web & Google Search",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Surface(
                        color = androidx.compose.ui.graphics.Color(0x3300FF7F),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            "● Connected",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = androidx.compose.ui.graphics.Color(0xFF00FF7F),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Allows local Ollama models to search Google & the web autonomously for live facts, current news, documentation, and citations:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
                Spacer(modifier = Modifier.height(8.dp))

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "Engine: Google & DuckDuckGo (Auto)",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Real-time autonomous tool calling with live web search & web page content extraction.",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }

                // Section 3: Speech Recognition (STT) Engine
                Spacer(modifier = Modifier.height(18.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    "🎤 Voice Recognition Language (STT)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Uses native Android speech recognition with instant bilingual support:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val langs = listOf(
                        Triple(VoiceManager.STT_LANG_HEBREW, "🇮🇱 עברית", "Hebrew"),
                        Triple(VoiceManager.STT_LANG_AUTO, "🌐 Auto", "Bilingual"),
                        Triple(VoiceManager.STT_LANG_ENGLISH, "🇺🇸 English", "English")
                    )
                    langs.forEach { (code, title, _) ->
                        val isSelected = sttLanguage == code
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { voiceManager.setSttLanguage(code) }
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    title,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
                // Section 4: Natural Reading Voice (TTS)
                Spacer(modifier = Modifier.height(18.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "🗣️ Natural AI Voice (TTS)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            "Neural Quality",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Ultra-natural studio male voices for Hebrew (Avri) & English (Guy/Christopher):",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
                Spacer(modifier = Modifier.height(8.dp))

                // Voice Selector Dropdown (Strictly Deduplicated)
                ExposedDropdownMenuBox(
                    expanded = expandedVoiceMenu,
                    onExpandedChange = { expandedVoiceMenu = !expandedVoiceMenu }
                ) {
                    val activeOption = availableVoices.find { it.name == tempVoice }
                    val currentDisplay = activeOption?.displayName ?: "✨ Auto-Detect (Avri / Guy Male)"

                    OutlinedTextField(
                        value = currentDisplay,
                        onValueChange = {},
                        readOnly = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedVoiceMenu) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )

                    ExposedDropdownMenu(
                        expanded = expandedVoiceMenu,
                        onDismissRequest = { expandedVoiceMenu = false }
                    ) {
                        availableVoices.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(
                                            option.displayName,
                                            fontWeight = if (option.isNeural) FontWeight.Bold else FontWeight.Normal,
                                            fontSize = 13.5.sp
                                        )
                                        if (option.name == VoiceManager.VOICE_AUTO) {
                                            Text(
                                                "Auto-detects language and uses natural male voice (Avri in Hebrew, Guy in English)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    tempVoice = option.name
                                    voiceManager.setVoice(option.name)
                                    expandedVoiceMenu = false
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Speech Speed Slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Speech Pace", style = MaterialTheme.typography.bodyMedium)
                    Text("${"%.2f".format(tempRate)}x (Conversational)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = tempRate,
                    onValueChange = {
                        tempRate = it
                        voiceManager.setSpeechRate(it)
                    },
                    valueRange = 0.85f..1.35f,
                    steps = 9
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Speech Pitch Slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Voice Pitch", style = MaterialTheme.typography.bodyMedium)
                    Text("${"%.2f".format(tempPitch)}x", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = tempPitch,
                    onValueChange = {
                        tempPitch = it
                        voiceManager.setSpeechPitch(it)
                    },
                    valueRange = 0.85f..1.15f,
                    steps = 6
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Test Voice Button
                OutlinedButton(
                    onClick = {
                        voiceManager.previewVoice()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.VolumeUp, contentDescription = "Test Voice")
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Preview Voice")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveIdentity(tempName, tempPersona)
                    onSaveIp(tempIp)
                    voiceManager.setVoice(tempVoice)
                    voiceManager.setSpeechRate(tempRate)
                    voiceManager.setSpeechPitch(tempPitch)
                    onDismiss()
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
