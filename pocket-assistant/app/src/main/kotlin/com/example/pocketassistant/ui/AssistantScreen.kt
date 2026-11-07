package com.example.pocketassistant.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pocketassistant.voice.VoiceManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantScreen(
    viewModel: AssistantViewModel,
    voiceManager: VoiceManager,
    isLandscape: Boolean = false
) {
    val messages by viewModel.messages.collectAsState()
    val isProcessing by viewModel.isProcessing.collectAsState()
    val thinkingStatus by viewModel.thinkingStatus.collectAsState()
    val hostIp by viewModel.hostIp.collectAsState()
    val currentMode by viewModel.mode.collectAsState()
    val claudeConfig by viewModel.claudeConfig.collectAsState()
    val selectedOllamaModel by viewModel.selectedOllamaModel.collectAsState()
    val availableOllamaModels by viewModel.availableOllamaModels.collectAsState()
    val isSyncingModels by viewModel.isSyncingModels.collectAsState()
    val serviceHealth by viewModel.serviceHealth.collectAsState()
    val systemProcesses by viewModel.systemProcesses.collectAsState()

    val isListening by voiceManager.isListening.collectAsState()
    val isSpeaking by voiceManager.isSpeaking.collectAsState()
    val spokenText by voiceManager.spokenText.collectAsState()
    val rmsLevel by voiceManager.normalizedRms.collectAsState()
    val continuousMode by voiceManager.isContinuousMode.collectAsState()
    val sttLanguage by voiceManager.sttLanguage.collectAsState()
    val sttEngine by voiceManager.sttEngine.collectAsState()

    var textInput by remember { mutableStateOf("") }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showHealthDialog by remember { mutableStateOf(false) }
    var showProcessGraphDialog by remember { mutableStateOf(false) }
    var showClaudeControllerDialog by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()

    val lastMsgLength = messages.lastOrNull()?.content?.length ?: 0

    // Auto-scroll to bottom as new tokens arrive, or when thinkingStatus changes
    LaunchedEffect(messages.size, isProcessing, lastMsgLength, thinkingStatus) {
        if (messages.isNotEmpty()) {
            val targetIndex = if (isProcessing) messages.size else messages.size - 1
            listState.animateScrollToItem(targetIndex.coerceAtLeast(0))
        }
    }

    // In Chat: after voice recognition ended, put text into the message field and wait for user to send.
    // Do NOT auto-submit.
    DisposableEffect(voiceManager) {
        voiceManager.onSpeechFinishedListener = { prompt ->
            if (prompt.isNotBlank()) {
                val cleaned = prompt.trim()
                textInput = if (textInput.isBlank()) cleaned else "${textInput.trim()} $cleaned"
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
            .padding(
                horizontal = if (isLandscape) 8.dp else 12.dp,
                vertical = if (isLandscape) 2.dp else 6.dp
            )
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // App Title above buttons
            Text(
                "Zull Assistant",
                fontSize = if (isLandscape) 15.sp else 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = if (isLandscape) 1.dp else 2.dp)
            )

            // TOP BAR: State on left & Action buttons on right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = if (isLandscape) 1.dp else 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isSpeaking) "Speaking... (tap to interrupt)" else if (isProcessing) thinkingStatus.ifBlank { "Processing..." } else if (isListening) "Listening..." else "Ready",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSpeaking) MaterialTheme.colorScheme.primary else if (isProcessing) Color(0xFF00B0FF) else if (isListening) Color(0xFFE53935) else Color(0xAAFFFFFF),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Live Agent Process Map Button
                    IconButton(onClick = {
                        viewModel.fetchSystemProcesses()
                        showProcessGraphDialog = true
                    }) {
                        Icon(
                            imageVector = Icons.Default.Terminal,
                            contentDescription = "Live Process Map",
                            tint = if (isProcessing) Color(0xFF00E5FF) else Color(0xCCFFFFFF)
                        )
                    }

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

                    // Hands-free Mode
                    IconButton(onClick = {
                        voiceManager.isContinuousModeEnabled = !continuousMode
                    }) {
                        Icon(
                            imageVector = Icons.Default.Hearing,
                            contentDescription = "Hands-free Mode",
                            tint = if (continuousMode) Color(0xFF00E5FF) else Color(0x88FFFFFF)
                        )
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    // Host Settings
                    Surface(
                        color = Color(0x33FFFFFF),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, Color(0x44FFFFFF)),
                        modifier = Modifier
                            .size(36.dp)
                            .clickable { showSettingsDialog = true }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Settings,
                                contentDescription = "Host Settings",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
            // Mode Selector Capsule Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                EngineSelectorTabs(
                    currentMode = currentMode,
                    onSelectMode = { viewModel.setMode(it) }
                )
            }

            // Claude Code CLI Remote Controller Deck (when in Claude Code mode)
            if (currentMode == AssistantMode.CLAUDE_CODE) {
                ClaudeControllerBar(
                    config = claudeConfig,
                    onOpenController = { showClaudeControllerDialog = true },
                    onExecuteQuickAction = { prompt ->
                        viewModel.executeClaudeQuickAction(prompt, voiceManager)
                    }
                )
            }

                // Chat Feed with distinct styling
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = if (isLandscape) 4.dp else 12.dp),
                    reverseLayout = false
                ) {
                    items(messages) { msg ->
                        MessageBubble(
                            msg = msg,
                            onCancel = if (msg.isExecuting) { { viewModel.cancelCurrentTask(voiceManager) } } else null,
                            onShowGraph = {
                                viewModel.fetchSystemProcesses()
                                showProcessGraphDialog = true
                            }
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    // Only show separate ThinkingLoaderCard for Chat mode (Ollama), NEVER for Claude requests
                    val isClaudeActive = currentMode == AssistantMode.CLAUDE_CODE || messages.lastOrNull()?.sender == "Claude"
                    if (isProcessing && !isClaudeActive) {
                        item {
                            ThinkingLoaderCard(
                                isTerminal = false,
                                statusText = thinkingStatus.ifBlank { "🧠 Chat is thinking..." },
                                onCancel = { viewModel.cancelCurrentTask(voiceManager) },
                                onShowGraph = {
                                    viewModel.fetchSystemProcesses()
                                    showProcessGraphDialog = true
                                }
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

                // Bottom Input Bar: Control buttons (Language, Mic, Send/Stop) above, compact text field below
                Surface(
                    color = Color(0xD90D0A1C),
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        // Actions Row ABOVE the text input
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Left: STT Language quick toggle pill
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = when {
                                    sttEngine == VoiceManager.STT_IVRIT_ONNX -> Color(0xFF2E7D32)
                                    sttLanguage == VoiceManager.STT_LANG_HEBREW -> Color(0xFF1976D2)
                                    sttLanguage == VoiceManager.STT_LANG_ENGLISH -> Color(0xFF455A64)
                                    else -> Color(0xFF6A1B9A)
                                },
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        val nextLang = when (sttLanguage) {
                                            VoiceManager.STT_LANG_HEBREW -> VoiceManager.STT_LANG_ENGLISH
                                            VoiceManager.STT_LANG_ENGLISH -> VoiceManager.STT_LANG_AUTO
                                            else -> VoiceManager.STT_LANG_HEBREW
                                        }
                                        voiceManager.setSttLanguage(nextLang)
                                    }
                            ) {
                                Text(
                                    text = when {
                                        sttEngine == VoiceManager.STT_IVRIT_ONNX -> "🇮🇱 ivrit"
                                        sttLanguage == VoiceManager.STT_LANG_HEBREW -> "🇮🇱 עב"
                                        sttLanguage == VoiceManager.STT_LANG_ENGLISH -> "🇺🇸 EN"
                                        else -> "🌐 Auto"
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }

                            // Right: Mic and Stop/Send action buttons
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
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
                                    ),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Mic,
                                        contentDescription = "Voice Input",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                // Action Button: Stop/Pause if processing, Send if ready
                                if (isProcessing) {
                                    IconButton(
                                        onClick = { viewModel.cancelCurrentTask(voiceManager) },
                                        colors = IconButtonDefaults.iconButtonColors(
                                            containerColor = Color(0xFFD32F2F),
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Stop,
                                            contentDescription = "Stop Task",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else {
                                    IconButton(
                                        onClick = {
                                            if (textInput.isNotBlank()) {
                                                viewModel.submitPrompt(textInput, voiceManager, isAvatarMode = false, isVoiceInput = false)
                                                textInput = ""
                                            }
                                        },
                                        enabled = textInput.isNotBlank(),
                                        colors = IconButtonDefaults.iconButtonColors(
                                            containerColor = Color(0xFF7C4DFF),
                                            contentColor = Color.White,
                                            disabledContainerColor = Color(0x22FFFFFF),
                                            disabledContentColor = Color(0x44FFFFFF)
                                        ),
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Send,
                                            contentDescription = "Send",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Compact Type Message Field (full width, less padding, max 3 lines, internal scroll)
                        BasicTextField(
                            value = textInput,
                            onValueChange = { textInput = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    color = Color(0x22FFFFFF),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .border(
                                    width = 1.dp,
                                    color = Color(0x33FFFFFF),
                                    shape = RoundedCornerShape(12.dp)
                                ),
                            maxLines = 3,
                            textStyle = TextStyle(
                                color = Color.White,
                                fontSize = 14.sp,
                                lineHeight = 19.sp
                            ),
                            cursorBrush = SolidColor(Color(0xFF00E5FF)),
                            decorationBox = { innerTextField ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (textInput.isEmpty()) {
                                        Text(
                                            text = if (isListening) {
                                                if (spokenText.isNotBlank()) "Listening: \"$spokenText\"..." else "Listening... (speak to type)"
                                            } else if (isProcessing) {
                                                "Task running... (type new or stop)"
                                            } else {
                                                "Type message..."
                                            },
                                            color = Color(0x66FFFFFF),
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    innerTextField()
                                }
                            }
                        )
                    }
                }
            }
        }

    if (showSettingsDialog) {
        AppSettingsDialog(
            currentIp = hostIp,
            voiceManager = voiceManager,
            selectedModel = selectedOllamaModel,
            availableModels = availableOllamaModels,
            isSyncingModels = isSyncingModels,
            onSelectModel = { viewModel.setOllamaModel(it) },
            onSyncModels = { viewModel.syncOllamaModels() },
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

    if (showProcessGraphDialog) {
        AgentProcessDiagramDialog(
            systemProcesses = systemProcesses,
            isExecuting = isProcessing,
            onRefresh = { viewModel.fetchSystemProcesses() },
            onDismiss = { showProcessGraphDialog = false }
        )
    }

    if (showClaudeControllerDialog) {
        ClaudeControllerDialog(
            config = claudeConfig,
            onUpdateConfig = { viewModel.updateClaudeConfig(it) },
            onExecuteQuickAction = { prompt ->
                viewModel.executeClaudeQuickAction(prompt, voiceManager)
            },
            onDismiss = { showClaudeControllerDialog = false }
        )
    }
}

/**
 * Compact Claude Code CLI Remote Controller Toolbar for out-of-office mobile execution.
 */
@Composable
fun ClaudeControllerBar(
    config: com.example.pocketassistant.data.ClaudeControllerConfig,
    onOpenController: () -> Unit,
    onExecuteQuickAction: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Main controller trigger capsule
        Surface(
            color = Color(0xFF142B24),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color(0xFF00FF7F).copy(alpha = 0.5f)),
            modifier = Modifier.clickable { onOpenController() }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Terminal,
                    contentDescription = "Claude CLI Controller",
                    tint = Color(0xFF00FF7F),
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "CLI: ",
                    fontSize = 11.sp,
                    color = Color(0xAAFFFFFF)
                )
                Text(
                    text = config.modelShortName,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF00FF7F)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Surface(
                    color = Color(0x3300FF7F),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = config.displayPermissionMode,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00FF7F),
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Surface(
                    color = Color(0x22FFFFFF),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "Think: ${config.displayThinking}",
                        fontSize = 9.5.sp,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text("⚙️", fontSize = 10.sp)
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Horizontal Quick Action Chips Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            QuickActionPill("🧪 Tests") {
                onExecuteQuickAction("cd pocket-assistant && ./gradlew testDebugUnitTest --no-daemon")
            }
            QuickActionPill("🔨 Build APK") {
                onExecuteQuickAction("cd pocket-assistant && ./gradlew assembleDebug --no-daemon")
            }
            QuickActionPill("🔍 Git Diff") {
                onExecuteQuickAction("git status -s && git diff --stat")
            }
            QuickActionPill("📋 Env Check") {
                onExecuteQuickAction("bash scripts/check-environment.sh")
            }
            QuickActionPill("🔄 Continue") {
                onExecuteQuickAction("Continue the previous task.")
            }
        }
    }
}

@Composable
private fun QuickActionPill(
    label: String,
    onClick: () -> Unit
) {
    Surface(
        color = Color(0x1A00FF7F),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(0.8.dp, Color(0x4400FF7F)),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = Color(0xFF00FF7F),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

/**
 * Visual differentiation between Ollama, Claude, and User.
 */
@Composable
fun MessageBubble(
    msg: DisplayMessage,
    onCancel: (() -> Unit)? = null,
    onShowGraph: (() -> Unit)? = null
) {
    val isUser = msg.sender == "You"
    val isClaude = msg.sender == "Claude"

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
            // Unified Claude Code Message Card (Emerald Green UI)
            val isExecuting = msg.isExecuting
            val isError = msg.content.contains("✗ Error") || msg.content.contains("❌") || msg.content.contains("Error:")
            val isStopped = msg.content.contains("🛑") || msg.content.contains("Stopped") || msg.content.contains("Interrupted")
            val isSuccess = !isError && !isStopped

            val infiniteTransition = rememberInfiniteTransition(label = "claudePulse")
            val pulseAlpha by infiniteTransition.animateFloat(
                initialValue = 0.35f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(650, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "pulseAlpha"
            )

            Surface(
                color = Color(0xFF0E1A18),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(
                    width = if (isExecuting) 1.5.dp else 1.2.dp,
                    color = if (isExecuting) Color(0xFF00FF7F).copy(alpha = pulseAlpha) else Color(0xFF00FF7F).copy(alpha = 0.5f)
                ),
                tonalElevation = 3.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Header Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "🤖 Claude Code",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF00FF7F)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            color = Color(0x3300FF7F),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.wrapContentSize(Alignment.Center)
                        ) {
                            Text(
                                text = "Agent",
                                fontSize = 10.sp,
                                color = Color(0xFF00FF7F),
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 10.sp,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        // Status Badge Capsule (Clean, un-stretched pill)
                        if (isExecuting) {
                            Surface(
                                color = Color(0x3300FF7F),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Color(0xFF00FF7F).copy(alpha = pulseAlpha)),
                                modifier = Modifier.wrapContentSize(Alignment.Center)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF00FF7F).copy(alpha = pulseAlpha))
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "RUNNING",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF00FF7F),
                                        fontFamily = FontFamily.Monospace,
                                        lineHeight = 10.sp
                                    )
                                }
                            }
                        } else {
                            val badgeBg = when {
                                isError -> Color(0x28FF5252)
                                isStopped -> Color(0x28FFB300)
                                else -> Color(0x2200FF7F)
                            }
                            val badgeBorder = when {
                                isError -> Color(0xFFFF5252).copy(alpha = 0.6f)
                                isStopped -> Color(0xFFFFB300).copy(alpha = 0.6f)
                                else -> Color(0xFF00FF7F).copy(alpha = 0.5f)
                            }
                            val badgeColor = when {
                                isError -> Color(0xFFFF5252)
                                isStopped -> Color(0xFFFFB300)
                                else -> Color(0xFF00FF7F)
                            }
                            val badgeText = when {
                                isError -> "✗ Error"
                                isStopped -> "⚠️ Stopped"
                                else -> "✓ Completed"
                            }

                            Surface(
                                color = badgeBg,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, badgeBorder),
                                modifier = Modifier.wrapContentSize(Alignment.Center)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = badgeText,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = badgeColor,
                                        lineHeight = 11.sp
                                    )
                                }
                            }
                        }
                    }

                    // Progress Indicator when actively executing
                    if (isExecuting) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp),
                            color = Color(0xFF00FF7F),
                            trackColor = Color(0x2200FF7F)
                        )
                    }

                    // Structured Collapsible Thinking Block (ordered, bounded, collapsible)
                    if (!msg.thinkingText.isNullOrBlank()) {
                        ClaudeThinkingSection(
                            thinkingText = msg.thinkingText,
                            isExecuting = isExecuting
                        )
                    }

                    // Structured Collapsible Subagents & Skills Section (span/collapse, ordered, bounded)
                    val (effectiveSteps, bottomLineContent) = remember(msg.content, msg.subagentSteps) {
                        AssistantViewModel.parseStepsAndCleanContent(msg.content, msg.subagentSteps)
                    }

                    if (effectiveSteps.isNotEmpty()) {
                        ClaudeSubagentsSkillsSection(
                            steps = effectiveSteps,
                            isExecuting = isExecuting
                        )
                    }

                    // Main Content (Pure Bottom Line!)
                    if (bottomLineContent.isNotBlank()) {
                        Text(
                            text = bottomLineContent,
                            color = Color(0xFFE8F5E9),
                            fontSize = 14.5.sp,
                            lineHeight = 21.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    } else if (isExecuting && msg.thinkingText.isNullOrBlank() && effectiveSteps.isEmpty()) {
                        Text(
                            text = "⚡ Initializing and executing command...",
                            color = Color(0x9900FF7F),
                            fontSize = 13.sp,
                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }

                    // Bottom unified action & status bar for Claude request (Flow and Stop buttons right here!)
                    if (isExecuting) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF0A1412))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Left: spinner + active step text
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                                    .then(if (onShowGraph != null) Modifier.clickable { onShowGraph() } else Modifier)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(13.dp),
                                    strokeWidth = 2.dp,
                                    color = Color(0xFF00FF7F)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = msg.activeStep?.ifBlank { "⚡ Claude is executing..." } ?: "⚡ Claude is executing...",
                                    color = Color(0xFF00FF7F),
                                    fontSize = 11.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // Right: Flow and Stop action buttons
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (onShowGraph != null) {
                                    Surface(
                                        color = Color(0x3300E5FF),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.7f)),
                                        modifier = Modifier.clickable { onShowGraph() }
                                    ) {
                                        Text(
                                            "⚡ Flow",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF00E5FF),
                                            lineHeight = 11.sp,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                if (onCancel != null) {
                                    Surface(
                                        color = Color(0x28D32F2F),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, Color(0xFFD32F2F).copy(alpha = 0.7f)),
                                        modifier = Modifier.clickable { onCancel() }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Stop,
                                                contentDescription = "Stop",
                                                tint = Color(0xFFFF5252),
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                "Stop",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFFF5252),
                                                lineHeight = 11.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else if (onShowGraph != null) {
                        // After execution completes: a discreet Flow inspect pill
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF0A1412))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.End
                        ) {
                            Surface(
                                color = Color(0x2200E5FF),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(0.8.dp, Color(0x6600E5FF)),
                                modifier = Modifier.clickable { onShowGraph() }
                            ) {
                                Text(
                                    "⚡ View Flow",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xFF00E5FF),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Chat Message Card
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
                            text = "💬 Chat",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF00E5FF)
                        )
                        if (!msg.modelName.isNullOrBlank()) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                color = Color(0x3300E5FF),
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = msg.modelName,
                                    fontSize = 10.sp,
                                    color = Color(0xFF00E5FF),
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        val isWebGrounded = msg.content.contains("Searching Google") ||
                            msg.content.contains("Searching Web") ||
                            msg.content.contains("http://") ||
                            msg.content.contains("https://")

                        if (isWebGrounded) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                color = Color(0x3300FF7F),
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = "🌐 Web Grounded",
                                    fontSize = 10.sp,
                                    color = Color(0xFF00FF7F),
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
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
 * Collapsible & bounded thinking block for Claude Code reasoning output.
 * Prioritizes the bottom-line response by keeping thinking collapsed by default.
 */
