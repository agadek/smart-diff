package io.github.agadek.smartdiff.ui

import com.intellij.diff.DiffContentFactory
import com.intellij.diff.contents.DocumentContent
import com.intellij.diff.impl.DiffSettingsHolder.DiffSettings
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.vcs.LocalFilePath
import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.changes.SimpleContentRevision
import com.intellij.openapi.vcs.history.VcsRevisionNumber
import com.intellij.testFramework.PlatformTestUtil
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.ui.changes.CrossFileMoveService
import java.awt.datatransfer.StringSelection

/** The outline of two snippets, such as a selection against the clipboard (outline/63). */
class SnippetComparisonsViewerTest : SmartDiffViewerTestCase() {

    // outline/63-snippet-comparisons R1, R2, R3
    fun `test two functions that are not versions of one file are paired and summed up`() {
        val shown = shown(openInSmartDiff(request(OLD, NEW, "Config.kt")))
        assertEquals(listOf("same parameters", "code changed"), shown.summaryParts.take(2).map { it.text })
        assertTrue(shown.result.relationships.any { RelationshipKind.RENAME in it.kinds })
    }

    // outline/63-snippet-comparisons R3, R4
    fun `test R3 R4 a changed return type is changed code, never the same code`() {
        val old = "fun parse(text: String): Int {\n    return text.length\n}\n"
        val new = "fun parse(text: String): Long {\n    return text.length\n}\n"
        val shown = shown(openInSmartDiff(request(old, new, "Parse.kt")))
        assertEquals(listOf("same parameters", "code changed"), shown.summaryParts.take(2).map { it.text })
    }

    // outline/63-snippet-comparisons R5
    fun `test a diff of a version control change is as before`() {
        val request = request(OLD, NEW, "Config.kt")
        val path = LocalFilePath("/repo/Config.kt", false)
        request.putUserData(CrossFileMoveService.changeKey()!!, Change(SimpleContentRevision(OLD, path, "abc123"), SimpleContentRevision(NEW, path, "def456")))
        assertNotSnippets(shown(openInSmartDiff(request)))
    }

    // outline/63-snippet-comparisons R1, R5
    fun `test R1 R5 a side that is a version control revision is a version of one file`() {
        val request = request(OLD, NEW, "Config.kt")
        val key = SnippetComparison.revisionInfo
        assertNotNull("the platform's REVISION_INFO key is found", key)
        val path = LocalFilePath("/repo/Config.kt", false)
        request.contents.first().putUserData(key!!, com.intellij.openapi.util.Pair(path, VcsRevisionNumber.NULL))
        assertNotSnippets(shown(openInSmartDiff(request)))
    }

    // outline/63-snippet-comparisons R1, R5
    fun `test R1 R5 two sides of one file, as in Local History, are versions of one file`() {
        val file = myFixture.addFileToProject("Config.kt", NEW).virtualFile
        val request = SimpleDiffRequest("Config.kt", DiffContentFactory.getInstance().create(OLD, file), DiffContents.localFile(project, file), "old", "current")
        assertNotSnippets(shown(openInSmartDiff(request)))
    }

    // outline/63-snippet-comparisons R1
    fun `test R1 the clipboard against its editor's file is a snippet comparison`() {
        val file = myFixture.addFileToProject("Config.kt", NEW).virtualFile
        val editorSide = DiffContents.localFile(project, file)
        CopyPasteManager.getInstance().setContents(StringSelection(OLD))
        val clipboard = DiffContentFactory.getInstance().createClipboardContent(project, editorSide) as DocumentContent
        assertSame("the clipboard side names the editor's file", file, clipboard.highlightFile)
        val shown = shown(openInSmartDiff(SimpleDiffRequest("Clipboard", clipboard, editorSide, "Clipboard", "Selection")))
        assertEquals(listOf("same parameters", "code changed"), shown.summaryParts.take(2).map { it.text })
    }

    private fun assertNotSnippets(shown: OutlineState.Shown) {
        assertFalse(shown.summaryParts.any { it.text == "same parameters" || it.text == "code changed" })
        assertFalse(shown.result.relationships.any { RelationshipKind.RENAME in it.kinds })
    }

    private fun openInSmartDiff(request: SimpleDiffRequest): FilteringDiffViewer {
        DiffSettings.getSettings().diffToolsOrder = listOf(FilteringDiffTool::class.java.canonicalName) + savedOrder
        return open(request) as FilteringDiffViewer
    }

    private fun shown(viewer: FilteringDiffViewer): OutlineState.Shown {
        val outline = OutlineController.of(viewer)!!
        PlatformTestUtil.waitWithEventsDispatching({ "no outline result: ${outline.state}" }, { outline.state is OutlineState.Shown }, 10)
        return outline.state as OutlineState.Shown
    }

    private companion object {
        val OLD = """
            fun parseConfigAlt(text: String): Int {
                val parts = text.split(',')
                var total = 0
                for (p in parts) total += p.trim().length
                return total
            }
        """.trimIndent() + "\n"

        val NEW = """
            fun parseConfig(text: String): Int =
                text.lineSequence().map { it.length }.fold(0) { acc, n -> acc + n * 2 }
        """.trimIndent() + "\n"
    }
}
