package com.example.pocketassistant.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pocketassistant.voice.VoiceManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSettingsDialog(
    currentIp: String,
    voiceManager: VoiceManager,
    onDismiss: () -> Unit,
    onSaveIp: (String) -> Unit
) {
    var tempIp by remember { mutableStateOf(currentIp) }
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
                // Section 1: Mac Host Connection
                Text(
                    "🌐 Host Connection",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Tailscale IP: 100.99.93.43\nLAN Wi-Fi IP: 10.218.75.9\nEmulator Host: 10.0.2.2",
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
                        onClick = { tempIp = "10.218.75.9" },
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

                Spacer(modifier = Modifier.height(18.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(14.dp))

                // Section 2: Real & Natural Reading Voice
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "🎙️ Natural AI Voice",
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
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Select a natural human reading persona:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
                Spacer(modifier = Modifier.height(8.dp))

                // Voice Selector Dropdown
                ExposedDropdownMenuBox(
                    expanded = expandedVoiceMenu,
                    onExpandedChange = { expandedVoiceMenu = !expandedVoiceMenu }
                ) {
                    val activeOption = availableVoices.find { it.name == tempVoice }
                    val currentDisplay = activeOption?.displayName ?: "Natural Neural Voice (Auto)"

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
                                            fontWeight = if (option.isNeural) FontWeight.Bold else FontWeight.Normal
                                        )
                                        if (option.isNeural) {
                                            Text(
                                                "✨ High-fidelity natural voice",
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
                        voiceManager.previewVoice("Hello! I am your AI assistant. This is my new natural voice. How does it sound?")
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

