package io.github.agadek.smartdiff.ui

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Content
import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.api.Presence
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.engine.api.WhitespacePolicy

/** The reviewed-mark service, its fingerprints and its workspace state (outline/12). */
class ReviewedMarksTest : BasePlatformTestCase() {

    private val service get() = ReviewedMarks.getInstance(project)
    private val request = ComparisonRequest("old text here\n", "new text here\n", "JAVA")
    private val node = ChangeNode(
        Subject.Declaration(DeclarationKind.METHOD, "hello", ""),
        TextRange(0, 3), TextRange(0, 3), Presence.MATCHED, content = Content.CHANGED,
    )
    private val result = ComparisonResult(EngineId("e"), "1", Status.ANALYZED, changes = listOf(node))

    override fun setUp() {
        super.setUp()
        service.loadState(ReviewedMarksState())
    }

    override fun tearDown() {
        try {
            service.loadState(ReviewedMarksState())
        } catch (e: Throwable) {
            addSuppressedException(e)
        } finally {
            super.tearDown()
        }
    }

    fun `test outline 12 R1 mark and unmark a node`() {
        // outline/12-reviewed-marks R1
        val path = ReviewedMarks.paths(result)[node]!!
        val fingerprint = ReviewedMarks.fingerprint(node, request)
        val mark = ReviewedMark(fileKey = "src/A.java", path = path, fingerprint = fingerprint, markedAt = 1)

        service.add("src/A.java", listOf(mark))
        assertEquals(listOf(mark.path), service.marksFor("src/A.java").map { it.path })
        assertTrue(service.hasMarks("src/A.java"))
        assertFalse(service.hasMarks("src/B.java"))

        service.removePaths("src/A.java", listOf(path))
        assertTrue("unmarking removes the mark", service.marksFor("src/A.java").isEmpty())
        assertFalse(service.hasMarks("src/A.java"))

        service.add("src/A.java", listOf(mark))
        service.clear("src/A.java")
        assertTrue("Clear removes every mark of the file", service.marksFor("src/A.java").isEmpty())
    }

    fun `test outline 12 R8 a fingerprint matches the marked text and differs after an edit`() {
        // outline/12-reviewed-marks R8
        val path = ReviewedMarks.paths(result)[node]!!
        val fingerprint = ReviewedMarks.fingerprint(node, request)
        val mark = ReviewedMark(path = path, fingerprint = fingerprint)

        assertTrue("the mark matches the shown text", ReviewedMarks.applyMarks(listOf(mark), result, request, WhitespacePolicy.INSIGNIFICANT).reviewed.contains(node))
        val edited = request.copy(newText = "xyz text changed here\n")
        val changed = ReviewedMarks.applyMarks(listOf(mark), result, edited, WhitespacePolicy.INSIGNIFICANT)
        assertFalse("an edit drops the mark", changed.reviewed.contains(node))
        assertEquals(listOf(mark), changed.stale)
        assertTrue("a missing side contributes a dash", ReviewedMarks.fingerprint(node.copy(newRange = null), request).isNotBlank())
    }

    fun `test outline 12 R8 a mismatched mark is deleted when the result is applied`() {
        // outline/12-reviewed-marks R8
        val path = ReviewedMarks.paths(result)[node]!!
        service.add("src/A.java", listOf(ReviewedMark(path = path, fingerprint = "old", markedAt = 1)))
        assertEquals(1, service.marksFor("src/A.java").size)

        val applied = service.apply("src/A.java", result, request, WhitespacePolicy.INSIGNIFICANT)

        assertTrue(applied.reviewed.isEmpty())
        assertTrue(
            "editing back does not bring the mark back; only a changed-since-review mark is left (outline/39 R1)",
            service.marksFor("src/A.java").none { it.isReviewed },
        )
    }

    fun `test outline 39 R1 R2 a reviewed change whose text changed is kept as changed since review`() {
        // outline/39-changed-since-review R1, R2
        val path = ReviewedMarks.paths(result)[node]!!
        service.add("src/A.java", listOf(ReviewedMark(path = path, fingerprint = "old", markedAt = 1)))

        val applied = service.apply("src/A.java", result, request, WhitespacePolicy.INSIGNIFICANT)

        assertTrue("the node is changed since review", node in applied.changed)
        assertFalse("a changed node is not reviewed", node in applied.reviewed)
        val stored = service.marksFor("src/A.java").single()
        assertEquals(ReviewedMark.CHANGED, stored.state)
        assertEquals(ReviewedMarks.fingerprint(node, request), stored.fingerprint)

        val again = service.apply("src/A.java", result, request, WhitespacePolicy.INSIGNIFICANT)
        assertTrue("the stored mark keeps the node changed since review", node in again.changed)

        service.add("src/A.java", listOf(ReviewedMark(path = path, fingerprint = stored.fingerprint, markedAt = 2)))
        val reviewed = service.apply("src/A.java", result, request, WhitespacePolicy.INSIGNIFICANT)
        assertTrue("marking it reviewed replaces the note", node in reviewed.reviewed && node !in reviewed.changed)
        assertEquals(listOf(ReviewedMark.REVIEWED), service.marksFor("src/A.java").map { it.state })
    }

