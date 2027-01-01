package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.Disposable
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Key
import com.intellij.openapi.vcs.FilePath
import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.changes.ContentRevision
import com.intellij.openapi.vcs.VcsException
import com.intellij.openapi.vfs.LocalFileSystem
import io.github.agadek.smartdiff.engine.api.Cancellation
import com.intellij.openapi.vcs.history.VcsRevisionNumber
import io.github.agadek.smartdiff.ui.CrossFileFile
import io.github.agadek.smartdiff.ui.CrossFileLink
import io.github.agadek.smartdiff.ui.CrossFileMoves
import io.github.agadek.smartdiff.ui.CrossFileType
import io.github.agadek.smartdiff.ui.MoveCandidate
import io.github.agadek.smartdiff.ui.OutlinePath
import io.github.agadek.smartdiff.ui.SmartDiffSettings

/**
 * The change sets of a project's diffs and the cross-file moves in them (relationships/09). The trees record the
 * changes they show; a diff finds its change set among them, or else in the local change list that holds its file, and
 * reads the other files' summaries, computed in the background in a summary scope each outline owns. When summaries
 * arrive, that scope tells its outline to match again.
 */
@Service(Service.Level.PROJECT)
class CrossFileMoveService(private val project: Project) : Disposable {

    /**
     * A summary scope of its own for one outline, disposed with [owner], so outlines on different change sets never
     * narrow each other's files or cancel each other's comparisons; [arrived] runs when summaries arrive.
     */
    fun createScope(owner: Disposable, arrived: () -> Unit): ChangesSummaryService.SummaryScope =
        ChangesSummaryService.getInstance(project).createScope(owner, arrived, maxExtraEntries = 0, isTree = false)

    override fun dispose() = Unit

    /** One change set as a diff sees it: its changes and the index of the diff's own file among them. */
    class ChangeSet(val changes: List<Change>, val own: Int, basePath: String?) {
        val files: List<CrossFileFile> = files(changes, basePath)
    }

    /**
     * What [lookUp] found: the diff's change [set], or null, and then whether the diff [isSingleFile], one file of a
     * change shown without the others (relationships/09 R26).
     */
    class LookUp(val set: ChangeSet?, val isSingleFile: Boolean = false)

    /**
     * The change set of the diff that shows [change], or the file at [filePath] when the diff gives no change: the
     * changes of the tree it was opened from (R3), or the local change list that holds it (R4); none when neither holds
     * it (R5). Only a diff with a [change] that no tree holds is one of a single file: two files compared by hand have
     * no others, and a tree that shows no summaries or too many files does not record all its changes, so the diff may
     * well come from it (R26).
     */
    fun lookUp(change: Change?, filePath: String?): LookUp {
        val sets = ChangesSummaryService.getInstance(project).changeSets()
        val found = choose(
            sets, change, filePath,
            isLocal = { isLocal(it) },
            localSet = { localChangeList(change, null) ?: localChangeList(null, filePath) },
            pathIndex = { set -> indexOf(set, null, filePath) },
        ) ?: return LookUp(null, isSingleFile = change != null && treesKeepChanges(sets))
        val (set, index) = found
        if (index >= ChangesSummaryModifier.MAX_FILES) return LookUp(null)
        return LookUp(ChangeSet(set.take(ChangesSummaryModifier.MAX_FILES), index, project.basePath))
    }

    /**
     * Whether [sets] hold every change the open trees show: with both of these settings off a review tree leaves the
     * platform's rows alone and records none, and a tree records no more than [ChangesSummaryModifier.MAX_FILES].
     */
    private fun treesKeepChanges(sets: List<List<Change>>): Boolean =
        SmartDiffSettings.getInstance().let { it.showChangesSummary || it.showReviewTreeDeclarations } &&
            sets.none { it.size >= ChangesSummaryModifier.MAX_FILES }

    /** Whether [change] is a change of the working copy: its new side is the current file, or a local change list holds it. */
    private fun isLocal(change: Change): Boolean =
        change.afterRevision?.revisionNumber === VcsRevisionNumber.NULL || localChangeList(change, null) != null

    /**
     * The links of the diff's own file, matched with [own], its declarations as the outline found them, against the
     * summaries of the other files of [set]. A file whose summary is not known yet takes no part until it arrives (R22).
     */
    fun linksOf(
        set: ChangeSet,
        own: List<MoveCandidate>,
        scope: ChangesSummaryService.SummaryScope,
        ownTypes: List<CrossFileType> = emptyList(),
    ): Map<CrossFileMoves.End, List<CrossFileLink>> = matchedOf(set, own, scope, ownTypes).links

