package io.github.agadek.smartdiff.ui.changes

import com.intellij.ide.PowerSaveMode
import com.intellij.openapi.vcs.FilePath
import com.intellij.openapi.vcs.VcsException
import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.changes.SimpleContentRevision
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.vcs.log.Hash
import com.intellij.vcs.log.VcsShortCommitDetails
import com.intellij.vcs.log.impl.HashImpl
import com.intellij.vcsUtil.VcsUtil
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ComparisonEngine
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.references.ReferencePass
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import io.github.agadek.smartdiff.ui.changes.ReviewTreeFixtures.modified
import java.lang.reflect.Proxy
import java.util.concurrent.CopyOnWriteArrayList
import javax.swing.JPanel
import javax.swing.JTable
import javax.swing.JViewport

/** Which commits of the Git log's list get the `refactoring only` tag, and when they are compared (changes-tree/14). */
class RefactoringOnlyCommitsTest : BasePlatformTestCase() {

    private val settings get() = SmartDiffSettings.getInstance()
    private var saved: SmartDiffSettings.SettingsState? = null
    private lateinit var service: RefactoringOnlyCommits
    private lateinit var root: VirtualFile

    /** The hashes of each read, in order. */
    private val loads = CopyOnWriteArrayList<List<String>>()
    private val commits = HashMap<String, List<Change>>()
    private val loader = CommitChangesLoader { _, hashes ->
        loads += hashes
        hashes.mapNotNull { hash -> commits[hash]?.let { hash to it } }.toMap()
    }

    override fun setUp() {
        super.setUp()
        saved = settings.state
        settings.loadState(SmartDiffSettings.SettingsState())
        // No summary or answer is left over from another test.
        ChangesSummaryService.getInstance(project).clear()
        service = RefactoringOnlyCommits(project)
        root = myFixture.tempDirFixture.findOrCreateDir("repo")
    }

    override fun tearDown() {
        try {
            service.dispose()
            PowerSaveMode.setEnabled(false)
            saved?.let(settings::loadState)
        } catch (e: Throwable) {
            addSuppressedException(e)
        } finally {
            super.tearDown()
        }
    }

    private val old = """
        class Cart {
            // The total.
            int total() {
                return 1;
            }

            int count() {
                return 0;
            }
        }
    """.trimIndent()

    private val reformatted = old.replace("int count() {\n        return 0;\n    }", "int count() { return 0; }")

    private fun refactoring(name: String = "Cart.java") = modified(name, old, reformatted)

    private fun ask(hash: String): Boolean = service.isMarked(LogCommit(root, hash), loader)

    /** The answer for [changes] once it is known. */
    private fun decided(hash: String, vararg changes: Change): Boolean {
        commits[hash] = changes.toList()
        assertFalse("not known yet", ask(hash))
        service.waitForCommits()
        return ask(hash)
    }

    fun `test changes-tree 14 R1 R2 only a refactoring-only commit is marked`() {
        // changes-tree/14-refactoring-only-commit-tags R1, R2
        assertTrue("reformatted", decided("a1", refactoring(), refactoring("Order.java")))
        assertFalse("one file changes behaviour", decided("a2", refactoring(), modified("Order.java")))
        assertFalse("a changed comment needs reading", decided("a3", modified("Cart.java", old, old.replace("The total", "The sum"))))
    }

    fun `test changes-tree 14 R2 a move between the commit's files counts`() {
        // changes-tree/14-refactoring-only-commit-tags R2; changes-tree/12 R8
        val method = "    int total(int[] prices) {\n        int sum = 0;\n        for (int price : prices) {\n            sum += price;\n        }\n        return sum;\n    }\n"
        val cart = "class Cart {\n    int count() { return 0; }\n"
        val order = "class Order {\n    int size() { return 3; }\n"
        val from = modified("Cart.java", "$cart$method}\n", "$cart}\n")
        assertTrue(decided("b1", from, modified("Order.java", "$order}\n", "$order$method}\n")))
        assertFalse("the other end is missing", decided("b2", from))
    }

