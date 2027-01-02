package io.github.agadek.smartdiff.ui.review

import java.util.IdentityHashMap

/**
 * What the thread popup shows for one outline row (outline/64 R4 to R7, R11, R16, R19, R24, R25; details §4). Pure: the
 * row's name and threads are given, with the order the open popup used, so the texts, the buttons and the order are
 * tested without a UI.
 */
internal data class ReviewThreadPopupModel(
    val title: String,
    val entries: List<Entry>,
    /** `Reply and resolve in the editor` when no thread can be changed from the popup (R19), otherwise null. */
    val message: String?,
    /** Whether "Next Unresolved" has a later row to go to (R14). */
    val hasNext: Boolean,
) {
    /** One button: its label, whether it is enabled, its tooltip when disabled, and its accessible name (R16). */
    data class Button(val label: String, val enabled: Boolean, val accessibleName: String, val tooltip: String? = null)

    /** One thread of the row, on [side], with its texts and buttons; the buttons are null without a handle (R19). */
    data class Entry(
        val thread: ReviewThreadInfo,
        val side: CommentMarks.Side,
        /** `author · line N`, or `author · old line N` on the old side, N counted from 1 (R5). */
        val header: String,
        /** The first line of the first comment, or null when it cannot be read. */
        val text: String?,
        /** `resolved` and `+N replies`, when they apply. */
        val notes: List<String>,
        val state: Button?,
        val reply: Button?,
    ) {
        /** What keeps the entry's place while the popup is open (R25): the thread's view model, or its line and author. */
        val key: Any get() = thread.handle ?: Triple(side, thread.line, thread.author)
    }

    /** The keys in the order shown, which the next update keeps (R25). */
    val order: List<Any> get() = entries.map { it.key }

    companion object {
        const val NO_ACTIONS = "Reply and resolve in the editor"
        const val HIDDEN_BY_VIEW = "Hidden by the plugin's view options"
        const val UNNAMED_AUTHOR = "Review thread"

        /**
         * The popup of the row named [name] with [oldThreads] and [newThreads]. With [previousOrder], the order of the
         * open popup, a thread keeps its place, a new one goes to the end and a gone one is dropped (R25); without it the
         * order is the tooltip's, unresolved first and then by line (R5). [hiddenByView] are the threads whose "Reply"
         * found the plugin's view option hiding them (R24; details §6).
         */
        fun of(
            name: String,
            oldThreads: List<ReviewThreadInfo>,
            newThreads: List<ReviewThreadInfo>,
            hasNext: Boolean,
            previousOrder: List<Any>? = null,
            hiddenByView: Set<ReviewThreadHandle> = emptySet(),
        ): ReviewThreadPopupModel {
            // By identity, since two threads can be equal, such as two on one line by one author without text.
            val sides = IdentityHashMap<ReviewThreadInfo, CommentMarks.Side>()
            oldThreads.forEach { sides[it] = CommentMarks.Side.OLD }
            newThreads.forEach { sides[it] = CommentMarks.Side.NEW }
            val first = ReviewThreadPreview.ordered(oldThreads + newThreads).map { entry(it, sides.getValue(it), hiddenByView) }
            val entries = if (previousOrder == null) {
                first
            } else {
                val byKey = first.associateBy { it.key }
                previousOrder.mapNotNull { byKey[it] } + first.filter { it.key !in previousOrder }
            }
            val all = oldThreads + newThreads
            val unresolved = all.count { !it.resolved }
            val title = "$name · " + if (unresolved > 0) "$unresolved unresolved" else "all resolved"
            val message = if (all.isNotEmpty() && all.none { it.handle != null }) NO_ACTIONS else null
            return ReviewThreadPopupModel(title, entries, message, hasNext)
        }

        private fun entry(thread: ReviewThreadInfo, side: CommentMarks.Side, hiddenByView: Set<ReviewThreadHandle>): Entry {
            val author = thread.author ?: UNNAMED_AUTHOR
            val line = if (side == CommentMarks.Side.OLD) "old line ${thread.line + 1}" else "line ${thread.line + 1}"
            val notes = listOfNotNull(if (thread.resolved) "resolved" else null, if (thread.replies > 0) "+${thread.replies} replies" else null)
            val handle = thread.handle ?: return Entry(thread, side, "$author · $line", thread.firstLine, notes, null, null)
            val state = if (thread.resolved) {
                Button("Reopen", thread.canChangeState, "Reopen thread by $author")
            } else {
                Button("Resolve", thread.canChangeState, "Resolve thread by $author")
            }
            val viewHides = thread.visibility == ReviewThreadVisibility.HIDDEN_BY_VIEW || handle in hiddenByView
            val reply = Button(
                "Reply", thread.canReply && !viewHides, "Reply to thread by $author",
                tooltip = if (viewHides) HIDDEN_BY_VIEW else null,
            )
            return Entry(thread, side, "$author · $line", thread.firstLine, notes, state, reply)
        }
    }
}

