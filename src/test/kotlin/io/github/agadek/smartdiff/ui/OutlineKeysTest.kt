package io.github.agadek.smartdiff.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.awt.event.InputEvent
import java.awt.event.KeyEvent

/** The single review keys of the outline (outline/31), without the IDE. */
class OutlineKeysTest {

    // outline/31-outline-review-keys R2
    @Test
    fun `outline 31 R2 each key maps to its entry`() {
        val shift = InputEvent.SHIFT_DOWN_MASK
        assertEquals(OutlineKeys.Key.MARK_AND_NEXT, OutlineKeys.of(KeyEvent.VK_SPACE, shift))
        assertEquals(OutlineKeys.Key.NEXT, OutlineKeys.of(KeyEvent.VK_J, 0))
        assertEquals(OutlineKeys.Key.PREVIOUS, OutlineKeys.of(KeyEvent.VK_K, 0))
        assertEquals(OutlineKeys.Key.LATER, OutlineKeys.of(KeyEvent.VK_L, 0))
        assertEquals(OutlineKeys.Key.COMMENT, OutlineKeys.of(KeyEvent.VK_C, 0))
        assertEquals(OutlineKeys.Key.NEXT_UNRESOLVED, OutlineKeys.of(KeyEvent.VK_N, 0))
        assertEquals(OutlineKeys.Key.PREVIOUS_UNRESOLVED, OutlineKeys.of(KeyEvent.VK_N, shift))
        assertEquals(OutlineKeys.Key.EXPAND, OutlineKeys.of(KeyEvent.VK_E, 0))
        assertEquals("every entry is reachable", OutlineKeys.Key.entries.size, OutlineKeys.Key.entries.map { it.keyCode to it.shift }.toSet().size)
    }

    // outline/31-outline-review-keys R4, R11
    @Test
    fun `outline 31 R4 other modifiers and plain Space map to none`() {
        for (modifier in listOf(InputEvent.CTRL_DOWN_MASK, InputEvent.ALT_DOWN_MASK, InputEvent.META_DOWN_MASK, InputEvent.ALT_GRAPH_DOWN_MASK)) {
            assertNull("J with $modifier", OutlineKeys.of(KeyEvent.VK_J, modifier))
            assertNull("Shift+Space with $modifier", OutlineKeys.of(KeyEvent.VK_SPACE, modifier or InputEvent.SHIFT_DOWN_MASK))
        }
        assertNull("Shift+J", OutlineKeys.of(KeyEvent.VK_J, InputEvent.SHIFT_DOWN_MASK))
        assertNull("plain Space stays the reviewed toggle", OutlineKeys.of(KeyEvent.VK_SPACE, 0))
        assertNull("Enter stays Go to the code", OutlineKeys.of(KeyEvent.VK_ENTER, 0))
        assertNull("an unbound letter", OutlineKeys.of(KeyEvent.VK_W, 0))
    }
}
