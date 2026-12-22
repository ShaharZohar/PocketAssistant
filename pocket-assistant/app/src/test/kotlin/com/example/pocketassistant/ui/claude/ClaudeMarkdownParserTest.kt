package com.example.pocketassistant.ui.claude

import com.example.pocketassistant.ui.SubagentStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClaudeMarkdownParserTest {

    @Test
    fun `parse handles headings lists callouts tables code and diff blocks`() {
        val md = """
            # Architecture Summary
            
            Here is an **important** update in `AssistantScreen.kt`.
            
            > Note: Tablet layout now uses a two-pane inspector.
            
            - [x] Added Markdown renderer
            - [ ] Optional polish
            
            | Component | Purpose |
            | --- | --- |
            | Parser | Structured blocks |
            | Inspector | Files & Diagrams |
            
            ```kotlin
            fun greet(name: String) = "Hi ${'$'}name"
            ```
            
            ```diff
            - oldLine()
            + newLine()
            ```
        """.trimIndent()

        val blocks = ClaudeMarkdownParser.parse(md)
        assertTrue(blocks.any { it is ClaudeContentBlock.HeadingBlock && it.level == 1 && it.text == "Architecture Summary" })
        assertTrue(blocks.any { it is ClaudeContentBlock.ParagraphBlock && it.text.contains("AssistantScreen.kt") })
        assertTrue(blocks.any { it is ClaudeContentBlock.CalloutBlock && it.lines.first().contains("Tablet layout") })

        val listBlock = blocks.filterIsInstance<ClaudeContentBlock.BulletListBlock>().first()
        assertEquals(2, listBlock.items.size)
        assertEquals(true, listBlock.items[0].isChecked)
        assertEquals(false, listBlock.items[1].isChecked)

        val table = blocks.filterIsInstance<ClaudeContentBlock.TableBlock>().first()
        assertEquals(listOf("Component", "Purpose"), table.headers)
        assertEquals(2, table.rows.size)

        val codeBlocks = blocks.filterIsInstance<ClaudeContentBlock.CodeBlock>()
        assertEquals(2, codeBlocks.size)
        assertEquals("kotlin", codeBlocks[0].language)
        assertFalse(codeBlocks[0].isDiff)
        assertTrue(codeBlocks[1].isDiff)
    }

    @Test
    fun `parseAsciiFileTree parses nested directories files and annotations`() {
        val rawTree = """
            pocket-assistant/
            ├── app/
            │   ├── build.gradle.kts # Gradle config
            │   └── src/
            │       └── MainActivity.kt // Entry point
            └── README.md
        """.trimIndent()

        val treeBlock = ClaudeMarkdownParser.parseAsciiFileTree(rawTree)
        assertEquals(1, treeBlock.rootNodes.size)
        val root = treeBlock.rootNodes.first()
        assertEquals("pocket-assistant", root.name)
        assertTrue(root.isDirectory)
        assertEquals(2, root.children.size)

        val appDir = root.children[0]
        assertEquals("app", appDir.name)
        assertTrue(appDir.isDirectory)
        assertEquals("build.gradle.kts", appDir.children[0].name)
        assertEquals("Gradle config", appDir.children[0].annotation)

        val srcDir = appDir.children[1]
        assertEquals("MainActivity.kt", srcDir.children[0].name)
        assertEquals("Entry point", srcDir.children[0].annotation)
        assertEquals("pocket-assistant/app/src/MainActivity.kt", srcDir.children[0].fullPath)
    }

    @Test
    fun `parse detects mermaid flowchart and sequence diagrams`() {
        val md = """
            ```mermaid
            flowchart LR
                A[Android App] -->|SSE| B(Relay Server)
                B --> C{Claude CLI}
            ```
            
            ```mermaid
            sequenceDiagram
                participant App as PocketAssistant
                participant Relay
                App->>Relay: POST /api/claude
                Relay-->>App: SSE stream
            ```
        """.trimIndent()

        val blocks = ClaudeMarkdownParser.parse(md)
        val diagrams = blocks.filterIsInstance<ClaudeContentBlock.MermaidDiagramBlock>()
        assertEquals(2, diagrams.size)

        val flow = diagrams[0]
        assertEquals(MermaidDiagramType.FLOWCHART_LR, flow.diagramType)
        assertEquals(3, flow.nodes.size)
        assertEquals(DiagramNodeShape.RECT, flow.nodes[0].shape)
        assertEquals(DiagramNodeShape.ROUNDED, flow.nodes[1].shape)
        assertEquals(DiagramNodeShape.DIAMOND, flow.nodes[2].shape)
        assertEquals(2, flow.edges.size)
        assertEquals("SSE", flow.edges[0].label)

        val seq = diagrams[1]
        assertEquals(MermaidDiagramType.SEQUENCE, seq.diagramType)
        assertEquals(listOf("PocketAssistant", "Relay"), seq.participants)
        assertEquals(2, seq.sequenceSteps.size)
        assertFalse(seq.sequenceSteps[0].isDashed)
        assertTrue(seq.sequenceSteps[1].isDashed)
    }

    @Test
    fun `extractTouchedFiles prioritizes stronger actions and builds sorted tree`() {
        val steps = listOf(
            SubagentStep(type = "tool", name = "Read", description = "app/src/main/MainActivity.kt"),
            SubagentStep(type = "tool", name = "Edit", description = "app/src/main/MainActivity.kt"),
            SubagentStep(type = "tool", name = "Write", description = "app/src/main/ui/NewRenderer.kt"),
            SubagentStep(type = "tool", name = "Read", description = "README.md")
        )
        val content = "Updated `app/src/main/MainActivity.kt` and ignore https://example.com/foo.kt."

        val files = ClaudeMarkdownParser.extractTouchedFiles(steps, content)
        assertEquals(3, files.size)
        val mainAct = files.first { it.path == "app/src/main/MainActivity.kt" }
        assertEquals(FileActionType.EDITED, mainAct.action)

        val newRenderer = files.first { it.path == "app/src/main/ui/NewRenderer.kt" }
        assertEquals(FileActionType.CREATED, newRenderer.action)

        val tree = ClaudeMarkdownParser.buildFileTreeFromPaths(files)
        // Directory 'app' sorted before file 'README.md'
        assertEquals(2, tree.size)
        assertEquals("app", tree[0].name)
        assertTrue(tree[0].isDirectory)
        assertEquals("README.md", tree[1].name)
        assertFalse(tree[1].isDirectory)
        assertEquals(FileActionType.READ, tree[1].action)
    }
}