    fun `test changes-tree 14 R3 a merge, a first commit and a large commit are not compared`() {
        // changes-tree/14-refactoring-only-commit-tags R3
        val shared = RefactoringOnlyCommits.getInstance(project)
        assertEquals("", RefactoringOnlyColumn.tag(project, details("c1", parents = 0), loader))
        assertEquals("", RefactoringOnlyColumn.tag(project, details("c2", parents = 2), loader))
        assertEquals("", RefactoringOnlyColumn.tag(project, null, loader))
        shared.waitForCommits()
        assertEmpty(loads)

        val many = Array(RefactoringOnlyCommits.MAX_FILES + 1) { refactoring("Cart$it.java") }
        assertFalse(decided("c3", *many))
        assertEquals("no file is read", 0, many.sumOf { (it.afterRevision as CountingRevision).reads })
    }

    fun `test changes-tree 14 R1 the column shows the tag`() {
        // changes-tree/14-refactoring-only-commit-tags R1
        val details = details("d1", parents = 1)
        commits[details.id.asString()] = listOf(refactoring())
        // The project's own service may still know a hidden log table of another test.
        val shared = RefactoringOnlyCommits.getInstance(project)
        val table = JPanel()
        shared.watch(table) { setOf(LogCommit(root, details.id.asString())) }
        assertEquals("", RefactoringOnlyColumn.tag(project, details, loader))
        shared.waitForCommits()
        assertEquals("refactoring only", RefactoringOnlyColumn.tag(project, details, loader))
        shared.watch(table) { emptySet() }
    }

    fun `test changes-tree 14 R4 R6 a commit is compared once and stops at its first changed file`() {
        // changes-tree/14-refactoring-only-commit-tags R4, R6
        val second = refactoring("Order.java")
        assertFalse(decided("e1", modified("Cart.java"), second))
        repeat(3) { ask("e1") }
        service.waitForCommits()
        assertEquals(listOf(listOf("e1")), loads)
        assertEquals("the file after the changed one is not read", 0, (second.afterRevision as CountingRevision).reads)
    }

    fun `test changes-tree 14 R5 the newest rows come first and only so many wait`() {
        // changes-tree/14-refactoring-only-commit-tags R5
        val asked = (1..RefactoringOnlyCommits.MAX_WAITING + 5).map { "f$it" }
        asked.forEach { ask(it) }
        assertEmpty("nothing is read while rows are still being painted", loads)
        service.waitForCommits()
        assertEquals("newest first, without the oldest", asked.drop(5).reversed(), loads.flatten())
        assertTrue(loads.all { it.size <= RefactoringOnlyCommits.BATCH })
    }

    fun `test changes-tree 14 R7 a rule turned off takes the tag away`() {
        // changes-tree/14-refactoring-only-commit-tags R7
        assertTrue(decided("g1", refactoring()))
        settings.linkCrossFileMoves = !settings.linkCrossFileMoves
        assertFalse("asked again under the new settings", ask("g1"))
        service.waitForCommits()
        assertTrue(ask("g1"))
        assertEquals(2, loads.size)
    }

    fun `test changes-tree 14 R8 R9 nothing is compared with the setting off or in power save mode`() {
        // changes-tree/14-refactoring-only-commit-tags R8, R9
        commits["h1"] = listOf(refactoring())
        settings.markRefactoringOnlyCommits = false
        assertFalse(RefactoringOnlyColumn().isAvailable(project, listOf(root)))
        ask("h1")
        settings.markRefactoringOnlyCommits = true
        assertTrue(RefactoringOnlyColumn().isAvailable(project, listOf(root)))
        PowerSaveMode.setEnabled(true)
        ask("h1")
        service.waitForCommits()
        assertEmpty(loads)
        PowerSaveMode.setEnabled(false)
        assertTrue(decided("h1", refactoring()))
    }

    fun `test changes-tree 14 R4 a commit Git cannot read is not asked for again`() {
        // changes-tree/14-refactoring-only-commit-tags R4
        var reads = 0
        service.retryMillis = listOf(0L, 0L)
        val failing = CommitChangesLoader { _, _ -> reads++; throw VcsException("no such commit") }
        val commit = LogCommit(root, "i1")
        repeat(5) {
            assertFalse(service.isMarked(commit, failing))
            service.waitForCommits()
        }
        assertEquals("once, and once more for each retry", 3, reads)
    }

    fun `test changes-tree 14 R4 only the commits still on screen are compared`() {
        // changes-tree/14-refactoring-only-commit-tags R4
        val table = JPanel()
        var shown = setOf("j3", "j4")
        service.watch(table) { shown.mapTo(HashSet()) { LogCommit(root, it) } }
        (1..4).forEach { ask("j$it") }
        service.waitForCommits()
        assertEquals("the rows scrolled past are not read", listOf("j4", "j3"), loads.flatten())

        shown = setOf("j1")
        ask("j1")
        service.waitForCommits()
        assertEquals("a row shown again is", listOf("j4", "j3", "j1"), loads.flatten())
    }

