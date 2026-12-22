package com.example.pocketassistant.ui.claude

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Schema
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.pocketassistant.ui.AssistantViewModel
import com.example.pocketassistant.ui.DisplayMessage
import com.example.pocketassistant.ui.SubagentStep

enum class InspectorTab(val label: String, val icon: ImageVector) {
    FILES("Files", Icons.Default.AccountTree),
    DIAGRAMS("Diagrams", Icons.Default.Schema)
}

data class SessionContextSnapshot(
    val touchedFiles: List<TouchedFileItem>,
    val fileTrees: List<ClaudeContentBlock.FileTreeBlock>,
    val mermaidDiagrams: List<ClaudeContentBlock.MermaidDiagramBlock>,
    val asciiDiagrams: List<ClaudeContentBlock.AsciiDiagramBlock>,
    val allSteps: List<SubagentStep>
)

fun buildSessionContextSnapshot(messages: List<DisplayMessage>): SessionContextSnapshot {
    val fileByPath = LinkedHashMap<String, TouchedFileItem>()
    val fileTrees = mutableListOf<ClaudeContentBlock.FileTreeBlock>()
    val mermaids = mutableListOf<ClaudeContentBlock.MermaidDiagramBlock>()
    val asciis = mutableListOf<ClaudeContentBlock.AsciiDiagramBlock>()
    val steps = mutableListOf<SubagentStep>()

    for (msg in messages) {
        if (msg.sender != "Claude") continue
        val (effectiveSteps, cleanContent) = AssistantViewModel.parseStepsAndCleanContent(msg.content, msg.subagentSteps)
        steps.addAll(effectiveSteps)

        val extracted = ClaudeMarkdownParser.extractTouchedFiles(effectiveSteps, cleanContent)
        for (item in extracted) {
            val existing = fileByPath[item.path]
            if (existing == null || item.action.priority > existing.action.priority) {
                fileByPath[item.path] = item
            }
        }

        val blocks = ClaudeMarkdownParser.parse(cleanContent)
        for (b in blocks) {
            when (b) {
                is ClaudeContentBlock.FileTreeBlock -> fileTrees.add(b)
                is ClaudeContentBlock.MermaidDiagramBlock -> mermaids.add(b)
                is ClaudeContentBlock.AsciiDiagramBlock -> asciis.add(b)
                else -> Unit
            }
        }
    }

    return SessionContextSnapshot(
        touchedFiles = fileByPath.values.toList(),
        fileTrees = fileTrees,
        mermaidDiagrams = mermaids,
        asciiDiagrams = asciis,
        allSteps = steps
    )
}

/**
 * Tablet / Big-Screen Right Side Inspector Panel (also usable inside a modal dialog on phones).
 * Displays aggregated Files Infrastructure, Diagrams, and Tool/Agent Activity for the active Claude session.
 */