    /** The links of the diff's own file and the "Compare Moved Code" chain of its whole change set (relationships/12 R1). */
    class Matched(
        val links: Map<CrossFileMoves.End, List<CrossFileLink>>,
        val chain: List<CrossFileLink>,
        /** The index of the diff's own file in the change set, or -1. */
        val own: Int = -1,
        /** Whether this file has code that may have moved, but its diff has none of the change's other files (relationships/09 R26). */
        val movesUnknown: Boolean = false,
    )

    /**
     * [linksOf], and the chain of every move and extraction of [set] (relationships/12 R1, R9, R10). [ownTypes] are the
     * type names of the diff's own file (relationships/14 R14).
     */
    fun matchedOf(set: ChangeSet, own: List<MoveCandidate>, scope: ChangesSummaryService.SummaryScope, ownTypes: List<CrossFileType> = emptyList()): Matched {
        val summaries = ChangesSummaryService.getInstance(project).summaries(set.changes, scope)
        val candidates = summaries.mapIndexed { index, summary -> if (index == set.own) own else summary?.candidates }
        val types = summaries.mapIndexed { index, summary -> if (index == set.own) ownTypes else summary?.types.orEmpty() }
        val pairs = CrossFileMoves.match(candidates, types)
        // relationships/10 R2: extractions are found in the same change set as moves.
        val cancellation = Cancellation { com.intellij.openapi.progress.ProgressManager.checkCanceled() }
        val extractions = CrossFileMoves.matchExtractions(candidates, pairs, cancellation = cancellation)
        // relationships/15: groups are found from the same pairs.
        val groups = CrossFileMoves.matchGroups(set.files, candidates, types, pairs)
        return Matched(
            CrossFileMoves.linksOf(set.own, set.files, candidates, pairs, extractions, cancellation, groups, types),
            CrossFileMoves.chainLinks(set.files, candidates, pairs, extractions),
            set.own,
        )
    }

    /**
     * The changes of the local change list that holds [change], or the file at [filePath] (R4). `ChangeListManager` is
     * not resolvable from the plugin's dependencies in 2026.3 although it is still present, so it is called by
     * reflection in [LocalChanges]; null when it cannot be reached or holds no such change.
     */
    private fun localChangeList(change: Change?, filePath: String?): List<Change>? {
        val own = change
            ?: filePath?.let { LocalFileSystem.getInstance().findFileByPath(it) }?.let { LocalChanges.changeOf(project, it) }
            ?: return null
        return LocalChanges.listOf(project, own)
    }

