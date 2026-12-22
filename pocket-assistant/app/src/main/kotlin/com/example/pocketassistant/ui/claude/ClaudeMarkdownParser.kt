package com.example.pocketassistant.ui.claude

import com.example.pocketassistant.ui.SubagentStep

enum class FileActionType(val priority: Int, val badge: String) {
    CREATED(6, "NEW"),
    EDITED(5, "EDIT"),
    DELETED(4, "DEL"),
    READ(3, "READ"),
    SEARCHED(2, "FIND"),
    MENTIONED(1, "REF")
}

data class TouchedFileItem(
    val path: String,
    val action: FileActionType,
    val toolName: String = ""
)

data class FileTreeNode(
    val name: String,
    val fullPath: String = name,
    val isDirectory: Boolean = false,
    val annotation: String = "",
    val action: FileActionType? = null,
    val children: List<FileTreeNode> = emptyList()
)

enum class MermaidDiagramType {
    FLOWCHART_TD,
    FLOWCHART_LR,
    SEQUENCE,
    STATE,
    UNKNOWN
}

enum class DiagramNodeShape {
    RECT,
    ROUNDED,
    DIAMOND,
    CIRCLE
}

data class DiagramNode(
    val id: String,
    val label: String,
    val shape: DiagramNodeShape = DiagramNodeShape.RECT
)

data class DiagramEdge(
    val fromId: String,
    val toId: String,
    val label: String = "",
    val isDashed: Boolean = false
)

data class SequenceStep(
    val from: String,
    val to: String,
    val message: String,
    val isDashed: Boolean = false
)

data class ListItemData(
    val marker: String,
    val text: String,
    val indentLevel: Int = 0,
    val isChecked: Boolean? = null
)

sealed class ClaudeContentBlock {
    data class HeadingBlock(val level: Int, val text: String) : ClaudeContentBlock()
    data class ParagraphBlock(val text: String) : ClaudeContentBlock()
    data class BulletListBlock(val items: List<ListItemData>) : ClaudeContentBlock()
    data class CalloutBlock(val lines: List<String>) : ClaudeContentBlock()
    data class CodeBlock(
        val language: String,
        val code: String,
        val isDiff: Boolean = false
    ) : ClaudeContentBlock()
    data class TableBlock(
        val headers: List<String>,
        val rows: List<List<String>>
    ) : ClaudeContentBlock()
    data class FileTreeBlock(
        val title: String?,
        val rootNodes: List<FileTreeNode>,
        val rawText: String
    ) : ClaudeContentBlock()
    data class MermaidDiagramBlock(
        val diagramType: MermaidDiagramType,
        val title: String?,
        val nodes: List<DiagramNode>,
        val edges: List<DiagramEdge>,
        val sequenceSteps: List<SequenceStep> = emptyList(),
        val participants: List<String> = emptyList(),
        val rawSource: String
    ) : ClaudeContentBlock()
    data class AsciiDiagramBlock(
        val title: String?,
        val rawDiagram: String
    ) : ClaudeContentBlock()
    data object DividerBlock : ClaudeContentBlock()
}

object ClaudeMarkdownParser {

    private val headingRegex = Regex("^(#{1,4})\\s+(.+)$")
    private val orderedListRegex = Regex("^(\\s*)(\\d+[.)])\\s+(.+)$")
    private val unorderedListRegex = Regex("^(\\s*)([-*•])\\s+(.+)$")
    private val dividerRegex = Regex("^\\s*([-*_])\\1{2,}\\s*$")
    private val tableSeparatorRegex = Regex("^\\s*\\|?(\\s*:?-{2,}:?\\s*\\|)+\\s*:?-{2,}:?\\s*\\|?\\s*$")

    private val knownExtensions = setOf(
        "kt", "kts", "java", "py", "ts", "tsx", "js", "jsx", "json", "md", "xml",
        "gradle", "yaml", "yml", "toml", "sh", "zsh", "bash", "html", "css", "scss",
        "sql", "go", "rs", "swift", "c", "cpp", "h", "hpp", "rb", "php", "env",
        "properties", "txt", "cfg", "ini", "proto", "graphql", "dockerfile", "lock"
    )

