package io.github.agadek.smartdiff.ui

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.UIUtil
import javax.swing.JComponent

/** The SMART Diff viewer's side title tags (outline/47-side-titles). */
class SideTitlesTest : BasePlatformTestCase() {

    private val settings get() = SmartDiffSettings.getInstance()

    override fun tearDown() {
        try {
            settings.sideTitleTags = true
        } finally {
            super.tearDown()
        }
    }

    private fun tagOf(title: JComponent?): String? =
        title?.let { UIUtil.findComponentsOfType(it, JBLabel::class.java).firstOrNull { label -> label.name == SideTitles.TAG_NAME }?.text }

    // outline/47-side-titles R2, R3
    fun `test outline 47 R3 a side without a title gets no tag`() {
        val right = JBLabel("def456")

        val tagged = SideTitles.tag(listOf(null, right))

        assertEquals(2, tagged.size)
        assertNull("R3: the missing left title stays missing", tagged[0])
        assertEquals("R2: the right title is tagged After", SideTitles.AFTER, tagOf(tagged[1]))
        assertTrue("R2: the platform's title is kept inside", UIUtil.isAncestor(tagged[1]!!, right))
    }

    // outline/47-side-titles R2
    fun `test outline 47 R2 a list without exactly two titles is left as it is`() {
        val one = listOf<JComponent?>(JBLabel("only"))
        val three = listOf<JComponent?>(JBLabel("a"), JBLabel("b"), JBLabel("c"))

        assertSame(one, SideTitles.tag(one))
        assertSame(three, SideTitles.tag(three))
    }

    // outline/47-side-titles R4
    fun `test outline 47 R4 with the setting off the titles are the platform's`() {
        settings.sideTitleTags = false
        val titles = listOf<JComponent?>(JBLabel("abc123"), JBLabel("def456"))

        assertSame(titles, SideTitles.tag(titles))
    }
}
