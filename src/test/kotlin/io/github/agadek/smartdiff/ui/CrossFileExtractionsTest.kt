package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Content
import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.api.Origin
import io.github.agadek.smartdiff.engine.api.Presence
import io.github.agadek.smartdiff.engine.api.RangePair
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cross-file extractions (relationships/10) over hand-built results of several files, without the IDE. */
class CrossFileExtractionsTest {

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

    private val unrelated = """
        public BigDecimal shipping(Address address) {
            return zones.lookup(address.country()).baseRate().add(BigDecimal.ONE).setScale(2, RoundingMode.HALF_UP);
        }
    """.trimIndent()

    private fun method(name: String, signature: String) = Subject.Declaration(DeclarationKind.METHOD, name, signature)

    private class FileFixture(val old: String, val new: String, val result: ComparisonResult)

    /** A file whose `summary` lost the price arithmetic: a changed method with a changed run over the removed lines. */
    private fun service(old: String = summaryOld, new: String = summaryNew, removed: String = arithmetic): FileFixture {
        val oldText = "class OrderService {\n$old\n}\n"
        val newText = "class OrderService {\n$new\n}\n"
        val oldStart = oldText.indexOf(old)
        val newStart = newText.indexOf(new)
        val run = oldText.indexOf(removed).let { TextRange(it, it + removed.length) }
        val node = ChangeNode(
            method("summary", "(Order)"),
            TextRange(oldStart, oldStart + old.length),
            TextRange(newStart, newStart + new.length),
            Presence.MATCHED,
            content = Content.CHANGED,
            changedRuns = listOf(RangePair(run, null)),
        )
        return FileFixture(oldText, newText, ComparisonResult(EngineId("e"), "1", Status.ANALYZED, changes = listOf(node)))
    }

    /** A new file with added methods, each with the body range an engine gives. */
    private fun added(vararg methods: Pair<Subject.Declaration, String>, extractedInFile: Boolean = false): FileFixture {
        val new = StringBuilder("class PriceCalculator {\n")
        val nodes = mutableListOf<ChangeNode>()
        for ((subject, text) in methods) {
            val start = new.length
            new.append(text).append('\n')
            val body = TextRange(start + text.indexOf('{') + 1, start + text.lastIndexOf('}'))
            @Suppress("DEPRECATION")
            nodes += ChangeNode(
                subject, null, TextRange(start, start + text.length), Presence.ADDED, body = body,
                extractedFrom = if (extractedInFile) listOf(Origin(subject, TextRange(0, 1), TextRange(0, 1))) else emptyList(),
            )
        }
        new.append("}\n")
        return FileFixture("", new.toString(), ComparisonResult(EngineId("e"), "1", Status.ANALYZED, changes = nodes))
    }

    private fun items(file: FileFixture) = OutlineModel.build(file.result, file.old, file.new, formattingInline = false)

    private fun candidates(file: FileFixture) = CrossFileMoves.candidates(items(file), file.old, file.new)

    private fun files(vararg names: String) = names.map { CrossFileFile(it.substringAfterLast('/'), it) }

    private val costForSubject = method("costFor", "(Item)")

    @Test
    fun `test relationships 10 R3 R4 R5 a method extracted into another file is linked to its source`() {
        val service = service()
        val calculator = added(costForSubject to costFor)
        val found = CrossFileMoves.matchExtractions(listOf(candidates(service), candidates(calculator)))
        val extraction = found.single()
        assertEquals(0, extraction.sourceFile)
        assertEquals(1, extraction.targetFile)
        val origin = service.old.substring(extraction.origin.start, extraction.origin.end)
        assertTrue(origin, origin.startsWith("BigDecimal cost"))
        assertTrue(origin, origin.endsWith("rate()));"))
    }

    @Test
    fun `test relationships 10 R5 a method whose code was not removed from the other file is not linked`() {
        // The arithmetic is still in summary: nothing was removed there.
        val kept = service(new = summaryOld, removed = "return text.toString();")
        val calculator = added(costForSubject to costFor)
        assertTrue(CrossFileMoves.matchExtractions(listOf(candidates(kept), candidates(calculator))).isEmpty())
        val other = added(method("shipping", "(Address)") to unrelated)
        assertTrue(CrossFileMoves.matchExtractions(listOf(candidates(service()), candidates(other))).isEmpty())
    }

    @Test
    fun `test relationships 10 R3 a body of fewer than 10 tokens is never a target`() {
        val short = "public int one() {\n    return 1;\n}"
        val file = added(method("one", "()") to short)
        val candidate = candidates(file).single()
        assertTrue(candidate.sequence!!.size < 10)
        assertTrue(CrossFileMoves.matchExtractions(listOf(candidates(service()), candidates(file))).isEmpty())
    }

    @Test
    fun `test relationships 10 R4 a source in the same file is left to the engine`() {
        val service = service()
        val calculator = added(costForSubject to costFor)
        val both = candidates(service) + candidates(calculator).map {
            MoveCandidate(it.removed, it.subject, it.range, it.path, it.tokens, -1, sequence = it.sequence)
        }
        assertTrue(CrossFileMoves.matchExtractions(listOf(both)).isEmpty())
    }

    @Test
    fun `test relationships 10 R6 two sources with the same share leave the target unlinked`() {
        val calculator = added(costForSubject to costFor)
        val found = CrossFileMoves.matchExtractions(listOf(candidates(service()), candidates(service()), candidates(calculator)))
        assertTrue(found.isEmpty())
    }

