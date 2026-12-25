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
    }

    fun `test merge 10 R7 a file with no VCS versions has no summary`() {
        assertNull(ConflictSummaries.summarize(LightVirtualFile("Tax.java", "class Tax {}")))
    }
}
