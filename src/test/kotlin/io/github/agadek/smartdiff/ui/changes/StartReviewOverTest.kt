package io.github.agadek.smartdiff.ui.changes

import com.intellij.notification.Notification
import com.intellij.notification.Notifications
import com.intellij.openapi.vcs.FilePath
import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.changes.SimpleContentRevision
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.vcsUtil.VcsUtil
import io.github.agadek.smartdiff.ui.ClearMarks
import io.github.agadek.smartdiff.ui.MarkContext
import io.github.agadek.smartdiff.ui.ReviewedMark
import io.github.agadek.smartdiff.ui.ReviewedMarks
import io.github.agadek.smartdiff.ui.ReviewedMarksState

/** Starting a review over, and the marks of committed files (outline/57). */
class StartReviewOverTest : BasePlatformTestCase() {

    private val marks get() = ReviewedMarks.getInstance(project)
    private val said = mutableListOf<Notification>()
    private val pullRequest = MarkContext.PULL_REQUEST
    private val commit = MarkContext("abc123", working = false)

    override fun setUp() {
        super.setUp()
        marks.loadState(ReviewedMarksState())
        project.messageBus.connect(testRootDisposable).subscribe(Notifications.TOPIC, object : Notifications {
            override fun notify(notification: Notification) {
                said += notification
            }
        })
    }

    override fun tearDown() {
        try {
            marks.loadState(ReviewedMarksState())
        } catch (e: Throwable) {
            addSuppressedException(e)
        } finally {
            super.tearDown()
        }
    }

    private fun mark(file: String, path: String, context: MarkContext?) =
        marks.add(file, listOf(ReviewedMark(file, path, "f-$path", context = context?.key.orEmpty())))

    private fun paths(file: String) = marks.marksFor(file).map { it.path }.sorted()

    fun `test outline 57 R2 R3 a review starts over in every file and comes back with Undo`() {
        // outline/57-start-review-over R2, R3
        mark("A.java", "a", pullRequest)
        mark("B.java", "b", pullRequest)
        mark("B.java", "local", MarkContext.LOCAL)
        mark("C.java", "c", commit)
        assertEquals(2, marks.filesOf(pullRequest))

        val removed = marks.clearReview(pullRequest)
        assertEquals(setOf("A.java", "B.java"), removed.keys)
        assertEquals(emptyList<String>(), paths("A.java"))
        assertEquals("other reviews keep their marks", listOf("local"), paths("B.java"))
        assertEquals(listOf("c"), paths("C.java"))

        marks.restoreAll(removed)
        assertEquals(listOf("a"), paths("A.java"))
        assertEquals(listOf("b", "local"), paths("B.java"))
    }

    fun `test outline 57 R2 Local Changes owns the marks stored without a review`() {
        mark("A.java", "old", null)
        assertEquals(1, marks.filesOf(MarkContext.LOCAL))
        marks.clearReview(MarkContext.LOCAL)
        assertEquals(emptyList<String>(), paths("A.java"))
    }

    fun `test outline 57 R6 R7 R8 committed files that left Local Changes lose their local marks, with an Undo`() {
        // outline/57-start-review-over R6, R7, R8
        val base = project.basePath!!
        mark("src/A.java", "a", MarkContext.LOCAL)
        mark("src/A.java", "pr", pullRequest)
        mark("src/B.java", "b", MarkContext.LOCAL)
        val committed = CommittedMarks.getInstance(project)
        val stillChanged = mutableSetOf("$base/src/B.java")
        committed.hasLocalChange = { path: FilePath -> path.path in stillChanged }
        committed.committed(listOf(change("$base/src/A.java"), change("$base/src/B.java")))

        committed.updateDone()
        assertEquals("the pull request's mark stays", listOf("pr"), paths("src/A.java"))
        assertEquals("a file still changed keeps its marks", listOf("b"), paths("src/B.java"))
        assertEquals(ClearMarks.committedDone(1), said.single().content)

        Notification.fire(said.single(), said.single().actions.single(), null)
        assertEquals(listOf("a", "pr"), paths("src/A.java"))

        repeat(CommittedMarks.MAX_UPDATES) { committed.updateDone() }
        assertEquals("a file committed in part is left alone", 0, committed.waitingCount())
        stillChanged.clear()
        committed.updateDone()
        assertEquals(listOf("b"), paths("src/B.java"))
    }

    private fun change(path: String): Change {
        val file = VcsUtil.getFilePath(path, false)
        return Change(SimpleContentRevision("old", file, "1"), SimpleContentRevision("new", file, "2"))
    }
}
