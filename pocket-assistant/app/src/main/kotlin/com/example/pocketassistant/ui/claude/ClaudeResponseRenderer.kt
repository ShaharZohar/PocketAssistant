package com.example.pocketassistant.ui.claude

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * Rich, compact Markdown + Code + Files Infrastructure + Diagram renderer
 * designed specifically for Claude Code responses.
 */
@Composable
fun ClaudeResponseRenderer(
    content: String,
    textScale: Float = 0.84f,
    onOpenFile: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val blocks = remember(content) { ClaudeMarkdownParser.parse(content) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is ClaudeContentBlock.HeadingBlock -> HeadingBlockView(block, textScale)
                is ClaudeContentBlock.ParagraphBlock -> ParagraphBlockView(block, textScale)
                is ClaudeContentBlock.BulletListBlock -> BulletListBlockView(block, textScale)
                is ClaudeContentBlock.CalloutBlock -> CalloutBlockView(block, textScale)
                is ClaudeContentBlock.CodeBlock -> CodeBlockView(block, textScale)
                is ClaudeContentBlock.TableBlock -> TableBlockView(block, textScale)
                is ClaudeContentBlock.FileTreeBlock -> FileTreeInfrastructureCard(
                    block = block,
                    textScale = textScale,
                    onOpenFile = onOpenFile
                )
                is ClaudeContentBlock.MermaidDiagramBlock -> MermaidDiagramCard(block, textScale)
                is ClaudeContentBlock.AsciiDiagramBlock -> AsciiDiagramCard(block, textScale)
                ClaudeContentBlock.DividerBlock -> HorizontalDivider(
                    color = Color(0x2800FF7F),
                    modifier = Modifier.padding(vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun HeadingBlockView(
    block: ClaudeContentBlock.HeadingBlock,
    textScale: Float
) {
    val (fontSize, accentColor) = when (block.level) {
        1 -> Pair((14.5f * textScale).sp, Color(0xFF00FF7F))
        2 -> Pair((13.5f * textScale).sp, Color(0xFF00E5FF))
        3 -> Pair((12.5f * textScale).sp, Color(0xFF80CBC4))
        else -> Pair((12f * textScale).sp, Color(0xFFB2DFDB))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (block.level <= 2) 4.dp else 2.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (block.level <= 2) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(15.dp)
                        .background(accentColor, RoundedCornerShape(2.dp))
                )
            }
            SelectionContainer {
                Text(
                    text = buildInlineMarkdown(block.text, textScale),
                    color = if (block.level == 1) Color.White else accentColor,
                    fontSize = fontSize,
                    fontWeight = FontWeight.Bold,
                    lineHeight = (fontSize.value + 4.5f).sp
                )
            }
        }
        if (block.level == 1) {
            Spacer(modifier = Modifier.height(3.dp))
            HorizontalDivider(color = Color(0x2A00FF7F))
        }
    }
}

@Composable
private fun ParagraphBlockView(
    block: ClaudeContentBlock.ParagraphBlock,
    textScale: Float
) {
    val styled = remember(block.text, textScale) { buildInlineMarkdown(block.text, textScale) }
    SelectionContainer {
        Text(
            text = styled,
            color = Color(0xFFE4F2EC),
            fontSize = (12.5f * textScale).sp,
            lineHeight = (18f * textScale).sp
        )
    }
}

@Composable
private fun BulletListBlockView(
    block: ClaudeContentBlock.BulletListBlock,
    textScale: Float
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        block.items.forEach { item ->
            val indentDp = (item.indentLevel.coerceAtMost(4) * 12).dp
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = indentDp),
                verticalAlignment = Alignment.Top
            ) {
                if (item.isChecked != null) {
                    Icon(
                        imageVector = if (item.isChecked) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                        contentDescription = null,
                        tint = if (item.isChecked) Color(0xFF00FF7F) else Color(0x8880CBC4),
                        modifier = Modifier
                            .padding(top = 2.dp, end = 6.dp)
                            .size(14.dp)
                    )
                } else {
                    Text(
                        text = item.marker,
                        color = Color(0xFF00E5FF),
                        fontSize = (12f * textScale).sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(end = 6.dp)
                    )
                }
                SelectionContainer(modifier = Modifier.weight(1f)) {
                    Text(
                        text = buildInlineMarkdown(item.text, textScale),
                        color = Color(0xFFE0EFE9),
                        fontSize = (12.5f * textScale).sp,
                        lineHeight = (17.5f * textScale).sp
                    )
                }
            }
        }
    }
}

