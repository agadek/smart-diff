package io.github.agadek.smartdiff.engine.declarations.analysis

import io.github.agadek.smartdiff.engine.api.RangePair
import io.github.agadek.smartdiff.engine.api.TextRange
import org.junit.Assert.assertEquals
import org.junit.Test

/** Which import blocks hold a changed run (outline/25 R17, R20, R25), without a parser. */
class ImportOnlyTest {

    private val oldBlocks = listOf(TextRange(0, 30), TextRange(50, 70))
    private val newBlocks = listOf(TextRange(0, 40))

    private fun run(old: TextRange?, new: TextRange?) = RangePair(old, new)

    @Test
    fun `test outline 25 R17 runs inside blocks give the blocks that hold them`() {
        // outline/25-fold-quiet-declarations R17
        val blocks = ImportOnly.blocks(
            listOf(run(TextRange(5, 12), TextRange(5, 20)), run(TextRange(55, 60), null)), oldBlocks, newBlocks,
        )
        assertEquals(
            listOf(RangePair(TextRange(0, 30), null), RangePair(TextRange(50, 70), null), RangePair(null, TextRange(0, 40))),
            blocks,
        )
    }

    @Test
    fun `test outline 25 R17 a block without a run is not listed`() {
        // outline/25-fold-quiet-declarations R17, R25
        val blocks = ImportOnly.blocks(listOf(run(null, TextRange(35, 39))), oldBlocks, newBlocks)
        assertEquals(listOf(RangePair(null, TextRange(0, 40))), blocks)
    }

    @Test
    fun `test outline 25 R20 a run outside every block of its side is not import-only`() {
        // outline/25-fold-quiet-declarations R20
        assertEquals(emptyList<RangePair>(), ImportOnly.blocks(listOf(run(TextRange(5, 12), null), run(TextRange(31, 40), null)), oldBlocks, newBlocks))
        assertEquals(emptyList<RangePair>(), ImportOnly.blocks(listOf(run(null, TextRange(38, 45))), oldBlocks, newBlocks))
    }

    @Test
    fun `test outline 25 R20 a run that spans a block and the code next to it is not import-only`() {
        // outline/25-fold-quiet-declarations R20
        assertEquals(emptyList<RangePair>(), ImportOnly.blocks(listOf(run(TextRange(20, 60), null)), oldBlocks, newBlocks))
    }

    @Test
    fun `test outline 25 R17 no runs or no token comparison is not import-only`() {
        // outline/25-fold-quiet-declarations R17
        assertEquals(emptyList<RangePair>(), ImportOnly.blocks(null, oldBlocks, newBlocks))
        assertEquals(emptyList<RangePair>(), ImportOnly.blocks(emptyList(), oldBlocks, newBlocks))
    }

    @Test
    fun `test outline 25 R17 a run side that is only whitespace is ignored`() {
        // outline/25-fold-quiet-declarations R17
        val blank = { range: TextRange -> range.start >= 90 }
        assertEquals(
            listOf(RangePair(TextRange(0, 30), null)),
            ImportOnly.blocks(listOf(run(TextRange(5, 12), null), run(TextRange(95, 96), TextRange(95, 96))), oldBlocks, newBlocks, blank, blank),
        )
        assertEquals(
            "a change of whitespace alone is no import change",
            emptyList<RangePair>(),
            ImportOnly.blocks(listOf(run(TextRange(95, 96), null)), oldBlocks, newBlocks, blank, blank),
        )
    }

    @Test
    fun `test outline 25 R25 a side without blocks leaves a run on that side outside`() {
        // outline/25-fold-quiet-declarations R25, R20
        assertEquals(emptyList<RangePair>(), ImportOnly.blocks(listOf(run(TextRange(5, 12), TextRange(5, 12))), oldBlocks, emptyList()))
        assertEquals(
            listOf(RangePair(TextRange(0, 30), null)),
            ImportOnly.blocks(listOf(run(TextRange(5, 12), null)), oldBlocks, emptyList()),
        )
    }
}