    private val filePathRegex = Regex(
        """(?<![a-zA-Z0-9_:/])((?:\.{0,2}/)?(?:[a-zA-Z0-9_.\-]+/)+[a-zA-Z0-9_.\-]+(?:\.[a-zA-Z0-9]+)?|[a-zA-Z0-9_\-]+\.(?:kt|kts|java|py|ts|tsx|js|jsx|json|md|xml|gradle|yaml|yml|toml|sh|html|css|sql|go|rs|swift|properties))"""
    )

    fun parse(markdown: String): List<ClaudeContentBlock> {
        if (markdown.isBlank()) return emptyList()
        val lines = markdown.replace("\r\n", "\n").lines()
        val blocks = mutableListOf<ClaudeContentBlock>()
        var i = 0

        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()

            if (trimmed.isEmpty()) {
                i++
                continue
            }

            // 1. Fenced code block (```lang ... ```)
            if (trimmed.startsWith("```")) {
                val lang = trimmed.removePrefix("```").trim().lowercase()
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    codeLines.add(lines[i])
                    i++
                }
                if (i < lines.size && lines[i].trim().startsWith("```")) {
                    i++ // consume closing fence
                }
                val code = codeLines.joinToString("\n").trimEnd()
                blocks.add(classifyFencedBlock(lang, code))
                continue
            }

            // 2. Bare ASCII file tree (consecutive lines containing tree connectors)
            if (isFileTreeStart(lines, i)) {
                val treeLines = mutableListOf<String>()
                while (i < lines.size) {
                    val current = lines[i]
                    val currentTrim = current.trim()
                    if (currentTrim.isEmpty()) break
                    if (treeLines.isEmpty() || containsTreeConnector(current) || isTreeContinuation(current)) {
                        treeLines.add(current)
                        i++
                    } else {
                        break
                    }
                }
                val rawTree = treeLines.joinToString("\n")
                blocks.add(parseAsciiFileTree(rawTree))
                continue
            }