    @Test
    fun `test relationships 10 R7 a target its own file already links is not linked again`() {
        val calculator = added(costForSubject to costFor, extractedInFile = true)
        assertTrue(CrossFileMoves.matchExtractions(listOf(candidates(service()), candidates(calculator))).isEmpty())
    }

    @Test
    fun `test relationships 10 R7 an end of a cross-file move is not a target`() {
        val calculator = added(costForSubject to costFor)
        val candidates = listOf(candidates(service()), candidates(calculator))
        val asMove = listOf(CrossFileMoves.Pair(0, 0, 1, 0))
        assertTrue(CrossFileMoves.matchExtractions(candidates, asMove).isEmpty())
    }

    @Test
    fun `test relationships 10 R8 R9 R10 R17 both ends get their note and keep their labels`() {
        val service = service()
        val calculator = added(costForSubject to costFor)
        val links = CrossFileMoves.links(files("src/OrderService.java", "src/PriceCalculator.java"), listOf(candidates(service), candidates(calculator)))
        val sourceRow = CrossFileMoves.annotate(items(service), links[0]).single()
        assertEquals("code extracted to costFor in PriceCalculator.java", sourceRow.note)
        assertEquals(items(service).single().tags, sourceRow.tags)
        assertEquals(CrossFileKind.EXTRACT, sourceRow.crossFileMove!!.kind)
        val targetRow = CrossFileMoves.annotate(items(calculator), links[1]).single()
        assertEquals("extracted from summary in OrderService.java", targetRow.note)
        assertEquals(listOf(Tag.ADDED), targetRow.tags)
    }

    @Test
    fun `test relationships 10 R9 R15 a source with two targets gets one note for each`() {
        val service = service()
        val a = added(costForSubject to costFor)
        val b = added(method("priceOf", "(Item)") to costFor.replace("costFor", "priceOf"))
        val links = CrossFileMoves.links(
            files("OrderService.java", "PriceCalculator.java", "Prices.java"),
            listOf(candidates(service), candidates(a), candidates(b)),
        )
        val row = CrossFileMoves.annotate(items(service), links[0]).single()
        assertEquals("code extracted to costFor in PriceCalculator.java, code extracted to priceOf in Prices.java", row.note)
        assertEquals(2, row.crossFileLinks.size)
    }

    @Test
    fun `test relationships 10 R12 the Go to action names the other end`() {
        val links = CrossFileMoves.links(files("OrderService.java", "PriceCalculator.java"), listOf(candidates(service()), candidates(added(costForSubject to costFor))))
        assertEquals(OutlinePanel.GO_TO_EXTRACTED_DECLARATION, OutlinePanel.goToText(links[0].values.single().single()))
        assertEquals(OutlinePanel.GO_TO_ORIGINAL_DECLARATION, OutlinePanel.goToText(links[1].values.single().single()))
    }

    @Test
    fun `test relationships 10 R13 R14 Compare with Original shows the extracted lines beside the new method`() {
        val service = service()
        val calculator = added(costForSubject to costFor)
        val links = CrossFileMoves.links(files("OrderService.java", "PriceCalculator.java"), listOf(candidates(service), candidates(calculator)))
        val fromSource = CompareWithOriginal.sides(links[0].values.single().single(), service.old, calculator.new)
        assertTrue(fromSource.oldCode, fromSource.oldCode.trim().startsWith("BigDecimal cost"))
        assertTrue(fromSource.oldCode, !fromSource.oldCode.contains("summary"))
        assertTrue(fromSource.newCode, fromSource.newCode.trimStart().startsWith("public BigDecimal costFor"))
        assertEquals("OrderService.java, lines 5–6", fromSource.oldTitle)
        assertTrue(fromSource.newTitle, fromSource.newTitle.startsWith("PriceCalculator.java, lines 2–"))
        val fromTarget = CompareWithOriginal.sides(links[1].values.single().single(), calculator.new, service.old)
        assertEquals(fromSource.oldCode, fromTarget.oldCode)
        assertEquals(fromSource.newCode, fromTarget.newCode)
        assertEquals("costFor: OrderService.java → PriceCalculator.java", CompareWithOriginal.title(links[0].values.single().single()))
    }

    @Test
    fun `test relationships 10 R16 a linked row adds an extraction row to the declaration's marker`() {
        val service = service()
        val links = CrossFileMoves.links(files("OrderService.java", "PriceCalculator.java"), listOf(candidates(service), candidates(added(costForSubject to costFor))))
        val target = CrossFileMoves.targets(CrossFileMoves.annotate(items(service), links[0]), emptyList()).single()
        assertNull(target.newRange)
        assertEquals("code extracted to costFor in PriceCalculator.java", target.rows.single().title)
        assertEquals(setOf(RelationshipKind.EXTRACT), target.rows.single().kinds)
    }

    @Test
    fun `test relationships 10 R5 over the work limit nothing is linked`() {
        val candidates = listOf(candidates(service()), candidates(added(costForSubject to costFor)))
        assertTrue(CrossFileMoves.matchExtractions(candidates, maxWork = 10).isEmpty())
    }

    @Test
    fun `test relationships 10 R5 kept runs shorter than a tile count as removed`() {
        // A call repeating two tokens of the extracted code splits the changed run; those tokens count as removed.
        val removed = booleanArrayOf(false, false, false, false, false, false, true, true, false, false, true, true, false)
        CrossFileMoves.keepOnlyLongRuns(removed)
        assertTrue("the header run of 6 stays kept", (0..5).none { removed[it] })
        assertTrue("a run of 2 between changed runs counts as removed", removed[8] && removed[9])
        assertTrue("the closing run of 1 counts as removed", removed[12])
    }
}
