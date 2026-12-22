package com.example.pocketassistant.ui.claude

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.pocketassistant.ui.FileReaderState
import kotlinx.coroutines.delay

/**
 * Simple in-app read-only text reader dialog (no editing controls).
 */
@Composable
fun ClaudeFileReaderDialog(
    state: FileReaderState,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1400)
            copied = false
        }
    }

    val fileName = remember(state.relativePath, state.path) {
        (state.relativePath.ifBlank { state.path }).substringAfterLast('/')
    }
    val lines = remember(state.content) {
        if (state.content.isEmpty()) emptyList() else state.content.replace("\r\n", "\n").lines()
    }
    val horizontalScroll = rememberScrollState()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF091214),
            border = BorderStroke(1.dp, Color(0xFF1F4248))
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Compact two-row Header (never wraps vertically)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0E1B1F))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Row 1: File icon + filename + Copy + Close
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = null,
                                tint = fileExtensionColor(fileName),
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = fileName,
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (!state.isLoading && state.error == null && state.content.isNotEmpty()) {
                                Surface(
                                    color = Color(0x1E00FF7F),
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(0.6.dp, Color(0x5500FF7F)),
                                    modifier = Modifier.clickable {
                                        clipboard.setText(AnnotatedString(state.content))
                                        copied = true
                                    }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                                            contentDescription = "Copy file",
                                            tint = Color(0xFF00FF7F),
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Text(
                                            text = if (copied) "Copied" else "Copy",
                                            color = Color(0xFF00FF7F),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }

                            IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close reader",
                                    tint = Color.White,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }

                    // Row 2: READ-ONLY badge + line count + relative path
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = Color(0x2200E5FF),
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = "READ-ONLY",
                                color = Color(0xFF00E5FF),
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        if (!state.isLoading && state.error == null && state.lineCount > 0) {
                            Text(
                                text = "${state.lineCount} lines",
                                color = Color(0x99FFFFFF),
                                fontSize = 9.5.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = "•",
                                color = Color(0x55FFFFFF),
                                fontSize = 9.5.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Text(
                            text = state.relativePath.ifBlank { state.path },
                            color = Color(0x8880CBC4),
                            fontSize = 9.5.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                HorizontalDivider(color = Color(0xFF1A363C))

                // Body
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    when {
                        state.isLoading -> {
                            Column(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.dp,
                                    color = Color(0xFF00E5FF)
                                )
                                Text(
                                    text = "Opening $fileName...",
                                    color = Color(0xAAFFFFFF),
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }

                        state.error != null -> {
                            Column(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Could not open file",
                                    color = Color(0xFFFF8A80),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = state.error,
                                    color = Color(0xBBFFFFFF),
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }

                        lines.isEmpty() -> {
                            Text(
                                text = "(Empty file)",
                                color = Color(0x77FFFFFF),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }

                        else -> {
                            val lineNumWidth = (lines.size.toString().length.coerceAtLeast(2) * 7 + 12).dp
                            SelectionContainer {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(vertical = 4.dp)
                                ) {
                                    itemsIndexed(lines) { idx, line ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 8.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Text(
                                                text = "${idx + 1}",
                                                color = Color(0x5580CBC4),
                                                fontSize = 9.sp,
                                                lineHeight = 13.5.sp,
                                                fontFamily = FontFamily.Monospace,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier
                                                    .width(lineNumWidth)
                                                    .padding(end = 6.dp)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .horizontalScroll(horizontalScroll)
                                            ) {
                                                Text(
                                                    text = line.ifEmpty { " " },
                                                    color = Color(0xFFE0F2F1),
                                                    fontSize = 9.8.sp,
                                                    lineHeight = 13.5.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }
                                    if (state.truncated) {
                                        item {
                                            Text(
                                                text = "… File truncated at 256 KB (read-only preview) …",
                                                color = Color(0xFFFFB74D),
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace,
                                                modifier = Modifier.padding(12.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
