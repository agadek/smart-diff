package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.api.Presence
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cross-file moves (relationships/09) over hand-built results of several files, without the IDE. */
class CrossFileMovesTest {

    private val find = """
        public List<Order> findByCustomer(Customer customer) {
            return orders.stream().filter(o -> o.customer().equals(customer)).toList();
        }
    """.trimIndent()

    private val findEdited = """
        public List<Order> findByCustomer(Customer customer) {
            return orders.stream().filter(o -> o.customer().equals(customer)).sorted().toList();
        }
    """.trimIndent()

    private val other = """
        public List<Order> findByCustomer(Customer customer) {
            log.info("lookup {}", customer.id());
            throw new UnsupportedOperationException("not supported in this repository");
        }
    """.trimIndent()

    private val getter = "int getId() { return id; }"

    private fun method(name: String, signature: String = "(Customer)") = Subject.Declaration(DeclarationKind.METHOD, name, signature)

    /** One file: [removed] declarations on its old side and [added] ones on its new side, each with its text. */
    private class FileFixture(val old: String, val new: String, val result: ComparisonResult)

    private fun file(removed: List<Pair<Subject.Declaration, String>> = emptyList(), added: List<Pair<Subject.Declaration, String>> = emptyList()): FileFixture {
        val old = StringBuilder("class A {\n")
        val new = StringBuilder("class B {\n")
        val nodes = mutableListOf<ChangeNode>()
        for ((subject, text) in removed) {
            val start = old.length
            old.append(text).append('\n')
            nodes += ChangeNode(subject, TextRange(start, start + text.length), null, Presence.REMOVED)
        }
        for ((subject, text) in added) {
            val start = new.length
            new.append(text).append('\n')
            nodes += ChangeNode(subject, null, TextRange(start, start + text.length), Presence.ADDED)
        }
        old.append("}\n")
        new.append("}\n")
        return FileFixture(old.toString(), new.toString(), ComparisonResult(EngineId("e"), "1", Status.ANALYZED, changes = nodes))
    }

    private fun items(file: FileFixture) = OutlineModel.build(file.result, file.old, file.new, formattingInline = false)

    private fun candidates(file: FileFixture) = CrossFileMoves.candidates(items(file), file.old, file.new)

    private fun files(vararg names: String) = names.map { CrossFileFile(it.substringAfterLast('/'), it) }

    @Test
    fun `test relationships 09 R6 a method moved unchanged to another file is paired`() {
        val service = file(removed = listOf(method("findByCustomer") to find))
        val repository = file(added = listOf(method("findByCustomer") to find))
        val pairs = CrossFileMoves.match(listOf(candidates(service), candidates(repository)))
        assertEquals(listOf(CrossFileMoves.Pair(0, 0, 1, 0)), pairs)
    }

    @Test
    fun `test relationships 09 R6 a moved method with a small edit is paired, a different body is not`() {
        val service = file(removed = listOf(method("findByCustomer") to find))
        assertEquals(1, CrossFileMoves.match(listOf(candidates(service), candidates(file(added = listOf(method("findByCustomer") to findEdited))))).size)
        assertTrue(CrossFileMoves.match(listOf(candidates(service), candidates(file(added = listOf(method("findByCustomer") to other))))).isEmpty())
    }

    @Test
    fun `test relationships 09 R6 another signature is not paired`() {
        val service = file(removed = listOf(method("findByCustomer") to find))
        val repository = file(added = listOf(method("findByCustomer", "(Customer, int)") to find))
        assertTrue(CrossFileMoves.match(listOf(candidates(service), candidates(repository))).isEmpty())
    }

    @Test
    fun `test relationships 09 R7 an identity removed twice or added twice is never paired`() {
        val a = file(removed = listOf(method("findByCustomer") to find))
        val b = file(removed = listOf(method("findByCustomer") to find))
        val c = file(added = listOf(method("findByCustomer") to find))
        assertTrue(CrossFileMoves.match(listOf(candidates(a), candidates(b), candidates(c))).isEmpty())
        val d = file(added = listOf(method("findByCustomer") to find))
        assertTrue(CrossFileMoves.match(listOf(candidates(a), candidates(c), candidates(d))).isEmpty())
    }

    @Test
    fun `test relationships 09 R6 a removal and an addition in the same file are not a cross-file move`() {
        val one = file(removed = listOf(method("findByCustomer") to find), added = listOf(method("findByCustomer") to find))
        assertTrue(CrossFileMoves.match(listOf(candidates(one), emptyList())).isEmpty())
    }

