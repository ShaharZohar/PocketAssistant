package com.assistant.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.assistant.app.voice.VoiceManager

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
    val spokenText by voiceManager.spokenText.collectAsState()

    var textInput by remember { mutableStateOf("") }
    var showIpDialog by remember { mutableStateOf(false) }

    // When voice finishes speaking, automatically submit prompt
    LaunchedEffect(isListening, spokenText) {
        if (!isListening && spokenText.isNotBlank()) {
            viewModel.submitPrompt(spokenText, voiceManager)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Pocket AI Assistant") },
                actions = {
                    IconButton(onClick = { showIpDialog = true }) {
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
            // Mode Selector Pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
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

            // Chat Feed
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

            // Listening Audio Waveform Indicator
            AnimatedVisibility(visible = isListening) {
                ListeningIndicator()
            }

            // Bottom Input Bar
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
                        placeholder = { Text(if (isListening) "Listening..." else "Ask or speak...") },
                        modifier = Modifier.weight(1f),
                        maxLines = 3,
                        colors = TextFieldDefaults.colors(
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        shape = RoundedCornerShape(24.dp)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    // Mic Button
                    IconButton(
                        onClick = {
                            if (isListening) {
                                voiceManager.stopListening()
                            } else {
                                voiceManager.startListening()
                            }
                        },
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondaryContainer
                        )
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = "Voice Input")
                    }

                    // Send Button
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

    // Host IP Config Dialog
    if (showIpDialog) {
        var tempIp by remember { mutableStateOf(hostIp) }
        AlertDialog(
            onDismissRequest = { showIpDialog = false },
            title = { Text("Configure Mac Host LAN IP") },
            text = {
                OutlinedTextField(
                    value = tempIp,
                    onValueChange = { tempIp = it },
                    label = { Text("Mac IP Address (e.g. 192.168.1.50)") }
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.setHostIp(tempIp)
                    showIpDialog = false
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showIpDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun MessageBubble(msg: DisplayMessage) {
    val isUser = msg.sender == "You"
    val alignment = if (isUser) Alignment.End else Alignment.Start
    val bgColor = when {
        isUser -> MaterialTheme.colorScheme.primaryContainer
        msg.isTerminal -> Color(0xFF1E1E1E) // Dark terminal background
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val textColor = when {
        msg.isTerminal -> Color(0xFF00FF66) // Terminal green text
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

@Composable
fun ListeningIndicator() {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val scale by infiniteTransition.animateFloat(
        initialValue = 0.8f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(600),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .scale(scale)
                .background(Color.Red, shape = CircleShape)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("Listening to your voice...", style = MaterialTheme.typography.bodyMedium, color = Color.Red)
    }
}
