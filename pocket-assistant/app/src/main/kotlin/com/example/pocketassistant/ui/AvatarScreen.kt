package com.example.pocketassistant.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.sp
import com.example.pocketassistant.voice.VoiceManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AvatarScreen(
    viewModel: AssistantViewModel,
    voiceManager: VoiceManager,
    isLandscape: Boolean = false
) {
    val isListening by voiceManager.isListening.collectAsState()
    val isSpeaking by voiceManager.isSpeaking.collectAsState()
    val spokenText by voiceManager.spokenText.collectAsState()
    val rmsLevel by voiceManager.normalizedRms.collectAsState()
    val continuousMode by voiceManager.isContinuousMode.collectAsState()

    val isProcessing by viewModel.isProcessing.collectAsState()
    val thinkingStatus by viewModel.thinkingStatus.collectAsState()
    val avatarVisualState by viewModel.avatarVisualState.collectAsState()
    val lastSpokenText by viewModel.avatarLastSpoken.collectAsState()
    val activeAgent by viewModel.activeAgentTag.collectAsState()
    val hostIp by viewModel.hostIp.collectAsState()
    val currentMode by viewModel.mode.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val selectedOllamaModel by viewModel.selectedOllamaModel.collectAsState()
    val availableOllamaModels by viewModel.availableOllamaModels.collectAsState()
    val isSyncingModels by viewModel.isSyncingModels.collectAsState()
    val alerts by viewModel.systemAlerts.collectAsState()
    val avatarEmotion by viewModel.avatarEmotion.collectAsState()
    val serviceHealth by viewModel.serviceHealth.collectAsState()
    val systemProcesses by viewModel.systemProcesses.collectAsState()

    var showSettingsDialog by remember { mutableStateOf(false) }
    var showHealthDialog by remember { mutableStateOf(false) }
    var showAlertsList by remember { mutableStateOf(false) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }
    var showChatPeek by remember { mutableStateOf(false) }
    var showProcessGraphDialog by remember { mutableStateOf(false) }

    var isWalkieTalkieActive by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    // In AI Avatar: when voice recognition ends, auto-submit with isVoiceInput = true
    DisposableEffect(voiceManager) {
        voiceManager.onSpeechFinishedListener = { prompt ->
            if (prompt.isNotBlank()) {
                viewModel.submitPrompt(prompt, voiceManager, isAvatarMode = true, isVoiceInput = true)
            }
        }
        onDispose {
            voiceManager.onSpeechFinishedListener = null
        }
    }

    // Synchronize visual state with voice manager
    val effectiveState = when {
        isSpeaking -> AvatarVisualState.SPEAKING
        isProcessing -> AvatarVisualState.THINKING
        isListening -> AvatarVisualState.LISTENING
        else -> AvatarVisualState.IDLE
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
                horizontal = if (isLandscape) 10.dp else 16.dp,
                vertical = if (isLandscape) 4.dp else 8.dp
            )
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (isLandscape) {
                // LANDSCAPE TOP BAR: Full width, Title on left, Tabs in middle, Actions + Peek button on right
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.padding(end = 8.dp)) {
                        Text(
                            "Zull Assistant",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = if (isSpeaking) "Speaking..." else if (isProcessing) thinkingStatus.ifBlank { "Processing..." } else if (isListening) "Listening..." else "Ready",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSpeaking) MaterialTheme.colorScheme.primary else if (isProcessing) Color(0xFF00B0FF) else if (isListening) Color(0xFFE53935) else Color(0xAAFFFFFF)
                        )
                    }

                    // Combined Center Tabs
                    EngineSelectorTabs(
                        currentMode = currentMode,
                        onSelectMode = { viewModel.setMode(it) }
                    )

                    // Right Action Buttons
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        // Sneak-Peek Chat Button
                        Surface(
                            color = if (showChatPeek) Color(0xFF7C4DFF) else Color(0x2AFFFFFF),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, if (showChatPeek) Color(0xFF00E5FF) else Color(0x33FFFFFF)),
                            modifier = Modifier.clickable { showChatPeek = !showChatPeek }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.ChatBubble,
                                    contentDescription = "Chat Peek",
                                    tint = if (showChatPeek) Color.White else Color(0xFF00E5FF),
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    if (showChatPeek) "Close Peek" else "Chat Peek",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        // Live Process Map Button
                        IconButton(
                            onClick = {
                                viewModel.fetchSystemProcesses()
                                showProcessGraphDialog = true
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Terminal,
                                contentDescription = "Live Process Map",
                                tint = if (isProcessing) Color(0xFF00E5FF) else Color(0xCCFFFFFF),
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // Status Button
                        IconButton(
                            onClick = {
                                viewModel.checkServicesStatus()
                                showHealthDialog = true
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Check Services Status",
                                tint = if (serviceHealth.ollamaOnline && serviceHealth.claudeOnline) Color(0xFF00FF7F) else Color(0xFFFFD54F),
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // Clear Chat Button
                        IconButton(
                            onClick = { showClearConfirmDialog = true },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Clear Chat",
                                tint = Color(0xCCFFFFFF),
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // Hands-free Button
                        IconButton(
                            onClick = { voiceManager.isContinuousModeEnabled = !continuousMode },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Hearing,
                                contentDescription = "Hands-free Mode",
                                tint = if (continuousMode) Color(0xFF00E5FF) else Color(0x66FFFFFF),
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        // Prominent Settings Button in Landscape
                        Surface(
                            color = Color(0x40FFFFFF),
                            shape = CircleShape,
                            border = BorderStroke(1.2.dp, Color(0x66FFFFFF)),
                            modifier = Modifier
                                .size(36.dp)
                                .clickable { showSettingsDialog = true }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = "Settings",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                // PORTRAIT TOP BAR: Pill & Controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color(0x33FFFFFF),
                        shape = RoundedCornerShape(20.dp),
                        tonalElevation = 2.dp,
                        modifier = Modifier.clickable { showHealthDialog = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (currentMode == AssistantMode.CLAUDE_CODE) Color(0xFF00FF7F) else Color(0xFF7C4DFF)
                                    )
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isProcessing) "⚡ Executing: $activeAgent" else if (currentMode == AssistantMode.CLAUDE_CODE) "⚡ Claude Code Mode" else "💬 Chat Mode",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                viewModel.fetchSystemProcesses()
                                showProcessGraphDialog = true
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Terminal,
                                contentDescription = "Live Process Map",
                                tint = if (isProcessing) Color(0xFF00E5FF) else Color(0xCCFFFFFF)
                            )
                        }

                        IconButton(
                            onClick = {
                                viewModel.checkServicesStatus()
                                showHealthDialog = true
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Check Services Status",
                                tint = if (serviceHealth.ollamaOnline && serviceHealth.claudeOnline) Color(0xFF00FF7F) else Color(0xFFFFD54F)
                            )
                        }

                        IconButton(
                            onClick = { showClearConfirmDialog = true }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Clear Chat",
                                tint = Color(0xCCFFFFFF)
                            )
                        }

                        IconButton(
                            onClick = { voiceManager.isContinuousModeEnabled = !continuousMode }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Hearing,
                                contentDescription = "Hands-free Mode",
                                tint = if (continuousMode) Color(0xFF00E5FF) else Color(0x66FFFFFF)
                            )
                        }

                        Spacer(modifier = Modifier.width(4.dp))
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
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = "Settings",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // PORTRAIT ENGINE SELECTOR TABS
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EngineSelectorTabs(
                        currentMode = currentMode,
                        onSelectMode = { viewModel.setMode(it) }
                    )
                }
            }

            // Scrollable Avatar Body
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {

            // EXPANDABLE ALERTS DRAWER: Hidden by default, expandable to see all alerts in small font
            if (alerts.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = Color(0x29FF5252),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0x55FF5252)),
                    modifier = Modifier.clickable { showAlertsList = !showAlertsList }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = "Alerts",
                            tint = Color(0xFFFF5252),
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${alerts.size} alert${if (alerts.size > 1) "s" else ""} • Tap to ${if (showAlertsList) "hide" else "expand"}",
                            color = Color(0xFFFF8A80),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                AnimatedVisibility(
                    visible = showAlertsList,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0x1F000000),
                        border = BorderStroke(1.dp, Color(0x33FF5252))
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "System Alerts Log",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFFF8A80)
                                )
                                TextButton(
                                    onClick = { viewModel.clearAlerts() },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                ) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear", tint = Color(0xAAFFFFFF), modifier = Modifier.size(12.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Clear", fontSize = 10.sp, color = Color(0xAAFFFFFF))
                                }
                            }
                            HorizontalDivider(color = Color(0x22FFFFFF), modifier = Modifier.padding(vertical = 4.dp))
                            alerts.take(5).forEach { alert ->
                                Text(
                                    text = "[${alert.timestamp}] [${alert.source}]: ${alert.message}",
                                    fontSize = 10.sp,
                                    color = Color(0xFFE0E0E0),
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.padding(vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(if (isLandscape) 4.dp else 10.dp))

            // The Glowing AI Avatar Orb (Supports Tap & Walkie-Talkie Long Press)
            Box(
                modifier = Modifier
                    .size(if (isLandscape) 130.dp else 200.dp)
                    .pointerInput(isProcessing, isSpeaking, isListening) {
                        detectTapGestures(
                            onPress = {
                                var isLongPress = false
                                val longPressJob = coroutineScope.launch {
                                    delay(300)
                                    if (!isProcessing && !isSpeaking && !voiceManager.isListening.value) {
                                        isLongPress = true
                                        isWalkieTalkieActive = true
                                        voiceManager.startListening(inactivityTimeoutMillis = 0)
                                    }
                                }

                                val released = tryAwaitRelease()
                                longPressJob.cancel()

                                if (isLongPress || isWalkieTalkieActive) {
                                    isWalkieTalkieActive = false
                                    if (released) {
                                        if (voiceManager.isListening.value) {
                                            voiceManager.finishListeningSession()
                                        }
                                    } else {
                                        voiceManager.stopListening()
                                    }
                                } else if (released) {
                                    if (isProcessing || isSpeaking) {
                                        viewModel.cancelCurrentTask(voiceManager)
                                    } else if (isListening) {
                                        voiceManager.finishListeningSession()
                                    } else {
                                        voiceManager.startListening(inactivityTimeoutMillis = 8000L)
                                    }
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                FuturisticAvatarOrb(
                    state = effectiveState,
                    emotion = avatarEmotion,
                    isClaude = currentMode == AssistantMode.CLAUDE_CODE || activeAgent == "Claude",
                    rmsLevel = rmsLevel
                )
            }

            // State Title
            Text(
                text = when {
                    isWalkieTalkieActive -> "📻 Walkie-Talkie Active • Speak while holding, release to send"
                    effectiveState == AvatarVisualState.LISTENING -> {
                        if (spokenText.isBlank()) "Listening... (Speak to reply • 8s timeout)"
                        else "Listening: \"$spokenText\""
                    }
                    effectiveState == AvatarVisualState.THINKING -> thinkingStatus.ifBlank { "Consulting AI Engine..." }
                    effectiveState == AvatarVisualState.SPEAKING -> "Speaking ($activeAgent)..."
                    else -> "Tap orb or hold for walkie-talkie"
                },
                color = when {
                    isWalkieTalkieActive -> Color(0xFFFF5252)
                    effectiveState == AvatarVisualState.LISTENING -> Color(0xFFFF5252)
                    effectiveState == AvatarVisualState.THINKING -> Color(0xFF00E5FF)
                    effectiveState == AvatarVisualState.SPEAKING -> Color(0xFF00FF7F)
                    else -> Color(0xAAFFFFFF)
                },
                fontSize = if (isLandscape) 11.5.sp else 13.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = if (isLandscape) 2.dp else 8.dp)
            )

            Spacer(modifier = Modifier.height(if (isLandscape) 4.dp else 10.dp))

            // Holographic Speech Bubble Card (Always clean, no raw errors)
            val isClaudeActive = currentMode == AssistantMode.CLAUDE_CODE || activeAgent == "Claude"
            val accentColor = if (isClaudeActive) Color(0xFF00FF7F) else Color(0xFF00E5FF)

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = if (isLandscape) 40.dp else 60.dp, max = if (isLandscape) 90.dp else 160.dp)
                    .padding(horizontal = if (isLandscape) 4.dp else 8.dp),
                shape = RoundedCornerShape(16.dp),
                color = if (isProcessing) Color(0x33101820) else Color(0x22FFFFFF),
                border = BorderStroke(
                    width = if (isProcessing) 1.5.dp else 1.dp,
                    color = if (isProcessing) accentColor else Color(0x33FFFFFF)
                )
            ) {
                Column(
                    modifier = Modifier
                        .padding(if (isLandscape) 8.dp else 14.dp)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (spokenText.isNotBlank() && isListening) {
                        Text(
                            text = "\"$spokenText\"",
                            color = Color(0xFF00E5FF),
                            fontSize = if (isLandscape) 12.sp else 14.sp,
                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                    }

                    if (isProcessing) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = accentColor
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = thinkingStatus.ifBlank { if (isClaudeActive) "⚡ Claude is executing command..." else "Consulting AI..." },
                                color = accentColor,
                                fontSize = if (isLandscape) 12.sp else 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                fontFamily = if (isClaudeActive) FontFamily.Monospace else FontFamily.Default
                            )
                        }
                    } else {
                        Text(
                            text = lastSpokenText,
                            color = Color.White,
                            fontSize = if (isLandscape) 12.sp else 14.sp,
                            lineHeight = if (isLandscape) 17.sp else 20.sp,
                            textAlign = TextAlign.Center,
                            fontFamily = if (activeAgent == "Claude") FontFamily.Monospace else FontFamily.Default
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(if (isLandscape) 6.dp else 14.dp))

            // Action Button: Stop if processing, Mic if idle, Stop Listening & Send if listening
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = if (isLandscape) 4.dp else 12.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                if (isProcessing || isSpeaking) {
                    Button(
                        onClick = { viewModel.cancelCurrentTask(voiceManager) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F)),
                        shape = RoundedCornerShape(28.dp),
                        modifier = Modifier
                            .height(if (isLandscape) 40.dp else 52.dp)
                            .shadow(8.dp, CircleShape)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = "Stop", tint = Color.White)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Stop / Cancel", color = Color.White, fontWeight = FontWeight.Bold, fontSize = if (isLandscape) 12.sp else 14.sp)
                    }
                } else if (isListening) {
                    if (isWalkieTalkieActive) {
                        Surface(
                            color = Color(0xFFE53935),
                            shape = RoundedCornerShape(28.dp),
                            shadowElevation = 8.dp,
                            modifier = Modifier.height(if (isLandscape) 40.dp else 52.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Default.Mic, contentDescription = "Recording", tint = Color.White)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    "📻 Release to Send",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = if (isLandscape) 12.sp else 14.sp
                                )
                            }
                        }
                    } else {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { voiceManager.finishListeningSession() },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F)),
                                shape = RoundedCornerShape(28.dp),
                                modifier = Modifier
                                    .height(if (isLandscape) 40.dp else 52.dp)
                                    .shadow(8.dp, CircleShape)
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = "Stop Listening", tint = Color.White)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Stop Listening", color = Color.White, fontWeight = FontWeight.Bold, fontSize = if (isLandscape) 12.sp else 14.sp)
                            }

                            OutlinedButton(
                                onClick = { voiceManager.stopListening() },
                                shape = RoundedCornerShape(28.dp),
                                modifier = Modifier.height(if (isLandscape) 40.dp else 52.dp),
                                border = BorderStroke(1.dp, Color(0x66FFFFFF))
                            ) {
                                Text("Cancel", color = Color.White, fontSize = if (isLandscape) 12.sp else 14.sp)
                            }
                        }
                    }
                } else {
                    Surface(
                        color = Color(0xFF6200EE),
                        shape = RoundedCornerShape(28.dp),
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .height(if (isLandscape) 40.dp else 52.dp)
                            .pointerInput(isProcessing, isSpeaking, isListening) {
                                detectTapGestures(
                                    onPress = {
                                        var isLongPress = false
                                        val longPressJob = coroutineScope.launch {
                                            delay(300)
                                            if (!isProcessing && !isSpeaking && !voiceManager.isListening.value) {
                                                isLongPress = true
                                                isWalkieTalkieActive = true
                                                voiceManager.startListening(inactivityTimeoutMillis = 0)
                                            }
                                        }

                                        val released = tryAwaitRelease()
                                        longPressJob.cancel()

                                        if (isLongPress || isWalkieTalkieActive) {
                                            isWalkieTalkieActive = false
                                            if (released) {
                                                if (voiceManager.isListening.value) {
                                                    voiceManager.finishListeningSession()
                                                }
                                            } else {
                                                voiceManager.stopListening()
                                            }
                                        } else if (released) {
                                            voiceManager.startListening(inactivityTimeoutMillis = 8000L)
                                        }
                                    }
                                )
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = "Voice", tint = Color.White)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                "Hold to Talk (Walkie-Talkie) • Tap to Speak",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = if (isLandscape) 12.sp else 14.sp
                            )
                        }
                    }
                }
            }
        }
        }

        // In landscape mode: Floating Chat Peek Overlay
        androidx.compose.animation.AnimatedVisibility(
            visible = isLandscape && showChatPeek,
            enter = slideInHorizontally(initialOffsetX = { -it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { -it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .fillMaxWidth(0.55f)
                .padding(top = 46.dp, bottom = 4.dp, start = 4.dp)
        ) {
            ChatPeekOverlay(
                messages = messages,
                isProcessing = isProcessing,
                thinkingStatus = thinkingStatus,
                currentMode = currentMode,
                onCancelTask = { viewModel.cancelCurrentTask(voiceManager) },
                onClose = { showChatPeek = false },
                onShowGraph = {
                    viewModel.fetchSystemProcesses()
                    showProcessGraphDialog = true
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    if (showProcessGraphDialog) {
        AgentProcessDiagramDialog(
            systemProcesses = systemProcesses,
            isExecuting = isProcessing,
            onRefresh = { viewModel.fetchSystemProcesses() },
            onDismiss = { showProcessGraphDialog = false }
        )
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
 * High-tech animated AI character face with expressive eyes, eyebrows, cheeks,
 * dynamic talking mouth articulation, and emotional reactions (happy, angry, curious, neutral).
 * When Claude Code is active, renders a sleek, minimalist tech terminal visor without heavy facial motions.
 */
@Composable
fun FuturisticAvatarOrb(
    state: AvatarVisualState,
    emotion: AvatarEmotion = AvatarEmotion.NEUTRAL,
    isClaude: Boolean = false,
    rmsLevel: Float = 0f
) {
    val infiniteTransition = rememberInfiniteTransition(label = "avatarAnim")

    // Slow continuous rotation for outer orbital rings & celestial aura
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(10000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    // Gentle breathing pulse for idle & thinking states
    val breathingPulse by infiniteTransition.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    // Natural periodic eye blink cycle (every 3.8 seconds)
    val blinkProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(3800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "blink"
    )

    // Primary speech articulation cycle (talking mouth motion)
    val speechCycle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(230, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "speechCycle"
    )

    // Secondary speech harmonic for varied organic syllable shapes
    val speechHarmonic by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(150, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "speechHarmonic"
    )

    // Listening soundwave ripple expansion pulse
    val listeningPulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1300, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "listeningPulse"
    )

    // Gaze wandering (soft horizontal eye drift while idle)
    val idleGazeShift by infiniteTransition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(4500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "gaze"
    )

    // Thinking scanner sweep angle
    val scanAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "scan"
    )

    // Dynamic color transition based on state & emotional sentiment
    val targetPrimaryColor = when {
        isClaude -> when (state) {
            AvatarVisualState.THINKING, AvatarVisualState.SPEAKING -> Color(0xFF00FF7F) // Emerald terminal
            AvatarVisualState.LISTENING -> Color(0xFFFF5252) // Neon Red / Coral
            else -> Color(0xFF00E5FF) // Electric Cyan developer theme
        }
        state == AvatarVisualState.LISTENING -> Color(0xFFFF5252) // Neon Red / Coral
        state == AvatarVisualState.THINKING -> Color(0xFF00E5FF)  // Electric Cyan
        state == AvatarVisualState.SPEAKING -> when (emotion) {
            AvatarEmotion.HAPPY -> Color(0xFF00E676)   // Warm Sunny Mint
            AvatarEmotion.ANGRY -> Color(0xFFFF3D00)   // Fiery Amber Crimson
            AvatarEmotion.CURIOUS -> Color(0xFF00E5FF) // Electric Cyan
            AvatarEmotion.NEUTRAL -> Color(0xFF00FF7F) // Vibrant Emerald Green
        }
        else -> when (emotion) {
            AvatarEmotion.HAPPY -> Color(0xFF8E24AA)   // Cheerful Violet
            AvatarEmotion.ANGRY -> Color(0xFFD32F2F)   // Stern Crimson
            AvatarEmotion.CURIOUS -> Color(0xFF5C6BC0) // Inquisitive Indigo
            else -> Color(0xFF7C4DFF) // Tech Violet
        }
    }

    val animatedColor by animateColorAsState(
        targetValue = targetPrimaryColor,
        animationSpec = tween(400),
        label = "orbColor"
    )

    // Eye scale adjustment per state & emotion (focused, squinted, alert)
    val targetEyeScaleY by animateFloatAsState(
        targetValue = when {
            isClaude -> if (state == AvatarVisualState.THINKING) 0.90f else 1.0f
            emotion == AvatarEmotion.ANGRY -> 0.72f // Focused, narrowed eyes
            state == AvatarVisualState.LISTENING -> 1.15f // Alert, attentive eyes
            state == AvatarVisualState.THINKING -> 0.88f
            state == AvatarVisualState.SPEAKING -> when (emotion) {
                AvatarEmotion.HAPPY -> 0.80f // Cheerful squint
                else -> 0.94f
            }
            else -> 1.0f
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "eyeScaleY"
    )

    // Natural eye blink scale calculation (smooth 200ms blink for both modes)
    val blinkFactor = if (blinkProgress > 0.93f) {
        val t = (blinkProgress - 0.93f) / 0.07f
        val blinkDip = sin(t * Math.PI.toFloat())
        (1.0f - blinkDip * 0.94f).coerceIn(0.06f, 1.0f)
    } else {
        1.0f
    }

    val coreRadiusMultiplier = when (state) {
        AvatarVisualState.LISTENING -> 1.0f + (rmsLevel * 0.30f)
        AvatarVisualState.SPEAKING -> 1.0f + (speechHarmonic * 0.05f)
        AvatarVisualState.THINKING -> breathingPulse
        AvatarVisualState.IDLE -> breathingPulse * 0.98f
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val baseRadius = size.minDimension / 3.4f
        val coreRadius = baseRadius * coreRadiusMultiplier

        // 1. Outermost Audio Ripple Ring (Listening only)
        if (state == AvatarVisualState.LISTENING) {
            val rippleRadius = baseRadius * (1.25f + rmsLevel * 0.65f)
            drawCircle(
                color = animatedColor.copy(alpha = 0.25f),
                radius = rippleRadius,
                center = center,
                style = Stroke(width = 3.dp.toPx())
            )
        }

        // 2. Concentric Orbital Rings with floating satellites
        for (i in 1..3) {
            val ringRadius = baseRadius + (i * 15.dp.toPx())
            drawCircle(
                color = animatedColor.copy(alpha = 0.16f / i),
                radius = ringRadius,
                center = center,
                style = Stroke(width = (2.2f - i * 0.4f).dp.toPx())
            )
        }

        // Orbiting Particle 1
        val rad1 = Math.toRadians((rotation * 1.5).toDouble())
        val orbitDist1 = baseRadius + 22.dp.toPx()
        val moon1 = Offset(
            x = center.x + (orbitDist1 * cos(rad1)).toFloat(),
            y = center.y + (orbitDist1 * sin(rad1)).toFloat()
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.85f),
            radius = 3.5.dp.toPx(),
            center = moon1
        )

        // Orbiting Particle 2 (counter-rotation)
        val rad2 = Math.toRadians((-rotation).toDouble())
        val orbitDist2 = baseRadius + 35.dp.toPx()
        val moon2 = Offset(
            x = center.x + (orbitDist2 * cos(rad2)).toFloat(),
            y = center.y + (orbitDist2 * sin(rad2)).toFloat()
        )
        drawCircle(
            color = animatedColor.copy(alpha = 0.7f),
            radius = 3.dp.toPx(),
            center = moon2
        )

        // 3. Soft Ambient Outer Glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    animatedColor.copy(alpha = 0.45f),
                    animatedColor.copy(alpha = 0.12f),
                    Color.Transparent
                ),
                center = center,
                radius = coreRadius * 1.5f
            ),
            radius = coreRadius * 1.5f,
            center = center
        )

        // 4. Glossy Dark Cyber Faceplate / Visor Head
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF23184A),
                    Color(0xFF100A26),
                    Color(0xFF06030F)
                ),
                center = Offset(center.x, center.y - coreRadius * 0.2f),
                radius = coreRadius
            ),
            radius = coreRadius,
            center = center
        )

        // Neon Visor Contour Border
        drawCircle(
            color = animatedColor,
            radius = coreRadius,
            center = center,
            style = Stroke(width = 3.dp.toPx())
        )

        // Glossy Specular Reflection Arc on Upper Visor
        drawArc(
            color = Color.White.copy(alpha = 0.25f),
            startAngle = 205f,
            sweepAngle = 70f,
            useCenter = false,
            topLeft = Offset(center.x - coreRadius + 6.dp.toPx(), center.y - coreRadius + 6.dp.toPx()),
            size = Size((coreRadius - 6.dp.toPx()) * 2f, (coreRadius - 6.dp.toPx()) * 2f),
            style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
        )

        // Claude Code Mode subtle forehead status node (keeps the full face intact!)
        if (isClaude) {
            val nodeY = center.y - coreRadius * 0.55f
            drawCircle(
                color = animatedColor,
                radius = 3.dp.toPx(),
                center = Offset(center.x, nodeY)
            )
        }

        // 5. Thinking Scanner Sweep Ring (Thinking state only)
        if (state == AvatarVisualState.THINKING) {
            drawArc(
                brush = Brush.sweepGradient(
                    listOf(
                        Color.Transparent,
                        animatedColor.copy(alpha = 0.2f),
                        animatedColor,
                        Color.White
                    ),
                    center = center
                ),
                startAngle = scanAngle,
                sweepAngle = 80f,
                useCenter = false,
                topLeft = Offset(center.x - coreRadius - 3.dp.toPx(), center.y - coreRadius - 3.dp.toPx()),
                size = Size((coreRadius + 3.dp.toPx()) * 2f, (coreRadius + 3.dp.toPx()) * 2f),
                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        // 6. LISTENING ANIMATION: Soundwave arcs rippling from cyber ear nodes
        if (state == AvatarVisualState.LISTENING) {
            // Cyber ear nodes
            drawCircle(
                color = animatedColor,
                radius = 4.5.dp.toPx(),
                center = Offset(center.x - coreRadius, center.y)
            )
            drawCircle(
                color = animatedColor,
                radius = 4.5.dp.toPx(),
                center = Offset(center.x + coreRadius, center.y)
            )

            // Dynamic soundwave bracket arcs rippling outward
            for (i in 0..2) {
                val waveOffset = (listeningPulse + i * 0.33f) % 1.0f
                val waveDist = 8.dp.toPx() + waveOffset * 24.dp.toPx()
                val waveAlpha = (1.0f - waveOffset) * (0.35f + rmsLevel * 0.65f)
                val arcH = 24.dp.toPx() + waveOffset * 16.dp.toPx()
                val arcW = 10.dp.toPx() + waveOffset * 8.dp.toPx()

                // Left ear soundwave arc )
                drawArc(
                    color = animatedColor.copy(alpha = waveAlpha),
                    startAngle = 110f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(center.x - coreRadius - waveDist - arcW, center.y - arcH / 2f),
                    size = Size(arcW * 2f, arcH),
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                )

                // Right ear soundwave arc (
                drawArc(
                    color = animatedColor.copy(alpha = waveAlpha),
                    startAngle = 290f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(center.x + coreRadius + waveDist - arcW, center.y - arcH / 2f),
                    size = Size(arcW * 2f, arcH),
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        // Compute Dynamic Gaze Offset
        val gazeX = when (state) {
            AvatarVisualState.IDLE -> idleGazeShift * 4.5.dp.toPx()
            AvatarVisualState.THINKING -> 6.dp.toPx()
            else -> 0f
        }
        val gazeY = when (state) {
            AvatarVisualState.THINKING -> -8.dp.toPx() // Looking up thoughtfully while computing
            AvatarVisualState.IDLE -> sin(idleGazeShift * 2f) * 2.dp.toPx()
            else -> 0f
        }

        // 7. Cyber Cheeks / Energy Accents (pulse when talking, blush when happy)
        val cheekAlpha = when {
            state == AvatarVisualState.SPEAKING -> 0.5f + (speechHarmonic * 0.45f)
            emotion == AvatarEmotion.HAPPY -> 0.65f
            emotion == AvatarEmotion.ANGRY -> 0.6f
            else -> 0.35f
        }
        val cheekY = center.y + coreRadius * 0.12f
        val leftCheekX = center.x - coreRadius * 0.58f
        val rightCheekX = center.x + coreRadius * 0.58f

        // Left Cheek Accent
        drawLine(
            color = animatedColor.copy(alpha = cheekAlpha),
            start = Offset(leftCheekX - 5.dp.toPx(), cheekY - 3.dp.toPx()),
            end = Offset(leftCheekX + 5.dp.toPx(), cheekY + 3.dp.toPx()),
            strokeWidth = 2.5.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = animatedColor.copy(alpha = cheekAlpha),
            start = Offset(leftCheekX - 1.dp.toPx(), cheekY - 7.dp.toPx()),
            end = Offset(leftCheekX + 9.dp.toPx(), cheekY - 1.dp.toPx()),
            strokeWidth = 2.5.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Right Cheek Accent
        drawLine(
            color = animatedColor.copy(alpha = cheekAlpha),
            start = Offset(rightCheekX - 5.dp.toPx(), cheekY + 3.dp.toPx()),
            end = Offset(rightCheekX + 5.dp.toPx(), cheekY - 3.dp.toPx()),
            strokeWidth = 2.5.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = animatedColor.copy(alpha = cheekAlpha),
            start = Offset(rightCheekX - 9.dp.toPx(), cheekY - 1.dp.toPx()),
            end = Offset(rightCheekX + 1.dp.toPx(), cheekY - 7.dp.toPx()),
            strokeWidth = 2.5.dp.toPx(),
            cap = StrokeCap.Round
        )

        // 8. Expressive Digital Eyes & Emotional Eyebrows
        val eyeSpacing = coreRadius * 0.35f
        val eyeCenterY = center.y - coreRadius * 0.14f + gazeY
        val eyeWidth = coreRadius * 0.25f
        val baseEyeHeight = coreRadius * 0.35f
        val effectiveEyeHeight = (baseEyeHeight * targetEyeScaleY * blinkFactor).coerceAtLeast(3.dp.toPx())

        val leftEyeCenter = Offset(center.x - eyeSpacing + gazeX, eyeCenterY)
        val rightEyeCenter = Offset(center.x + eyeSpacing + gazeX, eyeCenterY)
        val eyes = listOf(leftEyeCenter, rightEyeCenter)

        eyes.forEachIndexed { index, eye ->
            val isLeft = index == 0

            // Eyebrow emotional lift & tilt (angry: furrowed inward \ /, happy: arched ^ ^, curious: one raised)
            val browLift = when {
                emotion == AvatarEmotion.ANGRY -> -2.dp.toPx()
                emotion == AvatarEmotion.HAPPY -> 5.dp.toPx()
                state == AvatarVisualState.THINKING -> if (isLeft) 7.dp.toPx() else -2.dp.toPx()
                emotion == AvatarEmotion.CURIOUS -> if (isLeft) 6.dp.toPx() else -1.dp.toPx()
                state == AvatarVisualState.LISTENING -> 4.dp.toPx()
                state == AvatarVisualState.SPEAKING -> 3.dp.toPx()
                else -> 0f
            }
            val browTilt = when {
                emotion == AvatarEmotion.ANGRY -> if (isLeft) -5.dp.toPx() else 5.dp.toPx() // Stern furrow \ /
                emotion == AvatarEmotion.HAPPY -> if (isLeft) 2.dp.toPx() else -2.dp.toPx() // Cheerful ^ ^
                state == AvatarVisualState.THINKING -> if (isLeft) -3.dp.toPx() else 4.dp.toPx()
                else -> 0f
            }
            val browY = eye.y - (effectiveEyeHeight / 2f) - 6.dp.toPx() - browLift

            drawLine(
                color = animatedColor,
                start = Offset(eye.x - eyeWidth * 0.55f, browY + browTilt),
                end = Offset(eye.x + eyeWidth * 0.55f, browY - browTilt),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Draw Eye (Slit when blinking, full capsule when open)
            if (effectiveEyeHeight <= 4.dp.toPx()) {
                // Closed/Blinking eye slit
                drawLine(
                    color = Color.White,
                    start = Offset(eye.x - eyeWidth * 0.5f, eye.y),
                    end = Offset(eye.x + eyeWidth * 0.5f, eye.y),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
            } else {
                // Outer Eye Glow
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White,
                            animatedColor,
                            animatedColor.copy(alpha = 0.85f)
                        )
                    ),
                    topLeft = Offset(eye.x - eyeWidth / 2f, eye.y - effectiveEyeHeight / 2f),
                    size = Size(eyeWidth, effectiveEyeHeight),
                    cornerRadius = CornerRadius(eyeWidth / 2f, eyeWidth / 2f)
                )

                // Inner Pupil Core
                val pupilW = eyeWidth * 0.65f
                val pupilH = effectiveEyeHeight * 0.65f
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.95f),
                            animatedColor
                        )
                    ),
                    topLeft = Offset(eye.x - pupilW / 2f, eye.y - pupilH / 2f),
                    size = Size(pupilW, pupilH),
                    cornerRadius = CornerRadius(pupilW / 2f, pupilW / 2f)
                )

                // Specular Glint 1 (large top-right shine)
                drawCircle(
                    color = Color.White,
                    radius = eyeWidth * 0.17f,
                    center = Offset(eye.x + eyeWidth * 0.16f, eye.y - effectiveEyeHeight * 0.20f)
                )

                // Specular Glint 2 (small bottom-left shine)
                drawCircle(
                    color = Color.White.copy(alpha = 0.75f),
                    radius = eyeWidth * 0.09f,
                    center = Offset(eye.x - eyeWidth * 0.16f, eye.y + effectiveEyeHeight * 0.18f)
                )
            }
        }

        // 9. Mouth: Articulates dynamically when speaking (NO white lines); remains calm & still when listening
        val mouthX = center.x + gazeX * 0.35f
        val mouthY = center.y + coreRadius * 0.38f

        when (state) {
            AvatarVisualState.SPEAKING -> {
                if (isClaude) {
                    // For Claude Code: Calm, steady cyber smile without heavy mouth motions
                    val halfW = coreRadius * 0.18f
                    val claudeSmile = Path().apply {
                        moveTo(mouthX - halfW, mouthY - 1.dp.toPx())
                        quadraticTo(
                            mouthX,
                            mouthY + coreRadius * 0.05f,
                            mouthX + halfW,
                            mouthY - 1.dp.toPx()
                        )
                    }
                    drawPath(
                        path = claudeSmile,
                        color = animatedColor,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                } else {
                    // ACTIVE TALKING MOUTH ANIMATION for Ollama (Smooth syllable phoneme articulation)
                    val speechMouthOpen = (speechCycle * 0.65f + speechHarmonic * 0.35f).coerceIn(0.12f, 1.0f)
                    val mouthW = coreRadius * (0.32f + speechMouthOpen * 0.16f)
                    val mouthH = coreRadius * (0.09f + speechMouthOpen * 0.30f)
                    val corner = mouthH / 2f

                    // Clean dark mouth cavity
                    drawRoundRect(
                        color = Color(0xFF140A26),
                        topLeft = Offset(mouthX - mouthW / 2f, mouthY - mouthH / 2f),
                        size = Size(mouthW, mouthH),
                        cornerRadius = CornerRadius(corner, corner)
                    )

                    // Glowing neon mouth rim
                    drawRoundRect(
                        color = animatedColor,
                        topLeft = Offset(mouthX - mouthW / 2f, mouthY - mouthH / 2f),
                        size = Size(mouthW, mouthH),
                        cornerRadius = CornerRadius(corner, corner),
                        style = Stroke(width = 2.5.dp.toPx())
                    )

                    // Clean soft inner tongue/accent curve at bottom (no white lines/stripes)
                    val tongueW = mouthW * 0.65f
                    val tongueH = mouthH * 0.45f
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            listOf(
                                animatedColor.copy(alpha = 0.25f),
                                animatedColor.copy(alpha = 0.65f)
                            )
                        ),
                        topLeft = Offset(mouthX - tongueW / 2f, mouthY + mouthH / 2f - tongueH),
                        size = Size(tongueW, tongueH),
                        cornerRadius = CornerRadius(tongueW / 2f, tongueH)
                    )
                }
            }

            AvatarVisualState.LISTENING -> {
                // WHILE LISTENING: Mouth does NOT open or move - stays calm and still!
                val halfW = coreRadius * 0.18f
                val smilePath = Path().apply {
                    moveTo(mouthX - halfW, mouthY - 1.dp.toPx())
                    quadraticTo(
                        mouthX,
                        mouthY + coreRadius * 0.06f,
                        mouthX + halfW,
                        mouthY - 1.dp.toPx()
                    )
                }
                drawPath(
                    path = smilePath,
                    color = animatedColor,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            AvatarVisualState.THINKING -> {
                // Curious thinking wavy mouth line
                val halfW = coreRadius * 0.16f
                val thinkPath = Path().apply {
                    moveTo(mouthX - halfW, mouthY)
                    quadraticTo(mouthX, mouthY - 3.dp.toPx(), mouthX + halfW, mouthY)
                }
                drawPath(
                    path = thinkPath,
                    color = animatedColor,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            AvatarVisualState.IDLE -> {
                // Closed mouth reflecting current emotion
                val halfW = when (emotion) {
                    AvatarEmotion.HAPPY -> coreRadius * 0.22f
                    else -> coreRadius * 0.19f
                }
                val smilePath = Path().apply {
                    when (emotion) {
                        AvatarEmotion.ANGRY -> {
                            // Firm, stern downturned line ◠
                            moveTo(mouthX - halfW, mouthY + 3.dp.toPx())
                            quadraticTo(
                                mouthX,
                                mouthY - 3.dp.toPx(),
                                mouthX + halfW,
                                mouthY + 3.dp.toPx()
                            )
                        }
                        AvatarEmotion.HAPPY -> {
                            // Wide, cheerful happy smile ◡
                            moveTo(mouthX - halfW, mouthY - 3.dp.toPx())
                            quadraticTo(
                                mouthX,
                                mouthY + coreRadius * 0.10f,
                                mouthX + halfW,
                                mouthY - 3.dp.toPx()
                            )
                        }
                        else -> {
                            // Friendly, calm cyber smile
                            moveTo(mouthX - halfW, mouthY - 2.dp.toPx())
                            quadraticTo(
                                mouthX,
                                mouthY + coreRadius * 0.08f,
                                mouthX + halfW,
                                mouthY - 2.dp.toPx()
                            )
                        }
                    }
                }
                drawPath(
                    path = smilePath,
                    color = animatedColor,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }
    }
}
