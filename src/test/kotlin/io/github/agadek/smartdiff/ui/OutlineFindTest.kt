package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.Confidence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which rows the find field leaves shown (outline/18), without a viewer. */
class OutlineFindTest {

    private val tls = change("method enableTLS()", Tag.CHANGED)
    private val handshake = change("method handshake(TlsConfig)", Tag.ADDED)
    private val other = change("method close()", Tag.REMOVED, note = "inlined into shutdown()")
    private val noise = change("method renderPage()", Tag.FORMATTING_ONLY)
    private val group = OutlineItem(ItemKind.FORMATTING_GROUP, "Formatting-only (1)", children = listOf(noise))
    private val server = OutlineItem(ItemKind.CHANGE, "class Server", children = listOf(tls, handshake, other, group))
    private val client = OutlineItem(ItemKind.CHANGE, "class Client", children = listOf(change("method open()", Tag.CHANGED)))
    private val items = listOf(server, client)

    private fun change(title: String, tag: Tag, note: String? = null) = OutlineItem(ItemKind.CHANGE, title, listOf(tag), note = note)

    private fun find(text: String, quiet: Boolean = true, from: List<OutlineItem> = items) = OutlineFind.filter(from, OutlineFind.Query.of(text), quiet)

    /** The rows that stay, indented, with `*` on those that match. */
    private fun shown(rows: List<OutlineFind.Row>, depth: Int = 0): List<String> = rows.flatMap {
        listOf("  ".repeat(depth) + (if (it.matches) "*" else "") + it.item.title) + shown(it.children, depth + 1)
    }

    // outline/18-find-in-outline R4, R5
    @Test
    fun `test outline 18 R4 R5 matches by title ignoring case keep the rows above them`() {
        val rows = find("tls")
        assertEquals(listOf("class Server", "  *method enableTLS()", "  *method handshake(TlsConfig)"), shown(rows))
        assertEquals(2, OutlineFind.count(rows))
        assertEquals(shown(rows), shown(find("TLS")))
        assertEquals(shown(rows), shown(find("  Tls ")))
        assertSame("a row is not copied, so it keeps its children", server, rows.single().item)
    }

    // outline/18-find-in-outline R4
    @Test
    fun `test outline 18 R4 a matching row without matching children stays alone and a group stays for its child`() {
        assertEquals(listOf("*class Client"), shown(find("client")))
        assertEquals(listOf("class Server", "  Formatting-only (1)", "    *method renderPage()"), shown(find("renderP")))
        assertEquals(emptyList<String>(), shown(find("zzz")))
        assertEquals(0, OutlineFind.count(find("zzz")))
    }

    // outline/18-find-in-outline R5
    @Test
    fun `test outline 18 R5 camel-case initials match`() {
        assertEquals(listOf("class Server", "  Formatting-only (1)", "    *method renderPage()"), shown(find("rP")))
        assertEquals(listOf("class Server", "  *method enableTLS()"), shown(find("eTLS")))
        assertEquals("a part inside a word matches too", listOf("class Server", "  *method handshake(TlsConfig)"), shown(find("shake")))
    }

    // outline/18-find-in-outline R4
    @Test
    fun `test outline 18 R4 labels match as they are drawn`() {
        assertEquals(listOf("class Server", "  *method close()"), shown(find("removed")))
        assertEquals(listOf("class Server", "  *method close()"), shown(find("inlined into shut")))
        val relationship = OutlineItem(ItemKind.RELATIONSHIP, "rename a → b", confidence = Confidence.HIGH)
        assertEquals("high is not drawn on a quiet row", emptyList<String>(), shown(find("high", quiet = true, from = listOf(relationship))))
        assertEquals(listOf("*rename a → b"), shown(find("high", quiet = false, from = listOf(relationship))))
    }

    // outline/18-find-in-outline R4, outline/26-review-buttons R18
    @Test
    fun `test outline 26 the review later label matches`() {
        val flagged = OutlineItem(ItemKind.CHANGE, "method a()", later = true)
        val plain = OutlineItem(ItemKind.CHANGE, "method b()")
        assertEquals(listOf("*method a()"), shown(find("review later", from = listOf(flagged, plain))))
        assertTrue(rowLabelTexts(flagged, quiet = true).contains(REVIEW_LATER_LABEL))
    }

    // outline/18-find-in-outline R13
    @Test
    fun `test outline 18 R13 the refactorings view is filtered the same way`() {
        val usage = OutlineItem(ItemKind.USAGE, "usage  line 4", note = "resolves to method sum()")
        val rename = OutlineItem(ItemKind.RELATIONSHIP, "rename total → sum, 1 usage", children = listOf(usage), confidence = Confidence.HIGH)
        val sections = listOf(
            OutlineItem(ItemKind.SECTION, RefactoringsModel.REFACTORINGS, children = listOf(rename)),
            OutlineItem(ItemKind.SECTION, RefactoringsModel.OTHER_CHANGES, children = items),
        )
        assertEquals(listOf("Refactorings", "  *rename total → sum, 1 usage", "    *usage  line 4"), shown(find("sum", from = sections)))
        assertEquals(listOf("Other changes", "  class Server", "    *method enableTLS()"), shown(find("enable", from = sections)))
    }

    // outline/18-find-in-outline R4
    @Test
    fun `test outline 18 R4 a blank text leaves every row`() {
        assertNull(OutlineFind.Query.of("   "))
        val rows = find("")
        assertEquals(listOf("*class Server", "  *method enableTLS()", "  *method handshake(TlsConfig)", "  *method close()", "  *Formatting-only (1)", "    *method renderPage()", "*class Client", "  *method open()"), shown(rows))
    }

    // outline/18-find-in-outline R6
    @Test
    fun `test outline 18 R6 the matching parts are found`() {
        val query = OutlineFind.Query.of("tls")!!
        fun parts(text: String) = query.ranges(text).map { text.substring(it) }
        assertEquals(listOf("TLS"), parts("method enableTLS()"))
        assertEquals(listOf("Tls"), parts("method handshake(TlsConfig)"))
        assertTrue(query.ranges("method close()").isEmpty())
        val initials = OutlineFind.Query.of("rP")!!
        assertEquals(listOf("r", "P"), initials.ranges("renderPage").map { "renderPage".substring(it) })
    }

    // outline/18-find-in-outline R6; outline/17-quieter-outline-rows R7
    @Test
    fun `test outline 18 R6 only the part of a shortened text that is drawn is highlighted`() {
        val full = "method handshake(TlsConfig,TlsSession)"
        fun drawn(text: String, shortened: String) =
            OutlineFind.drawnRanges(OutlineFind.Query.of(text)!!, full, shortened).map { shortened.substring(it) }
        assertEquals(listOf("shake"), drawn("shake", "method handshake(…)"))
        assertEquals(emptyList<String>(), drawn("config", "method handshake(…)"))
        assertEquals(listOf("hand"), drawn("handshake", "method hand…"))
        assertEquals(listOf("handshake"), drawn("handshake", full))
    }
}
