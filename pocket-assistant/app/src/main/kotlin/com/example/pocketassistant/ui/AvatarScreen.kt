package com.example.pocketassistant.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pocketassistant.voice.VoiceManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AvatarScreen(
    viewModel: AssistantViewModel,
    voiceManager: VoiceManager
) {
    val isListening by voiceManager.isListening.collectAsState()
    val isSpeaking by voiceManager.isSpeaking.collectAsState()
    val spokenText by voiceManager.spokenText.collectAsState()
    val rmsLevel by voiceManager.normalizedRms.collectAsState()

    val isProcessing by viewModel.isProcessing.collectAsState()
    val thinkingStatus by viewModel.thinkingStatus.collectAsState()
    val avatarVisualState by viewModel.avatarVisualState.collectAsState()
    val lastSpokenText by viewModel.avatarLastSpoken.collectAsState()
    val activeAgent by viewModel.activeAgentTag.collectAsState()
    val hostIp by viewModel.hostIp.collectAsState()
    val engineMode by viewModel.avatarEngineMode.collectAsState()
    val alerts by viewModel.systemAlerts.collectAsState()

    var continuousMode by remember { mutableStateOf(voiceManager.isContinuousModeEnabled) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showAlertsList by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    // Wire up speech listeners: auto-submits on completion, auto-listens after responding
    DisposableEffect(voiceManager, continuousMode) {
        voiceManager.onSpeechFinishedListener = { fullText ->
            if (fullText.isNotBlank()) {
                viewModel.submitPrompt(fullText, voiceManager, isAvatarMode = true)
            }
        }
        voiceManager.onSpeechCompletedListener = {
            if (continuousMode && !viewModel.isProcessing.value) {
                coroutineScope.launch {
                    delay(500)
                    if (continuousMode && !viewModel.isProcessing.value && !voiceManager.isListening.value) {
                        voiceManager.startListening(inactivityTimeoutMillis = 8000L)
                    }
                }
            }
        }
        onDispose {
            voiceManager.onSpeechFinishedListener = null
            voiceManager.onSpeechCompletedListener = null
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
            .padding(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // TOP BAR: Engine Pill & Controls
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
                    tonalElevation = 2.dp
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
                                    when (engineMode) {
                                        AvatarEngineMode.CLAUDE_ONLY -> Color(0xFF00FF7F)
                                        AvatarEngineMode.OLLAMA_ONLY -> Color(0xFF7C4DFF)
                                        AvatarEngineMode.AUTO -> if (activeAgent == "Claude") Color(0xFF00FF7F) else Color(0xFF00E5FF)
                                    }
                                )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isProcessing) "⚡ Routing: $activeAgent" else when (engineMode) {
                                AvatarEngineMode.AUTO -> "✨ Auto-Brain (Ollama & Claude)"
                                AvatarEngineMode.OLLAMA_ONLY -> "💬 Ollama Mode"
                                AvatarEngineMode.CLAUDE_ONLY -> "⚡ Claude Code Mode"
                            },
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            continuousMode = !continuousMode
                            voiceManager.isContinuousModeEnabled = continuousMode
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Hearing,
                            contentDescription = "Hands-free Mode",
                            tint = if (continuousMode) Color(0xFF00E5FF) else Color(0x66FFFFFF)
                        )
                    }
                    IconButton(
                        onClick = { showSettingsDialog = true }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = Color.White
                        )
                    }
                }
            }

            // ENGINE SELECTOR: Default is Auto (Both engines), user can select Claude or Ollama
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                Surface(
                    color = Color(0x1AFFFFFF),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, Color(0x22FFFFFF))
                ) {
                    Row(
                        modifier = Modifier.padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Option 1: Auto (Both) - DEFAULT
                        EngineChip(
                            label = "✨ Auto (Both)",
                            isSelected = engineMode == AvatarEngineMode.AUTO,
                            activeColor = Color(0xFF7C4DFF),
                            onClick = { viewModel.setAvatarEngineMode(AvatarEngineMode.AUTO) }
                        )

                        Spacer(modifier = Modifier.width(4.dp))

                        // Option 2: Ollama Only
                        EngineChip(
                            label = "💬 Ollama",
                            isSelected = engineMode == AvatarEngineMode.OLLAMA_ONLY,
                            activeColor = Color(0xFF3D5AFE),
                            onClick = { viewModel.setAvatarEngineMode(AvatarEngineMode.OLLAMA_ONLY) }
                        )

                        Spacer(modifier = Modifier.width(4.dp))

                        // Option 3: Claude Code Only
                        EngineChip(
                            label = "⚡ Claude Code",
                            isSelected = engineMode == AvatarEngineMode.CLAUDE_ONLY,
                            activeColor = Color(0xFF00C853),
                            onClick = { viewModel.setAvatarEngineMode(AvatarEngineMode.CLAUDE_ONLY) }
                        )
                    }
                }
            }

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

            Spacer(modifier = Modifier.height(10.dp))

            // The Glowing AI Avatar Orb
            Box(
                modifier = Modifier
                    .size(200.dp)
                    .clickable {
                        if (isProcessing || isSpeaking) {
                            viewModel.cancelCurrentTask(voiceManager)
                        } else if (isListening) {
                            voiceManager.finishListeningSession()
                        } else {
                            voiceManager.startListening(inactivityTimeoutMillis = 8000L)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                FuturisticAvatarOrb(
                    state = effectiveState,
                    rmsLevel = rmsLevel
                )
            }

            // State Title
            Text(
                text = when {
                    effectiveState == AvatarVisualState.LISTENING -> {
                        if (spokenText.isBlank()) "Listening... (Speak to reply • 8s timeout)"
                        else "Listening... (Will auto-send when done speaking)"
                    }
                    effectiveState == AvatarVisualState.THINKING -> thinkingStatus.ifBlank { "Consulting AI Engine..." }
                    effectiveState == AvatarVisualState.SPEAKING -> "Speaking ($activeAgent)..."
                    else -> "Tap orb or speak to interact"
                },
                color = when {
                    effectiveState == AvatarVisualState.LISTENING -> Color(0xFFFF5252)
                    effectiveState == AvatarVisualState.THINKING -> Color(0xFF00E5FF)
                    effectiveState == AvatarVisualState.SPEAKING -> Color(0xFF00FF7F)
                    else -> Color(0xAAFFFFFF)
                },
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Holographic Speech Bubble Card (Always clean, no raw errors)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 60.dp, max = 160.dp)
                    .padding(horizontal = 8.dp),
                shape = RoundedCornerShape(20.dp),
                color = Color(0x22FFFFFF),
                border = BorderStroke(
                    width = 1.dp,
                    color = Color(0x33FFFFFF)
                )
            ) {
                Column(
                    modifier = Modifier
                        .padding(14.dp)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (spokenText.isNotBlank() && isListening) {
                        Text(
                            text = "\"$spokenText\"",
                            color = Color(0xFF00E5FF),
                            fontSize = 14.sp,
                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    Text(
                        text = lastSpokenText,
                        color = Color.White,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        textAlign = TextAlign.Center,
                        fontFamily = if (activeAgent == "Claude") FontFamily.Monospace else FontFamily.Default
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Action Button: Stop if processing, Mic if idle, Stop Listening & Send if listening
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                if (isProcessing || isSpeaking) {
                    Button(
                        onClick = { viewModel.cancelCurrentTask(voiceManager) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F)),
                        shape = RoundedCornerShape(28.dp),
                        modifier = Modifier
                            .height(52.dp)
                            .shadow(8.dp, CircleShape)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = "Stop", tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Stop / Cancel", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                } else if (isListening) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { voiceManager.finishListeningSession() },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F)),
                            shape = RoundedCornerShape(28.dp),
                            modifier = Modifier
                                .height(52.dp)
                                .shadow(8.dp, CircleShape)
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = "Stop Listening", tint = Color.White)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Stop Listening", color = Color.White, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = { voiceManager.stopListening() },
                            shape = RoundedCornerShape(28.dp),
                            modifier = Modifier.height(52.dp),
                            border = BorderStroke(1.dp, Color(0x66FFFFFF))
                        ) {
                            Text("Cancel", color = Color.White)
                        }
                    }
                } else {
                    Button(
                        onClick = { voiceManager.startListening(inactivityTimeoutMillis = 8000L) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6200EE)),
                        shape = RoundedCornerShape(28.dp),
                        modifier = Modifier
                            .height(52.dp)
                            .shadow(8.dp, CircleShape)
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = "Voice", tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Tap to Speak",
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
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
}

@Composable
private fun EngineChip(
    label: String,
    isSelected: Boolean,
    activeColor: Color,
    onClick: () -> Unit
) {
    Surface(
        color = if (isSelected) activeColor else Color.Transparent,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
            color = if (isSelected) Color.White else Color(0xAAFFFFFF),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

/**
 * High-tech animated AI energy orb rendered with Jetpack Compose Canvas.
 */
@Composable
fun FuturisticAvatarOrb(
    state: AvatarVisualState,
    rmsLevel: Float
) {
    val infiniteTransition = rememberInfiniteTransition(label = "orb")

    // Continuous smooth rotation for orbital rings
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    // Breathing pulse for idle & thinking states
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    // Dynamic color transition based on state
    val targetPrimaryColor = when (state) {
        AvatarVisualState.LISTENING -> Color(0xFFFF5252)
        AvatarVisualState.THINKING -> Color(0xFF00E5FF)
        AvatarVisualState.SPEAKING -> Color(0xFF00FF7F)
        AvatarVisualState.IDLE -> Color(0xFF7C4DFF)
    }

    val animatedColor by animateColorAsState(
        targetValue = targetPrimaryColor,
        animationSpec = tween(500),
        label = "orbColor"
    )

    val coreRadiusMultiplier = when (state) {
        AvatarVisualState.LISTENING -> 1.0f + (rmsLevel * 0.45f)
        AvatarVisualState.SPEAKING -> 1.0f + (pulse * 0.12f)
        AvatarVisualState.THINKING -> pulse
        AvatarVisualState.IDLE -> pulse * 0.98f
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val baseRadius = size.minDimension / 3.4f
        val coreRadius = baseRadius * coreRadiusMultiplier

        // Outermost Audio Ripple Ring (Listening only)
        if (state == AvatarVisualState.LISTENING) {
            val rippleRadius = baseRadius * (1.25f + rmsLevel * 0.65f)
            drawCircle(
                color = animatedColor.copy(alpha = 0.25f),
                radius = rippleRadius,
                center = center,
                style = Stroke(width = 3.dp.toPx())
            )
        }

        // Concentric Orbital Rings
        for (i in 1..3) {
            val ringRadius = baseRadius + (i * 16.dp.toPx())
            drawCircle(
                color = animatedColor.copy(alpha = 0.18f / i),
                radius = ringRadius,
                center = center,
                style = Stroke(width = (2.5f - i * 0.5f).dp.toPx())
            )
        }

        // Orbiting Particle 1
        val rad1 = Math.toRadians((rotation * 1.5).toDouble())
        val orbitDist1 = baseRadius + 24.dp.toPx()
        val moon1 = Offset(
            x = center.x + (orbitDist1 * cos(rad1)).toFloat(),
            y = center.y + (orbitDist1 * sin(rad1)).toFloat()
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.85f),
            radius = 4.dp.toPx(),
            center = moon1
        )

        // Orbiting Particle 2 (counter-rotation)
        val rad2 = Math.toRadians((-rotation).toDouble())
        val orbitDist2 = baseRadius + 38.dp.toPx()
        val moon2 = Offset(
            x = center.x + (orbitDist2 * cos(rad2)).toFloat(),
            y = center.y + (orbitDist2 * sin(rad2)).toFloat()
        )
        drawCircle(
            color = animatedColor.copy(alpha = 0.7f),
            radius = 3.dp.toPx(),
            center = moon2
        )

        // Soft Outer Glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    animatedColor.copy(alpha = 0.55f),
                    animatedColor.copy(alpha = 0.15f),
                    Color.Transparent
                ),
                center = center,
                radius = coreRadius * 1.6f
            ),
            radius = coreRadius * 1.6f,
            center = center
        )

        // High-Tech Energy Orb Core
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.95f),
                    animatedColor,
                    animatedColor.copy(alpha = 0.8f)
                ),
                center = Offset(center.x - coreRadius * 0.25f, center.y - coreRadius * 0.25f),
                radius = coreRadius
            ),
            radius = coreRadius,
            center = center
        )

        // Inner Specular Flare / Hologram Ring
        drawCircle(
            color = Color.White.copy(alpha = 0.45f),
            radius = coreRadius * 0.35f,
            center = Offset(center.x - coreRadius * 0.2f, center.y - coreRadius * 0.2f)
        )
    }
}
