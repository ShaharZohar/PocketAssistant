package com.example.pocketassistant.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.RepeatMode
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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
    val thinkingStatus by viewModel.thinkingStatus.collectAsState()
    val hostIp by viewModel.hostIp.collectAsState()
    val currentMode by viewModel.mode.collectAsState()
    val selectedOllamaModel by viewModel.selectedOllamaModel.collectAsState()
    val availableOllamaModels by viewModel.availableOllamaModels.collectAsState()
    val isSyncingModels by viewModel.isSyncingModels.collectAsState()
    val serviceHealth by viewModel.serviceHealth.collectAsState()

    val isListening by voiceManager.isListening.collectAsState()
    val isSpeaking by voiceManager.isSpeaking.collectAsState()
    val spokenText by voiceManager.spokenText.collectAsState()
    val rmsLevel by voiceManager.normalizedRms.collectAsState()

    var textInput by remember { mutableStateOf("") }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showHealthDialog by remember { mutableStateOf(false) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }
    var continuousMode by remember { mutableStateOf(voiceManager.isContinuousModeEnabled) }

    val listState = rememberLazyListState()

    // Auto-scroll to bottom as new tokens arrive
    LaunchedEffect(messages.size, isProcessing) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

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

    DisposableEffect(voiceManager) {
        voiceManager.onSpeechFinishedListener = { text ->
            if (text.isNotBlank()) {
                viewModel.submitPrompt(text, voiceManager)
            }
        }
        onDispose {
            voiceManager.onSpeechFinishedListener = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0F0C20),
                        Color(0xFF1B1438),
                        Color(0xFF080612)
                    )
                )
            )
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // TOP BAR: Title & Actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Pocket AI Assistant",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = if (isSpeaking) "Speaking... (tap to interrupt)" else if (isProcessing) thinkingStatus.ifBlank { "Processing..." } else if (isListening) "Listening..." else "Ready",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSpeaking) MaterialTheme.colorScheme.primary else if (isProcessing) Color(0xFF00B0FF) else if (isListening) Color(0xFFE53935) else Color(0xAAFFFFFF)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // One-Click Status Button
                    IconButton(onClick = {
                        viewModel.checkServicesStatus()
                        showHealthDialog = true
                    }) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Services Status",
                            tint = if (serviceHealth.ollamaOnline && serviceHealth.claudeOnline) Color(0xFF00FF7F) else Color(0xFFFFD54F)
                        )
                    }

                    // Clear Chat Button
                    IconButton(onClick = { showClearConfirmDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Clear Chat",
                            tint = Color(0xCCFFFFFF)
                        )
                    }

                    // Hands-free Mode
                    IconButton(onClick = {
                        continuousMode = !continuousMode
                        voiceManager.isContinuousModeEnabled = continuousMode
                    }) {
                        Icon(
                            imageVector = Icons.Default.Hearing,
                            contentDescription = "Hands-free Mode",
                            tint = if (continuousMode) Color(0xFF00E5FF) else Color(0x88FFFFFF)
                        )
                    }

                    // Host Settings
                    IconButton(onClick = { showSettingsDialog = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Host Settings", tint = Color.White)
                    }
                }
            }
                // Mode Selector Pill (Ollama Chat vs Claude Code)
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
                        modifier = Modifier.padding(end = 8.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0x337C4DFF),
                            selectedLabelColor = Color(0xFF00E5FF)
                        )
                    )
                    FilterChip(
                        selected = currentMode == AssistantMode.CLAUDE_CODE,
                        onClick = { viewModel.setMode(AssistantMode.CLAUDE_CODE) },
                        label = { Text("⚡ Claude Code") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0x3300E5FF),
                            selectedLabelColor = Color(0xFF00E5FF)
                        )
                    )
                }

                // Ollama Model Sync & Selection (when in Ollama Chat mode)
                if (currentMode == AssistantMode.OLLAMA_CHAT) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        var expandedModelMenu by remember { mutableStateOf(false) }

                        Box {
                            Surface(
                                color = Color(0x22FFFFFF),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, Color(0x337C4DFF)),
                                modifier = Modifier.clickable { expandedModelMenu = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("🧠 Model: ", fontSize = 12.sp, color = Color(0xAAFFFFFF))
                                    Text(
                                        selectedOllamaModel,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF00E5FF)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("▼", fontSize = 10.sp, color = Color(0xAAFFFFFF))
                                }
                            }

                            DropdownMenu(
                                expanded = expandedModelMenu,
                                onDismissRequest = { expandedModelMenu = false }
                            ) {
                                availableOllamaModels.forEach { modelName ->
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    modelName,
                                                    fontWeight = if (modelName == selectedOllamaModel) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (modelName == selectedOllamaModel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                                )
                                                if (modelName == selectedOllamaModel) {
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Icon(
                                                        Icons.Default.Check,
                                                        contentDescription = "Selected",
                                                        modifier = Modifier.size(16.dp),
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                        },
                                        onClick = {
                                            viewModel.setOllamaModel(modelName)
                                            expandedModelMenu = false
                                        }
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        // Sync Models Button
                        IconButton(
                            onClick = { viewModel.syncOllamaModels() },
                            modifier = Modifier.size(32.dp)
                        ) {
                            if (isSyncingModels) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = Color(0xFF00E5FF)
                                )
                            } else {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = "Sync Models from Ollama",
                                    tint = Color(0xFF00E5FF),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // Chat Feed with distinct styling
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    reverseLayout = false
                ) {
                    items(messages) { msg ->
                        MessageBubble(msg, selectedOllamaModel)
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    // Animated Loader / Thinking Indicator inside chat feed
                    if (isProcessing) {
                        item {
                            ThinkingLoaderCard(
                                isTerminal = currentMode == AssistantMode.CLAUDE_CODE,
                                statusText = thinkingStatus.ifBlank { "Generating response..." },
                                onCancel = { viewModel.cancelCurrentTask(voiceManager) }
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                    }
                }

                // Speaking Banner (Barge-in: tap to interrupt)
                AnimatedVisibility(visible = isSpeaking) {
                    Surface(
                        color = Color(0x337C4DFF),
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
                            Icon(Icons.Default.VolumeUp, contentDescription = null, tint = Color(0xFF00E5FF))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Assistant speaking • Tap to interrupt (Barge-in)", color = Color.White, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                // Live Audio Waveform (responds to live voice volume)
                AnimatedVisibility(visible = isListening) {
                    RealtimeAudioWaveform(rmsLevel = rmsLevel)
                }

                // Bottom Input Bar with Stop & Send
                Surface(
                    color = Color(0xD90D0A1C),
                    tonalElevation = 2.dp,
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
                            placeholder = { Text(if (isListening) "Listening..." else if (isProcessing) "Task running... (type new or stop)" else "Type message...") },
                            modifier = Modifier.weight(1f),
                            maxLines = 3,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color(0x22FFFFFF),
                                unfocusedContainerColor = Color(0x1AFFFFFF),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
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
                                    voiceManager.finishListeningSession()
                                } else {
                                    voiceManager.startListening()
                                }
                            },
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = if (isListening) Color(0xFFE53935) else Color(0x33FFFFFF),
                                contentColor = Color.White
                            )
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = "Voice Input")
                        }

                        // Action Button: Stop/Pause if processing, Send if ready
                        if (isProcessing) {
                            IconButton(
                                onClick = { viewModel.cancelCurrentTask(voiceManager) },
                                colors = IconButtonDefaults.iconButtonColors(
                                    containerColor = Color(0xFFD32F2F),
                                    contentColor = Color.White
                                )
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = "Stop Task")
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    if (textInput.isNotBlank()) {
                                        viewModel.submitPrompt(textInput, voiceManager)
                                        textInput = ""
                                    }
                                },
                                enabled = textInput.isNotBlank(),
                                colors = IconButtonDefaults.iconButtonColors(
                                    containerColor = Color(0xFF7C4DFF),
                                    contentColor = Color.White,
                                    disabledContainerColor = Color(0x22FFFFFF),
                                    disabledContentColor = Color(0x44FFFFFF)
                                )
                            ) {
                                Icon(Icons.Default.Send, contentDescription = "Send")
                            }
                        }
                    }
                }
            }
        }

    if (showSettingsDialog) {
        AppSettingsDialog(
            currentIp = hostIp,
            voiceManager = voiceManager,
            onDismiss = { showSettingsDialog = false },
            onSaveIp = { viewModel.setHostIp(it) }
        )
    }

    if (showHealthDialog) {
        ServiceHealthDialog(
            health = serviceHealth,
            hostIp = hostIp,
            onDismiss = { showHealthDialog = false },
            onRefresh = { viewModel.checkServicesStatus() }
        )
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = { Text("Clear Chat Conversation?", fontWeight = FontWeight.Bold) },
            text = { Text("This will erase all chat messages and reset the context session for a fresh start.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearChat(voiceManager)
                        showClearConfirmDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F))
                ) {
                    Text("Clear Chat")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

/**
 * Visual differentiation between Ollama, Claude, and User.
 */
@Composable
fun MessageBubble(msg: DisplayMessage, selectedModel: String = "qwen2.5:7b") {
    val isUser = msg.sender == "You"
    val isClaude = msg.sender == "Claude" || msg.isTerminal

    val alignment = if (isUser) Alignment.End else Alignment.Start

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        if (isUser) {
            // User Message Bubble
            Text(
                text = "You",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xAAFFFFFF),
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
            Surface(
                color = Color(0xFF6200EE),
                shape = RoundedCornerShape(18.dp),
                tonalElevation = 2.dp,
                modifier = Modifier.widthIn(max = 300.dp)
            ) {
                Text(
                    text = msg.content,
                    color = Color.White,
                    fontSize = 15.sp,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else if (isClaude) {
            // Claude Terminal Hacker Card
            Surface(
                color = Color(0xFF111215),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0xFF282A36)),
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    // Terminal Top Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF1B1D24))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Traffic light window controls
                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(Color(0xFFFF5F56)))
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(Color(0xFFFFBD2E)))
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(Color(0xFF27C93F)))
                        Spacer(modifier = Modifier.width(10.dp))
                        Icon(Icons.Default.Terminal, contentDescription = null, tint = Color(0xFF00FF7F), modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "claude-code (local)",
                            color = Color(0xFFAAAAAA),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Terminal Code Output
                    Text(
                        text = msg.content,
                        color = Color(0xFF00FF7F),
                        fontSize = 12.5.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        } else {
            // Ollama Local Card
            Surface(
                color = Color(0x331C1445),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.2.dp, Color(0x557C4DFF)),
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 6.dp)
                    ) {
                        Text(
                            text = "🦙 Ollama Local",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF00E5FF)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            color = Color(0x3300E5FF),
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = selectedModel,
                                fontSize = 10.sp,
                                color = Color(0xFF00E5FF),
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Text(
                        text = msg.content,
                        color = Color(0xFFE8EAF6),
                        fontSize = 15.sp,
                        lineHeight = 22.sp
                    )
                }
            }
        }
    }
}

/**
 * Animated thinking & waiting card with cancel button.
 */
@Composable
fun ThinkingLoaderCard(
    isTerminal: Boolean,
    statusText: String,
    onCancel: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alpha"
    )

    Surface(
        color = if (isTerminal) Color(0xFF1A1C23) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (isTerminal) Color(0xFF00FF7F).copy(alpha = alpha) else MaterialTheme.colorScheme.primary.copy(alpha = alpha)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = if (isTerminal) Color(0xFF00FF7F) else MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = statusText,
                    fontSize = 13.sp,
                    color = if (isTerminal) Color(0xFF00FF7F) else MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }

            OutlinedButton(
                onClick = onCancel,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFD32F2F)),
                border = BorderStroke(1.dp, Color(0xFFD32F2F)),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.height(32.dp)
            ) {
                Icon(Icons.Default.Stop, contentDescription = "Cancel", modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Stop", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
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
