package com.example.pocketassistant.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pocketassistant.data.ClaudeControllerConfig

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClaudeControllerDialog(
    config: ClaudeControllerConfig,
    onUpdateConfig: (ClaudeControllerConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var tempModel by remember(config.model) { mutableStateOf(config.model) }
    var tempModelShort by remember(config.modelShortName) { mutableStateOf(config.modelShortName) }
    var tempPermMode by remember(config.permissionMode) { mutableStateOf(config.permissionMode) }
    var tempSkipPerms by remember(config.dangerouslySkipPermissions) { mutableStateOf(config.dangerouslySkipPermissions) }
    var tempThinkingTokens by remember(config.thinkingTokens) { mutableIntStateOf(config.thinkingTokens) }
    var tempContinueSession by remember(config.continueSession) { mutableStateOf(config.continueSession) }
    var tempRolePresetId by remember(config.rolePresetId) { mutableStateOf(config.rolePresetId) }
    var tempRolePresetName by remember(config.rolePresetName) { mutableStateOf(config.rolePresetName) }
    var tempCustomPrompt by remember(config.customSystemPrompt) { mutableStateOf(config.customSystemPrompt) }
    var tempWorkspaceSubpath by remember(config.targetWorkspaceSubpath) { mutableStateOf(config.targetWorkspaceSubpath) }
    var tempOpenTerminal by remember(config.openTerminalWindow) { mutableStateOf(config.openTerminalWindow) }

    fun applyChanges() {
        onUpdateConfig(
            config.copy(
                model = tempModel,
                modelShortName = tempModelShort,
                permissionMode = tempPermMode,
                dangerouslySkipPermissions = tempSkipPerms,
                thinkingTokens = tempThinkingTokens,
                continueSession = tempContinueSession,
                rolePresetId = tempRolePresetId,
                rolePresetName = tempRolePresetName,
                customSystemPrompt = tempCustomPrompt,
                targetWorkspaceSubpath = tempWorkspaceSubpath,
                openTerminalWindow = tempOpenTerminal
            )
        )
    }

    AlertDialog(
        onDismissRequest = {
            applyChanges()
            onDismiss()
        },
        containerColor = Color(0xFF0A1412),
        shape = RoundedCornerShape(8.dp),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(0x3300FF7F)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Terminal,
                            contentDescription = "Claude CLI",
                            tint = Color(0xFF00FF7F),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            "Claude CLI Controller",
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontSize = 17.sp
                        )
                        Text(
                            "Out-of-Office Mobile Control Deck",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xAA00FF7F),
                            fontSize = 11.sp
                        )
                    }
                }
                IconButton(
                    onClick = {
                        applyChanges()
                        onDismiss()
                    },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = Color(0xAAFFFFFF),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // Section 1: Model Selection
                SectionTitle("⚡ Engine & Model Selection")
                Spacer(modifier = Modifier.height(6.dp))

                val availableModels = listOf(
                    Triple("claude-3-7-sonnet-20250219", "3.7 Sonnet", "Flagship Hybrid/Reasoning"),
                    Triple("claude-3-5-sonnet-20241022", "3.5 Sonnet", "High Speed & Coding Precision"),
                    Triple("claude-3-5-haiku-20241022", "3.5 Haiku", "Fast Lightweight Subtasks"),
                    Triple("qwen2.5:7b", "Qwen 2.5 7B", "100% Offline Local Model"),
                    Triple("gemma4:31b", "Gemma 4 31B", "Deep Offline Local Reasoning")
                )

                availableModels.forEach { (modelId, shortName, desc) ->
                    val isSelected = tempModel == modelId
                    Surface(
                        color = if (isSelected) Color(0xFF142B24) else Color(0x1AFFFFFF),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) Color(0xFF00FF7F) else Color(0x22FFFFFF)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clickable {
                                tempModel = modelId
                                tempModelShort = shortName
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = shortName,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 13.5.sp,
                                    color = if (isSelected) Color(0xFF00FF7F) else Color.White
                                )
                                Text(
                                    text = desc,
                                    fontSize = 10.5.sp,
                                    color = Color(0x88FFFFFF),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = Color(0xFF00FF7F),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = Color(0x2200FF7F))
                Spacer(modifier = Modifier.height(10.dp))

                // Section 2: Autonomy & Permission Mode
                SectionTitle("🛡️ Autonomy & Permission Mode")
                Spacer(modifier = Modifier.height(6.dp))

                val permModes = listOf(
                    Triple("bypassPermissions", "Full Autonomous (Out-of-Office)", "Auto-approves terminal bash & edits without blocking"),
                    Triple("acceptNonDestructive", "Safe Read-Only", "Auto-approves read queries; halts before destructive writes"),
                    Triple("planOnly", "Plan & Architecture Only", "Generates plan & designs without applying code changes")
                )

                permModes.forEach { (modeId, label, desc) ->
                    val isSelected = tempPermMode == modeId
                    Surface(
                        color = if (isSelected) Color(0xFF142B24) else Color(0x1AFFFFFF),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) Color(0xFF00FF7F) else Color(0x22FFFFFF)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clickable {
                                tempPermMode = modeId
                                tempSkipPerms = (modeId == "bypassPermissions")
                            }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = label,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 13.sp,
                                    color = if (isSelected) Color(0xFF00FF7F) else Color.White
                                )
                                if (isSelected) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = "Active",
                                        tint = Color(0xFF00FF7F),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Text(
                                text = desc,
                                fontSize = 10.5.sp,
                                color = Color(0x88FFFFFF)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = Color(0x2200FF7F))
                Spacer(modifier = Modifier.height(10.dp))

                // Section 3: Extended Reasoning / Thinking Budget
                SectionTitle("💭 Extended Thinking Budget")
                Spacer(modifier = Modifier.height(6.dp))

                val thinkingPresetsRow1 = listOf(
                    Pair(0, "Off (0)"),
                    Pair(2048, "2K Fast"),
                    Pair(8000, "8K Deep")
                )
                val thinkingPresetsRow2 = listOf(
                    Pair(16000, "16K Ultra"),
                    Pair(32000, "32K Max")
                )

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        thinkingPresetsRow1.forEach { (tokens, label) ->
                            val isSelected = tempThinkingTokens == tokens
                            Surface(
                                color = if (isSelected) Color(0xFF00FF7F) else Color(0xFF142B24),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) Color(0xFF00FF7F) else Color(0x3300FF7F)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { tempThinkingTokens = tokens }
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color(0xFF0A1412) else Color(0xFFC0E0D8)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        thinkingPresetsRow2.forEach { (tokens, label) ->
                            val isSelected = tempThinkingTokens == tokens
                            Surface(
                                color = if (isSelected) Color(0xFF00FF7F) else Color(0xFF142B24),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) Color(0xFF00FF7F) else Color(0x3300FF7F)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { tempThinkingTokens = tokens }
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color(0xFF0A1412) else Color(0xFFC0E0D8)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (tempThinkingTokens == 0) "Thinking budget off (faster execution)" else "Claude will reason up to $tempThinkingTokens tokens before responding",
                    fontSize = 10.5.sp,
                    color = Color(0x8880CBC4),
                    fontFamily = FontFamily.Monospace
                )

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = Color(0x2200FF7F))
                Spacer(modifier = Modifier.height(10.dp))

                // Section 4: Session Continuity (-c / --continue)
                SectionTitle("🔁 Session Continuity")
                Spacer(modifier = Modifier.height(6.dp))

                Surface(
                    color = Color(0x1AFFFFFF),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, Color(0x22FFFFFF)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Continue Active Session (-c)",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = Color.White
                            )
                            Text(
                                "Maintains conversation history and context between turns",
                                fontSize = 10.5.sp,
                                color = Color(0x88FFFFFF)
                            )
                        }
                        Switch(
                            checked = tempContinueSession,
                            onCheckedChange = { tempContinueSession = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF00FF7F),
                                checkedTrackColor = Color(0xFF142B24),
                                uncheckedThumbColor = Color.White,
                                uncheckedTrackColor = Color(0x33FFFFFF)
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Surface(
                    color = Color(0x1AFFFFFF),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, Color(0x22FFFFFF)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Live Laptop Terminal (macOS)",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = Color.White
                            )
                            Text(
                                "Opens macOS Terminal window to view background execution",
                                fontSize = 10.5.sp,
                                color = Color(0x88FFFFFF)
                            )
                        }
                        Switch(
                            checked = tempOpenTerminal,
                            onCheckedChange = { tempOpenTerminal = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF00FF7F),
                                checkedTrackColor = Color(0xFF142B24),
                                uncheckedThumbColor = Color.White,
                                uncheckedTrackColor = Color(0x33FFFFFF)
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = Color(0x2200FF7F))
                Spacer(modifier = Modifier.height(10.dp))

                // Section 5: Task Specialization & Role Preset
                SectionTitle("🎯 Specialization Preset (--append-system-prompt)")
                Spacer(modifier = Modifier.height(6.dp))

                val rolePresets = listOf(
                    Pair("clean_cli", "⚡ Clean CLI (Scratch)"),
                    Pair("full_dev", "💻 Full Stack Dev"),
                    Pair("tdd_tester", "🧪 TDD & Unit Testing"),
                    Pair("bug_fixer", "🐛 Bug Fixer & Debugger"),
                    Pair("code_reviewer", "🛡️ Code Review & Audit"),
                    Pair("architect", "📐 System Architect"),
                    Pair("custom", "✏️ Custom Persona")
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    rolePresets.chunked(2).forEach { rowPair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowPair.forEach { (presetId, label) ->
                                val isSelected = tempRolePresetId == presetId
                                Surface(
                                    color = if (isSelected) Color(0xFF142B24) else Color(0x1AFFFFFF),
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) Color(0xFF00FF7F) else Color(0x22FFFFFF)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            tempRolePresetId = presetId
                                            tempRolePresetName = label
                                        }
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) Color(0xFF00FF7F) else Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                                    )
                                }
                            }
                            if (rowPair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                if (tempRolePresetId == "custom") {
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = tempCustomPrompt,
                        onValueChange = { tempCustomPrompt = it },
                        label = { Text("Custom System Instructions", fontSize = 11.sp) },
                        placeholder = { Text("e.g. Focus on memory optimization...", fontSize = 11.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF00FF7F),
                            unfocusedBorderColor = Color(0x44FFFFFF),
                            focusedLabelColor = Color(0xFF00FF7F)
                        ),
                        maxLines = 3
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = Color(0x2200FF7F))
                Spacer(modifier = Modifier.height(10.dp))

                // Section 6: Target Subdirectory
                SectionTitle("📁 Working Directory Scope")
                Spacer(modifier = Modifier.height(6.dp))

                val subpaths = listOf(
                    Pair("", "Root (hybrid-workspace)"),
                    Pair("pocket-assistant", "pocket-assistant (Android)"),
                    Pair("scripts", "scripts (Backend/Tools)")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    subpaths.forEach { (subpath, label) ->
                        val isSelected = tempWorkspaceSubpath == subpath
                        Surface(
                            color = if (isSelected) Color(0xFF142B24) else Color(0x1AFFFFFF),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) Color(0xFF00FF7F) else Color(0x22FFFFFF)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { tempWorkspaceSubpath = subpath }
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 10.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) Color(0xFF00FF7F) else Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    applyChanges()
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF00FF7F),
                    contentColor = Color(0xFF0A1412)
                ),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text("Apply & Save", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = Color(0xFF00FF7F),
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp
    )
}

