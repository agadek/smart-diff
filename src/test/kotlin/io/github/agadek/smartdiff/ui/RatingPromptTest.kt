package io.github.agadek.smartdiff.ui

import com.intellij.ide.util.PropertiesComponent
import com.intellij.notification.Notification
import com.intellij.openapi.project.Project
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase

/** The rating notification and what it counts (settings/06). */
class RatingPromptTest : BasePlatformTestCase() {

    private val state get() = RatingPromptState.getInstance()
    private val marks get() = ReviewedMarks.getInstance(project)
    private var saved: RatingPromptState.Stored? = null
    private var savedToday: (() -> Long)? = null
    private var savedBrowse: ((String) -> Unit)? = null
    private var savedShow: ((Project?, Notification) -> Unit)? = null
    private var day = 20_000L
    private val shown = mutableListOf<Notification>()
    private val browsed = mutableListOf<String>()
    private var next = 0
    private val properties get() = PropertiesComponent.getInstance()
    private var savedShared: String? = null

    override fun setUp() {
        super.setUp()
        saved = state.state
        state.loadState(RatingPromptState.Stored())
        savedShared = properties.getValue(RatingPrompt.SHARED_LAST_ASKED_KEY)
        properties.unsetValue(RatingPrompt.SHARED_LAST_ASKED_KEY)
        marks.loadState(ReviewedMarksState())
        savedToday = RatingPrompt.today
        savedBrowse = RatingPrompt.browse
        savedShow = RatingPrompt.show
        RatingPrompt.today = { day }
        RatingPrompt.browse = { browsed += it }
        RatingPrompt.show = { _, notification -> shown += notification }
        RatingPrompt.countInTests = true
        RatingPrompt.shownThisSession = false
    }

    override fun tearDown() {
        try {
            RatingPrompt.countInTests = false
            RatingPrompt.shownThisSession = false
            savedToday?.let { RatingPrompt.today = it }
            savedBrowse?.let { RatingPrompt.browse = it }
            savedShow?.let { RatingPrompt.show = it }
            saved?.let(state::loadState)
            properties.setValue(RatingPrompt.SHARED_LAST_ASKED_KEY, savedShared)
            marks.loadState(ReviewedMarksState())
        } catch (e: Throwable) {
            addSuppressedException(e)
        } finally {
            super.tearDown()
        }
    }

    fun `test settings 06 R1 only a change newly marked reviewed counts`() {
        // settings/06-rate-smart-diff R1
        val mark = mark()
        marks.add("src/A.java", listOf(mark))
        assertEquals(1, state.reviewedChanges)
        assertEquals(1, state.days)
        assertEquals(setOf(day.toString()), state.state.reviewDays)

        marks.add("src/A.java", listOf(mark))
        assertEquals("the same change again counts nothing", 1, state.reviewedChanges)
        val twice = mark()
        marks.add("src/A.java", listOf(twice, twice))
        assertEquals("one change twice in one call counts once", 2, state.reviewedChanges)
        marks.add("src/A.java", listOf(mark()), ReviewedMark.LATER)
        assertEquals("a review-later flag counts nothing", 2, state.reviewedChanges)
        val flagged = mark()
        marks.add("src/A.java", listOf(flagged), ReviewedMark.LATER)
        marks.add("src/A.java", listOf(flagged))
        assertEquals("a flagged change then reviewed counts", 3, state.reviewedChanges)
    }

    fun `test settings 06 R1 a change unmarked and marked again counts once`() {
        // settings/06-rate-smart-diff R1
        val mark = mark()
        marks.add("src/A.java", listOf(mark))
        marks.removePaths("src/A.java", listOf(mark.path))
        marks.add("src/A.java", listOf(mark))
        assertEquals("mark, unmark, mark counts one change", 1, state.reviewedChanges)

        marks.clear("src/A.java")
        marks.add("src/A.java", listOf(mark))
        assertEquals("clearing and marking again counts nothing extra", 1, state.reviewedChanges)
        assertFalse("the stored state names no file or declaration", state.state.changeKeys.any { "A.java" in it || mark.path in it })
    }