@Composable
fun ClaudeThinkingSection(
    thinkingText: String,
    isExecuting: Boolean,
    modifier: Modifier = Modifier
) {
    var isExpanded by remember { mutableStateOf(false) }
    val wordCount = remember(thinkingText) {
        thinkingText.split(Regex("\\s+")).count { it.isNotBlank() }
    }

    Surface(
        color = Color(0xFF10221E),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, Color(0xFF1E3D35)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 5.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { isExpanded = !isExpanded }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .animateContentSize()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = if (isExecuting) "💭 Thinking in progress..." else "💭 Thought Process",
                        color = Color(0xFF80CBC4),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        color = Color(0x3300FF7F),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "$wordCount words",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF00FF7F),
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }

                Surface(
                    color = Color(0x1A00FF7F),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(0.6.dp, Color(0x4400FF7F))
                ) {
                    Text(
                        text = if (isExpanded) "Hide ▲" else "Show Details ▼",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00FF7F),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            if (!isExpanded) {
                val previewLine = thinkingText.lines().firstOrNull { it.isNotBlank() }?.trim() ?: ""
                if (previewLine.isNotBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = previewLine.take(90) + if (previewLine.length > 90) "..." else "",
                        color = Color(0x88C0E0D8),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isExpanded) {
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = Color(0x2200FF7F))
                Spacer(modifier = Modifier.height(6.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = thinkingText.trim(),
                        color = Color(0xFFC0E0D8),
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 17.sp
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = "Collapse ▲",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xAA80CBC4),
                        modifier = Modifier
                            .clickable { isExpanded = false }
                            .padding(4.dp)
                    )
                }
            }
        }
    }
}