    companion object {
        /**
         * The change set among [sets] and its index of the diff's own file (R3 to R5). A set that holds [change] itself
         * comes first. A file is matched by its path only when the diff gives no change or [isLocal] says its change is
         * of the working copy: then a tree that holds the path, else [localSet], the local change list. A history or
         * commit diff of a file that is also changed locally is never given the local changes (R5).
         */
        internal fun <T> choose(
            sets: List<List<T>>,
            change: T?,
            filePath: String?,
            isLocal: (T) -> Boolean,
            localSet: () -> List<T>?,
            pathIndex: (List<T>) -> Int,
        ): kotlin.Pair<List<T>, Int>? {
            if (change != null) {
                sets.firstNotNullOfOrNull { set -> set.indexOf(change).takeIf { it >= 0 }?.let { set to it } }?.let { return it }
                if (!isLocal(change)) return null
            }
            if (filePath != null && change == null) {
                sets.firstNotNullOfOrNull { set -> pathIndex(set).takeIf { it >= 0 }?.let { set to it } }?.let { return it }
            }
            val local = localSet() ?: return null
            val index = change?.let { local.indexOf(it) }?.takeIf { it >= 0 } ?: pathIndex(local)
            return if (index >= 0) local to index else null
        }

        fun getInstance(project: Project): CrossFileMoveService = project.service()

        /** Whether the setting is on (R1, R24). */
        fun enabled(): Boolean = SmartDiffSettings.getInstance().linkCrossFileMoves

        /**
         * The summaries of a tree's [changes] with the notes of their cross-file moves added to the rows (R13); the
         * summaries themselves are unchanged where no file has a move, or while the setting is off (R24).
         */
        fun annotate(project: Project, changes: List<Change>, summaries: List<FileSummary?>): List<FileSummary?> =
            annotateWithLinks(project, changes, summaries).first

        /**
         * [annotate], and each file's cross-file links in the order of [changes], or null when none were matched; the
         * refactoring-only row reads the links (changes-tree/12 R8).
         */
        fun annotateWithLinks(
            project: Project,
            changes: List<Change>,
            summaries: List<FileSummary?>,
        ): kotlin.Pair<List<FileSummary?>, List<Map<CrossFileMoves.End, List<CrossFileLink>>>?> {
            if (!enabled() || summaries.count { it != null && it.candidates.isNotEmpty() } < 2) return summaries to null
            val files = files(changes, project.basePath)
            val links = CrossFileMoves.links(files, summaries.map { it?.candidates }, summaries.map { it?.types.orEmpty() }) {
                com.intellij.openapi.progress.ProgressManager.checkCanceled()
            }
            return summaries.mapIndexed { index, summary ->
                if (summary == null || links[index].isEmpty()) summary else summary.withItems(CrossFileMoves.annotate(summary.items, links[index]))
            } to links
        }

        /** The index of [change] in [changes], or of the change of the file at [filePath]; -1 when it is not there. */
        internal fun indexOf(changes: List<Change>, change: Change?, filePath: String?): Int {
            if (change != null) changes.indexOf(change).takeIf { it >= 0 }?.let { return it }
            if (filePath == null) return -1
            return changes.indexOfFirst { it.afterRevision?.file?.path == filePath || (it.afterRevision == null && it.beforeRevision?.file?.path == filePath) }
        }

        /** The files of [changes], each named by its path from [basePath] when it is under it (R12). */
        private fun files(changes: List<Change>, basePath: String?): List<CrossFileFile> = changes.map { change ->
            val path = filePath(change)?.path ?: ""
            val name = path.substringAfterLast('/')
            val shown = if (basePath != null && path.startsWith("$basePath/")) path.removePrefix("$basePath/") else path
            CrossFileFile(name, shown, change)
        }

        private fun filePath(change: Change): FilePath? = (change.afterRevision ?: change.beforeRevision)?.file

        /** The text of the side of [change] where the declaration of [link]'s other end is, or null when it cannot be read. */
        fun otherText(link: CrossFileLink): String? {
            val change = link.files[link.otherFile].change as? Change ?: return null
            // The other end is removed when this end is added, so its text is the other file's old side.
            return content(if (link.removed) change.afterRevision else change.beforeRevision)
        }

        /**
         * The text of the side of one end of [link] where its declaration is: the old side of the removed end and the new
         * side of the added one, of its own declaration when [own] is true (relationships/12 R13); null when it cannot be read.
         */
        fun sideText(link: CrossFileLink, own: Boolean): String? {
            val change = link.files[link.fileOf(own)].change as? Change ?: return null
            return content(if (link.isRemovedEnd(own)) change.beforeRevision else change.afterRevision)
        }

        /** The old or new text of [file] of [files], for a group's popup (relationships/15 R11); null when it cannot be read. */
        fun fileText(files: List<CrossFileFile>, file: Int, old: Boolean): String? {
            val change = files[file].change as? Change ?: return null
            return content(if (old) change.beforeRevision else change.afterRevision)
        }

        private fun content(revision: ContentRevision?): String? = try {
            revision?.content
        } catch (e: VcsException) {
            null
        }

        /** Opens the other file's diff of [link] with its declaration selected in the outline (R14, R19). */
        fun goToOther(project: Project, link: CrossFileLink): Boolean {
            val changes = link.files.mapNotNull { it.change as? Change }
            if (changes.size != link.files.size) return false
            return ChangesDiff.show(project, changes, link.otherFile, OutlinePath.KEY, link.other.path)
        }

        /**
         * The change a diff request shows, which the platform puts on requests built from a change. Its class lives in a
         * package the plugin does not compile against (see [ChangesDiff]), so the key is read by reflection; null when
         * it cannot be found, and the file path is used instead.
         */
        fun changeKey(): Key<Change>? = changeKey

        private val changeKey: Key<Change>? by lazy {
            ChangesDiff.classLoaders().firstNotNullOfOrNull { loader ->
                try {
                    @Suppress("UNCHECKED_CAST")
                    Class.forName(CHANGE_PRODUCER, false, loader).getField("CHANGE_KEY").get(null) as? Key<Change>
                } catch (e: Exception) {
                    null
                } catch (e: LinkageError) {
                    null
                }
            }
        }

        private const val CHANGE_PRODUCER = "com.intellij.openapi.vcs.changes.actions.diff.ChangeDiffRequestProducer"
    }
}
