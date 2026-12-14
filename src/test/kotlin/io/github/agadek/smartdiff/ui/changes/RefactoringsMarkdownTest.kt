package io.github.agadek.smartdiff.ui.changes

import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Confidence
import io.github.agadek.smartdiff.engine.api.Content
import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.api.Evidence
import io.github.agadek.smartdiff.engine.api.Presence
import io.github.agadek.smartdiff.engine.api.RangePair
import io.github.agadek.smartdiff.engine.api.Relationship
import io.github.agadek.smartdiff.engine.api.RelationshipEndpoint
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.ui.CrossFileMoves
import io.github.agadek.smartdiff.ui.MoveCandidate
import io.github.agadek.smartdiff.ui.OutlineModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pure refactorings list of changes-tree/11, over hand-built relationships and cross-file candidates. */
class RefactoringsMarkdownTest {

    private fun method(name: String, signature: String = "()") = Subject.Declaration(DeclarationKind.METHOD, name, signature)

    private fun relationship(
        kinds: Set<RelationshipKind>,
        old: Subject,
        new: Subject,
        at: Int = 0,
        confidence: Confidence = Confidence.HIGH,
        usages: Int = 0,
        moreOld: Int = 0,
    ): Relationship {
        val references = (0 until usages).map { Evidence.Reference(new as Subject.Declaration, TextRange(100 + it, 101 + it), TextRange(100 + it, 101 + it)) }
        val oldEndpoints = (0..moreOld).map { RelationshipEndpoint(old, TextRange(at + it * 2, at + it * 2 + 1)) }
        return Relationship(kinds, oldEndpoints, listOf(RelationshipEndpoint(new, TextRange(at, at + 1))), confidence, references)
    }

    private val rename = setOf(RelationshipKind.RENAME)

    private fun format(vararg files: RefactoringsMarkdown.FileEntry, crossFile: Boolean = true) =
        RefactoringsMarkdown.format(files.toList(), crossFile)

    @Test
    fun `test changes-tree 11 R10 R11 each kind has its phrase`() {
        val total = method("total")
        val sum = method("sum")
        fun phrase(kinds: Set<RelationshipKind>, old: Subject, new: Subject) =
            RefactoringsMarkdown.phrase(relationship(kinds, old, new))
        assertEquals("Rename `total` to `sum`", phrase(rename, total, sum))
        assertEquals("Move `total`", phrase(setOf(RelationshipKind.MOVE), total, total))
        assertEquals("Extract `sum` from `total`", phrase(setOf(RelationshipKind.EXTRACT), total, sum))
        assertEquals("Inline `total` into `sum`", phrase(setOf(RelationshipKind.INLINE), total, sum))
        assertEquals(
            "Change kind of `Shape` from trait to class",
            phrase(
                setOf(RelationshipKind.KIND_CHANGE),
                Subject.Declaration(DeclarationKind.TRAIT, "Shape", null),
                Subject.Declaration(DeclarationKind.CLASS, "Shape", null),
            ),
        )
        assertEquals("Rename and move `parse` to `read`", phrase(setOf(RelationshipKind.RENAME, RelationshipKind.MOVE), method("parse"), method("read")))
        assertEquals("Extract `sum` from `total` +1 more", RefactoringsMarkdown.phrase(relationship(setOf(RelationshipKind.EXTRACT), total, sum, moreOld = 1)))
    }

    @Test
    fun `test changes-tree 11 R6 to R9 R14 R15 the feature file's example in one file each`() {
        val cart = RefactoringsMarkdown.FileEntry(
            "src/Cart.java",
            listOf(
                relationship(setOf(RelationshipKind.EXTRACT), method("total"), method("tax"), at = 50),
                relationship(rename, method("total"), method("sum"), at = 10, usages = 12),
            ),
        )
        val parser = RefactoringsMarkdown.FileEntry(
            "src/Parser.java",
            listOf(relationship(rename, method("parse"), method("read"), confidence = Confidence.MEDIUM)),
        )
        assertEquals(
            """
            - Rename `total` to `sum` in `Cart.java` (12 usages)
            - Extract `tax` from `total` in `Cart.java`
            - Rename `parse` to `read` in `Parser.java` (candidate)
            """.trimIndent(),
            format(cart, parser).text,
        )
    }