/**
 * Collapsible & bounded section for Subagents, Skills, and Tools execution details.
 * Collapsed by default so the user immediately sees the bottom line response.
 */
@Composable
fun ClaudeSubagentsSkillsSection(
    steps: List<SubagentStep>,
    isExecuting: Boolean,
    modifier: Modifier = Modifier
) {
    if (steps.isEmpty()) return

    var isExpanded by remember { mutableStateOf(false) }

    val subagentCount = remember(steps) { steps.count { it.type == "subagent" } }
    val skillCount = remember(steps) { steps.count { it.type == "skill" } }
    val toolCount = remember(steps) { steps.count { it.type == "tool" } }

    val summaryText = remember(subagentCount, skillCount, toolCount) {
        val parts = mutableListOf<String>()
        if (subagentCount > 0) parts.add("$subagentCount subagent${if (subagentCount > 1) "s" else ""}")
        if (skillCount > 0) parts.add("$skillCount skill${if (skillCount > 1) "s" else ""}")
        if (toolCount > 0 && subagentCount == 0 && skillCount == 0) parts.add("$toolCount tool${if (toolCount > 1) "s" else ""}")
        if (parts.isEmpty()) "${steps.size} steps" else parts.joinToString(", ")
    }

    Surface(
        color = Color(0xFF10221E),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, Color(0xFF1E3D35)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { isExpanded = !isExpanded }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .animateContentSize()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = if (isExecuting) "🤖 Subagents & Skills running..." else "🤖 Subagents & Skills",
                        color = Color(0xFF80CBC4),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        color = Color(0x3300E5FF),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = summaryText,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF00E5FF),
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }

                Surface(
                    color = Color(0x1A00E5FF),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(0.6.dp, Color(0x4400E5FF))
                ) {
                    Text(
                        text = if (isExpanded) "Hide ▲" else "Show Details ▼",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00E5FF),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            if (!isExpanded) {
                val lastStep = steps.lastOrNull()
                if (lastStep != null) {
                    Spacer(modifier = Modifier.height(3.dp))
                    val preview = "${lastStep.name}: ${lastStep.description.ifBlank { "Task in progress" }}"
                    Text(
                        text = preview.take(90) + if (preview.length > 90) "..." else "",
                        color = Color(0x88C0E0D8),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isExpanded) {
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = Color(0x2200E5FF))
                Spacer(modifier = Modifier.height(6.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    steps.forEach { step ->
                        Surface(
                            color = Color(0xFF0A1815),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(0.6.dp, Color(0xFF1E3D35)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    val (badgeBg, badgeColor, badgeLabel) = when (step.type) {
                                        "skill" -> Triple(Color(0x33FFD54F), Color(0xFFFFD54F), "🧩 SKILL")
                                        "subagent" -> Triple(Color(0x33B388FF), Color(0xFFB388FF), "🤖 AGENT")
                                        else -> Triple(Color(0x3300FF7F), Color(0xFF00FF7F), "🛠️ TOOL")
                                    }
                                    Surface(
                                        color = badgeBg,
                                        shape = RoundedCornerShape(4.dp)
                                    ) {
                                        Text(
                                            text = badgeLabel,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = badgeColor,
                                            fontFamily = FontFamily.Monospace,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = step.name,
                                        color = Color(0xFFE0F2F1),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (step.description.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = step.description,
                                        color = Color(0xFF80CBC4),
                                        fontSize = 10.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        lineHeight = 15.sp,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = "Collapse ▲",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xAA80CBC4),
                        modifier = Modifier
                            .clickable { isExpanded = false }
                            .padding(4.dp)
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
    onCancel: () -> Unit,
    onShowGraph: (() -> Unit)? = null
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

    val cardColor = if (isTerminal) Color(0xFF0E1A18) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
    val accentColor = if (isTerminal) Color(0xFF00FF7F) else MaterialTheme.colorScheme.primary

    Surface(
        color = cardColor,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.2.dp, accentColor.copy(alpha = alpha)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                        .then(if (onShowGraph != null) Modifier.clickable { onShowGraph() } else Modifier)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = accentColor
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = statusText,
                        fontSize = 12.5.sp,
                        color = accentColor,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.wrapContentSize(Alignment.Center)
                ) {
                    if (onShowGraph != null) {
                        Surface(
                            color = Color(0x3300E5FF),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.7f)),
                            modifier = Modifier
                                .wrapContentSize(Alignment.Center)
                                .clickable { onShowGraph() }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    "⚡ Flow",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF00E5FF),
                                    lineHeight = 11.sp
                                )
                            }
                        }
                    }

                    Surface(
                        color = Color(0x28D32F2F),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFFD32F2F).copy(alpha = 0.7f)),
                        modifier = Modifier
                            .wrapContentSize(Alignment.Center)
                            .clickable { onCancel() }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                Icons.Default.Stop,
                                contentDescription = "Cancel",
                                tint = Color(0xFFFF5252),
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                "Stop",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFF5252),
                                lineHeight = 11.sp
                            )
                        }
                    }
                }
            }

            if (isTerminal) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = accentColor,
                    trackColor = accentColor.copy(alpha = 0.2f)
                )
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
