package io.github.agadek.smartdiff.ui.changes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Which change set a diff takes (relationships/09 R3 to R5), over changes named by strings: `local:` marks a change of
 * the working copy, `history:` a change from a commit or a file history. A change's file is the text after the colon.
 */
class CrossFileMoveServiceTest {

    private val localChanges = listOf("local:Order.java", "local:OrderService.java")
    private val commit = listOf("commit:OrderService.java", "commit:OrderRepository.java")

    private fun choose(
        sets: List<List<String>>,
        change: String?,
        filePath: String?,
        localSet: List<String>? = localChanges,
    ) = CrossFileMoveService.choose(
        sets, change, filePath,
        isLocal = { it.startsWith("local:") },
        localSet = { localSet },
        pathIndex = { set -> set.indexOfFirst { it.substringAfter(':') == filePath } },
    )

    @Test
    fun `test relationships 09 R3 the tree that holds the change itself is the change set`() {
        assertEquals(commit to 0, choose(listOf(localChanges, commit), "commit:OrderService.java", "OrderService.java"))
        assertEquals(localChanges to 1, choose(listOf(commit, localChanges), "local:OrderService.java", "OrderService.java"))
    }

    @Test
    fun `test relationships 09 R5 a history change of a locally changed file gets no change set`() {
        // The Changes tree holds the same path, and so does the local change list, but neither holds this change.
        assertNull(choose(listOf(localChanges), "history:OrderService.java", "OrderService.java"))
        assertNull(choose(emptyList(), "history:OrderService.java", "OrderService.java"))
    }

    @Test
    fun `test relationships 09 R4 a local change no tree holds takes its local change list`() {
        assertEquals(localChanges to 1, choose(emptyList(), "local:OrderService.java", "OrderService.java"))
        assertNull(choose(emptyList(), "local:OrderService.java", "OrderService.java", localSet = null))
    }

    @Test
    fun `test relationships 09 R3 R4 a request without a change is matched by path`() {
        assertEquals(commit to 1, choose(listOf(commit), null, "OrderRepository.java"))
        assertEquals(localChanges to 0, choose(emptyList(), null, "Order.java"))
        assertNull(choose(emptyList(), null, "Missing.java"))
    }
}
