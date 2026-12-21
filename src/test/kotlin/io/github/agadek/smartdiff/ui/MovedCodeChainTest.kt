package io.github.agadek.smartdiff.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The comparisons of "Compare Moved Code" (relationships/12), from hand-built results of three files, without the IDE. */
class MovedCodeChainTest {

    private val fixture = MovedCodeFixture()

    private fun allLinks() = fixture.links.flatMap { it.values.flatten() }

    private fun describe(link: CrossFileLink) = CompareWithOriginal.title(link)

    @Test
    fun `test relationships 12 R9 R10 both ends of a move are one comparison, in the removed file's order`() {
        // relationships/12 R9, R10: four links, two per move, give two comparisons, ordered by where the removed code was.
        assertEquals(4, allLinks().size)
        val entries = MovedCodeChain.entries(allLinks().reversed())
        assertEquals(
            listOf("findByCustomer: OrderService.java → OrderFinder.java", "countByCustomer: OrderService.java → OrderRepository.java"),
            entries.map(::describe),
        )
    }

    @Test
    fun `test relationships 12 R1 R9 the change set's chain holds every move once, from its removed end, with its edits`() {
        // relationships/12 R1, R9: the outline's chain, matched once for the whole change set.
        val pairs = CrossFileMoves.match(fixture.candidates)
        val chain = CrossFileMoves.chainLinks(fixture.files, fixture.candidates, pairs, emptyList())
        assertEquals(MovedCodeChain.entries(allLinks()).map(::describe), chain.map(::describe))
        assertTrue("every entry is its removed end", chain.all { it.removed })
        assertEquals(listOf("moved unchanged to OrderFinder.java", "moved with 1 edit to OrderRepository.java"), chain.map { it.note })
    }

    @Test
    fun `test relationships 12 R3 R7 R8 the chain opens at the move of either end and at the first otherwise`() {
        // relationships/12 R3, R7, R8
        val entries = MovedCodeChain.entries(allLinks())
        val countAdded = fixture.links[1].values.flatten().single()
        val countRemoved = fixture.links[0].values.flatten().single { it.other.subject.name == "countByCustomer" }
        assertEquals(1, MovedCodeChain.indexOf(entries, countAdded))
        assertEquals(1, MovedCodeChain.indexOf(entries, countRemoved))
        assertEquals(0, MovedCodeChain.indexOf(entries, null))
        assertEquals("a link of another change set opens the first", 0, MovedCodeChain.indexOf(entries.take(1), countAdded))
        assertTrue(MovedCodeChain.contains(entries, countAdded))
        assertFalse(MovedCodeChain.contains(entries.take(1), countAdded))
    }

    @Test
    fun `test relationships 12 R11 each comparison shows what Compare with Original shows`() {
        // relationships/12 R11: the same sides and titles from either end.
        val entries = MovedCodeChain.entries(allLinks())
        val count = entries[1]
        val fromAdded = fixture.links[1].values.flatten().single()
        val chain = CompareWithOriginal.sides(count, fixture.text(count, true), fixture.text(count, false))
        val popup = CompareWithOriginal.sides(fromAdded, fixture.text(fromAdded, true), fixture.text(fromAdded, false))
        assertEquals(popup.oldTitle, chain.oldTitle)
        assertEquals(popup.newTitle, chain.newTitle)
        assertEquals(popup.oldCode, chain.oldCode)
        assertEquals(popup.newCode, chain.newCode)
        assertEquals("OrderService.java, lines 5–7", chain.oldTitle)
        assertEquals("OrderRepository.java, lines 2–4", chain.newTitle)
        assertTrue(chain.newCode.contains("distinct()"))
    }

    @Test
    fun `test relationships 12 R4 R6 the rows' links are found under every row`() {
        // relationships/12 R4, R6: the trees read the notes their rows carry.
        assertEquals(2, MovedCodeChain.linksOf(fixture.annotated[0]).size)
        assertTrue(MovedCodeChain.hasLinks(fixture.annotated[2]))
        assertFalse("rows without notes have none", MovedCodeChain.hasLinks(fixture.service.items))
    }
}
