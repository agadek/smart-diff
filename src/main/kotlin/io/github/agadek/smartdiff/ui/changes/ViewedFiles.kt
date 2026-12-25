package io.github.agadek.smartdiff.ui.changes

import com.intellij.collaboration.ui.codereview.details.model.CodeReviewChangeDetails
import com.intellij.collaboration.ui.codereview.details.model.CodeReviewChangeListViewModel
import com.intellij.ide.DataManager
import com.intellij.notification.Notification
import com.intellij.notification.NotificationAction
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.openapi.project.Project
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserNode
import com.intellij.openapi.vcs.changes.ui.ChangesTree
import io.github.agadek.smartdiff.engine.api.ApiGuard
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import io.github.agadek.smartdiff.ui.ReviewedMarks
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import java.lang.reflect.Modifier
import java.util.WeakHashMap
import java.util.concurrent.CancellationException
import org.jetbrains.annotations.TestOnly

/**
 * The "Viewed" ticks of one pull or merge request's files (changes-tree/15). A file is the user object of its row in the
 * request's tree. Called on the EDT.
 */
interface ViewedFiles {

    /** Where the ticks are, as in `marked Viewed on GitHub`. */
    val place: String

    /** Whether the ticks can be set now: only where the platform's own "Mark as Viewed" can (R3). */
    val canSet: Boolean

    /** Whether [file] is ticked, or null while that is not known. */
    fun isViewed(file: Any): Boolean?

    fun setViewed(files: List<Any>, viewed: Boolean)
}

/**
 * The ticks through the view model of the request's tree, which both platform plugins share. The method that sets them is
 * called by reflection, because it is on other interfaces in 2025.1 than in 2026.3 (changes-tree/15 details).
 */
internal class CodeReviewViewedFiles(private val model: CodeReviewChangeListViewModel, override val place: String) : ViewedFiles {

    override val canSet: Boolean
        // 2026.3 has the method only while all changes are shown; 2025.1 always has it and says when to use it.
        get() = setter() != null && method("isOnLatest")?.invoke(model) != false

    override fun isViewed(file: Any): Boolean? {
        val details: Map<*, *> = (model as? CodeReviewChangeListViewModel.WithDetails)?.detailsByChange?.value ?: return null
        return (details[file] as? CodeReviewChangeDetails)?.isRead
    }

    override fun setViewed(files: List<Any>, viewed: Boolean) {
        setter()?.invoke(model, files, viewed)
    }

    private fun setter() = method("setViewedState", Iterable::class.java, Boolean::class.javaPrimitiveType!!)

    /** The method of a public interface of the model, whose own class is not public. */
    private fun method(name: String, vararg parameters: Class<*>) =
        interfaces(model.javaClass).filter { Modifier.isPublic(it.modifiers) }.firstNotNullOfOrNull { type ->
            type.declaredMethods.firstOrNull { it.name == name && it.parameterTypes.contentEquals(parameters) }
        }

    private fun interfaces(type: Class<*>): Sequence<Class<*>> =
        generateSequence<Class<*>>(type) { it.superclass }.flatMap { it.interfaces.asSequence() }.flatMap { sequenceOf(it) + interfaces(it) }

    companion object {
        /** The ticks of the request that [tree] shows. The plugins give its view model only while the tree is showing. */
        fun of(tree: ChangesTree, place: String): ViewedFiles? =
            CodeReviewChangeListViewModel.DATA_KEY.getData(DataManager.getInstance().getDataContext(tree))
                ?.let { CodeReviewViewedFiles(it, place) }
    }
}

/**
 * Ticks "Viewed" for a pull or merge request's file once its last change is marked reviewed (changes-tree/15). It keeps
 * what each request's tree last showed, also while its tool window is hidden, and compares nothing itself.
 */
@Service(Service.Level.PROJECT)
class ViewedFilesSync(private val project: Project) : Disposable {

    /** One file of a request: its key and what a mark must match, and whether all its changes are reviewed. */
    private class Entry(val file: Any, val name: String, val index: ReviewIndex, var wasReviewed: Boolean)

    private class Request(val ticks: ViewedFiles, val entries: List<Entry>)

    // The tree is only a key: its request is dropped with it, when the request's tab is closed.
    private val requests = WeakHashMap<ChangesTree, Request>()
    private val pending = LinkedHashMap<Entry, ViewedFiles>()
    private var asked = false
    private var shown: Notification? = null

    init {
        project.messageBus.connect(this).subscribe(ReviewedMarks.CHANGED, ReviewedMarks.Listener(::marksChanged))
    }

    /** Remembers the files of [tree] and their [ticks]; without them, as in a hidden tree, the ones it had stay. */
    fun show(tree: ChangesTree, ticks: ViewedFiles?, nodes: List<ReviewSummaryNode>) {
        val known = ticks ?: requests[tree]?.ticks ?: return
        val entries = nodes.mapNotNull { node ->
            val index = node.review?.index?.takeIf { it.fileKey != null && it.markable.isNotEmpty() } ?: return@mapNotNull null
            val file = node.original.userObject ?: return@mapNotNull null
            Entry(file, node.change.let { (it.afterRevision ?: it.beforeRevision)?.file?.name }.orEmpty(), index, isReviewed(index))
        }
        requests[tree] = Request(known, entries)
    }

    private fun isReviewed(index: ReviewIndex): Boolean {
        val key = index.fileKey ?: return false
        return index.reviewed(ReviewedMarks.getInstance(project).marksFor(key)).size == index.markable.size
    }

