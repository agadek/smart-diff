package io.github.agadek.smartdiff.ui.merge

import com.intellij.testFramework.LightVirtualFile
import com.intellij.testFramework.fixtures.BasePlatformTestCase

/** The conflict summaries of the Conflicts dialog (merge/10-conflicts-dialog-summaries). */
class ConflictSummariesTest : BasePlatformTestCase() {

    fun `test merge 10 R1 to R5 the summary text`() {
        assertEquals("2 conflicts in method total(Order) · 5 changes merge cleanly", ConflictSummaries.text(2, listOf("method total(Order)"), 5))
        assertEquals("3 conflicts in 2 declarations", ConflictSummaries.text(3, listOf("method a()", "method b()"), 0))
        assertEquals("1 conflict outside declarations · 1 change merges cleanly", ConflictSummaries.text(1, emptyList(), 1))
        assertEquals("1 conflict", ConflictSummaries.text(1, null, 0))
        // R4: conflicts outside declarations beside ones inside are named apart.
        assertEquals("2 conflicts: 1 in method total(Order), 1 outside declarations", ConflictSummaries.text(2, listOf("method total(Order)"), 0, outside = 1))
        assertEquals("4 conflicts: 3 in 2 declarations, 1 outside declarations · 2 changes merge cleanly", ConflictSummaries.text(4, listOf("method a()", "method b()"), 2, outside = 1))
        assertEquals("2 conflicts outside declarations", ConflictSummaries.text(2, emptyList(), 0, outside = 2))
    }

    fun `test merge 10 R4 a conflict outside every declaration is counted apart`() {
        // A conflict in the imports and one in total(int): the outline marks only the method.
        val base = "import a.A;\n\nclass Tax {\n    int total(int a) {\n        return a;\n    }\n}\n"
        val left = "import a.B;\n\nclass Tax {\n    int total(int a) {\n        return a + 1;\n    }\n}\n"
        val right = "import a.C;\n\nclass Tax {\n    int total(int a) {\n        return a * 2;\n    }\n}\n"
        val conflicts = MergeWindowSupport.conflicts(left, base, right)!!
        assertEquals(2, conflicts.size)
        val joined = io.github.agadek.smartdiff.merge.MergeComparison.compare(
            io.github.agadek.smartdiff.engine.registry.EngineRegistry.getInstance(project)
                .select(io.github.agadek.smartdiff.engine.registry.EngineLanguage.of("JAVA", "Tax.java")!!).selected!!,
            io.github.agadek.smartdiff.merge.MergeTexts(base, left, right, io.github.agadek.smartdiff.engine.registry.EngineLanguage.of("JAVA", "Tax.java")!!, "Tax.java"),
            io.github.agadek.smartdiff.engine.api.Cancellation.NONE,
            com.intellij.util.concurrency.AppExecutorUtil.getAppExecutorService(),
        )
        assertEquals(1, MergeOutlineModel.conflictsOutsideRows(joined, conflicts))
    }

    fun `test merge 10 dispose removes the listener and gives the renderer back`() {
        // The plugin unloads without a restart: nothing of it stays in the toolkit or on an open dialog.
        val toolkit = java.awt.Toolkit.getDefaultToolkit()
        val before = toolkit.awtEventListeners.size
        val summaries = ConflictSummaries()
        summaries.install()
        assertEquals(before + 1, toolkit.awtEventListeners.size)
        com.intellij.openapi.util.Disposer.dispose(summaries)
        assertEquals(before, toolkit.awtEventListeners.size)
    }

    fun `test merge 10 R7 a file with no VCS versions has no summary`() {
        assertNull(ConflictSummaries.summarize(LightVirtualFile("Tax.java", "class Tax {}")))
    }
}
