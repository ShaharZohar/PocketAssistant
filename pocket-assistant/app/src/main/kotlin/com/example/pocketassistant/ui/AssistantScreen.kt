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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pocketassistant.data.ApprovalRequest
import com.example.pocketassistant.voice.VoiceManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantScreen(
    viewModel: AssistantViewModel,
    voiceManager: VoiceManager,
    isLandscape: Boolean = false,
    isControllerMode: Boolean = false
) {
    val messages by viewModel.messages.collectAsState()
    val isProcessing by viewModel.isProcessing.collectAsState()
    val thinkingStatus by viewModel.thinkingStatus.collectAsState()
    val hostIp by viewModel.hostIp.collectAsState()
    val relayAuthToken by viewModel.relayAuthToken.collectAsState()
    val currentMode by viewModel.mode.collectAsState()
    val claudeConfig by viewModel.claudeConfig.collectAsState()
    val selectedOllamaModel by viewModel.selectedOllamaModel.collectAsState()
    val availableOllamaModels by viewModel.availableOllamaModels.collectAsState()
    val isSyncingModels by viewModel.isSyncingModels.collectAsState()
    val serviceHealth by viewModel.serviceHealth.collectAsState()
    val systemProcesses by viewModel.systemProcesses.collectAsState()
    val claudeCommands by viewModel.claudeCommands.collectAsState()
    val assistantName by viewModel.assistantName.collectAsState()
    val assistantPersona by viewModel.assistantPersona.collectAsState()
    val pendingApprovals by viewModel.pendingApprovals.collectAsState()
    val resolvingApprovalIds by viewModel.resolvingApprovalIds.collectAsState()

    val isListening by voiceManager.isListening.collectAsState()
    val isSpeaking by voiceManager.isSpeaking.collectAsState()
    val spokenText by voiceManager.spokenText.collectAsState()
    val rmsLevel by voiceManager.normalizedRms.collectAsState()
    val continuousMode by voiceManager.isContinuousMode.collectAsState()

    var textInput by remember { mutableStateOf("") }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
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

    // In Chat: after voice recognition ended:
    // Check if it's a Voice DevOps command (e.g. "Run tests", "Build app", "Hey Pocket, git status")
    // If so, auto-execute hands-free! Otherwise, put text into the message field.
    DisposableEffect(voiceManager) {
        voiceManager.onSpeechFinishedListener = { prompt ->
            if (prompt.isNotBlank()) {
                val cleaned = prompt.trim()
                val devOpsCommand = com.example.pocketassistant.voice.DevOpsVoiceCommandParser.parse(cleaned)
                if (devOpsCommand != null) {
                    textInput = ""
                    viewModel.executeDevOpsVoiceCommand(devOpsCommand, voiceManager)
                } else {
                    textInput = if (textInput.isBlank()) cleaned else "${textInput.trim()} $cleaned"
                }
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
            .padding(
                horizontal = if (isLandscape) 8.dp else 16.dp,
                vertical = if (isLandscape) 2.dp else 4.dp
            )
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // TOP BAR: Shared AssistantTopBar across Chat, Avatar, and Controller
            AssistantTopBar(
                selectedModel = selectedOllamaModel,
                availableModels = availableOllamaModels,
                isSyncingModels = isSyncingModels,
                isProcessing = isProcessing,
                isServicesOnline = serviceHealth.ollamaOnline && serviceHealth.claudeOnline,
                isContinuousMode = continuousMode,
                onSelectModel = { viewModel.setOllamaModel(it) },
                onSyncModels = { viewModel.syncOllamaModels() },
                onShowProcessGraph = {
                    viewModel.fetchSystemProcesses()
                    showProcessGraphDialog = true
                },
                onShowHealth = {
                    viewModel.checkServicesStatus()
                    showHealthDialog = true
                },
                onClearChat = { viewModel.clearChat(voiceManager) },
                onToggleContinuousMode = { voiceManager.isContinuousModeEnabled = !continuousMode },
                onOpenSettings = { showSettingsDialog = true },
                modifier = Modifier.padding(bottom = 4.dp),
                leadingContent = if (isControllerMode) {
                    {
                        Text(
                            text = "⚡ Claude Controller",
                            fontSize = if (isLandscape) 15.sp else 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF00FF7F),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                } else {
                    null
                }
            )

            // Toolbar Header: Claude Controller Bar
            if (isControllerMode) {
                ClaudeControllerBar(
                    config = claudeConfig,
                    onOpenController = { showClaudeControllerDialog = true }
                )
            }

            AnimatedVisibility(visible = pendingApprovals.isNotEmpty()) {
                ApprovalRequestsBanner(
                    approvals = pendingApprovals,
                    resolvingIds = resolvingApprovalIds,
                    onApprove = { reqId -> viewModel.respondToApproval(reqId, approve = true) },
                    onDecline = { reqId -> viewModel.respondToApproval(reqId, approve = false) }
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
                    items(messages.filter { it.content.isNotBlank() || it.isExecuting }) { msg ->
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

                    // Show ThinkingLoaderCard only while waiting for the first token in Ollama Chat mode
                    val isClaudeActive = currentMode == AssistantMode.CLAUDE_CODE || messages.lastOrNull()?.sender == "Claude"
                    val hasStreamingReply = messages.lastOrNull()?.let { it.sender != "You" && it.content.isNotBlank() } == true
                    if (isProcessing && !isClaudeActive && !hasStreamingReply) {
                        item {
                            ThinkingLoaderCard(
                                isTerminal = false,
                                statusText = thinkingStatus.ifBlank { "✨ $assistantName is thinking..." },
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
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Mic and Stop/Send action buttons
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
                                                if (isControllerMode) {
                                                    viewModel.setMode(AssistantMode.CLAUDE_CODE)
                                                } else {
                                                    viewModel.setMode(AssistantMode.OLLAMA_CHAT)
                                                }
                                                viewModel.submitPrompt(textInput, voiceManager, isAvatarMode = false, isVoiceInput = false)
                                                textInput = ""
                                                keyboardController?.hide()
                                                focusManager.clearFocus()
                                            }
                                        },
                                        enabled = textInput.isNotBlank(),
                                        colors = IconButtonDefaults.iconButtonColors(
                                            containerColor = if (isControllerMode) Color(0xFF00FF7F) else Color(0xFF7C4DFF),
                                            contentColor = if (isControllerMode) Color(0xFF0A1412) else Color.White,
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

                        // Slash Command / Skill / Agent Autocomplete Popup when typing "/"
                        val trimmedInput = textInput.trimStart()
                        val showSlashMenu = trimmedInput.startsWith("/") && !trimmedInput.contains(" ")
                        val matchingSlashCommands = remember(trimmedInput, claudeCommands) {
                            if (!showSlashMenu) emptyList()
                            else {
                                val query = trimmedInput.lowercase()
                                claudeCommands.filter {
                                    it.command.lowercase().startsWith(query) ||
                                        it.label.lowercase().contains(query.removePrefix("/"))
                                }.take(8)
                            }
                        }

                        if (matchingSlashCommands.isNotEmpty()) {
                            Surface(
                                color = Color(0xFF141B24),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0x5500FF7F)),
                                shadowElevation = 6.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 220.dp)
                                    .padding(bottom = 6.dp)
                            ) {
                                LazyColumn(
                                    modifier = Modifier.padding(vertical = 4.dp)
                                ) {
                                    items(matchingSlashCommands) { cmd ->
                                        val catColor = when (cmd.category) {
                                            "skill" -> Color(0xFF00E5FF)
                                            "agent" -> Color(0xFFFFB300)
                                            else -> Color(0xFF00FF7F)
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    textInput = "${cmd.command} "
                                                }
                                                .padding(horizontal = 12.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                                Text(
                                                    text = cmd.command,
                                                    color = catColor,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    fontFamily = FontFamily.Monospace,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (cmd.description.isNotBlank()) {
                                                    Text(
                                                        text = cmd.description,
                                                        color = Color(0x99FFFFFF),
                                                        fontSize = 11.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            Surface(
                                                color = catColor.copy(alpha = 0.18f),
                                                shape = RoundedCornerShape(4.dp)
                                            ) {
                                                Text(
                                                    text = cmd.category.uppercase(),
                                                    color = catColor,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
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
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .border(
                                    width = 1.dp,
                                    color = Color(0x33FFFFFF),
                                    shape = RoundedCornerShape(8.dp)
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
            currentAuthToken = relayAuthToken,
            assistantName = assistantName,
            assistantPersona = assistantPersona,
            voiceManager = voiceManager,
            selectedModel = selectedOllamaModel,
            availableModels = availableOllamaModels,
            isSyncingModels = isSyncingModels,
            onSelectModel = { viewModel.setOllamaModel(it) },
            onSyncModels = { viewModel.syncOllamaModels() },
            onSaveIdentity = { name, persona -> viewModel.updateAssistantIdentity(name, persona) },
            onSaveAuthToken = { viewModel.setRelayAuthToken(it) },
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
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color(0xFF142B24),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Color(0xFF00FF7F).copy(alpha = 0.5f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable { onOpenController() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Terminal,
                    contentDescription = "Claude CLI Controller",
                    tint = Color(0xFF00FF7F),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = config.modelShortName,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF00FF7F),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    color = Color(0x3300FF7F),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = config.displayPermissionMode,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00FF7F),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
                Surface(
                    color = Color(0x22FFFFFF),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = "Think: ${config.displayThinking}",
                        fontSize = 9.5.sp,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }

            Surface(
                color = Color(0x2800FF7F),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(0.8.dp, Color(0x8800FF7F))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Configure Claude CLI",
                        tint = Color(0xFF00FF7F),
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "Config",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00FF7F),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun ApprovalRequestsBanner(
    approvals: List<ApprovalRequest>,
    resolvingIds: Set<String>,
    onApprove: (String) -> Unit,
    onDecline: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        approvals.forEach { req ->
            val isResolving = resolvingIds.contains(req.request_id)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF241B35),
                border = BorderStroke(1.dp, Color(0xFFFFB74D).copy(alpha = 0.65f))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Approval Required",
                                tint = Color(0xFFFFB74D),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "APPROVAL REQUIRED",
                                color = Color(0xFFFFB74D),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            )
                        }
                        Text(
                            text = "#${req.request_id}",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    Text(
                        text = req.action,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    if (req.details.isNotBlank()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF120E1D)
                        ) {
                            Text(
                                text = req.details,
                                color = Color(0xFFD5CEE8),
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onDecline(req.request_id) },
                            enabled = !isResolving,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFFFF5252).copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = Color(0xFFFF8A80)
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Decline",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Decline", fontWeight = FontWeight.SemiBold)
                        }

                        Button(
                            onClick = { onApprove(req.request_id) },
                            enabled = !isResolving,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF00C853),
                                contentColor = Color(0xFF06160C)
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Approve",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Approve", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CopyMessageButton(
    textToCopy: String,
    accentColor: Color = Color(0xFF00E5FF),
    modifier: Modifier = Modifier
) {
    val clipboardManager = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            kotlinx.coroutines.delay(1500)
            copied = false
        }
    }

    Surface(
        color = accentColor.copy(alpha = 0.14f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(0.8.dp, accentColor.copy(alpha = 0.45f)),
        modifier = modifier.clickable(enabled = textToCopy.isNotBlank()) {
            clipboardManager.setText(AnnotatedString(textToCopy))
            copied = true
        }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Icon(
                imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                contentDescription = if (copied) "Copied" else "Copy message",
                tint = accentColor,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = if (copied) "Copied" else "Copy",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                color = accentColor,
                maxLines = 1,
                softWrap = false
            )
        }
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
                shape = RoundedCornerShape(8.dp),
                tonalElevation = 2.dp,
                modifier = Modifier.widthIn(max = 300.dp)
            ) {
                SelectionContainer {
                    Text(
                        text = msg.content,
                        color = Color.White,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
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
                shape = RoundedCornerShape(8.dp),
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
                        SelectionContainer {
                            Text(
                                text = bottomLineContent,
                                color = Color(0xFFE8F5E9),
                                fontSize = 14.5.sp,
                                lineHeight = 21.sp,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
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
                    } else if (onShowGraph != null || bottomLineContent.isNotBlank()) {
                        // After execution completes: Copy button & discreet Flow inspect pill
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF0A1412))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                        ) {
                            if (bottomLineContent.isNotBlank()) {
                                CopyMessageButton(
                                    textToCopy = bottomLineContent,
                                    accentColor = Color(0xFF00FF7F)
                                )
                            }
                            if (onShowGraph != null) {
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
            }
        } else {
            // Chat Message Card
            Surface(
                color = Color(0x331C1445),
                shape = RoundedCornerShape(8.dp),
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
                            text = if (msg.sender == "Chat") "✨ $DEFAULT_ASSISTANT_NAME" else if (msg.sender != "You" && msg.sender != "Claude") "✨ ${msg.sender}" else msg.sender,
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

                        Spacer(modifier = Modifier.weight(1f))
                        if (msg.content.isNotBlank()) {
                            CopyMessageButton(
                                textToCopy = msg.content,
                                accentColor = Color(0xFF00E5FF)
                            )
                        }
                    }

                    SelectionContainer {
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
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, Color(0xFF1E3D35)),
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .padding(horizontal = 14.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable { isExpanded = !isExpanded }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .padding(horizontal = 10.dp, vertical = 5.dp)
                .animateContentSize()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isExecuting) "💭 Thinking in progress..." else "💭 Thought Process",
                    color = Color(0xFF80CBC4),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                Surface(
                    color = Color(0x3300FF7F),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = "$wordCount words",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF00FF7F),
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        softWrap = false,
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
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, Color(0xFF1E3D35)),
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .padding(horizontal = 14.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable { isExpanded = !isExpanded }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .padding(horizontal = 10.dp, vertical = 5.dp)
                .animateContentSize()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isExecuting) "🤖 Subagents & Skills running..." else "🤖 Subagents & Skills",
                    color = Color(0xFF80CBC4),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                Surface(
                    color = Color(0x3300E5FF),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = summaryText,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF00E5FF),
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        softWrap = false,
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
                            shape = RoundedCornerShape(6.dp),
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
        shape = RoundedCornerShape(8.dp),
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