    fun `test outline 39 R1 a rebuild reads the change as changed since review without storing it`() {
        // outline/39-changed-since-review R1; outline/12 R8 (dropStale false)
        val path = ReviewedMarks.paths(result)[node]!!
        val mark = ReviewedMark(path = path, fingerprint = "old", markedAt = 1)
        service.add("src/A.java", listOf(mark))

        val applied = service.apply("src/A.java", result, request, WhitespacePolicy.INSIGNIFICANT, dropStale = false)

        assertTrue(node in applied.changed)
        assertEquals("the reviewed mark is kept for the other text", listOf(ReviewedMark.REVIEWED), service.marksFor("src/A.java").map { it.state })
    }

    fun `test outline 39 R1 a stale review-later flag does not make a change changed since review`() {
        // outline/39-changed-since-review R1
        val path = ReviewedMarks.paths(result)[node]!!
        val flag = ReviewedMark(path = path, fingerprint = "old", state = ReviewedMark.LATER)
        val applied = ReviewedMarks.applyMarks(listOf(flag), result, request, WhitespacePolicy.INSIGNIFICANT)
        assertTrue(applied.changed.isEmpty())
        assertTrue(applied.changedMarks.isEmpty())
    }

    fun `test outline 12 R8 a mark whose path is absent is kept`() {
        // outline/12-reviewed-marks R8
        val mark = ReviewedMark(path = "method absent()", fingerprint = "abc", markedAt = 1)
        service.add("src/A.java", listOf(mark))

        val applied = service.apply("src/A.java", result, request, WhitespacePolicy.INSIGNIFICANT)

        assertTrue(applied.stale.isEmpty())
        assertEquals(listOf(mark.path), service.marksFor("src/A.java").map { it.path })
    }

    fun `test outline 12 R9 a new mark over the limit drops the oldest`() {
        // outline/12-reviewed-marks R9
        val marks = (1..ReviewedMarks.LIMIT + 1).map { i ->
            ReviewedMark(fileKey = "src/A.java", path = "method m$i()", fingerprint = "$i", markedAt = i.toLong())
        }

        service.add("src/A.java", marks)

        val kept = service.marksFor("src/A.java")
        assertEquals(ReviewedMarks.LIMIT, kept.size)
        assertFalse("the oldest mark is dropped", kept.any { it.path == "method m1()" })
        assertTrue("the newest mark is kept", kept.any { it.path == "method m${ReviewedMarks.LIMIT + 1}()" })
    }

    fun `test outline 12 R9 the marks round trip through the workspace state`() {
        // outline/12-reviewed-marks R9
        val mark = ReviewedMark(fileKey = "src/A.java", path = "method hello()", fingerprint = "abc", markedAt = 42)
        val state = ReviewedMarksState().also { it.marks.add(mark) }

        service.loadState(state)

        assertEquals(1, service.getState().marks.size)
        assertEquals(mark.path, service.marksFor("src/A.java").single().path)
        assertEquals("abc", service.getState().marks.single().fingerprint)
        assertEquals(42, service.getState().marks.single().markedAt)
    }

    fun `test outline 12 R10 a file without a project path has no key and keeps marks local`() {
        // outline/12-reviewed-marks R10
        assertNull(ReviewedMarks.keyOf(null, project.basePath))
        assertNull(ReviewedMarks.keyOf("/outside/file.java", project.basePath))
        val key = ReviewedMarks.keyOf(project.basePath + "/src/A.java", project.basePath)
        assertEquals("src/A.java", key)

        // A controller with no key applies local marks without touching the service; the pure apply is the same path.
        val mark = ReviewedMark(path = ReviewedMarks.paths(result)[node]!!, fingerprint = ReviewedMarks.fingerprint(node, request))
        val applied = ReviewedMarks.applyMarks(listOf(mark), result, request, WhitespacePolicy.INSIGNIFICANT)
        assertTrue(applied.reviewed.contains(node))
        assertTrue("no workspace mark was written", service.getState().marks.isEmpty())
    }

    fun `test outline 12 R8 the fingerprint uses the exact text of both sides`() {
        // outline/12-reviewed-marks R8
        val exact = ReviewedMarks.fingerprint(node, request)
        assertEquals(exact, ReviewedMarks.fingerprint(node, request))
        assertTrue("a different text has a different fingerprint", exact != ReviewedMarks.fingerprint(node, request.copy(oldText = "different text\n")))
        assertEquals(64, exact.length)
    }

