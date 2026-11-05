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
    voiceManager: VoiceManager,
    selectedModel: String,
    availableModels: List<String>,
    isSyncingModels: Boolean,
    onSelectModel: (String) -> Unit,
    onSyncModels: () -> Unit,
    onDismiss: () -> Unit,
    onSaveIp: (String) -> Unit
) {
    val coroutineScope = rememberCoroutineScope()

    var tempIp by remember { mutableStateOf(currentIp) }
    val currentSttEngine by voiceManager.sttEngine.collectAsState()
    var tempSttEngine by remember(currentSttEngine) { mutableStateOf(currentSttEngine) }
    val sttLanguage by voiceManager.sttLanguage.collectAsState()

    val availableVoices by voiceManager.availableVoices.collectAsState()
    val selectedVoice by voiceManager.selectedVoiceName.collectAsState()
    val currentRate by voiceManager.speechRate.collectAsState()
    val currentPitch by voiceManager.speechPitch.collectAsState()

    var tempRate by remember(currentRate) { mutableFloatStateOf(currentRate) }
    var tempPitch by remember(currentPitch) { mutableFloatStateOf(currentPitch) }
    var tempVoice by remember(selectedVoice) { mutableStateOf(selectedVoice) }
    var expandedVoiceMenu by remember { mutableStateOf(false) }

    val sherpaDownloadProgress by voiceManager.sherpaRecognizer.downloadProgress.collectAsState()
    var isSherpaModelReady by remember { mutableStateOf(voiceManager.sherpaRecognizer.isModelReady()) }
    var isDownloadingModel by remember { mutableStateOf(false) }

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
                        onClick = { tempIp = "100.99.93.43" },
                        label = { Text("Tailscale", fontSize = 11.sp) }
                    )
                    SuggestionChip(
                        onClick = { tempIp = "192.168.68.105" },
                        label = { Text("Wi-Fi LAN", fontSize = 11.sp) }
                    )
                    SuggestionChip(
                        onClick = { tempIp = "10.0.2.2" },
                        label = { Text("Emulator", fontSize = 11.sp) }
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
                    "🎤 Voice Recognition (STT)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Select speech input language & recognition engine:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
                Spacer(modifier = Modifier.height(10.dp))

                // Primary Language Selection
                Text(
                    "Speech Input Language",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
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
                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    "Recognition Engine",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))

                // Option 1: Native Bilingual Auto-Detect
                val isAutoSelected = tempSttEngine == VoiceManager.STT_AUTO
                Surface(
                    color = if (isAutoSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isAutoSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .clickable {
                            tempSttEngine = VoiceManager.STT_AUTO
                            voiceManager.setSttEngine(VoiceManager.STT_AUTO)
                        }
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(
                                    selected = isAutoSelected,
                                    onClick = {
                                        tempSttEngine = VoiceManager.STT_AUTO
                                        voiceManager.setSttEngine(VoiceManager.STT_AUTO)
                                    }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    "✨ Auto Bilingual (Google / Samsung)",
                                    fontWeight = if (isAutoSelected) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 13.5.sp
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    "Recommended",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            "Instant, zero downloads. Simultaneously auto-detects Hebrew and English speech.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.padding(start = 38.dp)
                        )
                    }
                }

                // Option 2: On-Device ivrit.ai via Sherpa-ONNX
                val isSherpaSelected = tempSttEngine == VoiceManager.STT_IVRIT_ONNX
                Surface(
                    color = if (isSherpaSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isSherpaSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .clickable {
                            tempSttEngine = VoiceManager.STT_IVRIT_ONNX
                            voiceManager.setSttEngine(VoiceManager.STT_IVRIT_ONNX)
                        }
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(
                                    selected = isSherpaSelected,
                                    onClick = {
                                        tempSttEngine = VoiceManager.STT_IVRIT_ONNX
                                        voiceManager.setSttEngine(VoiceManager.STT_IVRIT_ONNX)
                                    }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    "🔒 ivrit.ai On-Device (Sherpa-ONNX)",
                                    fontWeight = if (isSherpaSelected) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 13.5.sp
                                )
                            }
                            if (isSherpaModelReady) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = "Ready",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("Ready", fontSize = 10.sp, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                        Text(
                            "100% offline, zero-cloud transcription on phone's CPU (~70MB streaming Zipformer).",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.padding(start = 38.dp)
                        )

                        // If ivrit.ai is chosen and model is not ready, show single-tap download
                        if (!isSherpaModelReady) {
                            Spacer(modifier = Modifier.height(8.dp))
                            if (isDownloadingModel) {
                                val progress = sherpaDownloadProgress ?: 0f
                                Column(modifier = Modifier.padding(start = 38.dp)) {
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        "Downloading ivrit.ai model: ${(progress * 100).toInt()}%",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        isDownloadingModel = true
                                        coroutineScope.launch {
                                            val ok = voiceManager.sherpaRecognizer.downloadModel()
                                            isDownloadingModel = false
                                            isSherpaModelReady = ok
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 38.dp),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Download ivrit.ai Model (70MB)", fontSize = 12.sp)
                                }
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
                    "Hebrew reading uses automatic Niqqud vocalization for natural human cadence:",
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
                    val currentDisplay = activeOption?.displayName ?: "✨ Auto-Detect Language (Bilingual AI)"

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
                                                "Dynamically chooses natural Hebrew or English voice based on response language",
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
                    onSaveIp(tempIp)
                    voiceManager.setSttEngine(tempSttEngine)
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
