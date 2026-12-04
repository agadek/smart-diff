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
import com.intellij.util.messages.Topic
import io.github.agadek.smartdiff.ui.CrossFileFile
import io.github.agadek.smartdiff.ui.CrossFileLink
import io.github.agadek.smartdiff.ui.CrossFileMoves
import io.github.agadek.smartdiff.ui.MoveCandidate
import io.github.agadek.smartdiff.ui.OutlinePath
import io.github.agadek.smartdiff.ui.SmartDiffSettings

/**
 * The change sets of a project's diffs and the cross-file moves in them (relationships/09). The trees record the
 * changes they show; a diff finds its change set among them, or else in the local change list that holds its file, and
 * reads the other files' summaries, computed in the background in a scope of its own. When summaries arrive, [TOPIC]
 * tells the open outlines to match again.
 */
@Service(Service.Level.PROJECT)
class CrossFileMoveService(private val project: Project) : Disposable {

    private val scope by lazy {
        ChangesSummaryService.getInstance(project).createScope(this, ::summariesArrived)
    }

    override fun dispose() = Unit

    /** One change set as a diff sees it: its changes and the index of the diff's own file among them. */
    class ChangeSet(val changes: List<Change>, val own: Int, basePath: String?) {
        val files: List<CrossFileFile> = files(changes, basePath)
    }

    /**
     * The change set of the diff that shows [change], or the file at [filePath] when the diff gives no change: the
     * changes of the tree it was opened from (R3), or the local change list that holds it (R4); null when there is none
     * (R5).
     */
    fun changeSetOf(change: Change?, filePath: String?): ChangeSet? {
        val summaries = ChangesSummaryService.getInstance(project)
        val sets = summaries.changeSets(scope)
        // The tree that holds the diff's own change first; a tree that holds a file of the same path only after it.
        val found = change?.let { own -> sets.firstNotNullOfOrNull { set -> set.indexOf(own).takeIf { it >= 0 }?.let { set to it } } }
            ?: sets.firstNotNullOfOrNull { set -> indexOf(set, null, filePath).takeIf { it >= 0 }?.let { set to it } }
        if (found != null) {
            val (set, index) = found
            return if (index < ChangesSummaryModifier.MAX_FILES) ChangeSet(set.take(ChangesSummaryModifier.MAX_FILES), index, project.basePath) else null
        }
        val changes = localChangeList(change, filePath) ?: return null
        val index = indexOf(changes, change, filePath)
        if (index < 0 || index >= ChangesSummaryModifier.MAX_FILES) return null
        return ChangeSet(changes.take(ChangesSummaryModifier.MAX_FILES), index, project.basePath)
    }

    /**
     * The links of the diff's own file, matched with [own], its declarations as the outline found them, against the
     * summaries of the other files of [set]. A file whose summary is not known yet takes no part until it arrives (R22).
     */
    fun linksOf(set: ChangeSet, own: List<MoveCandidate>): Map<CrossFileMoves.End, CrossFileLink> {
        val summaries = ChangesSummaryService.getInstance(project).summaries(set.changes, scope)
        val candidates = summaries.mapIndexed { index, summary -> if (index == set.own) own else summary?.candidates }
        val pairs = CrossFileMoves.match(candidates)
        return CrossFileMoves.linksOf(set.own, set.files, candidates, pairs)
    }

    /**
     * The changes of the local change list that holds [change], or the file at [filePath] (R4). `ChangeListManager` is
     * not resolvable from the plugin's dependencies in 2026.3 although it is still present, so it is called by
     * reflection through the loaders [ChangesDiff] uses; null when it cannot be reached or holds no such change.
     */
    private fun localChangeList(change: Change?, filePath: String?): List<Change>? {
        for (loader in ChangesDiff.classLoaders()) {
            try {
                val managerClass = Class.forName(CHANGE_LIST_MANAGER, false, loader)
                val manager = managerClass.getMethod("getInstance", Project::class.java).invoke(null, project) ?: return null
                val own = change ?: filePath?.let { path ->
                    LocalFileSystem.getInstance().findFileByPath(path)?.let { file ->
                        managerClass.getMethod("getChange", com.intellij.openapi.vfs.VirtualFile::class.java).invoke(manager, file) as? Change
                    }
                } ?: return null
                val getChangeList = managerClass.getMethod("getChangeList", Change::class.java)
                val list = getChangeList.invoke(manager, own) ?: return null
                // The declared type's method, as the list's own class may not be public.
                val changes = getChangeList.returnType.getMethod("getChanges").invoke(list) as? Collection<*> ?: return null
                return changes.filterIsInstance<Change>()
            } catch (e: ClassNotFoundException) {
                // The next loader may see the class.
            } catch (e: ReflectiveOperationException) {
                return null
            } catch (e: LinkageError) {
                // The next loader may see a compatible copy.
            }
        }
        return null
    }

    private fun summariesArrived() {
        if (!project.isDisposed) project.messageBus.syncPublisher(TOPIC).changed()
    }

    /** Tells the open outlines that summaries of their change sets arrived. */
    fun interface Listener {
        fun changed()
    }

    companion object {
        @Topic.ProjectLevel
        val TOPIC: Topic<Listener> = Topic(Listener::class.java, Topic.BroadcastDirection.NONE)

        fun getInstance(project: Project): CrossFileMoveService = project.service()

        /** Whether the setting is on (R1, R24). */
        fun enabled(): Boolean = SmartDiffSettings.getInstance().linkCrossFileMoves

        /**
         * The summaries of a tree's [changes] with the notes of their cross-file moves added to the rows (R13); the
         * summaries themselves are unchanged where no file has a move, or while the setting is off (R24).
         */
        fun annotate(project: Project, changes: List<Change>, summaries: List<FileSummary?>): List<FileSummary?> {
            if (!enabled() || summaries.count { it != null && it.candidates.isNotEmpty() } < 2) return summaries
            val files = files(changes, project.basePath)
            val links = CrossFileMoves.links(files, summaries.map { it?.candidates })
            return summaries.mapIndexed { index, summary ->
                if (summary == null || links[index].isEmpty()) summary else summary.withItems(CrossFileMoves.annotate(summary.items, links[index]))
            }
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

        private const val CHANGE_LIST_MANAGER = "com.intellij.openapi.vcs.changes.ChangeListManager"

        private const val CHANGE_PRODUCER = "com.intellij.openapi.vcs.changes.actions.diff.ChangeDiffRequestProducer"
    }
}