    @Test
    fun `test changes-tree 11 R7 R9 low confidence and code moves are left out and one usage is singular`() {
        val file = RefactoringsMarkdown.FileEntry(
            "A.java",
            listOf(
                relationship(rename, method("a"), method("b"), confidence = Confidence.LOW),
                relationship(setOf(RelationshipKind.CODE_MOVE), method("c"), method("d"), at = 5),
                relationship(rename, method("e"), method("f"), at = 9, confidence = Confidence.MEDIUM, usages = 1),
            ),
        )
        assertEquals("- Rename `e` to `f` in `A.java` (candidate, 1 usage)", format(file).text)
    }

    @Test
    fun `test changes-tree 11 R14 two files with one name are named by their paths`() {
        val one = RefactoringsMarkdown.FileEntry("a/Util.java", listOf(relationship(rename, method("x"), method("y"))))
        val two = RefactoringsMarkdown.FileEntry("b/Util.java", listOf(relationship(rename, method("p"), method("q"))))
        assertEquals(
            "- Rename `x` to `y` in `a/Util.java`\n- Rename `p` to `q` in `b/Util.java`",
            format(one, two).text,
        )
    }

    @Test
    fun `test changes-tree 11 R19 at most 200 bullets then one italic line`() {
        val many = (0 until 201).map { relationship(rename, method("a$it"), method("b$it"), at = it * 10) }
        val output = format(RefactoringsMarkdown.FileEntry("A.java", many))
        assertEquals(200, output.bullets)
        assertEquals(1, output.omittedBullets)
        assertTrue(output.text.endsWith("\n- _1 more refactoring left out._"))
        val exact = format(RefactoringsMarkdown.FileEntry("A.java", many.take(200)))
        assertFalse(exact.text.contains("left out"))
    }

    @Test
    fun `test changes-tree 11 R20 names with backticks stay code spans`() {
        val file = RefactoringsMarkdown.FileEntry("we`ird.kt", listOf(relationship(rename, method("`a`"), method("b_c"))))
        assertEquals("- Rename `` `a` `` to `b_c` in ``we`ird.kt``", format(file).text)
    }

    @Test
    fun `test changes-tree 11 R25 no refactorings gives no text`() {
        val output = format(RefactoringsMarkdown.FileEntry("A.java"))
        assertEquals("", output.text)
        assertEquals(0, output.bullets)
    }

    // Cross-file fixtures: the shapes relationships/09 and relationships/10 tests use.

    private val find = """
        public List<Order> findByCustomer(Customer customer) {
            return orders.stream().filter(o -> o.customer().equals(customer)).toList();
        }
    """.trimIndent()

    private class FileFixture(val old: String, val new: String, val result: ComparisonResult)

    private fun moveFile(removed: Boolean): FileFixture {
        val old = StringBuilder("class A {\n")
        val new = StringBuilder("class B {\n")
        val subject = method("findByCustomer", "(Customer)")
        val side = if (removed) old else new
        val start = side.length
        side.append(find).append('\n')
        val node = if (removed) ChangeNode(subject, TextRange(start, start + find.length), null, Presence.REMOVED)
        else ChangeNode(subject, null, TextRange(start, start + find.length), Presence.ADDED)
        old.append("}\n")
        new.append("}\n")
        return FileFixture(old.toString(), new.toString(), ComparisonResult(EngineId("e"), "1", Status.ANALYZED, changes = listOf(node)))
    }

    private fun candidates(file: FileFixture): List<MoveCandidate> =
        CrossFileMoves.candidates(OutlineModel.build(file.result, file.old, file.new, formattingInline = false), file.old, file.new)

    @Test
    fun `test changes-tree 11 R12 R15 R17 a cross-file move is one bullet under its first file`() {
        val repository = RefactoringsMarkdown.FileEntry("src/OrderRepository.java", candidates = candidates(moveFile(removed = false)))
        val service = RefactoringsMarkdown.FileEntry(
            "src/OrderService.java",
            listOf(relationship(rename, method("a"), method("b"))),
            candidates(moveFile(removed = true)),
        )
        assertEquals(
            "- Move `findByCustomer` from `OrderService.java` to `OrderRepository.java`\n- Rename `a` to `b` in `OrderService.java`",
            format(repository, service).text,
        )
        assertEquals("- Rename `a` to `b` in `OrderService.java`", format(repository, service, crossFile = false).text)
        // A move whose other file is not listed has no bullet.
        assertEquals("- Rename `a` to `b` in `OrderService.java`", format(service).text)
    }