    fun `test settings 06 R1 marks kept only in an outline or a tree count too`() {
        // settings/06-rate-smart-diff R1: a diff whose content has no stored file key keeps its marks out of ReviewedMarks.
        val first = mark()
        val key = RatingPrompt.LOCAL_KEY_PREFIX + "Notes.java"
        RatingPrompt.reviewed(project, RatingPrompt.newlyReviewed(key, emptyList(), listOf(first), ReviewedMark.REVIEWED))
        assertEquals(1, state.reviewedChanges)
        val kept = listOf(ReviewedMark(path = first.path, fingerprint = first.fingerprint, state = ReviewedMark.REVIEWED))
        assertTrue("already reviewed there", RatingPrompt.newlyReviewed(key, kept, listOf(first), ReviewedMark.REVIEWED).isEmpty())
        assertTrue("a flag counts nothing", RatingPrompt.newlyReviewed(key, emptyList(), listOf(mark()), ReviewedMark.LATER).isEmpty())
        RatingPrompt.reviewed(project, RatingPrompt.newlyReviewed(key, emptyList(), listOf(first), ReviewedMark.REVIEWED))
        assertEquals("marked again after an unmark counts once", 1, state.reviewedChanges)
    }

    fun `test settings 06 R9 the state is saved and loaded as it was`() {
        // settings/06-rate-smart-diff R9
        reachThreshold()
        val element = com.intellij.util.xmlb.XmlSerializer.serialize(state.state)
        val loaded = com.intellij.util.xmlb.XmlSerializer.deserialize(element, RatingPromptState.Stored::class.java)
        assertEquals(state.state.changeKeys, loaded.changeKeys)
        assertEquals(state.state.reviewDays, loaded.reviewDays)
        assertEquals(state.askAfterDay, loaded.askAfterDay)
        assertEquals(state.askedTimes, loaded.asked)
    }

    fun `test settings 06 R7 a closed project uses up no ask`() {
        // settings/06-rate-smart-diff R7
        review(18)
        day += 1
        review(1)
        day += 1
        val other = mark()
        RatingPrompt.show = { _, _ -> fail("nothing shows for a disposed project") }
        val disposed = java.lang.reflect.Proxy.newProxyInstance(Project::class.java.classLoader, arrayOf(Project::class.java)) { _, method, _ ->
            when (method.name) {
                "isDisposed" -> true
                "toString" -> "disposed project"
                "hashCode" -> 0
                else -> null
            }
        } as Project
        RatingPrompt.reviewed(disposed, listOf(RatingPrompt.changeKey("src/B.java", other.path, other.fingerprint)))
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertEquals("no ask used up", 0, state.askedTimes)
        assertFalse(RatingPrompt.shownThisSession)
    }

    fun `test settings 06 R2 R3 R4 it asks after 20 changes on 3 days and Rate ends it`() {
        // settings/06-rate-smart-diff R2, R3, R4
        review(10)
        day += 1
        review(10)
        assertTrue("20 changes on 2 days ask nothing", shown.isEmpty())
        day += 5
        review(1)
        val notification = shown.single()
        assertEquals(RatingPrompt.TITLE, notification.title)
        assertEquals(RatingPrompt.TEXT, notification.content)
        assertEquals(listOf(RatingPrompt.RATE, RatingPrompt.LATER, RatingPrompt.NEVER), notification.actions.map { it.templateText })

        RatingPrompt.rate()
        assertEquals("R4", listOf(RatingPrompt.REVIEWS_URL), browsed)
        assertTrue(state.done)
        newSession(day + 30)
        review(1)
        assertEquals("R4: never again", 1, shown.size)
    }

    fun `test settings 06 R5 R10 don't ask again ends it and reset tips keeps it ended`() {
        // settings/06-rate-smart-diff R5, R10
        reachThreshold()
        assertEquals(1, shown.size)
        state.done = true
        FirstRunTips.reset()
        assertTrue("R10", state.done)
        newSession(day + 30)
        review(1)
        assertEquals("R5", 1, shown.size)
    }

