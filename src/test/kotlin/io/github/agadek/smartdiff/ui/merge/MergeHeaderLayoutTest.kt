package io.github.agadek.smartdiff.ui.merge

import org.junit.Assert.assertEquals
import org.junit.Test
import java.awt.Dimension
import javax.swing.JPanel

/** The merge outline header's layout (merge/08 R18), without the IDE. */
class MergeHeaderLayoutTest {

    private fun box(width: Int, height: Int) = JPanel().apply { preferredSize = Dimension(width, height) }

    @Test
    fun `R18 a summary line that fits shares the row with the buttons`() {
        // merge/08-merge-outline-header R18
        val summary = box(200, 20)
        val actions = box(100, 24)
        val conflict = box(150, 18)
        val header = JPanel(HeaderLayout(summary, actions, conflict)).apply { add(summary); add(actions); add(conflict) }
        header.setSize(400, 100)
        header.doLayout()
        assertEquals(0, summary.y)
        assertEquals(300, actions.x)
        assertEquals(24, conflict.y)
        assertEquals(42, header.preferredSize.height)
    }

    @Test
    fun `R18 a longer summary line goes below the buttons across the whole width`() {
        // merge/08-merge-outline-header R18
        val summary = box(350, 20)
        val actions = box(100, 24)
        val conflict = box(150, 18)
        val header = JPanel(HeaderLayout(summary, actions, conflict)).apply { add(summary); add(actions); add(conflict) }
        header.setSize(400, 100)
        header.doLayout()
        assertEquals(300, actions.x)
        assertEquals(24, summary.y)
        assertEquals(400, summary.width)
        assertEquals(44, conflict.y)
        assertEquals(62, header.preferredSize.height)
    }
}