    fun `test outline 26 R16 R17 a review-later flag is applied and replaces a reviewed mark both ways`() {
        // outline/26-review-buttons R16, R17
        val path = ReviewedMarks.paths(result)[node]!!
        val fingerprint = ReviewedMarks.fingerprint(node, request)
        val mark = ReviewedMark(path = path, fingerprint = fingerprint, markedAt = 1)

        service.add("src/A.java", listOf(mark), ReviewedMark.LATER)
        assertEquals(listOf(ReviewedMark.LATER), service.marksFor("src/A.java").map { it.state })
        val flagged = ReviewedMarks.applyMarks(service.marksFor("src/A.java"), result, request, WhitespacePolicy.INSIGNIFICANT)
        assertTrue("the flag is applied", node in flagged.later)
        assertFalse("a flagged node is not reviewed", node in flagged.reviewed)

        service.add("src/A.java", listOf(mark), ReviewedMark.REVIEWED)
        assertEquals("marking replaces the flag", listOf(ReviewedMark.REVIEWED), service.marksFor("src/A.java").map { it.state })

        service.add("src/A.java", listOf(mark), ReviewedMark.LATER)
        assertEquals("flagging replaces the mark", listOf(ReviewedMark.LATER), service.marksFor("src/A.java").map { it.state })

        service.removePaths("src/A.java", listOf(path), ReviewedMark.REVIEWED)
        assertEquals("unmarking leaves the flag", 1, service.marksFor("src/A.java").size)
        service.removePaths("src/A.java", listOf(path), ReviewedMark.LATER)
        assertTrue("unflagging removes it", service.marksFor("src/A.java").isEmpty())
    }

    fun `test outline 26 R17 a mark stored without a state loads as reviewed`() {
        // outline/26-review-buttons R17
        val path = ReviewedMarks.paths(result)[node]!!
        val state = ReviewedMarksState().apply {
            marks = mutableListOf(ReviewedMark(fileKey = "src/A.java", path = path, fingerprint = ReviewedMarks.fingerprint(node, request), markedAt = 1))
        }
        service.loadState(state)
        val applied = ReviewedMarks.applyMarks(service.marksFor("src/A.java"), result, request, WhitespacePolicy.INSIGNIFICANT)
        assertTrue(node in applied.reviewed)
        assertTrue(applied.later.isEmpty())
    }

    fun `test outline 26 R22 R23 clear removes flags and a stale flag is dropped`() {
        // outline/26-review-buttons R22, R23
        val path = ReviewedMarks.paths(result)[node]!!
        val fingerprint = ReviewedMarks.fingerprint(node, request)
        service.add("src/A.java", listOf(ReviewedMark(path = path, fingerprint = fingerprint, markedAt = 1)), ReviewedMark.LATER)
        assertTrue(service.hasMarks("src/A.java"))
        service.clear("src/A.java")
        assertTrue("Clear Reviewed Marks removes flags too", service.marksFor("src/A.java").isEmpty())

        val flag = ReviewedMark(path = path, fingerprint = fingerprint, state = ReviewedMark.LATER)
        val edited = request.copy(newText = "xyz text changed here\n")
        val applied = ReviewedMarks.applyMarks(listOf(flag), result, edited, WhitespacePolicy.INSIGNIFICANT)
        assertFalse("an edit drops the flag", node in applied.later)
        assertEquals(listOf(flag), applied.stale)
    }

    fun `test outline 12 R18 a diff of another review reads a mark but never drops it`() {
        // outline/12-reviewed-marks R18
        val local = MarkContext("abc123", working = true)
        val olderCommit = MarkContext("def456", working = false)
        val path = ReviewedMarks.paths(result)[node]!!
        val fingerprint = ReviewedMarks.fingerprint(node, request)
        service.add("src/A.java", listOf(ReviewedMark(path = path, fingerprint = fingerprint, markedAt = 1, context = local.key)))

        val older = request.copy(oldText = "abc text here\n", newText = "xyz text here\n")
        val history = service.apply("src/A.java", result, older, WhitespacePolicy.INSIGNIFICANT, dropStale = true, context = olderCommit)
        assertTrue("another review drops nothing", history.stale.isEmpty())
        assertTrue("and makes nothing changed since review", history.changed.isEmpty())
        assertFalse("the other text is not shown as reviewed", node in history.reviewed)
        assertEquals(listOf(ReviewedMark.REVIEWED), service.marksFor("src/A.java").map { it.state })

        val back = service.apply("src/A.java", result, request, WhitespacePolicy.INSIGNIFICANT, dropStale = true, context = local)
        assertTrue("the working copy is still reviewed", node in back.reviewed)

        val shared = service.apply("src/A.java", result, request, WhitespacePolicy.INSIGNIFICANT, dropStale = true, context = olderCommit)
        assertTrue("another review with the same text reads the mark", node in shared.reviewed)
        assertEquals("reading it does not move it", local.key, service.marksFor("src/A.java").single().context)
    }

