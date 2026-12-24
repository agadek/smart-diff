package io.github.agadek.smartdiff.ui.changes

import io.github.agadek.smartdiff.engine.api.EquivalenceRule
import io.github.agadek.smartdiff.ui.ChangeType
import io.github.agadek.smartdiff.ui.OutlineItem
import io.github.agadek.smartdiff.ui.ShowOnly
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import io.github.agadek.smartdiff.ui.Tag

/** The declaration rows left after the Changes tree's filter, and how many changes it hid. */
class FilteredRows(val items: List<OutlineItem>, val hiddenCount: Int)

/**
 * The filter the trees share with the outline, applied to the cached outline rows without comparing a file again
 * (changes-tree/04). It follows the outline's rules (outline/03 R2 to R5): a change is hidden only when every one of
 * its labels is of a hidden type, a hidden change with shown children stays as a container without labels, and
 * uncertain, rename candidate and unanalyzed rows are never hidden.
 */
object ChangesTreeFilter {

    /** The rows of [items] that the filter in [settings] leaves, as in the outline (changes-tree/04 R24). */
    fun filter(items: List<OutlineItem>, settings: SmartDiffSettings): FilteredRows = filter(
        items, settings.hiddenChangeTypes, settings.hideReviewed, settings.showOnly, settings.markCommentOnly, settings.rewriteOnlyRules,
    )

    /**
     * The rows of [items] that stay, and the number of changes hidden, including hidden containers that stay. With
     * [hideReviewed], a reviewed change row is hidden as a row of a hidden type is (changes-tree/09 R15); with
     * [showOnly], so is every change row not flagged for later (outline/26 R33), or every one that has not changed since
     * it was reviewed (outline/39 R5). The rows say `changed` for a comment-only or rewrite-only change; [markCommentOnly]
     * and [rewriteOnly] let the filter hide it as the outline does (changes-tree/04 R25).
     */
    fun filter(
        items: List<OutlineItem>,
        hidden: Set<ChangeType>,
        hideReviewed: Boolean = false,
        showOnly: ShowOnly = ShowOnly.ALL,
        markCommentOnly: Boolean = false,
        rewriteOnly: Set<EquivalenceRule> = emptySet(),
    ): FilteredRows {
        if (hidden.isEmpty() && !hideReviewed && showOnly == ShowOnly.ALL) return FilteredRows(items, 0)
        val hiddenTags = hidden.flatMapTo(HashSet()) { it.tags }
        var hiddenCount = 0

        /** The label the outline gives [item]'s change in place of `changed` (outline/11 R3, declarations/08 R4). */
        fun outlineTag(item: OutlineItem, tag: Tag): Tag {
            val node = item.node
            return when {
                tag != Tag.CHANGED || node == null -> tag
                markCommentOnly && node.commentOnly -> Tag.COMMENT_ONLY
                node.rewriteRules.isNotEmpty() && rewriteOnly.containsAll(node.rewriteRules) -> Tag.REWRITE_ONLY
                else -> tag
            }
        }

        fun notShown(item: OutlineItem): Boolean = when (showOnly) {
            ShowOnly.ALL -> false
            ShowOnly.REVIEW_LATER -> !item.later
            ShowOnly.CHANGED_SINCE_REVIEW -> !item.changedSinceReview
        }

        fun filter(item: OutlineItem): OutlineItem? {
            val children = item.children.mapNotNull(::filter)
            // A container without labels is not a change, so the review state neither hides nor counts it.
            val isChange = item.tags.isNotEmpty()
            val isHidden = isChange && (item.tags.all { outlineTag(item, it) in hiddenTags } ||
                (item.node != null && ((hideReviewed && item.reviewed) || notShown(item))))
            if (isHidden) {
                hiddenCount++
                if (children.isEmpty()) return null
                // The container keeps its node, so the reviewed actions still find it (changes-tree/09 details, Filter).
                return OutlineItem(
                    item.kind,
                    item.title,
                    emptyList(),
                    item.oldRange,
                    item.newRange,
                    item.details,
                    children,
                    frames = item.frames,
                    node = item.node,
                    endpoints = item.endpoints,
                    reviewed = item.reviewed,
                    later = item.later,
                )
            }
            // A container with no labels of its own disappears when every child is filtered. A shown change with
            // its own labels stays even when all of its children are hidden.
            if (item.tags.isEmpty() && item.children.isNotEmpty() && children.isEmpty()) return null
            if (children == item.children) return item
            return OutlineItem(
                item.kind,
                item.title,
                item.tags,
                item.oldRange,
                item.newRange,
                item.details,
                children,
                item.note,
                frames = item.frames,
                node = item.node,
                endpoints = item.endpoints,
                reviewed = item.reviewed,
                later = item.later,
                changedSinceReview = item.changedSinceReview,
            )
        }

        return FilteredRows(items.mapNotNull(::filter), hiddenCount)
    }

    /** [text] with how many changes the filter hid, or `· all hidden` when no declaration row is left. */
    fun summary(text: String, filtered: FilteredRows): String = when {
        filtered.hiddenCount == 0 -> text
        filtered.items.isEmpty() -> "$text · all hidden"
        else -> "$text · ${filtered.hiddenCount} hidden"
    }
}
