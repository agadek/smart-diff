package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserNode
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.ui.CompareWithOriginal
import io.github.agadek.smartdiff.ui.MovedCodeChain
import io.github.agadek.smartdiff.ui.MovedCodeFixture
import io.github.agadek.smartdiff.ui.SmartDiffSettings

/** "Compare Moved Code" in the trees' context menus (relationships/12 R4 to R7, R16). */
class MovedCodeSelectionTest : BasePlatformTestCase() {

    private val fixture = MovedCodeFixture()

    private fun fileRow(index: Int): ChangesBrowserNode<*> {
        val change = ReviewTreeFixtures.modified(fixture.files[index].path)
        val summary = FileSummary("1 added", fixture.annotated[index], analyzed = true)
        return ReviewSummaryNode(ChangesBrowserNode.createRoot(), change, summary.text, fileSummary = summary).node
    }

    private fun titles(selection: MovedCodeSelection.Selection) = selection.entries.map(CompareWithOriginal::title)

    fun `test relationships 12 R4 the action follows Copy Refactorings in the shared menu group`() {
        val manager = ActionManager.getInstance()
        val group = manager.getAction(CopySummaryMenus.GROUP_ID) as DefaultActionGroup
        val ids = group.childActionsOrStubs.mapNotNull { manager.getId(it) }
        assertEquals("SmartDiff.ChangesTree.CompareMovedCode", ids[ids.indexOf("SmartDiff.ChangesTree.CopyRefactorings") + 1])
        assertTrue(manager.getAction("SmartDiff.ChangesTree.CompareMovedCode") is CompareMovedCodeAction)
    }

    fun `test relationships 12 R4 R9 a file row gives the moves with an end in it`() {
        // relationships/12 R4, R9: OrderFinder.java has one end of one move.
        val selection = MovedCodeSelection.of(listOf(fileRow(2)))
        assertEquals(listOf("findByCustomer: OrderService.java → OrderFinder.java"), titles(selection))
        assertEquals(0, selection.index)
    }

    fun `test relationships 12 R5 R9 a directory row gives the files under it, each move once`() {
        // relationships/12 R5, R9
        val directory = ChangesBrowserNode.createRoot().apply { (0..2).forEach { add(fileRow(it)) } }
        val selection = MovedCodeSelection.of(listOf(directory))
        assertEquals(
            listOf("findByCustomer: OrderService.java → OrderFinder.java", "countByCustomer: OrderService.java → OrderRepository.java"),
            titles(selection),
        )
        assertTrue(MovedCodeSelection.hasLinks(listOf(directory)))
    }

    fun `test relationships 12 R7 one selected declaration row opens the chain at its move`() {
        // relationships/12 R7
        val file = fileRow(0)
        val count = fixture.annotated[0].flatMap { listOf(it) + it.children }.first { it.crossFileLinks.any { link -> link.other.subject.name == "countByCustomer" } }
        val selection = MovedCodeSelection.of(listOf(file, DeclarationNode(count)))
        assertEquals("two rows open at the first", 0, selection.index)
        val single = MovedCodeSelection.of(listOf(DeclarationNode(count)))
        assertEquals(listOf("countByCustomer: OrderService.java → OrderRepository.java"), titles(single))
        assertEquals(0, single.index)
        val all = MovedCodeSelection.of(listOf(ChangesBrowserNode.createRoot().apply { add(fileRow(0)) }))
        assertEquals(1, MovedCodeChain.indexOf(all.entries, count.crossFileLinks.first()))
    }

    fun `test relationships 12 R6 R16 rows without notes, or the setting off, show no action`() {
        // relationships/12 R6, R16
        val plain = ReviewSummaryNode(ChangesBrowserNode.createRoot(), ReviewTreeFixtures.modified("src/A.java"), "1 changed",
            fileSummary = FileSummary("1 changed", fixture.service.items, analyzed = true))
        assertFalse(MovedCodeSelection.hasLinks(listOf(plain.node)))
        val settings = SmartDiffSettings.getInstance()
        val before = settings.linkCrossFileMoves
        try {
            settings.linkCrossFileMoves = false
            assertFalse(MovedCodeSelection.hasLinks(listOf(fileRow(0))))
            assertTrue(MovedCodeSelection.of(listOf(fileRow(0))).entries.isEmpty())
        } finally {
            settings.linkCrossFileMoves = before
        }
    }
}