    @Test
    fun `test relationships 09 R8 a declaration of fewer than 10 tokens is never paired`() {
        val getterSubject = Subject.Declaration(DeclarationKind.METHOD, "getId", "()")
        val a = file(removed = listOf(getterSubject to getter))
        val b = file(added = listOf(getterSubject to getter))
        assertTrue(CrossFileMoves.tokens(getter).size < CrossFileMoves.MIN_TOKENS)
        assertTrue(CrossFileMoves.match(listOf(candidates(a), candidates(b))).isEmpty())
    }

    @Test
    fun `test relationships 09 R9 a moved class pairs and its members do not pair on their own`() {
        val cls = Subject.Declaration(DeclarationKind.CLASS, "Lookup", null)
        val body = "class Lookup {\n$find\n}"
        val memberStart = "class Lookup {\n".length
        val member = { start: Int, removed: Boolean ->
            val range = TextRange(start + memberStart, start + memberStart + find.length)
            if (removed) ChangeNode(method("findByCustomer"), range, null, Presence.REMOVED) else ChangeNode(method("findByCustomer"), null, range, Presence.ADDED)
        }
        val oldText = "package a;\n$body\n"
        val newText = "package b;\n$body\n"
        val start = "package a;\n".length
        val removedClass = ChangeNode(cls, TextRange(start, start + body.length), null, Presence.REMOVED, children = listOf(member(start, true)))
        val addedClass = ChangeNode(cls, null, TextRange(start, start + body.length), Presence.ADDED, children = listOf(member(start, false)))
        val a = ComparisonResult(EngineId("e"), "1", Status.ANALYZED, changes = listOf(removedClass))
        val b = ComparisonResult(EngineId("e"), "1", Status.ANALYZED, changes = listOf(addedClass))
        val candidatesA = CrossFileMoves.candidates(OutlineModel.build(a, oldText, "", false), oldText, "")
        val candidatesB = CrossFileMoves.candidates(OutlineModel.build(b, "", newText, false), "", newText)
        assertEquals(2, candidatesA.size)
        assertEquals(0, candidatesA[1].parent)
        // The method is unique too and could pair on its own; R9 leaves it to its class.
        assertEquals(listOf(CrossFileMoves.Pair(0, 0, 1, 0)), CrossFileMoves.match(listOf(candidatesA, candidatesB)))
    }

    @Test
    fun `test relationships 09 R10 R11 R23 both ends get their note and keep their label`() {
        val service = file(removed = listOf(method("findByCustomer") to find))
        val repository = file(added = listOf(method("findByCustomer") to find))
        val names = files("src/OrderService.java", "src/OrderRepository.java")
        val links = CrossFileMoves.links(names, listOf(candidates(service), candidates(repository)))
        val removedRow = CrossFileMoves.annotate(items(service), links[0]).single()
        assertEquals("moved unchanged to OrderRepository.java", removedRow.note)
        assertEquals(listOf(Tag.REMOVED), removedRow.tags)
        assertSame(links[0].values.single().single(), removedRow.crossFileMove)
        val addedRow = CrossFileMoves.annotate(items(repository), links[1]).single()
        assertEquals("moved unchanged from OrderService.java", addedRow.note)
        assertEquals(listOf(Tag.ADDED), addedRow.tags)
        assertEquals("findByCustomer", addedRow.crossFileMove!!.other.subject.name)
    }

    @Test
    fun `test relationships 09 R12 a file named like another is named by its path`() {
        val names = files("a/Order.java", "b/Order.java", "OrderRepository.java")
        assertEquals("a/Order.java", CrossFileMoves.nameOf(0, names))
        assertEquals("OrderRepository.java", CrossFileMoves.nameOf(2, names))
    }

    @Test
    fun `test relationships 09 R24 rows without links are the same rows`() {
        val service = file(removed = listOf(method("findByCustomer") to find))
        val rows = items(service)
        assertSame(rows, CrossFileMoves.annotate(rows, emptyMap()))
        assertNull(rows.single().crossFileMove)
    }

