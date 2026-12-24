package io.github.agadek.smartdiff.ui.changes

import com.intellij.ide.PowerSaveMode
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.openapi.progress.ProcessCanceledException
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.openapi.vcs.VcsException
import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.util.concurrency.AppExecutorUtil
import com.intellij.util.ui.UIUtil
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import org.jetbrains.annotations.TestOnly
import java.util.WeakHashMap
import java.util.concurrent.CancellationException
import java.util.concurrent.TimeUnit
import javax.swing.JComponent

/** A commit of the Git log, in the repository at [root]. */
data class LogCommit(val root: VirtualFile, val hash: String)

/** Reads the changes of commits of one repository, by hash; a commit that cannot be read is left out. */
fun interface CommitChangesLoader {
    @Throws(VcsException::class)
    fun load(root: VirtualFile, hashes: List<String>): Map<String, List<Change>>
}

/**
 * Which commits of the Git log's list are refactoring-only (changes-tree/14).
 *
 * The log asks for a commit only when it paints the commit's row, so only rows the user has seen are ever compared. A
 * commit not known yet waits until no new row was painted for [QUIET_MILLIS]. The ones still on screen are then compared
 * on one background thread, newest request first, each up to its first file that is not refactoring-only; the ones
 * scrolled past are dropped. What was found is kept for the session, since a commit never changes.
 */
@Service(Service.Level.PROJECT)
class RefactoringOnlyCommits(private val project: Project) : Disposable {

    /** What a kept answer depends on besides the commit. */
    private data class Stamp(val analysis: ChangesSummaryService.AnalysisStamp, val rewriteRules: Set<Any>, val crossFileMoves: Boolean)

    /** How often a commit could not be decided, and when it may be tried again, by [System.nanoTime]. */
    private class Undecided(val times: Int, val retryAt: Long)

