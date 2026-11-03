package com.example.pocketassistant.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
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

    var continuousMode by remember { mutableStateOf(voiceManager.isContinuousModeEnabled) }
    var showSettingsDialog by remember { mutableStateOf(false) }

    // Synchronize visual state with voice manager
    val effectiveState = when {
        isSpeaking -> AvatarVisualState.SPEAKING
        isProcessing -> AvatarVisualState.THINKING
        isListening -> AvatarVisualState.LISTENING
        else -> AvatarVisualState.IDLE
    }

    // Auto-submit when user finishes speaking
    LaunchedEffect(isListening, spokenText) {
        if (!isListening && spokenText.isNotBlank()) {
            viewModel.submitPrompt(spokenText, voiceManager, isAvatarMode = true)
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
            .padding(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Bar with Engine Pill & Hands-Free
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
                                .background(if (activeAgent == "Claude") Color(0xFF00FF7F) else Color(0xFF7C4DFF))
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isProcessing) "⚡ Routing: $activeAgent" else "✨ Auto-Brain: Ollama & Claude",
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

            Spacer(modifier = Modifier.height(24.dp))

            // The Glowing AI Avatar Orb
            Box(
                modifier = Modifier
                    .size(240.dp)
                    .clickable {
                        if (isProcessing || isSpeaking) {
                            viewModel.cancelCurrentTask(voiceManager)
                        } else if (isListening) {
                            voiceManager.stopListening()
                        } else {
                            voiceManager.startListening()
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
                text = when (effectiveState) {
                    AvatarVisualState.LISTENING -> "Listening to you..."
                    AvatarVisualState.THINKING -> thinkingStatus.ifBlank { "Consulting AI Engine..." }
                    AvatarVisualState.SPEAKING -> "Speaking ($activeAgent)..."
                    AvatarVisualState.IDLE -> "Tap orb or speak to interact"
                },
                color = when (effectiveState) {
                    AvatarVisualState.LISTENING -> Color(0xFFFF5252)
                    AvatarVisualState.THINKING -> Color(0xFF00E5FF)
                    AvatarVisualState.SPEAKING -> Color(0xFF00FF7F)
                    AvatarVisualState.IDLE -> Color(0xAAFFFFFF)
                },
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 16.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Holographic Speech Bubble Card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                shape = RoundedCornerShape(20.dp),
                color = Color(0x22FFFFFF),
                border = androidx.compose.foundation.BorderStroke(
                    width = 1.dp,
                    color = Color(0x33FFFFFF)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (spokenText.isNotBlank() && isListening) {
                        Text(
                            text = "\"$spokenText\"",
                            color = Color(0xFFE0E0E0),
                            fontSize = 15.sp,
                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    Text(
                        text = lastSpokenText,
                        color = Color.White,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        textAlign = TextAlign.Center,
                        fontFamily = if (activeAgent == "Claude") FontFamily.Monospace else FontFamily.Default
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Action Button: Stop if processing, Mic if idle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                if (isProcessing || isSpeaking) {
                    Button(
                        onClick = { viewModel.cancelCurrentTask(voiceManager) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F)),
                        shape = RoundedCornerShape(28.dp),
                        modifier = Modifier
                            .height(56.dp)
                            .shadow(8.dp, CircleShape)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = "Stop", tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Stop / Cancel", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = {
                            if (isListening) {
                                voiceManager.stopListening()
                            } else {
                                voiceManager.startListening()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isListening) Color(0xFFFF5252) else Color(0xFF6200EE)
                        ),
                        shape = RoundedCornerShape(28.dp),
                        modifier = Modifier
                            .height(56.dp)
                            .shadow(8.dp, CircleShape)
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = "Voice", tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (isListening) "Listening..." else "Tap to Speak",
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
            animation = tween(4000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    // Gentle breathing pulse
    val breathScale by infiniteTransition.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath"
    )

    // Dynamic orb colors based on state
    val coreColor1 by animateColorAsState(
        targetValue = when (state) {
            AvatarVisualState.LISTENING -> Color(0xFFFF1744)
            AvatarVisualState.THINKING -> Color(0xFF00E5FF)
            AvatarVisualState.SPEAKING -> Color(0xFF00E676)
            AvatarVisualState.IDLE -> Color(0xFF7C4DFF)
        },
        label = "color1"
    )

    val coreColor2 by animateColorAsState(
        targetValue = when (state) {
            AvatarVisualState.LISTENING -> Color(0xFFFF8A80)
            AvatarVisualState.THINKING -> Color(0xFF80D8FF)
            AvatarVisualState.SPEAKING -> Color(0xFFB9F6CA)
            AvatarVisualState.IDLE -> Color(0xFFB388FF)
        },
        label = "color2"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val center = Offset(size.width / 2, size.height / 2)
        val baseRadius = size.width / 3.2f

        // 1. Audio-reactive outer aura
        val reactiveRadius = if (state == AvatarVisualState.LISTENING) {
            baseRadius * (1f + (rmsLevel * 0.7f))
        } else if (state == AvatarVisualState.SPEAKING) {
            baseRadius * breathScale * 1.25f
        } else {
            baseRadius * breathScale
        }

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(coreColor1.copy(alpha = 0.45f), Color.Transparent),
                center = center,
                radius = reactiveRadius * 1.4f
            ),
            center = center,
            radius = reactiveRadius * 1.4f
        )

        // 2. Orbital Sci-Fi Rings
        val ringCount = 3
        for (i in 0 until ringCount) {
            val ringRadius = baseRadius * (1.1f + i * 0.15f)
            val angleOffset = Math.toRadians((rotation * (if (i % 2 == 0) 1 else -1) + (i * 60)).toDouble())

            drawCircle(
                color = coreColor2.copy(alpha = 0.35f - (i * 0.08f)),
                center = center,
                radius = ringRadius,
                style = Stroke(width = 2.dp.toPx())
            )

            // Orbiting particle beads
            val particleX = center.x + ringRadius * cos(angleOffset).toFloat()
            val particleY = center.y + ringRadius * sin(angleOffset).toFloat()
            drawCircle(
                color = coreColor2,
                center = Offset(particleX, particleY),
                radius = 4.dp.toPx()
            )
        }

        // 3. Central Luminous Core
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(coreColor2, coreColor1),
                center = center,
                radius = baseRadius
            ),
            center = center,
            radius = baseRadius * breathScale
        )

        // 4. Inner Energy Glimmer
        drawCircle(
            color = Color.White.copy(alpha = 0.4f),
            center = Offset(center.x - baseRadius * 0.25f, center.y - baseRadius * 0.25f),
            radius = baseRadius * 0.3f
        )
    }
}