    @Test
    fun `test relationships 09 R16 lines and code from the start of the first line`() {
        val text = "a\n    fun x() {\n        y()\n    }\n"
        val start = text.indexOf("fun")
        val range = TextRange(start, text.indexOf("}") + 1)
        assertEquals("lines 2–4", CrossFileMoves.lines(text, range))
        assertEquals("line 1", CrossFileMoves.lines(text, TextRange(0, 1)))
        assertEquals("    fun x() {\n        y()\n    }", CrossFileMoves.code(text, range))
    }

    @Test
    fun `test relationships 09 R20 a linked row adds a move row to the declaration's marker`() {
        val service = file(removed = listOf(method("findByCustomer") to find))
        val repository = file(added = listOf(method("findByCustomer") to find))
        val links = CrossFileMoves.links(files("OrderService.java", "OrderRepository.java"), listOf(candidates(service), candidates(repository)))
        val rows = CrossFileMoves.annotate(items(service), links[0])
        val targets = CrossFileMoves.targets(rows, emptyList())
        val target = targets.single()
        assertEquals(links[0].values.single().single().own.range, target.oldRange)
        assertNull(target.newRange)
        assertEquals("moved unchanged to OrderRepository.java", target.rows.single().title)
        assertEquals(setOf(RelationshipKind.MOVE), target.rows.single().kinds)
        val existing = RelationshipTarget(target.oldRange, null, listOf(RelationshipRow("inlined into total", OutlinePath(emptyList()), setOf(RelationshipKind.INLINE))))
        val merged = CrossFileMoves.targets(rows, listOf(existing)).single()
        assertEquals(listOf("inlined into total", "moved unchanged to OrderRepository.java"), merged.rows.map { it.title })
    }

    private fun notes(removed: String, added: String): kotlin.Pair<String?, String?> {
        val service = file(removed = listOf(method("findByCustomer") to removed))
        val repository = file(added = listOf(method("findByCustomer") to added))
        val links = CrossFileMoves.links(files("OrderService.java", "OrderRepository.java"), listOf(candidates(service), candidates(repository)))
        return CrossFileMoves.annotate(items(service), links[0]).single().note to CrossFileMoves.annotate(items(repository), links[1]).single().note
    }

    @Test
    fun `test relationships 11 R1 R3 a move without edits says unchanged on both ends`() {
        assertEquals("moved unchanged to OrderRepository.java" to "moved unchanged from OrderService.java", notes(find, find))
    }

    @Test
    fun `test relationships 11 R2 R3 a move with one edit says so on both ends`() {
        assertEquals("moved with 1 edit to OrderRepository.java" to "moved with 1 edit from OrderService.java", notes(find, findEdited))
    }

    @Test
    fun `test relationships 11 R2 each changed place is one edit`() {
        val twoEdits = findEdited.replace("Customer customer", "Customer owner").replace("equals(customer)", "equals(owner)")
        assertEquals("moved with 3 edits to OrderRepository.java", notes(find, twoEdits).first)
        val old = intArrayOf(1, 2, 3, 4, 5, 6)
        assertEquals(0, CrossFileMoves.edits(old, old.copyOf()))
        assertEquals(1, CrossFileMoves.edits(old, intArrayOf(1, 2, 9, 9, 5, 6)))
        assertEquals(2, CrossFileMoves.edits(old, intArrayOf(0, 1, 2, 3, 4, 5)))
        assertEquals(1, CrossFileMoves.edits(old, intArrayOf(1, 2, 3, 4, 5, 6, 7)))
        assertEquals(1, CrossFileMoves.edits(old, intArrayOf(1, 2, 3)))
    }

    @Test
    fun `test relationships 11 R4 whitespace and line breaks are not edits`() {
        val reformatted = find.replace("\n    ", "\n        ").replace(".filter(", "\n            .filter(")
        assertEquals("moved unchanged to OrderRepository.java", notes(find, reformatted).first)
    }

    @Test
    fun `test relationships 11 R5 a move whose edits are past the limit is not counted`() {
        val old = IntArray(CrossFileMoves.MAX_EDIT_TOKENS) { it }
        val new = IntArray(CrossFileMoves.MAX_EDIT_TOKENS) { -1 - it }
        assertNull(CrossFileMoves.edits(old, new))
        assertNull(CrossFileMoves.edits(null, old))
        val link = CrossFileLink(true, candidates(file(removed = listOf(method("findByCustomer") to find))).single(), 0,
            candidates(file(added = listOf(method("findByCustomer") to find))).single(), 1, files("A.java", "OrderRepository.java"), "OrderRepository.java")
        assertEquals("moved to OrderRepository.java", link.note)
    }
}
