package com.example.pocketassistant.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun EngineChip(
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

@Composable
fun EngineSelectorTabs(
    currentMode: AssistantMode,
    onSelectMode: (AssistantMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color(0x1AFFFFFF),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, Color(0x22FFFFFF)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EngineChip(
                label = "💬 Chat",
                isSelected = currentMode == AssistantMode.OLLAMA_CHAT,
                activeColor = Color(0xFF7C4DFF),
                onClick = { onSelectMode(AssistantMode.OLLAMA_CHAT) }
            )

            Spacer(modifier = Modifier.width(6.dp))

            EngineChip(
                label = "⚡ Claude Code",
                isSelected = currentMode == AssistantMode.CLAUDE_CODE,
                activeColor = Color(0xFF00E5FF),
                onClick = { onSelectMode(AssistantMode.CLAUDE_CODE) }
            )
        }
    }
}

@Composable
fun ModelSelectorDropdown(
    selectedModel: String,
    availableModels: List<String>,
    isSyncing: Boolean,
    onSelectModel: (String) -> Unit,
    onSync: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        var expandedModelMenu by remember { mutableStateOf(false) }

        Box {
            Surface(
                color = Color(0x22FFFFFF),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0x337C4DFF)),
                modifier = Modifier.clickable { expandedModelMenu = true }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🧠 ", fontSize = 11.5.sp)
                    Text(
                        text = selectedModel,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00E5FF),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("▼", fontSize = 8.5.sp, color = Color(0xAAFFFFFF))
                }
            }

            DropdownMenu(
                expanded = expandedModelMenu,
                onDismissRequest = { expandedModelMenu = false }
            ) {
                availableModels.forEach { modelName ->
                    DropdownMenuItem(
                        text = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    modelName,
                                    fontWeight = if (modelName == selectedModel) FontWeight.Bold else FontWeight.Normal,
                                    color = if (modelName == selectedModel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                                if (modelName == selectedModel) {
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
                            onSelectModel(modelName)
                            expandedModelMenu = false
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(4.dp))

        IconButton(
            onClick = onSync,
            modifier = Modifier.size(26.dp)
        ) {
            if (isSyncing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(12.dp),
                    strokeWidth = 1.5.dp,
                    color = Color(0xFF00E5FF)
                )
            } else {
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = "Sync Models",
                    tint = Color(0xFF00E5FF),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
fun ChatPeekOverlay(
    messages: List<DisplayMessage>,
    isProcessing: Boolean,
    thinkingStatus: String,
    currentMode: AssistantMode,
    onCancelTask: () -> Unit,
    onClose: () -> Unit,
    onShowGraph: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()

    val lastMsgLength = messages.lastOrNull()?.content?.length ?: 0

    LaunchedEffect(messages.size, isProcessing, lastMsgLength, thinkingStatus) {
        if (messages.isNotEmpty()) {
            val targetIndex = if (isProcessing) messages.size else messages.size - 1
            listState.animateScrollToItem(targetIndex.coerceAtLeast(0))
        }
    }

    Surface(
        modifier = modifier,
        color = Color(0xF20F0C20),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.5.dp, Color(0x447C4DFF)),
        shadowElevation = 16.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "💬 Chat Messages",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        color = Color(0x3300E5FF),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            "${messages.size}",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF00E5FF),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onShowGraph != null) {
                        IconButton(
                            onClick = onShowGraph,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.Default.Terminal,
                                contentDescription = "Process Map",
                                tint = if (isProcessing) Color(0xFF00E5FF) else Color(0xCCFFFFFF),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(2.dp))
                    }

                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Close Chat Peek",
                            tint = Color(0xCCFFFFFF),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = Color(0x22FFFFFF), modifier = Modifier.padding(bottom = 6.dp))

            if (messages.isEmpty() && !isProcessing) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "No messages yet.\nTap the orb or speak to chat!",
                        color = Color(0x88FFFFFF),
                        fontSize = 12.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    items(messages.filter { it.content.isNotBlank() || it.isExecuting }) { msg ->
                        MessageBubble(
                            msg = msg,
                            onCancel = if (msg.isExecuting) onCancelTask else null,
                            onShowGraph = onShowGraph
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    val isClaudeActive = currentMode == AssistantMode.CLAUDE_CODE || messages.lastOrNull()?.sender == "Claude"
                    val hasStreamingReply = messages.lastOrNull()?.let { it.sender != "You" && it.content.isNotBlank() } == true
                    if (isProcessing && !isClaudeActive && !hasStreamingReply) {
                        item {
                            ThinkingLoaderCard(
                                isTerminal = false,
                                statusText = thinkingStatus.ifBlank { "Thinking..." },
                                onCancel = onCancelTask,
                                onShowGraph = onShowGraph
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Shared top menu bar used by both Chat (AssistantScreen) and Avatar (AvatarScreen)
 * so model selection and action icons have identical layout and icon sizing (18.dp in 32.dp targets).
 */
@Composable
fun AssistantTopBar(
    selectedModel: String,
    availableModels: List<String>,
    isSyncingModels: Boolean,
    isProcessing: Boolean,
    isServicesOnline: Boolean,
    isContinuousMode: Boolean,
    onSelectModel: (String) -> Unit,
    onSyncModels: () -> Unit,
    onShowProcessGraph: () -> Unit,
    onShowHealth: () -> Unit,
    onClearChat: () -> Unit,
    onToggleContinuousMode: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    leadingContent: (@Composable RowScope.() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingContent != null) {
            leadingContent()
        } else {
            ModelSelectorDropdown(
                selectedModel = selectedModel,
                availableModels = availableModels,
                isSyncing = isSyncingModels,
                onSelectModel = onSelectModel,
                onSync = onSyncModels,
                modifier = Modifier.weight(1f, fill = false)
            )
        }

        Spacer(modifier = Modifier.width(4.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            IconButton(
                onClick = onShowProcessGraph,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Terminal,
                    contentDescription = "Live Process Map",
                    tint = if (isProcessing) Color(0xFF00E5FF) else Color(0xCCFFFFFF),
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = onShowHealth,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Check Services Status",
                    tint = if (isServicesOnline) Color(0xFF00FF7F) else Color(0xFFFFD54F),
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = onClearChat,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Clear Chat",
                    tint = Color(0xCCFFFFFF),
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = onToggleContinuousMode,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Hearing,
                    contentDescription = "Hands-free Mode",
                    tint = if (isContinuousMode) Color(0xFF00E5FF) else Color(0x66FFFFFF),
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.width(2.dp))

            Surface(
                color = Color(0x33FFFFFF),
                shape = CircleShape,
                border = BorderStroke(1.dp, Color(0x44FFFFFF)),
                modifier = Modifier
                    .size(32.dp)
                    .clickable { onOpenSettings() }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Settings",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}