    fun `test settings 06 R6 R7 later asks again after 30 days, once a session, 3 times in all`() {
        // settings/06-rate-smart-diff R6, R7
        reachThreshold()
        assertEquals(1, shown.size)
        review(1)
        assertEquals("R7: once a session", 1, shown.size)

        newSession(day + 29)
        review(1)
        assertEquals("R6: not before 30 days", 1, shown.size)
        newSession(day + 1)
        review(1)
        assertEquals("R6: 30 days later", 2, shown.size)

        newSession(day + 30)
        review(1)
        assertEquals(3, shown.size)
        newSession(day + 30)
        review(1)
        assertEquals("R7: 3 times in all", 3, shown.size)
    }

    fun `test settings 06 R6 a showing saved before the 30-day wait still waits 30 days`() {
        // settings/06-rate-smart-diff R6: a state saved by 0.7.2 set askAfterDay to the showing plus 14.
        reachThreshold()
        val legacy = RatingPromptState.Stored().apply {
            changeKeys = LinkedHashSet(state.state.changeKeys)
            reviewDays = LinkedHashSet(state.state.reviewDays)
            asked = 1
            askAfterDay = day + 14
        }
        state.loadState(legacy)
        properties.unsetValue(RatingPrompt.SHARED_LAST_ASKED_KEY)
        assertEquals(day + 30, state.askAfterDay)
        newSession(day + 29)
        review(1)
        assertEquals("not before 30 days after the old showing", 1, shown.size)
        newSession(day + 1)
        review(1)
        assertEquals(2, shown.size)

        state.loadState(com.intellij.util.xmlb.XmlSerializer.deserialize(com.intellij.util.xmlb.XmlSerializer.serialize(state.state), RatingPromptState.Stored::class.java))
        assertEquals("a state saved by this version is not moved again", day + 30, state.askAfterDay)
    }

    fun `test settings 06 R11 it waits 30 days after a rating request from either plugin`() {
        // settings/06-rate-smart-diff R11
        properties.setValue(RatingPrompt.SHARED_LAST_ASKED_KEY, (day - 27).toString())
        reachThreshold()
        assertTrue("Markdown Review asked 29 days ago", shown.isEmpty())
        assertEquals("a request that waits uses up no ask", 0, state.askedTimes)

        day += 1
        review(1)
        assertEquals("30 days after the other plugin's request", 1, shown.size)
        assertEquals("records the request for Markdown Review", day.toString(), properties.getValue(RatingPrompt.SHARED_LAST_ASKED_KEY))

        properties.setValue(RatingPrompt.SHARED_LAST_ASKED_KEY, (day + 20).toString())
        newSession(day + 30)
        review(1)
        assertEquals("Markdown Review asked 10 days ago, after SMART Diff's own wait", 1, shown.size)
        newSession(day + 20)
        review(1)
        assertEquals(2, shown.size)

        properties.setValue(RatingPrompt.SHARED_LAST_ASKED_KEY, (day + 100).toString())
        newSession(day + 30)
        review(1)
        assertEquals("a day after today, left by a clock set back, counts as none", 3, shown.size)
    }

    fun `test settings 06 R11 the settings link records no request`() {
        // settings/06-rate-smart-diff R8, R11
        RatingPrompt.rate()
        assertNull(properties.getValue(RatingPrompt.SHARED_LAST_ASKED_KEY))
    }

    private fun reachThreshold() {
        review(18)
        day += 1
        review(1)
        day += 1
        review(1)
    }

    private fun newSession(newDay: Long) {
        day = newDay
        RatingPrompt.shownThisSession = false
    }

    private fun review(count: Int) {
        repeat(count) { marks.add("src/A.java", listOf(mark())) }
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
    }

    private fun mark(): ReviewedMark = ReviewedMark(path = "method m${next++}()", fingerprint = "f", markedAt = 1)
}
