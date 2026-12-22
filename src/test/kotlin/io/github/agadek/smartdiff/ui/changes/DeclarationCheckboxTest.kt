package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.util.Key
import io.github.agadek.smartdiff.ui.ItemKind
import io.github.agadek.smartdiff.ui.OutlineItem
import io.github.agadek.smartdiff.ui.Tag
import org.junit.Assert.assertEquals
import org.junit.Test

/** The commit checkbox of declaration rows (changes-tree/02 R23). */
class DeclarationCheckboxTest {

    @Test
    @Suppress("DEPRECATION")
    fun `test changes-tree 02 R23 declaration rows carry the platform's hide-checkbox key once it exists`() {
        // changes-tree/02-changes-tree-declarations R23
        DeclarationCheckbox.resetForTests()
        val item = OutlineItem(ItemKind.CHANGE, "class Cart", children = listOf(OutlineItem(ItemKind.CHANGE, "method total()", listOf(Tag.CHANGED))))
        // 2025.1 has no such key: the row is drawn as before and nothing fails.
        DeclarationNode(item)

        // From 2025.3 the platform's ChangesBrowserNodeKeys creates the key under this name.
        @Suppress("UNCHECKED_CAST")
        val key = (Key.findKeyByName(DeclarationCheckbox.HIDE_KEY_NAME) as Key<Boolean>?) ?: Key.create(DeclarationCheckbox.HIDE_KEY_NAME)
        val node = DeclarationNode(item)
        val child = node.getChildAt(0) as DeclarationNode

        assertEquals(true, node.getUserData(key))
        assertEquals("rows under it too", true, child.getUserData(key))
        DeclarationCheckbox.resetForTests()
    }
}
