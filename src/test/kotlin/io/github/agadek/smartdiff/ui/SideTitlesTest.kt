package io.github.agadek.smartdiff.ui

import com.intellij.openapi.vcs.FilePath
import com.intellij.openapi.vcs.LocalFilePath
import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.changes.ContentRevision
import com.intellij.openapi.vcs.changes.CurrentContentRevision
import com.intellij.openapi.vcs.changes.SimpleContentRevision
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

    // outline/47-side-titles R6
    fun `test outline 47 R6 only a diff whose left side is the earlier version is tagged`() {
        val path = LocalFilePath("/repo/Order.java", false)
        val head = SimpleContentRevision("old", path, "abc123")
        val branch = SimpleContentRevision("newer", path, "fed987")
        val local = Change(head, CurrentContentRevision.create(path))
        fun workingCopyAgainst(before: ContentRevision?) = Change(before, CurrentContentRevision.create(path))
        val added = workingCopyAgainst(null)
        val noLocalChange = { _: FilePath -> null }

        assertFalse("no change, as in Compare Files", SideTitles.leftIsEarlier(null) { local })
        assertTrue("two revisions, as in a commit or a pull request", SideTitles.leftIsEarlier(Change(head, branch), noLocalChange))
        assertTrue("a deleted file", SideTitles.leftIsEarlier(Change(head, null), noLocalChange))
        assertTrue("the local change itself", SideTitles.leftIsEarlier(local) { file -> local.takeIf { file == path } })
        assertTrue("another change from the same revision", SideTitles.leftIsEarlier(workingCopyAgainst(head)) { local })
        assertTrue("a new file", SideTitles.leftIsEarlier(workingCopyAgainst(null)) { added })
        assertFalse("another revision, as in Compare with Branch", SideTitles.leftIsEarlier(workingCopyAgainst(branch)) { local })
        assertFalse("a file without a local change", SideTitles.leftIsEarlier(workingCopyAgainst(branch), noLocalChange))

        val titles = listOf<JComponent?>(JBLabel("abc123"), JBLabel("Your version"))
        assertSame("a left side not known to be earlier keeps the titles", titles, SideTitles.tag(titles, leftIsEarlier = false))
    }
}
