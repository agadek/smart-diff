package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Content
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.api.Presence
import io.github.agadek.smartdiff.engine.api.RangePair
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import org.junit.Assert.assertEquals
import org.junit.Test

/** The outline's file region row for an import-only change (outline/25 R27, R29). */
class ImportOnlyOutlineTest {

    private val old = "import a.B;\nimport a.C;\nimport a.D;\n\nclass A {}\n"
    private val new = "import a.B;\nimport a.E;\nimport a.D;\n\nclass A {}\n"

    private fun rows(blocks: List<RangePair>): List<OutlineItem> {
        val region = ChangeNode(
            Subject.Region("file region"), TextRange(0, 36), TextRange(0, 36), Presence.MATCHED, content = Content.CHANGED,
            importOnlyBlocks = blocks,
        )
        val result = ComparisonResult(EngineId("test"), "1", Status.ANALYZED, fileRegion = region)
        return OutlineModel.build(result, old, new, false)
    }

    @Test
    fun `test outline 25 R27 R29 the file region row of an import-only change is titled imports and keeps its labels`() {
        // outline/25-fold-quiet-declarations R27, R29
        val plain = rows(emptyList())
        val importOnly = rows(listOf(RangePair(TextRange(0, 36), null), RangePair(null, TextRange(0, 36))))

        assertEquals(listOf("File region"), plain.map { it.title })
        assertEquals(listOf("imports"), importOnly.map { it.title })
        assertEquals(plain.map { it.tags }, importOnly.map { it.tags })
        assertEquals(ItemKind.FILE_REGION, importOnly.single().kind)
    }
}
