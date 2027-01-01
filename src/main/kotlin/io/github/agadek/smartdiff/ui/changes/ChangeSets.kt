package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.changes.ChangesUtil
import com.intellij.util.messages.Topic
import io.github.agadek.smartdiff.ui.MarkContext
import io.github.agadek.smartdiff.ui.ReviewedMark
import org.jetbrains.annotations.TestOnly
import java.util.WeakHashMap

/**
 * One file of a [ChangeSet]: the index that matches its reviewed marks, or null while it has no summary or has a reason in
 * place of one, whether it is generated, and whether its summary is still [pending] (changes-tree/16, outline/55). A file
 * with a final reason (binary, too large, failed), a generated one and one with no change that can be marked have nothing
 * to mark: they count as done and add nothing to the changes.
 */
class ChangeSetFile internal constructor(
    val index: ReviewIndex?,
    internal val scope: ChangesSummaryService.SummaryScope?,
    val generated: Boolean,
    val pending: Boolean = false,
    /** The file's summary as the tree shows it, cross-file notes included, or null while it has none (changes-tree/17 R17). */
    val summary: FileSummary? = null,
    /** The file's change, to open its diff from the overview (changes-tree/17 R5). */
    val change: Change? = null,
) {
    /** The file's name, as the overview shows it (changes-tree/17 R8, R19). */
    val name: String get() = change?.let { ChangesUtil.getFilePath(it).name }.orEmpty()

    /** The file's path, which tells apart files of the same name (changes-tree/17 R7). */
    val path: String get() = change?.let { ChangesUtil.getFilePath(it).path }.orEmpty()

    /** Whether the file has no change that can be marked, so it needs no look (changes-tree/16 R2, R6). */
    val nothingToMark: Boolean get() = !pending && (generated || index == null || index.markable.isEmpty())
}

/**
 * The files one tree shows, in the tree's order (changes-tree/16 R1, outline/55 R1). [kind] names it in the end-of-review
 * panel, such as `pull request`; [capped] says that the tree has more files than it summarizes.
 */
class ChangeSet internal constructor(val kind: String, val files: List<ChangeSetFile>, val capped: Boolean = false) {

    /** Where the file of [fileKey] compared in [context] is in the set, or null when the set does not hold it. */
    fun positionOf(fileKey: String, context: MarkContext): Int? =
        files.indexOfFirst { it.index?.fileKey == fileKey && it.index.context?.key == context.key }.takeIf { it >= 0 }

    /** The set's totals against the marks [marksOf] gives for each summarized file. */
    fun totals(marksOf: (ChangeSetFile) -> List<ReviewedMark>): ChangeSetTotals {
        var reviewedFiles = 0
        var changes = 0
        var reviewed = 0
        var unsummarized = 0
        for (file in files) {
            if (file.pending) {
                unsummarized++
                continue
            }
            if (file.nothingToMark) {
                reviewedFiles++
                continue
            }
            val index = file.index!!
            val total = index.markable.size
            val done = index.reviewed(marksOf(file)).size
            changes += total
            reviewed += done
            if (done == total) reviewedFiles++
        }
        return ChangeSetTotals(files.size, reviewedFiles, changes, reviewed, unsummarized, capped)
    }

    /**
     * Whether [file] still needs a look: its summary is still pending, or it has a change that can be marked and is not
     * reviewed (changes-tree/16 R6).
     */
    fun needsReview(file: ChangeSetFile, marksOf: (ChangeSetFile) -> List<ReviewedMark>): Boolean {
        if (file.pending) return true
        if (file.nothingToMark) return false
        val index = file.index!!
        return index.reviewed(marksOf(file)).size < index.markable.size
    }
}

/**
 * How far the review of a change set is: [files] and how many are fully reviewed, the changes of its summarized files that
 * can be marked and how many are reviewed, and the files that are not summarized (yet).
 */
data class ChangeSetTotals(
    val files: Int,
    val reviewedFiles: Int,
    val changes: Int,
    val reviewed: Int,
    val unsummarized: Int = 0,
    val capped: Boolean = false,
) {
    /** Whether every change of the set is reviewed and every file is summarized (outline/55 R6). */
    val allReviewed: Boolean get() = changes > 0 && reviewed == changes && unsummarized == 0 && !capped

    /** `9 of 15 files · 52 of 130 changes reviewed` (changes-tree/16 R2). */
    val treeText: String
        get() = "${reviewedFiles} of $files ${if (files == 1) "file" else "files"} · $reviewed of $changes ${if (changes == 1) "change" else "changes"} reviewed"

    /** The tooltip of the tree row and of the toolbar's part (changes-tree/16 R4, outline/55 R4). */
    val tooltip: String?
        get() = listOfNotNull(
            "Counts only the files with a summary; $unsummarized ${if (unsummarized == 1) "file has" else "files have"} none yet.".takeIf { unsummarized > 0 },
            "Only the first ${ChangesSummaryModifier.MAX_FILES} files are summarized and counted.".takeIf { capped },
        ).joinToString(" ").ifEmpty { null }

    companion object {
        /** The toolbar's part for the file at [position] (0-based), such as `File 4 of 15 · 52/130 reviewed` (outline/55 R2). */
        fun toolbarText(position: Int, totals: ChangeSetTotals): String = listOfNotNull(
            "File ${position + 1} of ${totals.files}",
            "${totals.reviewed}/${totals.changes} reviewed in all".takeIf { totals.reviewed > 0 },
        ).joinToString(" · ")

        /** The end-of-review panel's title once the whole set is reviewed (outline/55 R6). */
        fun doneText(kind: String, totals: ChangeSetTotals): String =
            "${kind.replaceFirstChar { it.uppercase() }} reviewed: all ${totals.changes} ${if (totals.changes == 1) "change" else "changes"} in ${totals.files} ${if (totals.files == 1) "file" else "files"}"
    }
}