    /** Collects the files whose last change this mark reviewed (R1); one action may mark many files, so they wait for it to end. */
    private fun marksChanged(fileKey: String) {
        if (!ApplicationManager.getApplication().isDispatchThread) return
        for (request in requests.values) {
            for (entry in request.entries) {
                if (entry.index.fileKey != fileKey) continue
                val reviewed = isReviewed(entry.index)
                if (reviewed && !entry.wasReviewed) pending[entry] = request.ticks
                entry.wasReviewed = reviewed
            }
        }
        if (pending.isEmpty()) return
        ApplicationManager.getApplication().invokeLater(::handlePending, ModalityState.any()) { project.isDisposed }
    }

    private fun handlePending() {
        val settings = SmartDiffSettings.getInstance()
        val files = pending.entries.filter { isReviewed(it.key.index) }.groupBy({ it.value }, { it.key })
        pending.clear()
        for ((ticks, entries) in files) {
            val open = guarded(emptyList()) { if (ticks.canSet) entries.filter { ticks.isViewed(it.file) != true } else emptyList() }
            if (open.isEmpty()) continue
            when {
                settings.tickViewedFiles -> tick(ticks, open)
                !settings.tickViewedFilesAnswered && !asked -> ask(ticks, open)
            }
        }
    }

    /**
     * Ticks [entries] and says so in one balloon with the files this request ticked in the last [BATCH_MILLIS] while that
     * balloon is up, so a fast review gets one balloon whose Undo takes every tick off (changes-tree/15 R11, R12).
     */
    private fun tick(ticks: ViewedFiles, entries: List<Entry>) {
        if (!set(ticks, entries, true)) return
        val now = clock()
        val earlier = batch?.takeIf { it.ticks === ticks && now - it.at <= BATCH_MILLIS && shown?.isExpired == false }?.entries.orEmpty()
        val all = (earlier + entries).distinct()
        batch = Batch(ticks, all, now)
        say(
            reviewedText(all.map { it.name }) + " Also marked ${if (all.size == 1) "it" else "them"} Viewed ${ticks.place}.",
            (if (all.size == 1) UNDO else UNDO_ALL) to { set(ticks, all, false) },
            STOP to {
                SmartDiffSettings.getInstance().tickViewedFiles = false
                set(ticks, all, false)
            },
        )
    }

    /** The files the shown balloon names, the request they are in, and when it was shown (changes-tree/15 R11). */
    private class Batch(val ticks: ViewedFiles, val entries: List<Entry>, val at: Long)

    private var batch: Batch? = null

    /** Test seam: the clock that dates a balloon's batch. */
    internal var clock: () -> Long = System::currentTimeMillis

    /** Offers the ticks at the first fully reviewed file, and sets none before the answer (R4). */
    private fun ask(ticks: ViewedFiles, entries: List<Entry>) {
        asked = true
        say(
            reviewedText(entries.map { it.name }) + " Mark such files Viewed ${ticks.place} from now on?",
            YES to {
                SmartDiffSettings.getInstance().tickViewedFiles = true
                set(ticks, entries.filter { isReviewed(it.index) }, true)
            },
            NO to { SmartDiffSettings.getInstance().tickViewedFilesAnswered = true },
        )
    }

    private fun set(ticks: ViewedFiles, entries: List<Entry>, viewed: Boolean): Boolean = guarded(false) {
        if (entries.isEmpty() || !ticks.canSet) return@guarded false
        ticks.setViewed(entries.map { it.file }, viewed)
        true
    }

    /** A balloon with [actions], in place of this feature's earlier one. */
    private fun say(text: String, vararg actions: Pair<String, () -> Unit>) {
        shown?.expire()
        val notification = NotificationGroupManager.getInstance().getNotificationGroup(GROUP)
            .createNotification(text, NotificationType.INFORMATION)
        for ((name, run) in actions) {
            notification.addAction(NotificationAction.createSimpleExpiring(name) { if (!project.isDisposed) run() })
        }
        shown = notification
        notification.notify(project)
    }

    /** platform/01 R10: a missing API turns the ticks off; a failure of the request's own code only skips this one. */
    private fun <T> guarded(fallback: T, block: () -> T): T = ApiGuard.run(GuardedFeature.VIEWED_FILES, { fallback }) {
        try {
            block()
        } catch (e: ReflectiveOperationException) {
            e.cause?.let { if (it is LinkageError || it is CancellationException) throw it }
            thisLogger().warn("Cannot read or set the Viewed ticks", e)
            fallback
        }
    }

    /** Forgets every request and the offer, so each test starts as with a project just opened. */
    @TestOnly
    internal fun reset() {
        requests.clear()
        pending.clear()
        asked = false
        batch = null
        shown = null
    }

    override fun dispose() {
        requests.clear()
        pending.clear()
    }

    companion object {
        /** Says what it undoes, unlike the Undo of cleared marks (changes-tree/15 R12). */
        const val UNDO = "Undo Viewed"
        const val UNDO_ALL = "Undo All Viewed"

        /** The notification group of plugin.xml for these balloons alone (changes-tree/15 R12). */
        const val GROUP = "SMART Diff Viewed Files"

        /** How long after a balloon a newly ticked file joins it (changes-tree/15 R11). */
        const val BATCH_MILLIS = 60_000L
        const val STOP = "Don't Do This"
        const val YES = "Mark Viewed"
        const val NO = "Don't Ask Again"

        fun getInstance(project: Project): ViewedFilesSync = project.service()

        /** `All changes in OrderService.java reviewed.` */
        fun reviewedText(names: List<String>): String = "All changes in ${names.singleOrNull() ?: "${names.size} files"} reviewed."

        /** The summarized file rows under [root]. */
        internal fun rowsOf(root: ChangesBrowserNode<*>): List<ReviewSummaryNode> =
            root.depthFirstEnumeration().asSequence().filterIsInstance<ReviewSummaryNode>().toList()
    }
}
