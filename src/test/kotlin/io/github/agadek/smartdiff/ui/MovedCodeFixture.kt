package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.api.Presence
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange

/**
 * A change set of three files for "Compare Moved Code" (relationships/12): `OrderService.java` loses `findByCustomer` and
 * `countByCustomer`, `OrderRepository.java` gains `countByCustomer` with one edit, and `OrderFinder.java` gains
 * `findByCustomer` unchanged.
 */
internal class MovedCodeFixture {

    class FileFixture(val old: String, val new: String, val result: ComparisonResult) {
        val items: List<OutlineItem> = OutlineModel.build(result, old, new, formattingInline = false)
        val candidates: List<MoveCandidate> = CrossFileMoves.candidates(items, old, new)
    }

    private val find = """
        public List<Order> findByCustomer(Customer customer) {
            return orders.stream().filter(o -> o.customer().equals(customer)).toList();
        }
    """.trimIndent()

    private val count = """
        public long countByCustomer(Customer customer) {
            return orders.stream().filter(o -> o.customer().equals(customer)).count();
        }
    """.trimIndent()

    private val countEdited = """
        public long countByCustomer(Customer customer) {
            return orders.stream().filter(o -> o.customer().equals(customer)).distinct().count();
        }
    """.trimIndent()

    private fun method(name: String) = Subject.Declaration(DeclarationKind.METHOD, name, "(Customer)")

    private fun file(removed: List<Pair<String, String>> = emptyList(), added: List<Pair<String, String>> = emptyList()): FileFixture {
        val old = StringBuilder("class A {\n")
        val new = StringBuilder("class B {\n")
        val nodes = mutableListOf<ChangeNode>()
        for ((name, text) in removed) {
            val start = old.length
            old.append(text).append('\n')
            nodes += ChangeNode(method(name), TextRange(start, start + text.length), null, Presence.REMOVED)
        }
        for ((name, text) in added) {
            val start = new.length
            new.append(text).append('\n')
            nodes += ChangeNode(method(name), null, TextRange(start, start + text.length), Presence.ADDED)
        }
        old.append("}\n")
        new.append("}\n")
        return FileFixture(old.toString(), new.toString(), ComparisonResult(EngineId("e"), "1", Status.ANALYZED, changes = nodes))
    }

    val service = file(removed = listOf("findByCustomer" to find, "countByCustomer" to count))
    val repository = file(added = listOf("countByCustomer" to countEdited))
    val finder = file(added = listOf("findByCustomer" to find))

    val fixtures = listOf(service, repository, finder)

    val files = listOf("src/OrderService.java", "src/OrderRepository.java", "src/OrderFinder.java")
        .map { CrossFileFile(it.substringAfterLast('/'), it) }

    val candidates: List<List<MoveCandidate>?> = fixtures.map { it.candidates }

    /** Each file's links, as the outline and the trees find them. */
    val links: List<Map<CrossFileMoves.End, List<CrossFileLink>>> = CrossFileMoves.links(files, candidates)

    /** Each file's rows with their notes, as the trees show them. */
    val annotated: List<List<OutlineItem>> = fixtures.indices.map { CrossFileMoves.annotate(fixtures[it].items, links[it]) }

    /** The text of one end of a link: the old side of its removed end, the new side of its added end. */
    fun text(link: CrossFileLink, own: Boolean): String {
        val file = fixtures[if (own) link.ownFile else link.otherFile]
        val removedEnd = if (own) link.removed else !link.removed
        return if (removedEnd) file.old else file.new
    }
}