@Composable
fun ClaudeWorkspaceInspectorPane(
    messages: List<DisplayMessage>,
    isExecuting: Boolean,
    textScale: Float = 0.84f,
    onOpenFile: (String) -> Unit,
    onShowProcessGraph: () -> Unit,
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val snapshot = remember(messages) { buildSessionContextSnapshot(messages) }
    val diagramCount = snapshot.mermaidDiagrams.size + snapshot.asciiDiagrams.size
    val filesCount = snapshot.touchedFiles.size

    // Show Diagrams tab ONLY if there are diagrams in the session
    val availableTabs = remember(diagramCount) {
        if (diagramCount > 0) listOf(InspectorTab.FILES, InspectorTab.DIAGRAMS)
        else listOf(InspectorTab.FILES)
    }
    var selectedTab by remember { mutableStateOf(InspectorTab.FILES) }
    LaunchedEffect(availableTabs) {
        if (selectedTab !in availableTabs) {
            selectedTab = availableTabs.first()
        }
    }

    Surface(
        color = Color(0xFF0A1316),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, Color(0xFF1D3A3E)),
        modifier = modifier.fillMaxHeight()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0E1B20))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountTree,
                        contentDescription = null,
                        tint = Color(0xFF00FF7F),
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Session Inspector",
                        color = Color.White,
                        fontSize = (12.5f * textScale).sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (onClose != null) {
                    IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Inspector",
                            tint = Color(0xAAFFFFFF),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Tab selector row (shows Diagrams tab only when diagrams exist in session)
            if (availableTabs.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0C171B))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableTabs.forEach { tab ->
                        val isSelected = selectedTab == tab
                        val count = when (tab) {
                            InspectorTab.FILES -> filesCount + snapshot.fileTrees.size
                            InspectorTab.DIAGRAMS -> diagramCount
                        }
                        Surface(
                            color = if (isSelected) Color(0x2800FF7F) else Color(0x14FFFFFF),
                            shape = RoundedCornerShape(7.dp),
                            border = BorderStroke(
                                width = 0.8.dp,
                                color = if (isSelected) Color(0xFF00FF7F) else Color(0x22FFFFFF)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedTab = tab }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label,
                                    tint = if (isSelected) Color(0xFF00FF7F) else Color(0x88FFFFFF),
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (count > 0) "${tab.label} ($count)" else tab.label,
                                    color = if (isSelected) Color(0xFF00FF7F) else Color(0xBBFFFFFF),
                                    fontSize = (10f * textScale).sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = Color(0xFF193338))

            // Tab body
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (selectedTab) {
                    InspectorTab.FILES -> {
                        if (snapshot.touchedFiles.isEmpty() && snapshot.fileTrees.isEmpty()) {
                            InspectorEmptyState(
                                icon = Icons.Default.AccountTree,
                                title = "No files tracked yet",
                                subtitle = "Files read, edited, created, or listed by Claude Code will appear here. Tap any file to open it in the read-only text reader."
                            )
                        } else {
                            if (snapshot.touchedFiles.isNotEmpty()) {
                                TouchedFilesInfrastructureCard(
                                    files = snapshot.touchedFiles,
                                    title = "Session Files Infrastructure",
                                    initiallyExpanded = true,
                                    textScale = textScale,
                                    onOpenFile = onOpenFile
                                )
                            }
                            snapshot.fileTrees.forEachIndexed { idx, tree ->
                                FileTreeInfrastructureCard(
                                    block = tree.copy(title = tree.title ?: "Response File Tree #${idx + 1}"),
                                    textScale = textScale,
                                    onOpenFile = onOpenFile
                                )
                            }
                        }
                    }

                    InspectorTab.DIAGRAMS -> {
                        snapshot.mermaidDiagrams.forEach { MermaidDiagramCard(it, textScale) }
                        snapshot.asciiDiagrams.forEach { AsciiDiagramCard(it, textScale) }
                    }
                }
            }
        }
    }
}

/**
 * Modal wrapper for ClaudeWorkspaceInspectorPane on phones & medium screens.
 */
@Composable
fun ClaudeWorkspaceInspectorDialog(
    messages: List<DisplayMessage>,
    isExecuting: Boolean,
    textScale: Float = 0.84f,
    onOpenFile: (String) -> Unit,
    onShowProcessGraph: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ClaudeWorkspaceInspectorPane(
            messages = messages,
            isExecuting = isExecuting,
            textScale = textScale,
            onOpenFile = onOpenFile,
            onShowProcessGraph = {
                onDismiss()
                onShowProcessGraph()
            },
            onClose = onDismiss,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.84f)
        )
    }
}

@Composable
private fun InspectorEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color(0x5500E5FF),
            modifier = Modifier.size(28.dp)
        )
        Text(
            text = title,
            color = Color(0xCCFFFFFF),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = subtitle,
            color = Color(0x77FFFFFF),
            fontSize = 10.5.sp,
            lineHeight = 15.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}
