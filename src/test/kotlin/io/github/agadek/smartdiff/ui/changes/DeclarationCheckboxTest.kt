package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.util.Key
import io.github.agadek.smartdiff.ui.ItemKind
import io.github.agadek.smartdiff.ui.OutlineItem
import io.github.agadek.smartdiff.ui.Tag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The commit checkbox of declaration rows (changes-tree/02 R23). */
class DeclarationCheckboxTest {

    @Test
    fun `test changes-tree 02 R23 without the platform's key declaration rows are drawn as before`() {
        // changes-tree/02-changes-tree-declarations R23: 2025.1 and 2025.2 have no such key, and nothing fails.
        DeclarationCheckbox.resetForTests()
        val node = DeclarationNode(item())
        assertNull(DeclarationCheckbox.lookup())
        assertEquals(1, node.childCount)
    }

    @Test
    fun `test changes-tree 02 R23 declaration rows carry the platform's hide-checkbox key`() {
        // changes-tree/02-changes-tree-declarations R23
        val key = Key.create<Boolean>("test.hide.checkbox")
        DeclarationCheckbox.resetForTests { key }
        val node = DeclarationNode(item())
        val child = node.getChildAt(0) as DeclarationNode

        assertEquals(true, node.getUserData(key))
        assertEquals("rows under it too", true, child.getUserData(key))
        DeclarationCheckbox.resetForTests()
    }

    private fun item() = OutlineItem(ItemKind.CHANGE, "class Cart", children = listOf(OutlineItem(ItemKind.CHANGE, "method total()", listOf(Tag.CHANGED))))
}