@Composable
private fun CalloutBlockView(
    block: ClaudeContentBlock.CalloutBlock,
    textScale: Float
) {
    Surface(
        color = Color(0xFF102420),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(0.8.dp, Color(0x3300E5FF)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(Color(0xFF00E5FF))
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                block.lines.forEach { line ->
                    SelectionContainer {
                        Text(
                            text = buildInlineMarkdown(line, textScale),
                            color = Color(0xFFB2DFDB),
                            fontSize = (12f * textScale).sp,
                            lineHeight = (17f * textScale).sp,
                            fontStyle = FontStyle.Italic
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CodeBlockView(
    block: ClaudeContentBlock.CodeBlock,
    textScale: Float
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1400)
            copied = false
        }
    }

    val headerLabel = when {
        block.isDiff -> "DIFF"
        block.language.isNotBlank() -> block.language.uppercase()
        else -> "CODE"
    }

    Surface(
        color = Color(0xFF081110),
        shape = RoundedCornerShape(7.dp),
        border = BorderStroke(1.dp, if (block.isDiff) Color(0xFF284D42) else Color(0xFF1B332E)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Code header bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0D1C1A))
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = headerLabel,
                    color = if (block.isDiff) Color(0xFFFFB74D) else Color(0xFF80CBC4),
                    fontSize = (9.5f * textScale).sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )

                Surface(
                    color = Color(0x1C00FF7F),
                    shape = RoundedCornerShape(5.dp),
                    modifier = Modifier.clickable {
                        clipboard.setText(AnnotatedString(block.code))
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
                            contentDescription = "Copy code",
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

            HorizontalDivider(color = Color(0xFF162D28))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 9.dp, vertical = 7.dp)
            ) {
                SelectionContainer {
                    if (block.isDiff) {
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            block.code.lines().forEach { line ->
                                val (lineBg, lineColor) = when {
                                    line.startsWith("+") && !line.startsWith("+++") ->
                                        Pair(Color(0x2400FF7F), Color(0xFF69F0AE))
                                    line.startsWith("-") && !line.startsWith("---") ->
                                        Pair(Color(0x24FF5252), Color(0xFFFF8A80))
                                    line.startsWith("@@") ->
                                        Pair(Color(0x1E00E5FF), Color(0xFF80DEEA))
                                    else -> Pair(Color.Transparent, Color(0xFFCFE4DD))
                                }
                                Text(
                                    text = line.ifEmpty { " " },
                                    color = lineColor,
                                    fontSize = (11f * textScale).sp,
                                    fontFamily = FontFamily.Monospace,
                                    lineHeight = (15.5f * textScale).sp,
                                    softWrap = false,
                                    modifier = Modifier
                                        .background(lineBg)
                                        .padding(horizontal = 3.dp)
                                )
                            }
                        }
                    } else {
                        Text(
                            text = block.code,
                            color = Color(0xFFD7EAE3),
                            fontSize = (11f * textScale).sp,
                            fontFamily = FontFamily.Monospace,
                            lineHeight = (15.5f * textScale).sp,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TableBlockView(
    block: ClaudeContentBlock.TableBlock,
    textScale: Float
) {
    val colCount = block.headers.size
    Surface(
        color = Color(0xFF0A1614),
        shape = RoundedCornerShape(7.dp),
        border = BorderStroke(1.dp, Color(0xFF1E3C35)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            // Header row
            Row(
                modifier = Modifier
                    .background(Color(0xFF122823))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                block.headers.forEach { header ->
                    Text(
                        text = buildInlineMarkdown(header, textScale),
                        color = Color(0xFF00FF7F),
                        fontSize = (11f * textScale).sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.widthIn(min = 84.dp, max = 200.dp)
                    )
                }
            }
            HorizontalDivider(color = Color(0xFF1E3C35))

            // Body rows
            block.rows.forEachIndexed { idx, row ->
                Row(
                    modifier = Modifier
                        .background(if (idx % 2 == 1) Color(0x0FFFFFFF) else Color.Transparent)
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    for (c in 0 until colCount) {
                        val cell = row.getOrNull(c).orEmpty()
                        Text(
                            text = buildInlineMarkdown(cell, textScale),
                            color = Color(0xFFE0F2F1),
                            fontSize = (11f * textScale).sp,
                            lineHeight = (15.5f * textScale).sp,
                            modifier = Modifier.widthIn(min = 84.dp, max = 200.dp)
                        )
                    }
                }
                if (idx < block.rows.lastIndex) {
                    HorizontalDivider(color = Color(0x16FFFFFF))
                }
            }
        }
    }
}

/**
 * Parses inline markdown tokens: `code`, **bold**, *italic*, and [label](url).
 */
internal fun buildInlineMarkdown(text: String, textScale: Float = 1f): AnnotatedString {
    val tokenRegex = Regex("""(`[^`\n]+`|\*\*[^*\n]+\*\*|\*[^*\n]+\*|\[[^\]\n]+\]\([^)\n]+\))""")
    return buildAnnotatedString {
        var lastIndex = 0
        for (match in tokenRegex.findAll(text)) {
            if (match.range.first > lastIndex) {
                append(text.substring(lastIndex, match.range.first))
            }
            val token = match.value
            when {
                token.startsWith("`") && token.endsWith("`") -> {
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            color = Color(0xFF00E5FF),
                            background = Color(0x2600E5FF),
                            fontSize = (11.2f * textScale).sp
                        )
                    ) {
                        append(" ${token.substring(1, token.length - 1)} ")
                    }
                }
                token.startsWith("**") && token.endsWith("**") -> {
                    withStyle(
                        SpanStyle(
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    ) {
                        append(token.substring(2, token.length - 2))
                    }
                }
                token.startsWith("*") && token.endsWith("*") -> {
                    withStyle(
                        SpanStyle(
                            fontStyle = FontStyle.Italic,
                            color = Color(0xFFC8E6C9)
                        )
                    ) {
                        append(token.substring(1, token.length - 1))
                    }
                }
                token.startsWith("[") && token.contains("](") -> {
                    val label = token.substringAfter("[").substringBefore("](")
                    withStyle(
                        SpanStyle(
                            color = Color(0xFF40C4FF),
                            textDecoration = TextDecoration.Underline,
                            fontWeight = FontWeight.Medium
                        )
                    ) {
                        append(label)
                    }
                }
                else -> append(token)
            }
            lastIndex = match.range.last + 1
        }
        if (lastIndex < text.length) {
            append(text.substring(lastIndex))
        }
    }
}
