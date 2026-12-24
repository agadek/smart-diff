package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.util.BooleanGetter
import com.intellij.openapi.util.registry.Registry
import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserNodeRenderer
import com.intellij.openapi.vcs.changes.ui.VcsTreeModelData
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.engine.api.EquivalenceRule
import io.github.agadek.smartdiff.ui.ChangeType
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import io.github.agadek.smartdiff.ui.changes.ReviewTreeFixtures.modified
import javax.swing.tree.TreePath

/**
 * The `Refactoring only` row of the Git log's commit details (changes-tree/12), on a real changes tree whose model is
 * set as the log sets its own, with the Java declaration engine.
 */
class RefactoringOnlyTreeTest : BasePlatformTestCase() {

    private val settings get() = SmartDiffSettings.getInstance()
    private var saved: SmartDiffSettings.SettingsState? = null
    private val service get() = ChangesSummaryService.getInstance(project)

    override fun setUp() {
        super.setUp()
        saved = settings.state
        settings.loadState(SmartDiffSettings.SettingsState())
        service.waitForSummaries()
        service.clear()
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

    private val ordered = """
        class Cart {
            int total() {
                return 1;
            }

            int count() {
                return 0;
            }
        }
    """.trimIndent()

    /** [ordered] with its two methods swapped: both are moved, nothing else changed. */
    private val swapped = """
        class Cart {
            int count() {
                return 0;
            }

            int total() {
                return 1;
            }
        }
    """.trimIndent()

    /** [ordered] reformatted. */
    private val reformatted = """
        class Cart {
            int total() { return 1; }

            int count() { return 0; }
        }
    """.trimIndent()

    private fun refactored(name: String = "Cart.java", old: String = ordered, new: String = swapped): Change = modified(name, old, new)

    private fun summarized(changes: List<Change>, adapter: ReviewTreeAdapter = GitLogTreeAdapter()): TestReviewTree {
        val tree = TestReviewTree(project)
        ReviewTreeSummaries(project, tree, adapter, testRootDisposable)
        tree.showChanges(changes)
        settle(tree)
        return tree
    }

    private fun settle(tree: TestReviewTree) {
        service.waitForSummaries()
        Thread.sleep(ChangesSummaryService.REFRESH_DELAY_MILLIS + 100)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        tree.rebuildTree()
    }

    private fun marker(tree: TestReviewTree): RefactoringOnlyNode? =
        tree.root.children().toList().filterIsInstance<RefactoringOnlyNode>().singleOrNull()

    fun `test changes-tree 12 R1 R2 R3 a refactoring-only commit gets the row first`() {
        // changes-tree/12-refactoring-only-commits R1, R2, R3, R5, R6
        val tree = summarized(listOf(refactored("Cart.java"), refactored("Order.java", new = reformatted)))

        val row = marker(tree)
        assertNotNull("the row is shown", row)
        assertSame("the row is first", row, tree.root.getChildAt(0))
        val renderer = ChangesBrowserNodeRenderer(project, BooleanGetter { false }, false)
        row!!.render(renderer, false, false, false)
        val text = renderer.getCharSequence(false).toString()
        assertTrue(text, text.startsWith(RefactoringOnly.TEXT))
        assertTrue(text, text.endsWith("2 files · moved, formatting-only"))
        assertEquals(RefactoringOnly.TOOLTIP, row.tooltip)
    }

    fun `test changes-tree 12 R20 a commit that only changes a comment says so`() {
        // changes-tree/12-refactoring-only-commits R20
        val old = "class Cart {\n    // The total.\n    int total() { return 1; }\n}\n"
        val row = marker(summarized(listOf(modified("Cart.java", old, old.replace("The total", "The sum of all items")))))
        assertNotNull("the row is shown", row)
        val renderer = ChangesBrowserNodeRenderer(project, BooleanGetter { false }, false)
        row!!.render(renderer, false, false, false)
        val text = renderer.getCharSequence(false).toString()
        assertTrue(text, text.startsWith("Comments only"))
        assertTrue(text, text.endsWith("1 file · comment-only"))
    }

    fun `test changes-tree 12 R21 a renamed method keeps the row only at high confidence`() {
        // changes-tree/12-refactoring-only-commits R21
        val old = """
            class Cart {
                int total(int[] prices) {
                    int sum = 0;
                    for (int price : prices) {
                        sum += price;
                    }
                    return sum;
                }
            }
        """.trimIndent()
        val rename = listOf(modified("Cart.java", old, old.replace("total(", "totalPrice(")))

        val row = marker(summarized(rename))
        assertNotNull("a clear rename keeps the row", row)
        val renderer = ChangesBrowserNodeRenderer(project, BooleanGetter { false }, false)
        row!!.render(renderer, false, false, false)
        val text = renderer.getCharSequence(false).toString()
        assertTrue(text, text.startsWith(RefactoringOnly.TEXT))
        assertTrue(text, text.endsWith("1 file · rename candidate"))

        // The engine's own score for the same rename, below a stricter high threshold.
        val key = Registry.get(SmartDiffSettings.CONFIDENCE_KEY)
        val previous = key.asString()
        try {
            key.setValue("1.0,0.7")
            assertNull("the pairing may be wrong", marker(summarized(rename)))
        } finally {
            key.setValue(previous)
        }
        assertNotNull("the row is back with the default thresholds", marker(summarized(rename)))
    }

    fun `test changes-tree 12 R4 R5 a commit with a behaviour change gets no row`() {
        // changes-tree/12-refactoring-only-commits R4, R5
        val tree = summarized(listOf(refactored(), modified("Order.java")))
        assertNull(marker(tree))
    }

    fun `test changes-tree 12 R1 only the Git log marks commits`() {
        // changes-tree/12-refactoring-only-commits R1
        val tree = summarized(listOf(refactored()), TestAdapter())
        assertNull(marker(tree))
    }

    fun `test changes-tree 12 R13 a file shown twice gets no row`() {
        // changes-tree/12-refactoring-only-commits R13
        val tree = summarized(listOf(refactored(), modified("Cart.java", ordered, swapped, oldNumber = "3", newNumber = "4")))
        assertNull(marker(tree))
    }

    fun `test changes-tree 12 R13 a tree with more than 500 files gets no row`() {
        // changes-tree/12-refactoring-only-commits R13
        val changes = (0..ChangesSummaryModifier.MAX_FILES).map { refactored("Cart$it.java") }
        assertNull(marker(summarized(changes)))
    }

    fun `test changes-tree 12 R7 the row follows the rewrite rules without comparing again`() {
        // changes-tree/12-refactoring-only-commits R7
        settings.markRewriteOnly = true
        val change = modified("Hex.java", "class Hex {\n    int value() { return 0x1F; }\n}\n", "class Hex {\n    int value() { return 31; }\n}\n")
        val tree = summarized(listOf(change))
        assertEquals("1 file · rewrite-only", marker(tree)?.row?.detail)

        val revision = settings.treeRevision
        settings.disabledEquivalenceRules = setOf(EquivalenceRule.JAVA_NUMERIC_LITERALS.name)
        assertTrue("turning the rule off rebuilds the tree", settings.treeRevision > revision)
        tree.rebuildTree()
        assertNull("the rule is off", marker(tree))

        settings.disabledEquivalenceRules = emptySet()
        settings.markRewriteOnly = false
        tree.rebuildTree()
        assertNull("the option is off", marker(tree))
        settings.markRewriteOnly = true
        tree.rebuildTree()
        assertNotNull("both on again", marker(tree))
        val revisions = listOf(change.beforeRevision, change.afterRevision).map { it as CountingRevision }
        assertEquals("no comparison runs again", listOf(1, 1), revisions.map { it.reads })
    }

    fun `test changes-tree 12 R12 a binary file keeps the commit unmarked`() {
        // changes-tree/12-refactoring-only-commits R12
        val tree = summarized(listOf(refactored(), modified("image.png")))
        assertNull(marker(tree))
    }

    fun `test changes-tree 12 R12 a generated file keeps the commit unmarked whatever marking is set to`() {
        // changes-tree/12-refactoring-only-commits R12
        val header = "// @generated\n"
        for (mark in listOf(true, false)) {
            service.clear()
            settings.markGeneratedFiles = mark
            settings.summarizeGeneratedFiles = true
            val change = refactored("Gen.java", header + ordered, header + swapped)
            val tree = summarized(listOf(change))
            assertNull("marking generated files: $mark", marker(tree))
            if (!mark) {
                val summary = tree.root.depthFirstEnumeration().toList().filterIsInstance<ReviewSummaryNode>().single()
                assertFalse("the summary stays as the setting says", summary.summary.startsWith(ChangesSummaryService.GENERATED))
            }
        }
    }

    fun `test changes-tree 12 R11 a file with the same content counts and keeps its row`() {
        // changes-tree/12-refactoring-only-commits R11
        val alone = marker(summarized(listOf(refactored())))?.row
        assertNotNull("the refactored file alone is marked", alone)
        val same = modified("Same.java", ordered, ordered)
        val tree = summarized(listOf(refactored(), same))

        val row = marker(tree)?.row
        assertEquals("the file counts", 2, row?.files)
        assertEquals("the file adds no label", alone!!.labels, row?.labels)

        settings.markRefactoringOnlyCommits = false
        service.clear()
        val before = summarized(listOf(refactored(), modified("Same.java", ordered, ordered)))
        assertEquals("its row stays as it was before", sameRow(before), sameRow(tree))
    }

    /** What the tree shows for `Same.java`: its summary, or null for the platform's own row. */
    private fun sameRow(tree: TestReviewTree): String? =
        tree.fileRows().filterIsInstance<ReviewSummaryNode>().singleOrNull { it.change.afterRevision?.file?.name == "Same.java" }?.summary

    fun `test changes-tree 12 R16 R18 R19 filters do not change the row and the settings turn it off`() {
        // changes-tree/12-refactoring-only-commits R16, R18, R19
        settings.hiddenChangeTypes = setOf(ChangeType.MOVED)
        settings.showReviewTreeDeclarations = false
        assertNotNull("filters and declarations off keep the row", marker(summarized(listOf(refactored()))))

        settings.markRefactoringOnlyCommits = false
        assertNull("the setting turns it off", marker(summarized(listOf(refactored()))))

        settings.markRefactoringOnlyCommits = true
        settings.showChangesSummary = false
        assertNull("with both summary settings off nothing is computed", marker(summarized(listOf(refactored()))))
    }

    fun `test changes-tree 12 R17 the row is not a change`() {
        // changes-tree/12-refactoring-only-commits R17
        val change = refactored()
        val tree = summarized(listOf(change))
        val row = marker(tree)!!

        assertEquals(listOf(change), VcsTreeModelData.all(tree).userObjects(Change::class.java))
        assertEquals("the file count is the platform's", 1, tree.root.fileCount)
        tree.selectionPath = TreePath(row.path)
        assertEquals(emptyList<Change>(), VcsTreeModelData.selected(tree).userObjects(Change::class.java))
    }

    fun `test changes-tree 12 R14 R15 no row while summaries are computed and no extra comparison`() {
        // changes-tree/12-refactoring-only-commits R14, R15
        val change = refactored()
        val tree = TestReviewTree(project)
        ReviewTreeSummaries(project, tree, GitLogTreeAdapter(), testRootDisposable)
        tree.showChanges(listOf(change))
        assertNull("no row before the summary is known", marker(tree))
        settle(tree)
        assertNotNull(marker(tree))
        val revisions = listOf(change.beforeRevision, change.afterRevision).map { it as CountingRevision }
        assertEquals("each side is read once", listOf(1, 1), revisions.map { it.reads })
        tree.rebuildTree()
        assertNotNull("the row is rebuilt from the cache", marker(tree))
        assertEquals(listOf(1, 1), revisions.map { it.reads })
    }
}
