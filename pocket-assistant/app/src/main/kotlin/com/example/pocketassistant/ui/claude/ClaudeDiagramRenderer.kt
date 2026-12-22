package com.example.pocketassistant.ui.claude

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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Schema
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.pocketassistant.ui.SubagentStep
import kotlinx.coroutines.delay

/**
 * Interactive Mermaid Diagram Card (Flowchart TD/LR, Sequence Diagram, State Diagram)
 * with Visual / Source toggle and Fullscreen Expand Dialog.
 */
@Composable
fun MermaidDiagramCard(
    block: ClaudeContentBlock.MermaidDiagramBlock,
    textScale: Float = 1f,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    var showSource by remember { mutableStateOf(false) }
    var showFullscreen by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1400)
            copied = false
        }
    }

    val hasVisualData = block.sequenceSteps.isNotEmpty() || block.nodes.isNotEmpty()

    Surface(
        color = Color(0xFF0A141E),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, Color(0xFF1F4260)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0E1D2C))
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
                        imageVector = Icons.Default.Schema,
                        contentDescription = "Diagram",
                        tint = Color(0xFF00E5FF),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = block.title ?: "Mermaid Diagram",
                        color = Color(0xFFE0F7FA),
                        fontSize = (11.5f * textScale).sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = if (block.diagramType == MermaidDiagramType.SEQUENCE) {
                        "${block.participants.size} actors · ${block.sequenceSteps.size} msgs"
                    } else {
                        "${block.nodes.size} nodes · ${block.edges.size} links"
                    }
                    Surface(
                        color = Color(0x2200E5FF),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = meta,
                            color = Color(0xFF00E5FF),
                            fontSize = (9f * textScale).sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (hasVisualData) {
                        Surface(
                            color = if (showSource) Color(0x337C4DFF) else Color(0x22FFFFFF),
                            shape = RoundedCornerShape(5.dp),
                            modifier = Modifier.clickable { showSource = !showSource }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            ) {
                                Icon(
                                    imageVector = if (showSource) Icons.Default.Schema else Icons.Default.Code,
                                    contentDescription = "Toggle source",
                                    tint = Color(0xFFB388FF),
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = if (showSource) "Visual" else "Code",
                                    color = Color(0xFFB388FF),
                                    fontSize = (9f * textScale).sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Surface(
                        color = Color(0x1E00FF7F),
                        shape = RoundedCornerShape(5.dp),
                        modifier = Modifier.clickable {
                            clipboard.setText(AnnotatedString(block.rawSource))
                            copied = true
                        }
                    ) {
                        Icon(
                            imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                            contentDescription = "Copy Mermaid",
                            tint = Color(0xFF00FF7F),
                            modifier = Modifier
                                .padding(4.dp)
                                .size(12.dp)
                        )
                    }

                    Surface(
                        color = Color(0x2200E5FF),
                        shape = RoundedCornerShape(5.dp),
                        modifier = Modifier.clickable { showFullscreen = true }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Fullscreen,
                            contentDescription = "Expand Diagram",
                            tint = Color(0xFF00E5FF),
                            modifier = Modifier
                                .padding(4.dp)
                                .size(13.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = Color(0xFF17314A))

            if (showSource || !hasVisualData) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(10.dp)
                ) {
                    Text(
                        text = block.rawSource,
                        color = Color(0xFFB2EBF2),
                        fontSize = (10.5f * textScale).sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = (15f * textScale).sp
                    )
                }
            } else {
                MermaidDiagramCanvas(
                    block = block,
                    textScale = textScale,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp)
                )
            }
        }
    }

    if (showFullscreen) {
        FullscreenDiagramDialog(
            title = block.title ?: "Mermaid Diagram",
            onDismiss = { showFullscreen = false }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                MermaidDiagramCanvas(
                    block = block,
                    textScale = (textScale * 1.1f).coerceAtMost(1.25f),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun MermaidDiagramCanvas(
    block: ClaudeContentBlock.MermaidDiagramBlock,
    textScale: Float,
    modifier: Modifier = Modifier
) {
    if (block.diagramType == MermaidDiagramType.SEQUENCE && block.sequenceSteps.isNotEmpty()) {
        SequenceDiagramVisual(
            participants = block.participants,
            steps = block.sequenceSteps,
            textScale = textScale,
            modifier = modifier
        )
    } else {
        FlowchartVisual(
            block = block,
            textScale = textScale,
            modifier = modifier
        )
    }
}

@Composable
private fun FlowchartVisual(
    block: ClaudeContentBlock.MermaidDiagramBlock,
    textScale: Float,
    modifier: Modifier = Modifier
) {
    val layers = remember(block.nodes, block.edges) {
        computeTopologicalLayers(block.nodes, block.edges)
    }
    val isHorizontal = block.diagramType == MermaidDiagramType.FLOWCHART_LR

    if (isHorizontal) {
        Row(
            modifier = modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            layers.forEachIndexed { layerIdx, layerNodes ->
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    layerNodes.forEach { node ->
                        FlowchartNodeCard(node = node, textScale = textScale)
                    }
                }
                if (layerIdx < layers.lastIndex) {
                    val nextIds = layers[layerIdx + 1].map { it.id }.toSet()
                    val curIds = layerNodes.map { it.id }.toSet()
                    val matchingEdge = block.edges.firstOrNull { it.fromId in curIds && it.toId in nextIds }
                    FlowArrowHorizontal(
                        label = matchingEdge?.label.orEmpty(),
                        isDashed = matchingEdge?.isDashed == true,
                        textScale = textScale
                    )
                }
            }
        }
    } else {
        Column(
            modifier = modifier.horizontalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            layers.forEachIndexed { layerIdx, layerNodes ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    layerNodes.forEach { node ->
                        FlowchartNodeCard(node = node, textScale = textScale)
                    }
                }
                if (layerIdx < layers.lastIndex) {
                    val nextIds = layers[layerIdx + 1].map { it.id }.toSet()
                    val curIds = layerNodes.map { it.id }.toSet()
                    val matchingEdges = block.edges.filter { it.fromId in curIds && it.toId in nextIds }
                    val combinedLabel = matchingEdges.map { it.label }.filter { it.isNotBlank() }.distinct().joinToString(" / ")
                    FlowArrowVertical(
                        label = combinedLabel,
                        isDashed = matchingEdges.any { it.isDashed },
                        textScale = textScale
                    )
                }
            }
        }
    }
}

@Composable
private fun FlowchartNodeCard(
    node: DiagramNode,
    textScale: Float
) {
    val (bgColor, borderColor, badgePrefix) = when (node.shape) {
        DiagramNodeShape.DIAMOND -> Triple(Color(0xFF231B0E), Color(0xFFFFB74D), "◇ ")
        DiagramNodeShape.CIRCLE -> Triple(Color(0xFF14112E), Color(0xFFB388FF), "● ")
        DiagramNodeShape.ROUNDED -> Triple(Color(0xFF0E2522), Color(0xFF00FF7F), "")
        DiagramNodeShape.RECT -> Triple(Color(0xFF102233), Color(0xFF00E5FF), "")
    }
    val shape = when (node.shape) {
        DiagramNodeShape.CIRCLE -> CircleShape
        DiagramNodeShape.ROUNDED -> RoundedCornerShape(16.dp)
        DiagramNodeShape.DIAMOND -> RoundedCornerShape(4.dp)
        DiagramNodeShape.RECT -> RoundedCornerShape(7.dp)
    }

    Surface(
        color = bgColor,
        shape = shape,
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.7f)),
        modifier = Modifier.widthIn(min = 76.dp, max = 180.dp)
    ) {
        Text(
            text = "$badgePrefix${node.label}",
            color = Color.White,
            fontSize = (11f * textScale).sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            lineHeight = (14.5f * textScale).sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun FlowArrowHorizontal(
    label: String,
    isDashed: Boolean,
    textScale: Float
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.widthIn(min = 28.dp, max = 96.dp)
    ) {
        if (label.isNotBlank()) {
            Text(
                text = label,
                color = Color(0xFF80DEEA),
                fontSize = (9f * textScale).sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Canvas(modifier = Modifier.size(width = 28.dp, height = 12.dp)) {
            val color = Color(0xFF00E5FF)
            val effect = if (isDashed) PathEffect.dashPathEffect(floatArrayOf(6f, 4f)) else null
            drawLine(
                color = color,
                start = Offset(0f, size.height / 2),
                end = Offset(size.width - 2.dp.toPx(), size.height / 2),
                strokeWidth = 1.8.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = effect
            )
            drawLine(
                color = color,
                start = Offset(size.width - 6.dp.toPx(), size.height / 2 - 4.dp.toPx()),
                end = Offset(size.width, size.height / 2),
                strokeWidth = 1.8.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = color,
                start = Offset(size.width - 6.dp.toPx(), size.height / 2 + 4.dp.toPx()),
                end = Offset(size.width, size.height / 2),
                strokeWidth = 1.8.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun FlowArrowVertical(
    label: String,
    isDashed: Boolean,
    textScale: Float
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Canvas(modifier = Modifier.size(width = 14.dp, height = 20.dp)) {
            val color = Color(0xFF00E5FF)
            val effect = if (isDashed) PathEffect.dashPathEffect(floatArrayOf(6f, 4f)) else null
            drawLine(
                color = color,
                start = Offset(size.width / 2, 0f),
                end = Offset(size.width / 2, size.height - 2.dp.toPx()),
                strokeWidth = 1.8.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = effect
            )
            drawLine(
                color = color,
                start = Offset(size.width / 2 - 4.dp.toPx(), size.height - 6.dp.toPx()),
                end = Offset(size.width / 2, size.height),
                strokeWidth = 1.8.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = color,
                start = Offset(size.width / 2 + 4.dp.toPx(), size.height - 6.dp.toPx()),
                end = Offset(size.width / 2, size.height),
                strokeWidth = 1.8.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
        if (label.isNotBlank()) {
            Surface(
                color = Color(0x2200E5FF),
                shape = RoundedCornerShape(4.dp)
            ) {
                Text(
                    text = label,
                    color = Color(0xFF80DEEA),
                    fontSize = (9.5f * textScale).sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
        }
    }
}

@Composable
private fun SequenceDiagramVisual(
    participants: List<String>,
    steps: List<SequenceStep>,
    textScale: Float,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Participant actor chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            participants.forEachIndexed { idx, actor ->
                val accent = actorAccentColor(idx)
                Surface(
                    color = accent.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(0.8.dp, accent.copy(alpha = 0.65f))
                ) {
                    Text(
                        text = actor,
                        color = accent,
                        fontSize = (10.5f * textScale).sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // Ordered interaction steps
        steps.forEachIndexed { idx, step ->
            val fromIdx = participants.indexOf(step.from).coerceAtLeast(0)
            val toIdx = participants.indexOf(step.to).coerceAtLeast(0)
            val fromColor = actorAccentColor(fromIdx)
            val toColor = actorAccentColor(toIdx)

            Surface(
                color = Color(0xFF0E1D2B),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(0.6.dp, Color(0xFF1C354D)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${idx + 1}.",
                            color = Color(0x88FFFFFF),
                            fontSize = (9.5f * textScale).sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = step.from,
                            color = fromColor,
                            fontSize = (10.5f * textScale).sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (step.isDashed) "╌╌▶" else "──▶",
                            color = if (step.isDashed) Color(0xFFFFB74D) else Color(0xFF00E5FF),
                            fontSize = (10.5f * textScale).sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = step.to,
                            color = toColor,
                            fontSize = (10.5f * textScale).sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (step.message.isNotBlank()) {
                        Text(
                            text = step.message,
                            color = Color(0xFFE0F2F1),
                            fontSize = (11f * textScale).sp,
                            modifier = Modifier.padding(start = 18.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Blueprint-styled card for ASCII architecture / box diagrams with non-wrapping scroll & expand.
 */
@Composable
fun AsciiDiagramCard(
    block: ClaudeContentBlock.AsciiDiagramBlock,
    textScale: Float = 1f,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    var showFullscreen by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1400)
            copied = false
        }
    }

    Surface(
        color = Color(0xFF09131D),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, Color(0xFF1F3E5A)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0D1B2A))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Schema,
                        contentDescription = "ASCII Diagram",
                        tint = Color(0xFF00E5FF),
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = block.title ?: "Architecture Diagram",
                        color = Color(0xFF80DEEA),
                        fontSize = (11f * textScale).sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        color = Color(0x1E00FF7F),
                        shape = RoundedCornerShape(5.dp),
                        modifier = Modifier.clickable {
                            clipboard.setText(AnnotatedString(block.rawDiagram))
                            copied = true
                        }
                    ) {
                        Icon(
                            imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                            contentDescription = "Copy diagram",
                            tint = Color(0xFF00FF7F),
                            modifier = Modifier
                                .padding(4.dp)
                                .size(12.dp)
                        )
                    }
                    Surface(
                        color = Color(0x2200E5FF),
                        shape = RoundedCornerShape(5.dp),
                        modifier = Modifier.clickable { showFullscreen = true }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Fullscreen,
                            contentDescription = "Expand",
                            tint = Color(0xFF00E5FF),
                            modifier = Modifier
                                .padding(4.dp)
                                .size(13.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = Color(0xFF162F47))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(10.dp)
            ) {
                Text(
                    text = block.rawDiagram,
                    color = Color(0xFFB2EBF2),
                    fontSize = (10.5f * textScale).sp,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = (14.5f * textScale).sp,
                    softWrap = false
                )
            }
        }
    }

    if (showFullscreen) {
        FullscreenDiagramDialog(
            title = block.title ?: "Architecture Diagram",
            onDismiss = { showFullscreen = false }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
                    .padding(14.dp)
            ) {
                Text(
                    text = block.rawDiagram,
                    color = Color(0xFFB2EBF2),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 17.sp,
                    softWrap = false
                )
            }
        }
    }
}

/**
 * Compact horizontal node-flow mini diagram of executed tools / skills / subagents.
 */
@Composable
fun ExecutionPipelineMiniDiagram(
    steps: List<SubagentStep>,
    isExecuting: Boolean,
    textScale: Float = 1f,
    modifier: Modifier = Modifier
) {
    if (steps.isEmpty()) return

    val distinctSteps = remember(steps) { steps.take(12) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        distinctSteps.forEachIndexed { idx, step ->
            val accent = when (step.type) {
                "skill" -> Color(0xFFFFD54F)
                "subagent" -> Color(0xFFB388FF)
                else -> Color(0xFF00FF7F)
            }
            val isLastActive = isExecuting && idx == distinctSteps.lastIndex
            Surface(
                color = accent.copy(alpha = if (isLastActive) 0.24f else 0.12f),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(
                    width = if (isLastActive) 1.2.dp else 0.7.dp,
                    color = accent.copy(alpha = if (isLastActive) 0.9f else 0.45f)
                )
            ) {
                Text(
                    text = step.name,
                    color = accent,
                    fontSize = (9.5f * textScale).sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
            if (idx < distinctSteps.lastIndex) {
                Text(
                    text = "→",
                    color = Color(0x7700E5FF),
                    fontSize = (10f * textScale).sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        if (steps.size > distinctSteps.size) {
            Text(
                text = "+${steps.size - distinctSteps.size}",
                color = Color(0x88FFFFFF),
                fontSize = (9.5f * textScale).sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun FullscreenDiagramDialog(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.86f),
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF09131D),
            border = BorderStroke(1.2.dp, Color(0xFF00E5FF).copy(alpha = 0.55f))
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0E1D2C))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Schema,
                            contentDescription = null,
                            tint = Color(0xFF00E5FF),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = title,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                }
                HorizontalDivider(color = Color(0xFF1F4260))
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    content()
                }
            }
        }
    }
}

private fun computeTopologicalLayers(
    nodes: List<DiagramNode>,
    edges: List<DiagramEdge>
): List<List<DiagramNode>> {
    if (nodes.isEmpty()) return emptyList()
    val nodeById = nodes.associateBy { it.id }
    val inDegree = mutableMapOf<String, Int>().apply {
        nodes.forEach { put(it.id, 0) }
    }
    val adj = mutableMapOf<String, MutableList<String>>().apply {
        nodes.forEach { put(it.id, mutableListOf()) }
    }
    for (edge in edges) {
        if (edge.fromId in nodeById && edge.toId in nodeById && edge.fromId != edge.toId) {
            adj[edge.fromId]?.add(edge.toId)
            inDegree[edge.toId] = (inDegree[edge.toId] ?: 0) + 1
        }
    }

    val layers = mutableListOf<List<DiagramNode>>()
    val visited = mutableSetOf<String>()
    var current = nodes.filter { (inDegree[it.id] ?: 0) == 0 }
    if (current.isEmpty()) {
        current = listOf(nodes.first())
    }

    while (current.isNotEmpty()) {
        layers.add(current)
        current.forEach { visited.add(it.id) }
        val nextIds = linkedSetOf<String>()
        for (n in current) {
            for (target in adj[n.id].orEmpty()) {
                if (target !in visited) {
                    inDegree[target] = (inDegree[target] ?: 1) - 1
                    if ((inDegree[target] ?: 0) <= 0) {
                        nextIds.add(target)
                    }
                }
            }
        }
        current = nextIds.mapNotNull { nodeById[it] }
        if (current.isEmpty() && visited.size < nodes.size) {
            // Break cycle gracefully by picking next unvisited node
            val remaining = nodes.firstOrNull { it.id !in visited }
            if (remaining != null) current = listOf(remaining)
        }
    }

    return layers
}

private fun actorAccentColor(index: Int): Color {
    val palette = listOf(
        Color(0xFF00E5FF),
        Color(0xFF00FF7F),
        Color(0xFFB388FF),
        Color(0xFFFFB74D),
        Color(0xFFFF80AB),
        Color(0xFF80CBC4)
    )
    return palette[index % palette.size]
}
