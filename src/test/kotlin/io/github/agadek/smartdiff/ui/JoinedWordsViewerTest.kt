package io.github.agadek.smartdiff.ui

import com.intellij.diff.fragments.DiffFragment
import com.intellij.diff.fragments.LineFragment
import com.intellij.diff.tools.util.base.HighlightPolicy
import com.intellij.diff.util.Side
import com.intellij.testFramework.PlatformTestUtil

/** The SMART Diff viewer's joined word highlights (outline/62). */
class JoinedWordsViewerTest : SmartDiffViewerTestCase() {

    override fun setUp() {
        super.setUp()
        // Plain text without an engine then gets no outline: the native highlights are joined (R4).
        SmartDiffSettings.getInstance().compareLinesWithoutEngine = false
    }

    // outline/62-joined-word-highlights R4, R6, R8
    fun `test R4 R6 R8 the native highlights are joined in the SMART Diff viewer only`() {
        val native = openNative(TEXT_OLD, TEXT_NEW)
        val nativeChange = native.diffChanges.single()
        val nativeWords = nativeChange.fragment.innerFragments!!

        val viewer = openSmartDiff(TEXT_OLD, TEXT_NEW, "notes.txt")
        assertNull(OutlineController.of(viewer))
        awaitChanges(viewer) { it.size == 1 && words(it.single()) != null }
        val change = viewer.diffChanges.single()
        // R4: exactly the native highlights, joined.
        val expected = JoinedWords.join(nativeChange.fragment, TEXT_OLD, TEXT_NEW).innerFragments!!
        assertTrue("the native diff splits the edit into more highlights", expected.size < nativeWords.size)
        assertEquals(expected.map(::spans), words(change)!!.map(::spans))
        // R6: the same lines and order.
        assertEquals(nativeChange.getStartLine(Side.LEFT) to nativeChange.getStartLine(Side.RIGHT), change.getStartLine(Side.LEFT) to change.getStartLine(Side.RIGHT))
        // R8: the native viewer keeps its own.
        assertEquals(nativeWords.map(::spans), native.diffChanges.single().fragment.innerFragments!!.map(::spans))
    }

    // outline/62-joined-word-highlights R4
    fun `test R4 changed runs are joined with the outline`() {
        val viewer = openSmartDiff(JAVA_OLD, JAVA_NEW, "C.java")
        val outline = OutlineController.of(viewer)!!
        PlatformTestUtil.waitWithEventsDispatching({ "no outline result: ${outline.state}" }, { outline.state is OutlineState.Shown }, 10)
        awaitChanges(viewer) { changes -> changes.any { it is KindDiffChange } && !viewer.changedRuns.isEmpty }
        // `key`, `value` and `key` to `k`, `v` and `k`: one highlight over the commas on each side.
        val change = viewer.diffChanges.single { it.getStartLine(Side.RIGHT) == 2 }
        assertEquals("key, value, key" to "k, v, k", texts(change.fragment, words(change)!!.first(), JAVA_OLD, JAVA_NEW))
    }

    // outline/62-joined-word-highlights R5
    fun `test R5 a change is mostly different by its highlights before joining`() {
        // Each line: 10 of 18 characters changed (56%); joined over ` b `, 11 of 18 (61%).
        val old = "Title\n" + "aaaaa b ccccc ddddddd\n".repeat(3) + "End\n"
        val new = "Title\n" + "xxxxx b yyyyy ddddddd\n".repeat(3) + "End\n"
        val viewer = openSmartDiff(old, new, "letters.txt")
        awaitChanges(viewer) { it.size == 1 }
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertFalse(words(viewer.diffChanges.single()).isNullOrEmpty())
        assertEquals(emptyList<Any>(), viewer.mostlyDifferentChipsShown)
    }

    // outline/62-joined-word-highlights R7
    fun `test R7 highlighting by lines joins nothing`() {
        val viewer = openSmartDiff(TEXT_OLD, TEXT_NEW, "notes.txt")
        awaitChanges(viewer) { it.isNotEmpty() }
        withPolicy(viewer, HighlightPolicy.BY_LINE) {
            awaitChanges(viewer) { changes -> changes.size == 1 && words(changes.single()) == null }
        }
    }

    // outline/62-joined-word-highlights R7
    fun `test R7 highlighting by characters joins nothing`() {
        // By characters, `test1` to `best2` is `t` to `b` and `1` to `2`, which `est` separates.
        val old = "Title\ntest1\nEnd\n"
        val new = "Title\nbest2\nEnd\n"
        val viewer = openSmartDiff(old, new, "chars.txt")
        awaitChanges(viewer) { it.isNotEmpty() }
        withPolicy(viewer, HighlightPolicy.BY_CHAR) {
            awaitChanges(viewer) { changes -> changes.size == 1 && words(changes.single())?.size == 2 }
        }
    }

    private fun withPolicy(viewer: FilteringDiffViewer, policy: HighlightPolicy, check: () -> Unit) {
        val saved = viewer.textSettings.highlightPolicy
        try {
            viewer.textSettings.highlightPolicy = policy
            viewer.rediff()
            check()
        } finally {
            viewer.textSettings.highlightPolicy = saved
        }
    }

    /** The old and new text [word], an inner fragment of [change], highlights. */
    private fun texts(change: LineFragment, word: DiffFragment, old: String, new: String) =
        old.substring(change.startOffset1 + word.startOffset1, change.startOffset1 + word.endOffset1) to
            new.substring(change.startOffset2 + word.startOffset2, change.startOffset2 + word.endOffset2)

    private fun spans(f: DiffFragment) = listOf(f.startOffset1, f.endOffset1, f.startOffset2, f.endOffset2)

    private companion object {
        // The native word diff already spans unchanged punctuation between changed words, but stops at an unchanged
        // word: `item` and `items` are two highlights that ` in ` separates.
        val TEXT_OLD = "Title\nfor item in items\nEnd\n"
        val TEXT_NEW = "Title\nfor entry in entries\nEnd\n"

        val JAVA_OLD = """
            class C {
                void a() {
                    use(key, value, key.strip());
                }
            }
        """.trimIndent() + "\n"

        val JAVA_NEW = """
            class C {
                void a() {
                    use(k, v, k.strip());
                }
            }
        """.trimIndent() + "\n"
    }
}
