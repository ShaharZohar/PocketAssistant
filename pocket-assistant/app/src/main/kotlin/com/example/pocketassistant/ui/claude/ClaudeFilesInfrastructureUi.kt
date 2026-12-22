package com.example.pocketassistant.ui.claude

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * Interactive Files Infrastructure tree card for directory trees parsed from Claude responses.
 */
@Composable
fun FileTreeInfrastructureCard(
    block: ClaudeContentBlock.FileTreeBlock,
    textScale: Float = 0.84f,
    onOpenFile: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    var copiedPath by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1400)
            copied = false
        }
    }
    LaunchedEffect(copiedPath) {
        if (copiedPath != null) {
            delay(1400)
            copiedPath = null
        }
    }

    val stats = remember(block.rootNodes) { countTreeNodes(block.rootNodes) }

    Surface(
        color = Color(0xFF0A1614),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, Color(0xFF1F453B)),
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0F221E))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountTree,
                        contentDescription = "Files Infrastructure",
                        tint = Color(0xFF00E5FF),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = block.title ?: "Files Infrastructure",
                        color = Color(0xFFE0F2F1),
                        fontSize = (11.5f * textScale).sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        color = Color(0x2200E5FF),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = "${stats.first} dirs · ${stats.second} files",
                            color = Color(0xFF00E5FF),
                            fontSize = (9.5f * textScale).sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }

                Surface(
                    color = Color(0x1E00FF7F),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(0.6.dp, Color(0x5500FF7F)),
                    modifier = Modifier.clickable {
                        clipboard.setText(AnnotatedString(block.rawText))
                        copied = true
                    }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                            contentDescription = "Copy tree",
                            tint = Color(0xFF00FF7F),
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = if (copied) "Copied" else "Copy",
                            color = Color(0xFF00FF7F),
                            fontSize = (9.5f * textScale).sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            HorizontalDivider(color = Color(0xFF19352E))

            // Interactive scrollable tree body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                block.rootNodes.forEach { node ->
                    FileTreeNodeRow(
                        node = node,
                        depth = 0,
                        textScale = textScale,
                        copiedPath = copiedPath,
                        onOpenFile = onOpenFile,
                        onCopyPath = { path ->
                            clipboard.setText(AnnotatedString(path))
                            copiedPath = path
                        }
                    )
                }
            }
        }
    }
}

/**
 * Collapsible Files Infrastructure summary card for files touched/referenced by Claude Code.
 */