            // 3. Bare ASCII box diagram
            if (isBareAsciiDiagramStart(lines, i)) {
                val diagLines = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().isNotEmpty() && !lines[i].trim().startsWith("```")) {
                    if (isBoxOrArrowLine(lines[i]) || diagLines.isNotEmpty() && lines[i].contains("│")) {
                        diagLines.add(lines[i])
                        i++
                    } else {
                        break
                    }
                }
                if (diagLines.size >= 2) {
                    blocks.add(ClaudeContentBlock.AsciiDiagramBlock(null, diagLines.joinToString("\n")))
                    continue
                }
            }

            // 4. Headings (# .. ####)
            val headingMatch = headingRegex.matchEntire(trimmed)
            if (headingMatch != null) {
                val level = headingMatch.groupValues[1].length
                val text = headingMatch.groupValues[2].trim()
                blocks.add(ClaudeContentBlock.HeadingBlock(level, text))
                i++
                continue
            }

            // 5. Horizontal divider (---, ***, ___)
            if (dividerRegex.matches(trimmed)) {
                blocks.add(ClaudeContentBlock.DividerBlock)
                i++
                continue
            }

            // 6. Blockquote / Callout (> ...)
            if (trimmed.startsWith(">")) {
                val quoteLines = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().startsWith(">")) {
                    quoteLines.add(lines[i].trim().removePrefix(">").trim())
                    i++
                }
                blocks.add(ClaudeContentBlock.CalloutBlock(quoteLines))
                continue
            }

            // 7. Markdown Table
            if (trimmed.contains("|") && i + 1 < lines.size && tableSeparatorRegex.matches(lines[i + 1].trim())) {
                val headers = parseTableRow(trimmed)
                i += 2 // skip header + separator
                val rows = mutableListOf<List<String>>()
                while (i < lines.size) {
                    val rowLine = lines[i].trim()
                    if (rowLine.isEmpty() || !rowLine.contains("|")) break
                    rows.add(parseTableRow(rowLine))
                    i++
                }
                if (headers.isNotEmpty()) {
                    blocks.add(ClaudeContentBlock.TableBlock(headers, rows))
                }
                continue
            }

            // 8. Bullet / Numbered / Checkbox List
            if (unorderedListRegex.matches(line) || orderedListRegex.matches(line)) {
                val items = mutableListOf<ListItemData>()
                while (i < lines.size) {
                    val itemLine = lines[i]
                    val uMatch = unorderedListRegex.matchEntire(itemLine)
                    val oMatch = orderedListRegex.matchEntire(itemLine)
                    if (uMatch != null) {
                        val indent = uMatch.groupValues[1].length / 2
                        val rawText = uMatch.groupValues[3].trim()
                        val (checked, text) = when {
                            rawText.startsWith("[x] ", ignoreCase = true) -> Pair(true, rawText.drop(4).trim())
                            rawText.startsWith("[ ] ") -> Pair(false, rawText.drop(4).trim())
                            else -> Pair(null, rawText)
                        }
                        items.add(ListItemData("•", text, indent, checked))
                        i++
                    } else if (oMatch != null) {
                        val indent = oMatch.groupValues[1].length / 2
                        val marker = oMatch.groupValues[2]
                        val text = oMatch.groupValues[3].trim()
                        items.add(ListItemData(marker, text, indent, null))
                        i++
                    } else {
                        break
                    }
                }
                blocks.add(ClaudeContentBlock.BulletListBlock(items))
                continue
            }

            // 9. Paragraph (accumulate until blank line or another block trigger)
            val paraLines = mutableListOf<String>()
            while (i < lines.size) {
                val cur = lines[i]
                val curTrim = cur.trim()
                if (curTrim.isEmpty() ||
                    curTrim.startsWith("```") ||
                    headingRegex.matches(curTrim) ||
                    dividerRegex.matches(curTrim) ||
                    curTrim.startsWith(">") ||
                    unorderedListRegex.matches(cur) ||
                    orderedListRegex.matches(cur) ||
                    isFileTreeStart(lines, i) ||
                    (curTrim.contains("|") && i + 1 < lines.size && tableSeparatorRegex.matches(lines[i + 1].trim()))
                ) {
                    break
                }
                paraLines.add(curTrim)
                i++
            }
            if (paraLines.isNotEmpty()) {
                blocks.add(ClaudeContentBlock.ParagraphBlock(paraLines.joinToString("\n")))
            } else {
                // Safety advance to prevent any infinite loop
                i++
            }
        }

        return blocks
    }

    private fun classifyFencedBlock(lang: String, code: String): ClaudeContentBlock {
        if (lang == "mermaid") {
            return parseMermaid(code)
        }
        val codeLines = code.lines()
        val treeLineCount = codeLines.count { containsTreeConnector(it) }
        if (lang == "tree" || lang == "filetree" || treeLineCount >= 2) {
            return parseAsciiFileTree(code)
        }
        if (lang == "diagram" || lang == "ascii" || (lang.isEmpty() || lang == "text" || lang == "txt") && looksLikeAsciiDiagram(codeLines)) {
            return ClaudeContentBlock.AsciiDiagramBlock(
                title = if (lang == "diagram" || lang == "ascii") "Architecture Diagram" else null,
                rawDiagram = code
            )
        }
        val isDiff = lang == "diff" || looksLikeDiff(codeLines)
        return ClaudeContentBlock.CodeBlock(language = lang, code = code, isDiff = isDiff)
    }

    private fun looksLikeDiff(lines: List<String>): Boolean {
        var plusOrMinus = 0
        for (line in lines) {
            if (line.startsWith("@@") || line.startsWith("+++ ") || line.startsWith("--- ")) return true
            if ((line.startsWith("+") && !line.startsWith("+++")) || (line.startsWith("-") && !line.startsWith("---"))) {
                plusOrMinus++
            }
        }
        return plusOrMinus >= 2
    }

    private fun containsTreeConnector(line: String): Boolean {
        return line.contains("├──") || line.contains("└──") || line.contains("├─") || line.contains("└─")
    }

    private fun isTreeContinuation(line: String): Boolean {
        val trimmed = line.trim()
        return trimmed.startsWith("│") || trimmed.startsWith("|")
    }

    private fun isFileTreeStart(lines: List<String>, index: Int): Boolean {
        if (containsTreeConnector(lines[index])) return true
        // Root directory line followed immediately by ├── or └──
        if (index + 1 < lines.size && containsTreeConnector(lines[index + 1])) {
            val cur = lines[index].trim()
            return cur.isNotEmpty() && !cur.startsWith("#") && !cur.startsWith("```") && cur.length <= 80
        }
        return false
    }

    private fun isBoxOrArrowLine(line: String): Boolean {
        return line.contains("┌") || line.contains("┐") || line.contains("└") || line.contains("┘") ||
            line.contains("──▶") || line.contains("──>") || line.contains("◀──") ||
            line.contains("▼") || line.contains("▲") || line.contains("+---") || line.contains("+===")
    }

    private fun looksLikeAsciiDiagram(lines: List<String>): Boolean {
        if (lines.size < 2) return false
        val boxLines = lines.count { isBoxOrArrowLine(it) }
        return boxLines >= 2
    }

    private fun isBareAsciiDiagramStart(lines: List<String>, index: Int): Boolean {
        if (!isBoxOrArrowLine(lines[index])) return false
        var count = 0
        var j = index
        while (j < lines.size && j < index + 8 && lines[j].trim().isNotEmpty()) {
            if (isBoxOrArrowLine(lines[j]) || lines[j].contains("│")) count++
            j++
        }
        return count >= 2
    }

    private fun parseTableRow(rowLine: String): List<String> {
        val stripped = rowLine.trim().removePrefix("|").removeSuffix("|")
        return stripped.split("|").map { it.trim() }
    }

    /**
     * Parses Mermaid diagrams (flowchart/graph TD & LR, sequenceDiagram, stateDiagram).
     */
    fun parseMermaid(source: String): ClaudeContentBlock.MermaidDiagramBlock {
        val rawLines = source.replace("\r\n", "\n").lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("%%") }

        if (rawLines.isEmpty()) {
            return ClaudeContentBlock.MermaidDiagramBlock(
                diagramType = MermaidDiagramType.UNKNOWN,
                title = null,
                nodes = emptyList(),
                edges = emptyList(),
                rawSource = source
            )
        }

        val firstLine = rawLines.first().lowercase()
        val diagramType = when {
            firstLine.startsWith("sequencediagram") -> MermaidDiagramType.SEQUENCE
            firstLine.startsWith("flowchart lr") || firstLine.startsWith("graph lr") ||
                firstLine.startsWith("flowchart rl") || firstLine.startsWith("graph rl") -> MermaidDiagramType.FLOWCHART_LR
            firstLine.startsWith("flowchart") || firstLine.startsWith("graph") -> MermaidDiagramType.FLOWCHART_TD
            firstLine.startsWith("statediagram") -> MermaidDiagramType.STATE
            else -> MermaidDiagramType.FLOWCHART_TD
        }

        if (diagramType == MermaidDiagramType.SEQUENCE) {
            return parseMermaidSequence(rawLines.drop(1), source)
        }

        return parseMermaidFlowchart(diagramType, rawLines.drop(1), source)
    }

    private fun parseMermaidSequence(lines: List<String>, rawSource: String): ClaudeContentBlock.MermaidDiagramBlock {
        val participants = linkedSetOf<String>()
        val aliasMap = mutableMapOf<String, String>()
        val steps = mutableListOf<SequenceStep>()

        val participantRegex = Regex("^(?:participant|actor)\\s+([A-Za-z0-9_]+(?:-[A-Za-z0-9_]+)*)(?:\\s+as\\s+(.+))?$", RegexOption.IGNORE_CASE)
        val arrowRegex = Regex("^([A-Za-z0-9_]+(?:-[A-Za-z0-9_]+)*)\\s*(-->>|->>|-->|->|-x|--x)\\s*([A-Za-z0-9_]+(?:-[A-Za-z0-9_]+)*)\\s*:\\s*(.*)$")

        for (line in lines) {
            val pMatch = participantRegex.matchEntire(line)
            if (pMatch != null) {
                val id = pMatch.groupValues[1].trim()
                val label = pMatch.groupValues[2].trim().ifEmpty { id }
                aliasMap[id] = label
                participants.add(label)
                continue
            }
            val aMatch = arrowRegex.matchEntire(line)
            if (aMatch != null) {
                val fromId = aMatch.groupValues[1].trim()
                val arrow = aMatch.groupValues[2]
                val toId = aMatch.groupValues[3].trim()
                val msg = aMatch.groupValues[4].trim()
                val fromLabel = aliasMap[fromId] ?: fromId
                val toLabel = aliasMap[toId] ?: toId
                participants.add(fromLabel)
                participants.add(toLabel)
                steps.add(
                    SequenceStep(
                        from = fromLabel,
                        to = toLabel,
                        message = msg,
                        isDashed = arrow.startsWith("--")
                    )
                )
            }
        }

        return ClaudeContentBlock.MermaidDiagramBlock(
            diagramType = MermaidDiagramType.SEQUENCE,
            title = "Sequence Diagram",
            nodes = participants.map { DiagramNode(it, it, DiagramNodeShape.ROUNDED) },
            edges = emptyList(),
            sequenceSteps = steps,
            participants = participants.toList(),
            rawSource = rawSource
        )
    }

    private fun parseMermaidFlowchart(
        type: MermaidDiagramType,
        lines: List<String>,
        rawSource: String
    ): ClaudeContentBlock.MermaidDiagramBlock {
        val nodeMap = LinkedHashMap<String, DiagramNode>()
        val edges = mutableListOf<DiagramEdge>()

        // Edge patterns: A -->|label| B, A -- label --> B, A -.-> B, A ==> B, A --> B
        val edgeRegex = Regex(
            """^(.+?)\s*(?:(-->|-.->|==>|-->>|->)\s*(?:\|([^|]*)\|)?|--\s+([^->]+?)\s+(-->|-.->|==>))\s*(.+)$"""
        )

        fun registerNode(token: String): String {
            val trimmed = token.trim().trimEnd(';')
            if (trimmed.isEmpty()) return ""
            val parsed = parseNodeToken(trimmed)
            val existing = nodeMap[parsed.id]
            // Prefer explicit labeled/shaped definitions over bare IDs
            if (existing == null || (existing.label == existing.id && parsed.label != parsed.id)) {
                nodeMap[parsed.id] = parsed
            }
            return parsed.id
        }

        for (rawLine in lines) {
            val line = rawLine.trim().trimEnd(';')
            if (line.isEmpty() ||
                line.startsWith("subgraph", ignoreCase = true) ||
                line.equals("end", ignoreCase = true) ||
                line.startsWith("classDef", ignoreCase = true) ||
                line.startsWith("style ", ignoreCase = true) ||
                line.startsWith("class ", ignoreCase = true) ||
                line.startsWith("direction ", ignoreCase = true)
            ) {
                continue
            }

            // State diagram: StateA --> StateB : event
            if (type == MermaidDiagramType.STATE && line.contains("-->")) {
                val parts = line.split("-->", limit = 2)
                val fromToken = parts[0].trim().let { if (it == "[*]") "Start" else it }
                val rightParts = parts[1].split(":", limit = 2)
                val toToken = rightParts[0].trim().let { if (it == "[*]") "End" else it }
                val label = rightParts.getOrNull(1)?.trim().orEmpty()
                val fromId = registerNode(fromToken)
                val toId = registerNode(toToken)
                if (fromId.isNotEmpty() && toId.isNotEmpty()) {
                    edges.add(DiagramEdge(fromId, toId, label))
                }
                continue
            }

            val edgeMatch = edgeRegex.matchEntire(line)
            if (edgeMatch != null) {
                val leftPart = edgeMatch.groupValues[1].trim()
                val arrow1 = edgeMatch.groupValues[2]
                val pipeLabel = edgeMatch.groupValues[3].trim()
                val inlineLabel = edgeMatch.groupValues[4].trim()
                val arrow2 = edgeMatch.groupValues[5]
                val rightPart = edgeMatch.groupValues[6].trim()

                val label = pipeLabel.ifEmpty { inlineLabel }
                val isDashed = arrow1.contains("-.") || arrow2.contains("-.")

                // Support chained edges or '&' multi-targets simply
                val leftIds = leftPart.split("&").map { registerNode(it) }.filter { it.isNotEmpty() }
                val rightIds = rightPart.split("&").map { registerNode(it) }.filter { it.isNotEmpty() }
                for (lId in leftIds) {
                    for (rId in rightIds) {
                        edges.add(DiagramEdge(lId, rId, label, isDashed))
                    }
                }
            } else {
                // Standalone node definition
                val parsed = parseNodeToken(line)
                if (parsed.id.isNotEmpty() && parsed.label != parsed.id) {
                    nodeMap[parsed.id] = parsed
                }
            }
        }

        val title = when (type) {
            MermaidDiagramType.FLOWCHART_LR -> "Flowchart (Left → Right)"
            MermaidDiagramType.FLOWCHART_TD -> "Flowchart (Top → Down)"
            MermaidDiagramType.STATE -> "State Diagram"
            else -> "Diagram"
        }

        return ClaudeContentBlock.MermaidDiagramBlock(
            diagramType = type,
            title = title,
            nodes = nodeMap.values.toList(),
            edges = edges,
            rawSource = rawSource
        )
    }

    private fun parseNodeToken(token: String): DiagramNode {
        val clean = token.trim()
        // Circle: A((Label))
        Regex("""^([A-Za-z0-9_\-]+)\(\((.+)\)\)$""").matchEntire(clean)?.let {
            return DiagramNode(it.groupValues[1], cleanLabel(it.groupValues[2]), DiagramNodeShape.CIRCLE)
        }
        // Stadium/Rounded: A([Label]) or A(Label)
        Regex("""^([A-Za-z0-9_\-]+)\(\[?(.+?)\]?\)$""").matchEntire(clean)?.let {
            return DiagramNode(it.groupValues[1], cleanLabel(it.groupValues[2]), DiagramNodeShape.ROUNDED)
        }
        // Diamond: A{Label}
        Regex("""^([A-Za-z0-9_\-]+)\{(.+)\}$""").matchEntire(clean)?.let {
            return DiagramNode(it.groupValues[1], cleanLabel(it.groupValues[2]), DiagramNodeShape.DIAMOND)
        }
        // Rect: A[Label]
        Regex("""^([A-Za-z0-9_\-]+)\[(.+)\]$""").matchEntire(clean)?.let {
            return DiagramNode(it.groupValues[1], cleanLabel(it.groupValues[2]), DiagramNodeShape.RECT)
        }
        // Bare ID
        val safeId = clean.replace(Regex("[^A-Za-z0-9_\\-]"), "_").ifEmpty { clean }
        return DiagramNode(safeId, cleanLabel(clean), DiagramNodeShape.RECT)
    }

    private fun cleanLabel(raw: String): String {
        return raw.trim().removeSurrounding("\"").removeSurrounding("'")
            .replace("<br/>", "\n")
            .replace("<br>", "\n")
    }

    /**
     * Parses an ASCII directory tree (├──, └──, │) into a nested FileTreeNode hierarchy.
     */
    fun parseAsciiFileTree(raw: String, title: String? = null): ClaudeContentBlock.FileTreeBlock {
        val lines = raw.replace("\r\n", "\n").lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) {
            return ClaudeContentBlock.FileTreeBlock(title, emptyList(), raw)
        }

        class MutableNode(
            val name: String,
            var isDirectory: Boolean,
            val annotation: String,
            val depth: Int,
            val children: MutableList<MutableNode> = mutableListOf()
        )

        val roots = mutableListOf<MutableNode>()
        val stack = ArrayDeque<MutableNode>()

        for (line in lines) {
            val connectorIdx = listOf(
                line.indexOf("├──"),
                line.indexOf("└──"),
                line.indexOf("├─"),
                line.indexOf("└─")
            ).filter { it >= 0 }.minOrNull()

            val depth: Int
            val contentPart: String
            if (connectorIdx != null) {
                depth = (connectorIdx / 4) + 1
                contentPart = line.substring(connectorIdx)
                    .removePrefix("├──")
                    .removePrefix("└──")
                    .removePrefix("├─")
                    .removePrefix("└─")
                    .trim()
            } else {
                val leadingSpaces = line.indexOfFirst { !it.isWhitespace() && it != '│' && it != '|' }.coerceAtLeast(0)
                depth = leadingSpaces / 4
                contentPart = line.trim().trimStart('│', '|').trim()
            }

            if (contentPart.isEmpty()) continue

            val (rawName, annotation) = splitNameAndAnnotation(contentPart)
            val isDir = rawName.endsWith("/")
            val cleanName = rawName.trimEnd('/')
            if (cleanName.isEmpty()) continue

            val node = MutableNode(cleanName, isDir, annotation, depth)

            while (stack.isNotEmpty() && stack.last().depth >= depth) {
                stack.removeLast()
            }

            if (stack.isEmpty()) {
                roots.add(node)
            } else {
                val parent = stack.last()
                parent.isDirectory = true
                parent.children.add(node)
            }
            stack.addLast(node)
        }

        fun freeze(node: MutableNode, parentPath: String): FileTreeNode {
            val fullPath = if (parentPath.isEmpty()) node.name else "$parentPath/${node.name}"
            val frozenChildren = node.children.map { freeze(it, fullPath) }
            return FileTreeNode(
                name = node.name,
                fullPath = fullPath,
                isDirectory = node.isDirectory || frozenChildren.isNotEmpty(),
                annotation = node.annotation,
                children = frozenChildren
            )
        }

        return ClaudeContentBlock.FileTreeBlock(
            title = title ?: "Files Infrastructure",
            rootNodes = roots.map { freeze(it, "") },
            rawText = raw
        )
    }

    private fun splitNameAndAnnotation(text: String): Pair<String, String> {
        val hashIdx = text.indexOf(" #")
        if (hashIdx > 0) {
            return Pair(text.substring(0, hashIdx).trim(), text.substring(hashIdx + 2).trim())
        }
        val slashCommentIdx = text.indexOf(" //")
        if (slashCommentIdx > 0) {
            return Pair(text.substring(0, slashCommentIdx).trim(), text.substring(slashCommentIdx + 3).trim())
        }
        val emDashIdx = text.indexOf(" — ")
        if (emDashIdx > 0) {
            return Pair(text.substring(0, emDashIdx).trim(), text.substring(emDashIdx + 3).trim())
        }
        val dashIdx = text.indexOf(" - ")
        if (dashIdx > 0) {
            return Pair(text.substring(0, dashIdx).trim(), text.substring(dashIdx + 3).trim())
        }
        return Pair(text.trim(), "")
    }

    /**
     * Extracts touched/referenced files from Claude Code tool steps and response text.
     */
    fun extractTouchedFiles(
        steps: List<SubagentStep>,
        content: String = ""
    ): List<TouchedFileItem> {
        val byPath = LinkedHashMap<String, TouchedFileItem>()

        fun record(rawPath: String, action: FileActionType, toolName: String) {
            val normalized = normalizeFilePath(rawPath) ?: return
            val existing = byPath[normalized]
            if (existing == null || action.priority > existing.action.priority) {
                byPath[normalized] = TouchedFileItem(normalized, action, toolName)
            }
        }

        for (step in steps) {
            val lowerName = step.name.lowercase()
            val action = when {
                lowerName.contains("write") || lowerName.contains("create") -> FileActionType.CREATED
                lowerName.contains("edit") || lowerName.contains("replace") || lowerName.contains("patch") -> FileActionType.EDITED
                lowerName.contains("delete") || lowerName.contains("remove") -> FileActionType.DELETED
                lowerName.contains("read") || lowerName.contains("view") || lowerName.contains("cat") -> FileActionType.READ
                lowerName.contains("glob") || lowerName.contains("grep") || lowerName.contains("search") || lowerName.contains("find") -> FileActionType.SEARCHED
                else -> FileActionType.MENTIONED
            }
            for (match in filePathRegex.findAll(step.description)) {
                record(match.groupValues[1], action, step.name)
            }
        }

        // Also scan inline backticked file paths in response text
        if (content.isNotBlank()) {
            val backtickRegex = Regex("`([^`\\n]{3,160})`")
            for (bt in backtickRegex.findAll(content)) {
                val candidate = bt.groupValues[1].trim()
                if (!candidate.contains(" ") && !candidate.startsWith("http")) {
                    for (match in filePathRegex.findAll(candidate)) {
                        record(match.groupValues[1], FileActionType.MENTIONED, "")
                    }
                }
            }
        }

        return byPath.values.toList()
    }

    private fun normalizeFilePath(raw: String): String? {
        val cleaned = raw.trim()
            .trim('"', '\'', '`', ',', ';', ')', '(', '[', ']')
            .removePrefix("./")
        if (cleaned.isEmpty() || cleaned.startsWith("http://") || cleaned.startsWith("https://")) return null
        if (cleaned.length < 3 || cleaned.length > 220) return null
        val fileName = cleaned.substringAfterLast('/')
        if (fileName.isEmpty() || fileName == "." || fileName == "..") return null
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val hasKnownExt = ext.isNotEmpty() && ext in knownExtensions
        val isSpecialFile = fileName in setOf("Dockerfile", "Makefile", "README", "LICENSE", "gradlew", "Podfile")
        if (!hasKnownExt && !isSpecialFile) return null
        return cleaned
    }

    /**
     * Converts a flat list of TouchedFileItem paths into a sorted nested FileTreeNode tree.
     */
    fun buildFileTreeFromPaths(files: List<TouchedFileItem>): List<FileTreeNode> {
        if (files.isEmpty()) return emptyList()

        class TrieNode(
            val name: String,
            val fullPath: String,
            var isDirectory: Boolean = false,
            var action: FileActionType? = null,
            val children: LinkedHashMap<String, TrieNode> = LinkedHashMap()
        )

        val root = TrieNode("", "", isDirectory = true)

        for (file in files) {
            val segments = file.path.trim('/').split('/').filter { it.isNotEmpty() }
            if (segments.isEmpty()) continue
            var current = root
            var builtPath = ""
            segments.forEachIndexed { idx, seg ->
                builtPath = if (builtPath.isEmpty()) seg else "$builtPath/$seg"
                val isLast = idx == segments.lastIndex
                val child = current.children.getOrPut(seg) {
                    TrieNode(name = seg, fullPath = builtPath, isDirectory = !isLast)
                }
                if (!isLast) {
                    child.isDirectory = true
                } else {
                    val existing = child.action
                    if (existing == null || file.action.priority > existing.priority) {
                        child.action = file.action
                    }
                }
                current = child
            }
        }

        fun toImmutable(node: TrieNode): FileTreeNode {
            val sortedChildren = node.children.values
                .map { toImmutable(it) }
                .sortedWith(compareByDescending<FileTreeNode> { it.isDirectory }.thenBy { it.name.lowercase() })
            return FileTreeNode(
                name = node.name,
                fullPath = node.fullPath,
                isDirectory = node.isDirectory || sortedChildren.isNotEmpty(),
                action = node.action,
                children = sortedChildren
            )
        }

        return root.children.values
            .map { toImmutable(it) }
            .sortedWith(compareByDescending<FileTreeNode> { it.isDirectory }.thenBy { it.name.lowercase() })
    }
}
