package io.github.agadek.smartdiff.ui.review

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The comment mark's tooltip preview and the first lines it shows, without an editor (outline/29 R8 to R10). */
class ReviewThreadPreviewTest {

    private fun thread(line: Int, resolved: Boolean = false, author: String? = "ana", text: String? = "Why here?", replies: Int = 0) =
        ReviewThreadInfo(line, resolved, author, text, replies)

    @Test
    fun `test outline 29 R9 the first line of HTML and Markdown bodies`() {
        // outline/29-review-thread-details R9
        assertEquals("Why not reuse <b>parse</b>? & more", ReviewThreadText.fromHtml("<p>Why not reuse &lt;b&gt;parse&lt;/b&gt;? &amp; more</p><p>Second</p>"))
        assertEquals("First", ReviewThreadText.fromHtml("<p><br/></p><ul><li>First</li><li>Second</li></ul>"))
        assertEquals("Line one", ReviewThreadText.fromHtml("Line <em>one</em><br>line two"))
        assertEquals("a’b", ReviewThreadText.fromHtml("a&#8217;b"))
        assertEquals("**Bold** start", ReviewThreadText.fromMarkdown("\n\n  **Bold** start  \nnext"))
        assertNull(ReviewThreadText.fromMarkdown("  \n "))
    }

    @Test
    fun `test outline 29 R9 a long first line is cut at 80 characters`() {
        // outline/29-review-thread-details R9
        val long = "x".repeat(120)
        val cut = ReviewThreadText.fromText(long)!!
        assertEquals(80, cut.length)
        assertTrue(cut.endsWith("…"))
        assertEquals("y".repeat(80), ReviewThreadText.fromText("y".repeat(80)))
    }

    @Test
    fun `test outline 29 R8 the header`() {
        // outline/29-review-thread-details R8
        assertEquals("3 review threads, 2 unresolved", ReviewThreadPreview.header(3, 2))
        assertEquals("2 review threads, all resolved", ReviewThreadPreview.header(2, 0))
        assertEquals("1 review thread, unresolved", ReviewThreadPreview.header(1, 1))
        assertEquals("1 review thread, resolved", ReviewThreadPreview.header(1, 0))
    }

    @Test
    fun `test outline 29 R9 unresolved first, then by line, with resolved and replies`() {
        // outline/29-review-thread-details R9
        val lines = ReviewThreadPreview.lines(
            listOf(thread(9, resolved = true, author = "bo", replies = 2), thread(12, text = "Later"), thread(4, text = "Earlier", replies = 1)),
        )
        assertEquals(
            listOf(
                ReviewThreadPreview.Line("ana: Earlier", listOf("+1 replies")),
                ReviewThreadPreview.Line("ana: Later", emptyList()),
                ReviewThreadPreview.Line("bo: Why here?", listOf("resolved", "+2 replies")),
            ),
            lines,
        )
    }

    @Test
    fun `test outline 29 R9 a thread without text shows its author`() {
        // outline/29-review-thread-details R9; details §2: a changed body class leaves the text out
        assertEquals(listOf(ReviewThreadPreview.Line("ana", listOf("resolved"))), ReviewThreadPreview.lines(listOf(thread(1, resolved = true, text = null))))
    }

    @Test
    fun `test outline 29 R10 at most 5 threads, then more`() {
        // outline/29-review-thread-details R10
        val lines = ReviewThreadPreview.lines((1..8).map { thread(it, text = "t$it") })
        assertEquals(6, lines.size)
        assertEquals("ana: t5", lines[4].text)
        assertEquals(ReviewThreadPreview.Line("+3 more", emptyList()), lines[5])
    }

    @Test
    fun `test outline 29 R8 R9 the tooltip escapes every text`() {
        // outline/29-review-thread-details R8, R9
        val html = ReviewThreadPreview.html(listOf(thread(1, author = "<script>", text = "a < b & c", replies = 1)), "808080")
        assertTrue(html, html.startsWith("<html>"))
        assertTrue(html, html.contains("1 review thread, unresolved"))
        assertTrue(html, html.contains("&lt;script&gt;: a &lt; b &amp; c"))
        assertFalse(html, html.contains("<script>"))
        assertTrue("the notes are grey: $html", html.contains("color:#808080"))
        assertTrue(html, html.contains("+1 replies"))
    }
}
