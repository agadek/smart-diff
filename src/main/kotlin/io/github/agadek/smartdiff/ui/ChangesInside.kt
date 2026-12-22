package io.github.agadek.smartdiff.ui

import com.intellij.openapi.application.ApplicationManager

/**
 * The count of behaviour changes inside a declaration whose own labels are all quiet, such as
 * `formatting-only, 7 changes inside` (outline/30). It is worked out from the rows that are shown, so a hidden or
 * filtered row does not count, and it is drawn only: the rows themselves do not change.
 */
internal object ChangesInside {

    /** The labels that say a declaration's own change needs no reading for behaviour (R2). */
    val QUIET_TAGS: Set<Tag> = setOf(
        Tag.FORMATTING_ONLY, Tag.COMMENT_ONLY, Tag.REWRITE_ONLY, Tag.MOVED, Tag.RENAMED, Tag.RENAME_CANDIDATE, Tag.USAGES_RENAMED,
    )

    /** The labels of a change that may change behaviour (R3). */
    val BEHAVIOUR_TAGS: Set<Tag> = setOf(Tag.CHANGED, Tag.SIGNATURE_CHANGED, Tag.ADDED, Tag.REMOVED)

    /** Whether "Show changes inside quiet declarations" is on; without an application, as in plain unit tests, it is. */
    fun enabled(): Boolean =
        ApplicationManager.getApplication() == null || SmartDiffSettings.getInstance().showChangesInside

    /** The rows under [item], at any depth, that have a behaviour label; 0 unless [item] is a quiet declaration (R2, R3). */
    fun count(item: OutlineItem): Int {
        if (item.kind != ItemKind.CHANGE || item.tags.isEmpty() || item.tags.any { it !in QUIET_TAGS }) return 0
        return item.children.sumOf(::behaviourRows)
    }

    private fun behaviourRows(item: OutlineItem): Int {
        val own = if ((item.kind == ItemKind.CHANGE || item.kind == ItemKind.CODE_MOVE) && item.tags.any { it in BEHAVIOUR_TAGS }) 1 else 0
        return own + item.children.sumOf(::behaviourRows)
    }

    /** The label after a quiet declaration's own labels, such as `7 changes inside`, or null (R1, R4, R5). */
    fun label(item: OutlineItem): String? {
        if (!enabled()) return null
        return when (val n = count(item)) {
            0 -> null
            1 -> "1 change inside"
            else -> "$n changes inside"
        }
    }
}