/**
 * The change sets the project's trees show, so a diff opened from one can say where its file is in it (outline/55). Each
 * tree records its set whenever it puts its summaries in; the tree is only a key and its set goes with it. Called on the
 * EDT, and from the Changes tree's model builder.
 */
@Service(Service.Level.PROJECT)
class ChangeSets(private val project: Project) {

    private val sets = WeakHashMap<Any, Recorded>()
    private var stamp = 0L

    private class Recorded(val set: ChangeSet, val stamp: Long)

    /** Records [set] for [owner], such as a review tree, in place of the one it had, and tells [RECORDED]'s listeners. */
    fun record(owner: Any, set: ChangeSet) {
        synchronized(this) { sets[owner] = Recorded(set, ++stamp) }
        if (!project.isDisposed) project.messageBus.syncPublisher(RECORDED).recorded(owner)
    }

    /** Forgets the set of [owner] and tells [RECORDED]'s listeners why (changes-tree/17 R15). */
    fun forget(owner: Any, reason: Forgotten = Forgotten.CLOSED) {
        synchronized(this) { sets.remove(owner) }
        if (!project.isDisposed) project.messageBus.syncPublisher(RECORDED).forgotten(owner, reason)
    }

    /** The set recorded for [owner], if any. */
    @Synchronized
    fun of(owner: Any): ChangeSet? = sets[owner]?.set

    /**
     * The most recently recorded set of at least two files that holds the file of [fileKey] compared in [context], with the
     * file's position in it (outline/55 R1, R7).
     */
    @Synchronized
    fun find(fileKey: String?, context: MarkContext): Pair<ChangeSet, Int>? {
        if (fileKey == null) return null
        return sets.values.sortedByDescending { it.stamp }.firstNotNullOfOrNull { recorded ->
            recorded.set.takeIf { it.files.size >= 2 }?.positionOf(fileKey, context)?.let { recorded.set to it }
        }
    }

    /** The stored marks of [file], as the tree reads them. */
    fun marksOf(file: ChangeSetFile): List<ReviewedMark> {
        val index = file.index ?: return emptyList()
        val scope = file.scope ?: return emptyList()
        return ChangesSummaryService.getInstance(project).marksOf(index, scope)
    }

    fun totals(set: ChangeSet): ChangeSetTotals = set.totals(::marksOf)

    @TestOnly
    @Synchronized
    internal fun reset() {
        sets.clear()
    }

    /** Told on any thread when a tree records its set, such as when a file's summary arrives (outline/60 R10). */
    fun interface Listener {
        fun recorded(owner: Any)

        /** Told when [owner]'s set is forgotten, for [reason] (changes-tree/17 R15). */
        fun forgotten(owner: Any, reason: Forgotten) {}
    }

    /** Why a tree's set was forgotten: the tree was closed, or both summary settings were turned off (changes-tree/17 R15). */
    enum class Forgotten { CLOSED, SUMMARIES_OFF }

    companion object {
        val RECORDED: Topic<Listener> = Topic(Listener::class.java, Topic.BroadcastDirection.NONE)

        fun getInstance(project: Project): ChangeSets = project.service()

        /**
         * The set of the files a tree shows, from each file's summary in [scope], null where it has none, and whether
         * that summary is still [pending] ([ChangesSummaryService.pending]); a null summary that is not pending is final.
         */
        internal fun setOf(
            kind: String,
            summaries: List<FileSummary?>,
            pending: List<Boolean>,
            scope: ChangesSummaryService.SummaryScope,
            capped: Boolean,
            changes: List<Change?> = emptyList(),
        ): ChangeSet =
            ChangeSet(
                kind,
                summaries.mapIndexed { at, summary ->
                    val generated = summary?.text?.let(NextUnreviewedFileAction::isGenerated) == true
                    // An analyzed generated file has an index too; it is left out of the counts as Next Unreviewed File passes it.
                    ChangeSetFile(
                        summary?.review?.takeUnless { generated }, scope, generated, pending = summary == null && pending[at],
                        summary = summary, change = changes.getOrNull(at),
                    )
                },
                capped,
            )
    }
}