    private val arithmetic = """
            BigDecimal cost = item.price().multiply(BigDecimal.valueOf(item.quantity()));
            if (item.discount() != null) cost = cost.subtract(cost.multiply(item.discount().rate()));
    """.trimIndent()

    private val summaryOld = """
        public String summary(Order order) {
            StringBuilder text = new StringBuilder();
            for (Item item : order.items()) {
                $arithmetic
                text.append(item.name()).append(": ").append(cost);
            }
            return text.toString();
        }
    """.trimIndent()

    private val summaryNew = """
        public String summary(Order order) {
            StringBuilder text = new StringBuilder();
            for (Item item : order.items()) {
                text.append(item.name()).append(": ").append(calculator.costFor(item));
            }
            return text.toString();
        }
    """.trimIndent()

    private val costFor = """
        public BigDecimal costFor(Item item) {
            $arithmetic
            return cost;
        }
    """.trimIndent()

    @Test
    fun `test changes-tree 11 R13 a cross-file extraction is one bullet`() {
        val oldText = "class OrderService {\n$summaryOld\n}\n"
        val newText = "class OrderService {\n$summaryNew\n}\n"
        val oldStart = oldText.indexOf(summaryOld)
        val newStart = newText.indexOf(summaryNew)
        val run = oldText.indexOf(arithmetic).let { TextRange(it, it + arithmetic.length) }
        val summary = ChangeNode(
            method("summary", "(Order)"),
            TextRange(oldStart, oldStart + summaryOld.length), TextRange(newStart, newStart + summaryNew.length),
            Presence.MATCHED, content = Content.CHANGED, changedRuns = listOf(RangePair(run, null)),
        )
        val service = FileFixture(oldText, newText, ComparisonResult(EngineId("e"), "1", Status.ANALYZED, changes = listOf(summary)))
        val calcText = "class PriceCalculator {\n$costFor\n}\n"
        val start = calcText.indexOf(costFor)
        val body = TextRange(start + costFor.indexOf('{') + 1, start + costFor.lastIndexOf('}'))
        val target = ChangeNode(method("costFor", "(Item)"), null, TextRange(start, start + costFor.length), Presence.ADDED, body = body)
        val calculator = FileFixture("", calcText, ComparisonResult(EngineId("e"), "1", Status.ANALYZED, changes = listOf(target)))
        assertEquals(
            "- Extract `costFor` in `PriceCalculator.java` from `summary` in `OrderService.java`",
            format(
                RefactoringsMarkdown.FileEntry("src/OrderService.java", candidates = candidates(service)),
                RefactoringsMarkdown.FileEntry("src/PriceCalculator.java", candidates = candidates(calculator)),
            ).text,
        )
    }

    @Test
    fun `test changes-tree 11 R18 R26 files that are not analyzed add no bullet and are counted`() {
        val analyzed = FileSummary("1 rename", emptyList(), analyzed = true, relationships = listOf(relationship(rename, method("a"), method("b"))))
        val failed = FileSummary("not analyzed: too large", emptyList())
        val generated = FileSummary("generated", emptyList())
        val result = RefactoringsCopy.format(listOf("A.java", "B.java", "C.lock", "README.txt"), listOf(analyzed, failed, generated, null), crossFile = false)
        assertEquals("- Rename `a` to `b` in `A.java`", result.output.text)
        assertEquals(2, result.notAnalyzed)
        assertEquals("Refactorings copied (1), 2 files not analyzed", RefactoringsCopy.status("copied", result))
        val none = RefactoringsCopy.format(listOf("B.java"), listOf(failed), crossFile = false)
        assertEquals("No refactorings found, 1 file not analyzed", RefactoringsCopy.status("inserted", none))
    }

    @Test
    fun `test changes-tree 11 R23 R24 the list follows the message after one blank line`() {
        val list = "- Rename `a` to `b` in `A.java`"
        assertEquals(list, RefactoringsCopy.appended("", list))
        assertEquals(list, RefactoringsCopy.appended("  \n", list))
        assertEquals("Fix\n\n$list", RefactoringsCopy.appended("Fix", list))
        assertEquals("Fix\n\n$list", RefactoringsCopy.appended("Fix\n", list))
        assertEquals("Fix\n\n$list", RefactoringsCopy.appended("Fix\n\n", list))
        assertEquals("Fix\n  \n$list", RefactoringsCopy.appended("Fix\n  ", list))
    }
}
