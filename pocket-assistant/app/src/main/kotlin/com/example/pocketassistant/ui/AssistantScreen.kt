package com.example.pocketassistant.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.RepeatMode
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pocketassistant.voice.VoiceManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantScreen(
    viewModel: AssistantViewModel,
    voiceManager: VoiceManager
) {
    val messages by viewModel.messages.collectAsState()
    val isProcessing by viewModel.isProcessing.collectAsState()
    val hostIp by viewModel.hostIp.collectAsState()
    val currentMode by viewModel.mode.collectAsState()

    val isListening by voiceManager.isListening.collectAsState()
    val isSpeaking by voiceManager.isSpeaking.collectAsState()
    val spokenText by voiceManager.spokenText.collectAsState()
    val rmsLevel by voiceManager.normalizedRms.collectAsState()

    var textInput by remember { mutableStateOf("") }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var continuousMode by remember { mutableStateOf(voiceManager.isContinuousModeEnabled) }

    DisposableEffect(voiceManager) {
        voiceManager.onSpeechCompletedListener = {
            if (voiceManager.isContinuousModeEnabled && !voiceManager.isListening.value) {
                voiceManager.startListening()
            }
        }
        onDispose {
            voiceManager.onSpeechCompletedListener = null
        }
    }

    LaunchedEffect(isListening, spokenText) {
        if (!isListening && spokenText.isNotBlank()) {
            viewModel.submitPrompt(spokenText, voiceManager)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Pocket AI Assistant", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (isSpeaking) "Speaking... (tap to interrupt)" else if (isListening) "Listening..." else "Ready",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSpeaking) MaterialTheme.colorScheme.primary else if (isListening) Color(0xFFE53935) else MaterialTheme.colorScheme.outline
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {
                        continuousMode = !continuousMode
                        voiceManager.isContinuousModeEnabled = continuousMode
                    }) {
                        Icon(
                            imageVector = Icons.Default.Hearing,
                            contentDescription = "Hands-free Mode",
                            tint = if (continuousMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        )
                    }
                    IconButton(onClick = { showSettingsDialog = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Host Settings")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                FilterChip(
                    selected = currentMode == AssistantMode.OLLAMA_CHAT,
                    onClick = { viewModel.setMode(AssistantMode.OLLAMA_CHAT) },
                    label = { Text("💬 Ollama Chat") },
                    modifier = Modifier.padding(end = 8.dp)
                )
                FilterChip(
                    selected = currentMode == AssistantMode.CLAUDE_CODE,
                    onClick = { viewModel.setMode(AssistantMode.CLAUDE_CODE) },
                    label = { Text("⚡ Claude Code") }
                )
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                reverseLayout = false
            ) {
                items(messages) { msg ->
                    MessageBubble(msg)
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            AnimatedVisibility(visible = isSpeaking) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { voiceManager.stopSpeaking() }
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Default.VolumeUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Assistant speaking • Tap to interrupt (Barge-in)", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            AnimatedVisibility(visible = isListening) {
                RealtimeAudioWaveform(rmsLevel = rmsLevel)
            }

            Surface(
                tonalElevation = 3.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextField(
                        value = textInput,
                        onValueChange = { textInput = it },
                        placeholder = { Text(if (isListening) "Listening to voice..." else "Type or tap mic to speak...") },
                        modifier = Modifier.weight(1f),
                        maxLines = 3,
                        colors = TextFieldDefaults.colors(
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        shape = RoundedCornerShape(24.dp)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    IconButton(
                        onClick = {
                            if (isListening) {
                                voiceManager.stopListening()
                            } else {
                                voiceManager.startListening()
                            }
                        },
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = if (isListening) Color(0xFFE53935) else MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = if (isListening) Color.White else MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = "Voice Input")
                    }

                    IconButton(
                        onClick = {
                            if (textInput.isNotBlank()) {
                                viewModel.submitPrompt(textInput, voiceManager)
                                textInput = ""
                            }
                        },
                        enabled = textInput.isNotBlank() && !isProcessing
                    ) {
                        Icon(Icons.Default.Send, contentDescription = "Send")
                    }
                }
            }
        }
    }

    if (showSettingsDialog) {
        var tempIp by remember { mutableStateOf(hostIp) }
        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            title = { Text("Mac Host Settings (Tailscale)") },
            text = {
                Column {
                    Text(
                        "Configure your Mac's Tailscale IP address (e.g. 100.99.93.43).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = tempIp,
                        onValueChange = { tempIp = it },
                        label = { Text("Tailscale IP") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.setHostIp(tempIp)
                    showSettingsDialog = false
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSettingsDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun RealtimeAudioWaveform(rmsLevel: Float) {
    val barCount = 7
    val baseColor = MaterialTheme.colorScheme.primary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until barCount) {
            val phase = kotlin.math.sin((i / (barCount - 1).toFloat()) * Math.PI).toFloat()
            val animatedHeight = (10.dp + (34.dp * (rmsLevel * phase)))

            Box(
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .width(4.dp)
                    .height(animatedHeight)
                    .clip(RoundedCornerShape(2.dp))
                    .background(baseColor)
            )
        }
    }
}

@Composable
fun MessageBubble(msg: DisplayMessage) {
    val isUser = msg.sender == "You"
    val alignment = if (isUser) Alignment.End else Alignment.Start
    val bgColor = when {
        isUser -> MaterialTheme.colorScheme.primaryContainer
        msg.isTerminal -> Color(0xFF1E1E1E)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val textColor = when {
        msg.isTerminal -> Color(0xFF00FF66)
        else -> MaterialTheme.colorScheme.onSurface
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        Text(
            text = msg.sender,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
        )
        Surface(
            color = bgColor,
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 1.dp
        ) {
            Text(
                text = msg.content,
                color = textColor,
                fontSize = if (msg.isTerminal) 12.sp else 15.sp,
                fontFamily = if (msg.isTerminal) FontFamily.Monospace else FontFamily.Default,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