    fun `test outline 12 R18 the review a mark was made in still drops it on other text`() {
        // outline/12-reviewed-marks R18, outline/39-changed-since-review R1
        val local = MarkContext("abc123", working = true)
        val path = ReviewedMarks.paths(result)[node]!!
        service.add("src/A.java", listOf(ReviewedMark(path = path, fingerprint = ReviewedMarks.fingerprint(node, request), markedAt = 1, context = local.key)))

        val edited = request.copy(newText = "xyz text here\n")
        val applied = service.apply("src/A.java", result, edited, WhitespacePolicy.INSIGNIFICANT, dropStale = true, context = local)
        assertTrue("an edit in the same review makes it changed since review", node in applied.changed)
        val stored = service.marksFor("src/A.java").single()
        assertEquals(ReviewedMark.CHANGED, stored.state)
        assertEquals("the changed-since-review mark keeps the review", local.key, stored.context)
    }

    fun `test outline 12 R18 unmarking in another review leaves the other text's mark`() {
        // outline/12-reviewed-marks R18
        val local = MarkContext("abc123", working = true)
        val olderCommit = MarkContext("def456", working = false)
        val path = ReviewedMarks.paths(result)[node]!!
        service.add("src/A.java", listOf(ReviewedMark(path = path, fingerprint = "local text", markedAt = 1, context = local.key)))
        service.add("src/A.java", listOf(ReviewedMark(path = path, fingerprint = "older text", markedAt = 2, context = olderCommit.key)))
        assertEquals(2, service.marksFor("src/A.java").size)

        service.removePaths("src/A.java", listOf(path), ReviewedMark.REVIEWED, olderCommit, setOf(path to "older text"))
        assertEquals(listOf("local text"), service.marksFor("src/A.java").map { it.fingerprint })
    }

    fun `test outline 12 R19 a mark with no review belongs to the working copy and follows it`() {
        // outline/12-reviewed-marks R19
        val olderCommit = MarkContext("def456", working = false)
        val local = MarkContext("abc123", working = true)
        val path = ReviewedMarks.paths(result)[node]!!
        val fingerprint = ReviewedMarks.fingerprint(node, request)
        service.add("src/A.java", listOf(ReviewedMark(path = path, fingerprint = fingerprint, markedAt = 1)))

        val older = request.copy(newText = "xyz text here\n")
        assertTrue("a commit diff does not own a mark with no review",
            service.apply("src/A.java", result, older, WhitespacePolicy.INSIGNIFICANT, dropStale = true, context = olderCommit).stale.isEmpty())
        assertEquals(1, service.marksFor("src/A.java").size)

        service.apply("src/A.java", result, request, WhitespacePolicy.INSIGNIFICANT, dropStale = true, context = local)
        assertEquals("the working copy adopts it", local.key, service.marksFor("src/A.java").single().context)

        val afterCommit = MarkContext("fff999", working = true)
        service.apply("src/A.java", result, request, WhitespacePolicy.INSIGNIFICANT, dropStale = true, context = afterCommit)
        assertEquals("it follows the working copy to a new base", afterCommit.key, service.marksFor("src/A.java").single().context)
        service.apply("src/A.java", result, request, WhitespacePolicy.INSIGNIFICANT, dropStale = true, context = olderCommit)
        assertEquals("a commit diff never adopts it", afterCommit.key, service.marksFor("src/A.java").single().context)

        val edited = request.copy(newText = "xyz text here\n")
        assertTrue("and the working copy still drops it on other text",
            node in service.apply("src/A.java", result, edited, WhitespacePolicy.INSIGNIFICANT, dropStale = true, context = afterCommit).changed)
    }

    fun `test outline 12 R18 a tree of another review shows no change as changed since review`() {
        // outline/12-reviewed-marks R18, changes-tree/09-review-progress R13
        val local = MarkContext("abc123", working = true)
        val olderCommit = MarkContext("def456", working = false)
        val path = ReviewedMarks.paths(result)[node]!!
        val mark = ReviewedMark(path = path, fingerprint = "local text", markedAt = 1, context = local.key)
        fun index(context: MarkContext) = io.github.agadek.smartdiff.ui.changes.ReviewIndex.of(
            project, "${project.basePath}/src/A.java", result, request, WhitespacePolicy.INSIGNIFICANT, context,
        )
        assertTrue("the commit tree only reads the mark", index(olderCommit).changed(listOf(mark)).isEmpty())
        assertEquals("the working copy's tree shows the change as changed since review", setOf(node), index(local).changed(listOf(mark)).toSet())
        assertEquals("a tree mark carries its review", local.key, index(local).marksOf(listOf(node)).single().context)
    }
}
