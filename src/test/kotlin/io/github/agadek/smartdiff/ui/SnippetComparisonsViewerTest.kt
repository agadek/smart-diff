package io.github.agadek.smartdiff.ui

import com.intellij.diff.impl.DiffSettingsHolder.DiffSettings
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.openapi.vcs.LocalFilePath
import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.changes.SimpleContentRevision
import com.intellij.testFramework.PlatformTestUtil
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.ui.changes.CrossFileMoveService

/** The outline of two snippets, such as a selection against the clipboard (outline/63). */
class SnippetComparisonsViewerTest : SmartDiffViewerTestCase() {

    // outline/63-snippet-comparisons R1, R2, R3
    fun `test two functions that are not versions of one file are paired and summed up`() {
        val shown = shown(openInSmartDiff(request(OLD, NEW, "Config.kt")))
        assertEquals(listOf("same parameters", "code changed"), shown.summaryParts.take(2).map { it.text })
        assertTrue(shown.result.relationships.any { RelationshipKind.RENAME in it.kinds })
    }

    // outline/63-snippet-comparisons R5
    fun `test a diff of a version control change is as before`() {
        val request = request(OLD, NEW, "Config.kt")
        val path = LocalFilePath("/repo/Config.kt", false)
        request.putUserData(CrossFileMoveService.changeKey()!!, Change(SimpleContentRevision(OLD, path, "abc123"), SimpleContentRevision(NEW, path, "def456")))
        val shown = shown(openInSmartDiff(request))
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