    fun `test changes-tree 14 R4 the shown rows are those in the visible part of the table`() {
        // changes-tree/14-refactoring-only-commit-tags R4
        val table = JTable(100, 1)
        table.rowHeight = 20
        table.setSize(100, 2_000)
        val viewport = JViewport()
        viewport.setSize(100, 100)
        viewport.view = table
        table.setSize(100, 2_000)
        table.setLocation(0, -410)
        assertEquals(20..25, RefactoringOnlyColumn.shownRows(table))
        assertEquals(IntRange.EMPTY, RefactoringOnlyColumn.shownRows(JTable(0, 1)))
    }

    /** Runs out of time for its first [timeouts] files, then finds no change. */
    private class SlowEngine(var timeouts: Int) : ComparisonEngine {
        override val id = EngineId("smartdiff.test.slow")
        override val displayName = "Slow (test)"
        override val version = "1"

        override fun supports(languageId: String) = true

        override fun compare(request: ComparisonRequest, cancellation: Cancellation): ComparisonResult =
            if (timeouts-- > 0) ComparisonResult.timedOut(this, 1) else ComparisonResult(id, version, Status.ANALYZED)
    }

    fun `test changes-tree 14 R12 a comparison that ran out of time is tried again and not kept as unmarked`() {
        // changes-tree/14-refactoring-only-commit-tags R12
        ReviewTreeFixtures.maskEngines(testRootDisposable, SlowEngine(timeouts = 1))
        service.retryMillis = listOf(0L)
        assertFalse(decided("k1", refactoring()))
        service.waitForCommits()
        assertTrue("the second try had the time", ask("k1"))
    }

    fun `test changes-tree 14 R12 renamed usages that ran out of time are tried again`() {
        // changes-tree/14-refactoring-only-commit-tags R12
        val summaries = ChangesSummaryService.getInstance(project)
        val before = "class Order {\n    int total() { return 2; }\n    int twice() { return total() * 2; }\n}\n"
        val after = "class Order {\n    int sum() { return 2; }\n    int twice() { return sum() * 2; }\n}\n"
        // The light project's files are not on disk, so the path gives the file itself.
        val virtualFile = myFixture.addFileToProject("Order.java", after).virtualFile
        val file = object : FilePath by VcsUtil.getFilePath(virtualFile.path, false) {
            override fun getVirtualFile(): VirtualFile = virtualFile
        }
        val change = Change(SimpleContentRevision(before, file, "1"), SimpleContentRevision(after, file, "2"))
        var passes = 0
        summaries.passRunner = { projectFile, request, result ->
            passes++
            if (passes == 1) ReferencePass.Outcome(result, ReferencePass.Status.TIMED_OUT)
            else ReferencePass.run(project, projectFile, request, result, Cancellation.NONE)
        }
        service.retryMillis = listOf(0L)
        try {
            assertFalse(decided("l1", change))
            service.waitForCommits()
            assertEquals(2, passes)
            assertTrue("the second try grouped the usages", ask("l1"))
        } finally {
            summaries.passRunner = null
        }
    }

    fun `test changes-tree 14 R12 a file that cannot be read now is not an answer`() {
        // changes-tree/14-refactoring-only-commit-tags R12
        val file = ReviewTreeFixtures.path("Cart.java")
        val change = Change(CountingRevision(null, file, "1"), CountingRevision(old, file, "2"))
        assertNull(ChangesSummaryService.getInstance(project).refactoringOnly(listOf(change)))
    }

    /** A commit row's details with [parents] parents. */
    private fun details(hash: String, parents: Int): VcsShortCommitDetails {
        fun hash(text: String): Hash = HashImpl.build(text.padEnd(40, '0'))
        return Proxy.newProxyInstance(javaClass.classLoader, arrayOf(VcsShortCommitDetails::class.java)) { _, method, _ ->
            when (method.name) {
                "getId" -> hash(hash)
                "getParents" -> List(parents) { hash("$it") }
                "getRoot" -> root
                else -> null
            }
        } as VcsShortCommitDetails
    }
}
