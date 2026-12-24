package io.github.agadek.smartdiff.ui.changes

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import io.github.agadek.smartdiff.ui.changes.ReviewTreeFixtures.modified

/** When a diff counts as one file of a change without the others (relationships/09 R26). */
class SingleFileDiffTest : BasePlatformTestCase() {

    private val settings get() = SmartDiffSettings.getInstance()
    private var saved: SmartDiffSettings.SettingsState? = null
    private val service get() = CrossFileMoveService.getInstance(project)

    override fun setUp() {
        super.setUp()
        saved = settings.state
        settings.loadState(SmartDiffSettings.SettingsState())
    }

    override fun tearDown() {
        try {
            saved?.let(settings::loadState)
        } catch (e: Throwable) {
            addSuppressedException(e)
        } finally {
            super.tearDown()
        }
    }

    fun `test relationships 09 R26 a change that no tree holds is a single file and two files compared by hand are not`() {
        // relationships/09-moves-across-files R26
        val found = service.lookUp(modified("Cart.java"), null)
        assertNull(found.set)
        assertTrue(found.isSingleFile)
        assertFalse(service.lookUp(null, "/repo/Cart.java").isSingleFile)
    }

    fun `test relationships 09 R26 a commit's diff is no single file while its tree shows no summaries`() {
        // relationships/09-moves-across-files R26
        settings.showChangesSummary = false
        settings.showReviewTreeDeclarations = false
        val changes = listOf(modified("Cart.java"), modified("Order.java"))
        val tree = TestReviewTree(project)
        ReviewTreeSummaries(project, tree, GitLogTreeAdapter(), testRootDisposable)
        tree.showChanges(changes)
        val found = service.lookUp(changes[0], null)
        assertNull("the tree does not say which changes it holds", found.set)
        assertFalse(found.isSingleFile)

        settings.showReviewTreeDeclarations = true
        tree.rebuildTree()
        assertEquals("with summaries it does", changes, service.lookUp(changes[0], null).set?.changes)
    }

    fun `test relationships 09 R26 a file past the limit of a large commit is no single file`() {
        // relationships/09-moves-across-files R26
        val changes = List(ChangesSummaryModifier.MAX_FILES + 1) { modified("Cart$it.java") }
        val scope = ChangesSummaryService.getInstance(project).createScope(testRootDisposable, refresh = {})
        // A tree records its first files only, so the last one is in no set although its diff comes from the commit.
        scope.changes = changes.dropLast(1)
        val last = service.lookUp(changes.last(), null)
        assertNull(last.set)
        assertFalse(last.isSingleFile)
        assertEquals(ChangesSummaryModifier.MAX_FILES, service.lookUp(changes.first(), null).set?.changes?.size)

        scope.changes = changes.take(2)
        assertTrue("a smaller tree would hold it", service.lookUp(changes.last(), null).isSingleFile)
    }
}