@Composable
fun TouchedFilesInfrastructureCard(
    files: List<TouchedFileItem>,
    title: String = "Files Infrastructure",
    initiallyExpanded: Boolean = false,
    textScale: Float = 0.84f,
    onOpenFile: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (files.isEmpty()) return

    val clipboard = LocalClipboardManager.current
    var isExpanded by remember(initiallyExpanded) { mutableStateOf(initiallyExpanded) }
    var copiedPath by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(copiedPath) {
        if (copiedPath != null) {
            delay(1400)
            copiedPath = null
        }
    }

    val treeNodes = remember(files) { ClaudeMarkdownParser.buildFileTreeFromPaths(files) }
    val actionCounts = remember(files) {
        files.groupingBy { it.action }.eachCount()
    }

    Surface(
        color = Color(0xFF0B1917),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, Color(0xFF1D3F37)),
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Collapsible header bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isExpanded = !isExpanded }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight,
                        contentDescription = if (isExpanded) "Collapse" else "Expand",
                        tint = Color(0xFF00E5FF),
                        modifier = Modifier.size(16.dp)
                    )
                    Icon(
                        imageVector = Icons.Default.AccountTree,
                        contentDescription = null,
                        tint = Color(0xFF00E5FF),
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = title,
                        color = Color(0xFFE0F2F1),
                        fontSize = (11.5f * textScale).sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        color = Color(0x2800E5FF),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = "${files.size}",
                            color = Color(0xFF00E5FF),
                            fontSize = (9.5f * textScale).sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }

                // Compact action count chips (e.g. 2 EDIT, 1 NEW, 3 READ)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(
                        FileActionType.CREATED,
                        FileActionType.EDITED,
                        FileActionType.DELETED,
                        FileActionType.READ,
                        FileActionType.SEARCHED,
                        FileActionType.MENTIONED
                    ).forEach { action ->
                        val count = actionCounts[action] ?: 0
                        if (count > 0) {
                            val chipColor = fileActionColor(action)
                            Surface(
                                color = chipColor.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(4.dp),
                                border = BorderStroke(0.5.dp, chipColor.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = "$count ${action.badge}",
                                    color = chipColor,
                                    fontSize = (8.5f * textScale).sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (isExpanded) {
                HorizontalDivider(color = Color(0xFF19352E))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    treeNodes.forEach { node ->
                        FileTreeNodeRow(
                            node = node,
                            depth = 0,
                            textScale = textScale,
                            copiedPath = copiedPath,
                            onOpenFile = onOpenFile,
                            onCopyPath = { path ->
                                clipboard.setText(AnnotatedString(path))
                                copiedPath = path
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FileTreeNodeRow(
    node: FileTreeNode,
    depth: Int,
    textScale: Float,
    copiedPath: String?,
    onOpenFile: ((String) -> Unit)? = null,
    onCopyPath: (String) -> Unit
) {
    var expanded by remember(node.fullPath) { mutableStateOf(true) }
    val isCopied = copiedPath == node.fullPath

    Column {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .clickable {
                    if (node.isDirectory && node.children.isNotEmpty()) {
                        expanded = !expanded
                    } else if (onOpenFile != null) {
                        onOpenFile(node.fullPath)
                    } else {
                        onCopyPath(node.fullPath)
                    }
                }
                .padding(vertical = 2.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Indentation guide bars
            repeat(depth) {
                Box(
                    modifier = Modifier
                        .width(14.dp)
                        .height(18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(Color(0x3300FF7F))
                    )
                }
            }

            if (node.isDirectory) {
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = Color(0x8880CBC4),
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(2.dp))
                Icon(
                    imageVector = if (expanded) Icons.Default.FolderOpen else Icons.Default.Folder,
                    contentDescription = null,
                    tint = Color(0xFFFFCA28),
                    modifier = Modifier.size(13.dp)
                )
            } else {
                Spacer(modifier = Modifier.width(15.dp))
                Icon(
                    imageVector = Icons.Default.Description,
                    contentDescription = null,
                    tint = fileExtensionColor(node.name),
                    modifier = Modifier.size(12.dp)
                )
            }

            Spacer(modifier = Modifier.width(5.dp))

            Text(
                text = if (node.isDirectory) "${node.name}/" else node.name,
                color = if (node.isDirectory) Color(0xFFFFECB3) else Color(0xFFE0F2F1),
                fontSize = (11.5f * textScale).sp,
                fontWeight = if (node.isDirectory) FontWeight.SemiBold else FontWeight.Normal,
                fontFamily = FontFamily.Monospace,
                maxLines = 1
            )

            // File extension pill for files
            if (!node.isDirectory) {
                val ext = node.name.substringAfterLast('.', "").uppercase()
                if (ext.isNotEmpty() && ext.length <= 6 && ext != node.name.uppercase()) {
                    Spacer(modifier = Modifier.width(5.dp))
                    val extColor = fileExtensionColor(node.name)
                    Surface(
                        color = extColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(3.dp)
                    ) {
                        Text(
                            text = ext,
                            color = extColor,
                            fontSize = (8.5f * textScale).sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 0.5.dp)
                        )
                    }
                }
            }

            // Action badge (NEW / EDIT / READ / DEL)
            if (node.action != null) {
                Spacer(modifier = Modifier.width(5.dp))
                val actionColor = fileActionColor(node.action)
                Surface(
                    color = actionColor.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(3.dp),
                    border = BorderStroke(0.5.dp, actionColor.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = node.action.badge,
                        color = actionColor,
                        fontSize = (8.5f * textScale).sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 0.5.dp)
                    )
                }
            }

            // Annotation comment
            if (node.annotation.isNotBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "# ${node.annotation}",
                    color = Color(0x8880CBC4),
                    fontSize = (10.5f * textScale).sp,
                    fontFamily = FontFamily.Monospace,
                    fontStyle = FontStyle.Italic,
                    maxLines = 1
                )
            }

            if (isCopied) {
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "✓ copied",
                    color = Color(0xFF00FF7F),
                    fontSize = (9.5f * textScale).sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (node.isDirectory && expanded && node.children.isNotEmpty()) {
            node.children.forEach { child ->
                FileTreeNodeRow(
                    node = child,
                    depth = depth + 1,
                    textScale = textScale,
                    copiedPath = copiedPath,
                    onOpenFile = onOpenFile,
                    onCopyPath = onCopyPath
                )
            }
        }
    }
}

private fun countTreeNodes(nodes: List<FileTreeNode>): Pair<Int, Int> {
    var dirs = 0
    var files = 0
    fun walk(list: List<FileTreeNode>) {
        for (n in list) {
            if (n.isDirectory) dirs++ else files++
            if (n.children.isNotEmpty()) walk(n.children)
        }
    }
    walk(nodes)
    return Pair(dirs, files)
}

internal fun fileActionColor(action: FileActionType): Color = when (action) {
    FileActionType.CREATED -> Color(0xFF00FF7F)
    FileActionType.EDITED -> Color(0xFFFFB74D)
    FileActionType.DELETED -> Color(0xFFFF5252)
    FileActionType.READ -> Color(0xFF00E5FF)
    FileActionType.SEARCHED -> Color(0xFFB388FF)
    FileActionType.MENTIONED -> Color(0xFF90A4AE)
}

internal fun fileExtensionColor(fileName: String): Color {
    return when (fileName.substringAfterLast('.', "").lowercase()) {
        "kt", "kts" -> Color(0xFFB388FF)
        "py" -> Color(0xFF4FC3F7)
        "ts", "tsx" -> Color(0xFF42A5F5)
        "js", "jsx" -> Color(0xFFFFD54F)
        "json", "yaml", "yml", "toml" -> Color(0xFF81C784)
        "md", "txt" -> Color(0xFF80DEEA)
        "xml", "html", "css" -> Color(0xFFFF8A65)
        "gradle", "properties" -> Color(0xFFAED581)
        "sh", "zsh", "bash" -> Color(0xFF00FF7F)
        "sql" -> Color(0xFFCE93D8)
        else -> Color(0xFFB0BEC5)
    }
}