    private val lock = Any()
    private val known = object : LinkedHashMap<LogCommit, Boolean>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<LogCommit, Boolean>): Boolean = size > MAX_KNOWN
    }

    /** Commits to compare, in the order they were last asked for. */
    private val waiting = LinkedHashMap<LogCommit, CommitChangesLoader>()
    private val running = HashSet<LogCommit>()

    /** Commits that could not be decided for a passing reason, such as a busy computer. */
    private val undecided = HashMap<LogCommit, Undecided>()
    private var stamp: Stamp? = null

    /** When a commit not asked for before was last asked for, by [System.nanoTime]. */
    private var lastNew = 0L

    /** Whether a run is scheduled or under way; there is at most one. */
    private var isScheduled = false

    @Volatile
    private var isDisposed = false

    private val executor = AppExecutorUtil.createBoundedScheduledExecutorService("SMART Diff refactoring-only commits", 1)

    /** The log tables, each with what gives the commits it shows now; used on the event dispatch thread only. */
    private val tables = WeakHashMap<JComponent, (JComponent) -> Set<LogCommit>>()

    /** Test seam: how long an undecided commit waits before each new try. Production never sets it. */
    internal var retryMillis: List<Long> = RETRY_MILLIS

    /**
     * Repaints [table] whenever a commit gets its mark, and compares only the commits that [shown] says a table shows
     * once scrolling has stopped. [shown] is called with the table, so it must not hold on to it.
     */
    fun watch(table: JComponent, shown: (JComponent) -> Set<LogCommit>) {
        tables[table] = shown
    }

    /**
     * Whether [commit] is known to be refactoring-only. An unknown commit gives false and is queued, with [loader] to
     * read its changes (R1, R4, R5); nothing is queued in power save mode or while the project is indexing (R9).
     */
    fun isMarked(commit: LogCommit, loader: CommitChangesLoader): Boolean {
        if (isDisposed || !isOn()) return false
        val current = currentStamp()
        synchronized(lock) {
            useStamp(current)
            known[commit]?.let { return it }
            undecided[commit]?.let { if (System.nanoTime() - it.retryAt < 0) return false }
            if (commit in running || PowerSaveMode.isEnabled() || DumbService.isDumb(project)) return false
            val isNew = waiting.remove(commit) == null
            waiting[commit] = loader
            if (waiting.size > MAX_WAITING) waiting.keys.iterator().run { next(); remove() }
            if (isNew) lastNew = System.nanoTime()
            schedule()
        }
        return false
    }

    /** Schedules a run unless there is one; called with [lock] held. */
    private fun schedule() {
        if (isScheduled || isDisposed) return
        isScheduled = true
        executor.schedule(::settle, QUIET_MILLIS, TimeUnit.MILLISECONDS)
    }

    /** Starts a run with the commits on screen once no new row was painted for [QUIET_MILLIS], else waits again. */
    private fun settle() {
        val isQuiet = synchronized(lock) {
            isScheduled = false
            if (waiting.isEmpty() || isDisposed) return
            isQuiet().also { if (!it) schedule() else isScheduled = true }
        }
        if (!isQuiet) return
        ApplicationManager.getApplication().invokeLater({
            if (!isDisposed && !project.isDisposed) {
                dropScrolledPast()
                executor.execute(::run)
            }
        }, ModalityState.any())
    }

    /** Drops the waiting commits that no table shows any more; they are asked for again when shown again (R4). */
    private fun dropScrolledPast() {
        if (tables.isEmpty()) return
        val shown = tables.entries.flatMapTo(HashSet()) { (table, commits) -> commits(table) }
        synchronized(lock) { waiting.keys.retainAll(shown) }
    }

    /** Whether no new row was painted for [QUIET_MILLIS]; called with [lock] held. */
    private fun isQuiet(): Boolean = System.nanoTime() - lastNew >= TimeUnit.MILLISECONDS.toNanos(QUIET_MILLIS)

    private fun run() {
        try {
            while (!isDisposed && !project.isDisposed) {
                val batch = nextBatch() ?: return
                try {
                    decide(batch)
                } finally {
                    synchronized(lock) { running -= batch.keys }
                }
            }
        } finally {
            // Commits left because the user is scrolling, or that came just now, wait for the next run.
            synchronized(lock) {
                isScheduled = false
                if (waiting.isNotEmpty()) schedule()
            }
        }
    }

    /**
     * The commits asked for last, all of one repository so one Git command reads them; null when none waits, or while
     * new rows are still being painted (R5).
     */
    private fun nextBatch(): Map<LogCommit, CommitChangesLoader>? = synchronized(lock) {
        val last = waiting.keys.lastOrNull() ?: return null
        if (!isQuiet()) return null
        // A commit tried before is read alone, since one that Git cannot read fails the whole command.
        val batch = if (last in undecided) mapOf(last to waiting.getValue(last)) else {
            waiting.entries.toList().asReversed().filter { it.key.root == last.root && it.key !in undecided }.take(BATCH).associate { it.key to it.value }
        }
        waiting -= batch.keys
        running += batch.keys
        batch
    }

    private fun decide(batch: Map<LogCommit, CommitChangesLoader>) {
        val used = currentStamp()
        val (first, loader) = batch.entries.first()
        val changes = try {
            loader.load(first.root, batch.keys.map { it.hash })
        } catch (e: ProcessCanceledException) {
            return
        } catch (e: CancellationException) {
            return
        } catch (e: Exception) {
            thisLogger().info("Cannot read the changes of ${batch.size} commits", e)
            emptyMap()
        }
        for (commit in batch.keys) {
            if (isDisposed || project.isDisposed || !isOn()) return
            val marked = changes[commit.hash]?.let(::isRefactoringOnly)
            val stored = synchronized(lock) {
                (stamp == used).also { if (it) if (marked != null) decided(commit, marked) else notDecided(commit) }
            }
            if (stored && marked == true) repaint()
        }
    }

    /** Keeps the answer for [commit]; called with [lock] held. */
    private fun decided(commit: LogCommit, marked: Boolean) {
        undecided -= commit
        known[commit] = marked
    }

    /**
     * Lets the row of [commit] ask again after a while: it could not be read or compared now, for example because the
     * computer is busy. After the last try it stays unmarked, so a commit Git does not have is not read for ever.
     * Called with [lock] held.
     */
    private fun notDecided(commit: LogCommit) {
        val times = undecided[commit]?.times ?: 0
        val delay = retryMillis.getOrNull(times) ?: return decided(commit, false)
        undecided[commit] = Undecided(times + 1, System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(delay))
        if (!isDisposed) executor.schedule(::repaint, delay, TimeUnit.MILLISECONDS)
    }

    /** Whether [changes] get the plain `Refactoring only` title (R2), or null when that cannot be told now. */
    private fun isRefactoringOnly(changes: List<Change>): Boolean? {
        if (changes.isEmpty() || changes.size > MAX_FILES) return false
        return try {
            val verdict = ChangesSummaryService.getInstance(project).refactoringOnly(changes) ?: return null
            verdict.row?.title == RefactoringOnly.TEXT
        } catch (e: ProcessCanceledException) {
            null
        } catch (e: CancellationException) {
            null
        } catch (e: Exception) {
            thisLogger().warn("Cannot decide whether a commit is refactoring-only", e)
            false
        }
    }

    private fun repaint() = ApplicationManager.getApplication().invokeLater({ tables.keys.forEach { it.repaint() } }, ModalityState.any())

    /** Forgets every answer when what they depend on changed (R7); called with [lock] held. */
    private fun useStamp(current: Stamp) {
        if (stamp == current) return
        stamp = current
        known.clear()
        undecided.clear()
    }

    private fun currentStamp(): Stamp {
        val settings = SmartDiffSettings.getInstance()
        return Stamp(ChangesSummaryService.getInstance(project).currentAnalysisStamp(), settings.rewriteOnlyRules, settings.linkCrossFileMoves)
    }

    override fun dispose() {
        isDisposed = true
        synchronized(lock) {
            waiting.clear()
            known.clear()
            undecided.clear()
        }
    }

    /** Waits until every commit asked for so far is decided. */
    @TestOnly
    internal fun waitForCommits() {
        val end = System.currentTimeMillis() + 30_000
        while (synchronized(lock) { waiting.isNotEmpty() || running.isNotEmpty() || isScheduled }) {
            check(System.currentTimeMillis() < end) { "the commits are not decided" }
            UIUtil.dispatchAllInvocationEvents()
            Thread.sleep(20)
        }
    }

    companion object {
        /** How long no new row must be painted before commits are compared, so scrolling past rows costs nothing (R5). */
        const val QUIET_MILLIS = 500L

        /** Commits that wait at once, about two screens of the log; the one asked for longest ago is dropped (R5). */
        const val MAX_WAITING = 100

        /** How long an undecided commit waits before each new try; after the last one it stays unmarked. */
        val RETRY_MILLIS = listOf(2_000L, 15_000L, 60_000L)

        /** Commits read with one Git command. */
        const val BATCH = 10

        /** A commit with more files gets no tag (R3). */
        const val MAX_FILES = 100

        /** Answers kept; each is one hash and one flag. */
        const val MAX_KNOWN = 10_000

        fun getInstance(project: Project): RefactoringOnlyCommits = project.service()

        /** Whether commits are marked at all, as the commit details row is (R8). */
        fun isOn(): Boolean {
            val settings = SmartDiffSettings.getInstance()
            return settings.markRefactoringOnlyCommits && (settings.showChangesSummary || settings.showReviewTreeDeclarations)
        }
    }
}
