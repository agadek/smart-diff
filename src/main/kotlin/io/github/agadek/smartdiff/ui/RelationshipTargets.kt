package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Evidence
import io.github.agadek.smartdiff.engine.api.Relationship
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.api.TextRange
import java.util.IdentityHashMap

/** One relationship of a marked declaration: its wording in the refactorings view, and the row it leads to (outline/19 R5 to R7). */
internal class RelationshipRow(
    val title: String,
    val path: OutlinePath,
    val kinds: Set<RelationshipKind>,
    /** The cross-file move this row shows, whose marker offers its two actions (relationships/09 R21). */
    val crossFile: CrossFileLink? = null,
)

/** A declaration to mark in the gutter, with its range on each side where it exists (outline/19 R2). */
internal class RelationshipTarget(val oldRange: TextRange?, val newRange: TextRange?, val rows: List<RelationshipRow>)

/**
 * Which declarations get a relationship marker (outline/19 R2, R8, R15). The targets come from the shown rows, so every
 * filter of the outline applies to them without repeating its rules.
 */
internal object RelationshipTargets {

    /** A declaration a relationship links, on the sides where it exists. */
    private class Declaration(val node: ChangeNode?, val oldRange: TextRange?, val newRange: TextRange?)

    /** The targets of the shown [items], in the order of their lines. */
    fun from(items: List<OutlineItem>, result: ComparisonResult, view: OutlineView): List<RelationshipTarget> {
        val declarations = Declarations(result)
        val rows = LinkedHashMap<Any, MutableList<RelationshipRow>>()
        val byKey = HashMap<Any, Declaration>()
        fun add(declaration: Declaration, relationship: Relationship, path: OutlinePath) {
            val key = keyOf(declaration)
            byKey.putIfAbsent(key, declaration)
            rows.getOrPut(key, ::mutableListOf) += RelationshipRow(RefactoringsModel.rowTitle(relationship), path, relationship.kinds)
        }
        if (view == OutlineView.REFACTORINGS) {
            visit(items) { item, path ->
                val relationship = item.relationship
                if (relationship != null && isMarked(relationship)) declarations.of(relationship).forEach { add(it, relationship, path) }
            }
        } else {
            val shown = ShownRows(items)
            // The relationship kind filter is the refactorings view's, whose shown rows already follow it (R8).
            for (relationship in RefactoringsModel.visibleRelationships(result).filter(::isMarked)) {
                val ends = declarations.of(relationship)
                for (declaration in ends) {
                    val own = shown.path(declaration.node) ?: continue
                    val other = ends.filter { it.node !== declaration.node }.firstNotNullOfOrNull { shown.path(it.node) }
                    add(declaration, relationship, shown.codeMovePath(relationship) ?: other ?: own)
                }
            }
        }
        return rows.map { (key, list) -> byKey.getValue(key).let { RelationshipTarget(it.oldRange, it.newRange, list) } }
            .sortedBy { (it.newRange ?: it.oldRange)!!.start }
    }

    /** Every kind but a rename that no usage follows (R2). */
    private fun isMarked(relationship: Relationship): Boolean =
        relationship.kinds != setOf(RelationshipKind.RENAME) || relationship.evidence.any { it is Evidence.Reference }

    private fun visit(items: List<OutlineItem>, above: List<OutlineItem> = emptyList(), action: (OutlineItem, OutlinePath) -> Unit) {
        for (item in items) {
            val path = above + item
            action(item, OutlinePath.of(path))
            visit(item.children, path, action)
        }
    }

    /** The node of [declaration] by identity, or its ranges when no node is at them. */
    private fun keyOf(declaration: Declaration): Any =
        declaration.node?.let(::NodeKey) ?: (declaration.oldRange to declaration.newRange)

    /** Compares nodes by identity, as two declarations can be equal. */
    private class NodeKey(private val node: ChangeNode) {
        override fun equals(other: Any?): Boolean = other is NodeKey && node === other.node
        override fun hashCode(): Int = System.identityHashCode(node)
    }

    /** The declarations of a result's relationships, found through the change nodes at the endpoints' ranges. */
    private class Declarations(result: ComparisonResult) {
        private val byOld = HashMap<TextRange, ChangeNode>()
        private val byNew = HashMap<TextRange, ChangeNode>()

        init {
            fun visit(node: ChangeNode) {
                node.oldRange?.let { byOld.putIfAbsent(it, node) }
                node.newRange?.let { byNew.putIfAbsent(it, node) }
                node.children.forEach(::visit)
            }
            result.changes.forEach(::visit)
        }

        fun of(relationship: Relationship): List<Declaration> {
            val found = relationship.old.map { byOld[it.range].declaration() ?: Declaration(null, it.range, null) } +
                relationship.new.map { byNew[it.range].declaration() ?: Declaration(null, null, it.range) }
            return found.distinctBy(::keyOf)
        }

        private fun ChangeNode?.declaration(): Declaration? = this?.let { Declaration(it, it.oldRange, it.newRange) }
    }

    /** The container tree's rows that list a change of their own. */
    private class ShownRows(items: List<OutlineItem>) {
        private val paths = IdentityHashMap<ChangeNode, OutlinePath>()
        private val codeMoves = HashMap<Pair<TextRange?, TextRange?>, OutlinePath>()

        init {
            visit(items) { item, path ->
                if (item.kind == ItemKind.CODE_MOVE) codeMoves.putIfAbsent(item.oldRange to item.newRange, path)
                if (!item.isContainerOnly) item.node?.let { paths.putIfAbsent(it, path) }
            }
        }

        fun path(node: ChangeNode?): OutlinePath? = node?.let { paths[it] }

        fun codeMovePath(relationship: Relationship): OutlinePath? {
            if (RelationshipKind.CODE_MOVE !in relationship.kinds) return null
            return relationship.evidence.filterIsInstance<Evidence.Content>().firstNotNullOfOrNull { codeMoves[it.oldRange to it.newRange] }
        }
    }
}
