package io.github.agadek.smartdiff.ui

/** Which changes the outline shows by their review state, one at a time (outline/52 R5). */
enum class ShowOnly {
    /** Every change the rest of the filter leaves, the default. */
    ALL,

    /** The changes flagged for later (outline/26 R24). */
    REVIEW_LATER,

    /** The changes that changed since they were reviewed (outline/39 R5). */
    CHANGED_SINCE_REVIEW,
}
