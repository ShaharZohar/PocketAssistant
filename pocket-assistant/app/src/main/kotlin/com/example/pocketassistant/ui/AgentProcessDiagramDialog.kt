package com.example.pocketassistant.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.pocketassistant.data.SystemProcessesResponse
import kotlinx.coroutines.delay

@Composable
fun AgentProcessDiagramDialog(
    systemProcesses: SystemProcessesResponse?,
    isExecuting: Boolean,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    // Auto-polling effect while dialog is open
    LaunchedEffect(Unit) {
        while (true) {
            onRefresh()
            delay(2500)
        }
    }

    // Pulse animation for active execution connections
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF100D24),
            border = BorderStroke(1.2.dp, Color(0xFF00E5FF).copy(alpha = 0.4f)),
            tonalElevation = 12.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp)
            ) {
                // Header with live pulsing status
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(if (isExecuting) Color(0xFF00E5FF) else Color(0xFF00FF7F))
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                "⚡ Live Agent Process Map",
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                color = Color.White
                            )
                            Text(
                                if (isExecuting) "Active Execution • Real-time Topology" else "All Daemons Online • Standby",
                                fontSize = 11.sp,
                                color = if (isExecuting) Color(0xFF00E5FF) else Color(0xAAFFFFFF)
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = Color.White)
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = Color(0x22FFFFFF))
                Spacer(modifier = Modifier.height(12.dp))

                // Scrollable Content
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    // SECTION 1: INTERACTIVE LINKED-NODE FLOW DIAGRAM
                    Text(
                        "🔗 Dynamic Connection Topology",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00E5FF)
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Surface(
                        color = Color(0x1F000000),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, Color(0x2AFFFFFF)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Node 1: Mobile App
                            DiagramNodeCard(
                                icon = "📱",
                                label = "PocketAssistant",
                                subLabel = "Client UI",
                                status = "Connected",
                                isActive = true,
                                activeColor = Color(0xFF7C4DFF)
                            )

                            // Animated Connection Link
                            DiagramConnectionLink(isActive = true, pulseAlpha = pulseAlpha)

                            // Node 2: Relay Gateway
                            DiagramNodeCard(
                                icon = "🌐",
                                label = "Relay Gateway",
                                subLabel = "Port :8765",
                                status = "Online",
                                isActive = true,
                                activeColor = Color(0xFF00E5FF)
                            )

                            // Animated Connection Link
                            DiagramConnectionLink(isActive = isExecuting, pulseAlpha = pulseAlpha)

                            // Node 3: Claude Code Agent
                            DiagramNodeCard(
                                icon = "⚡",
                                label = "Claude Code",
                                subLabel = "Agentic CLI",
                                status = if (isExecuting) "Executing" else "Ready",
                                isActive = isExecuting,
                                activeColor = Color(0xFF00E5FF)
                            )

                            // Animated Connection Link
                            DiagramConnectionLink(isActive = isExecuting, pulseAlpha = pulseAlpha)

                            // Node 4: LiteLLM Router
                            DiagramNodeCard(
                                icon = "🔄",
                                label = "LiteLLM Router",
                                subLabel = "Port :4000",
                                status = "Bridging",
                                isActive = isExecuting,
                                activeColor = Color(0xFFFFB300)
                            )

                            // Animated Connection Link
                            DiagramConnectionLink(isActive = isExecuting, pulseAlpha = pulseAlpha)

                            // Node 5: Ollama Engine
                            DiagramNodeCard(
                                icon = "🧠",
                                label = "Ollama Engine",
                                subLabel = "gemma4:31b",
                                status = if (isExecuting) "Generating" else "Standby",
                                isActive = isExecuting,
                                activeColor = Color(0xFF00FF7F)
                            )

                            // Animated Connection Link
                            DiagramConnectionLink(isActive = true, pulseAlpha = pulseAlpha)

                            // Node 6: hybrid-workspace
                            DiagramNodeCard(
                                icon = "📂",
                                label = "Workspace FS",
                                subLabel = "hybrid-workspace",
                                status = "Secured",
                                isActive = true,
                                activeColor = Color(0xFF64B5F6)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // SECTION 2: LIVE EXECUTION HUD (when running)
                    val activeTask = systemProcesses?.active_task
                    if (isExecuting || activeTask?.is_running == true) {
                        Surface(
                            color = Color(0x3300E5FF),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.2.dp, Color(0xFF00E5FF).copy(alpha = pulseAlpha)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("⚡", fontSize = 14.sp)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            "Active Task: ${activeTask?.active_tool ?: "Claude Code"}",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = Color.White
                                        )
                                    }
                                    Text(
                                        "${activeTask?.elapsed_seconds ?: 0}s elapsed",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF00E5FF)
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = activeTask?.active_step?.ifBlank { "Executing investigation and code synthesis..." } ?: "Running...",
                                    fontSize = 12.sp,
                                    color = Color(0xEEFFFFFF),
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    // SECTION 3: STRICT WORKSPACE PERMISSIONS & SANDBOX
                    Text(
                        "🔒 File System Sandbox & Permissions",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00FF7F)
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    Surface(
                        color = Color(0x1F000000),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0x3300FF7F)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Allowed Scope:", fontSize = 11.5.sp, color = Color(0xAAFFFFFF))
                                Surface(
                                    color = Color(0x3300FF7F),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        "hybrid-workspace only",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF00FF7F),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "Claude Code has strict permissions to open, read, edit, and create folders/files within hybrid-workspace ONLY. All operations outside this root are blocked.",
                                fontSize = 11.5.sp,
                                color = Color(0xDDFFFFFF)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // SECTION 4: RUNNING SYSTEM PROCESSES & DAEMONS
                    Text(
                        "🖥️ Running Daemons & Services",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    val processes = systemProcesses?.processes ?: listOf(
                        com.example.pocketassistant.data.ProcessItem("relay", "Claude Relay Gateway", 8765, "running", "gateway", scope = "LAN/Tailscale :8765"),
                        com.example.pocketassistant.data.ProcessItem("litellm", "LiteLLM Router", 4000, "running", "router", scope = "Anthropic -> Ollama Bridge"),
                        com.example.pocketassistant.data.ProcessItem("ollama", "Ollama LLM Engine", 11434, "running", "llm", scope = "gemma4:31b (Offline)"),
                        com.example.pocketassistant.data.ProcessItem("claude", "Claude Code CLI Agent", null, if (isExecuting) "busy" else "standby", "agent", scope = "hybrid-workspace only")
                    )

                    processes.forEach { proc ->
                        Surface(
                            color = Color(0x1F000000),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0x1AFFFFFF)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val icon = when (proc.type) {
                                        "gateway" -> "🌐"
                                        "router" -> "🔄"
                                        "llm" -> "🧠"
                                        "agent" -> "⚡"
                                        else -> "⚙️"
                                    }
                                    Text(icon, fontSize = 14.sp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            proc.name,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.5.sp,
                                            color = Color.White
                                        )
                                        Text(
                                            proc.scope ?: "Local process",
                                            fontSize = 10.5.sp,
                                            color = Color(0x88FFFFFF)
                                        )
                                    }
                                }

                                Surface(
                                    color = if (proc.status == "running" || proc.status == "busy") Color(0x3300FF7F) else Color(0x22FFFFFF),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        proc.status.uppercase(),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (proc.status == "running" || proc.status == "busy") Color(0xFF00FF7F) else Color(0xAAFFFFFF),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // SECTION 5: AVAILABLE AGENT SKILLS
                    Text(
                        "🧩 Agent Skills & Tools",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    val skills = systemProcesses?.skills ?: listOf(
                        com.example.pocketassistant.data.SkillItem("fs", "Workspace File System", "ready", "hybrid-workspace only"),
                        com.example.pocketassistant.data.SkillItem("bash", "Terminal Command Runner", "ready", "Sandboxed CLI Shell"),
                        com.example.pocketassistant.data.SkillItem("mcp", "Ollama MCP Subtask Protocol", "ready", "Local Models Subagent")
                    )

                    skills.forEach { skill ->
                        Surface(
                            color = Color(0x1F000000),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0x1AFFFFFF)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("⚡", fontSize = 13.sp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(skill.name, fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Medium)
                                        Text(skill.scope ?: "Integrated skill", fontSize = 10.sp, color = Color(0x88FFFFFF))
                                    }
                                }
                                Surface(
                                    color = Color(0x2A7C4DFF),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        skill.status.uppercase(),
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF00E5FF),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C4DFF))
                ) {
                    Text("Close Process Map", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun DiagramNodeCard(
    icon: String,
    label: String,
    subLabel: String,
    status: String,
    isActive: Boolean,
    activeColor: Color
) {
    Surface(
        color = if (isActive) activeColor.copy(alpha = 0.15f) else Color(0x1AFFFFFF),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.2.dp,
            if (isActive) activeColor.copy(alpha = 0.7f) else Color(0x22FFFFFF)
        ),
        modifier = Modifier.width(108.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(icon, fontSize = 20.sp)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                label,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1
            )
            Text(
                subLabel,
                fontSize = 9.5.sp,
                color = Color(0x99FFFFFF),
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                color = if (isActive) activeColor else Color(0x33FFFFFF),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    status,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                )
            }
        }
    }
}

@Composable
fun DiagramConnectionLink(
    isActive: Boolean,
    pulseAlpha: Float
) {
    Box(
        modifier = Modifier.width(26.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(width = 26.dp, height = 12.dp)) {
            val color = if (isActive) Color(0xFF00E5FF).copy(alpha = pulseAlpha) else Color(0x33FFFFFF)
            drawLine(
                color = color,
                start = Offset(0f, size.height / 2),
                end = Offset(size.width, size.height / 2),
                strokeWidth = if (isActive) 3.dp.toPx() else 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )
            // Arrowhead
            drawLine(
                color = color,
                start = Offset(size.width - 6.dp.toPx(), size.height / 2 - 4.dp.toPx()),
                end = Offset(size.width, size.height / 2),
                strokeWidth = if (isActive) 3.dp.toPx() else 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = color,
                start = Offset(size.width - 6.dp.toPx(), size.height / 2 + 4.dp.toPx()),
                end = Offset(size.width, size.height / 2),
                strokeWidth = if (isActive) 3.dp.toPx() else 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

