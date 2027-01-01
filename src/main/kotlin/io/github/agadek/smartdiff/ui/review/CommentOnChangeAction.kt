package io.github.agadek.smartdiff.ui.review

import com.intellij.diff.tools.simple.SimpleDiffViewer
import com.intellij.diff.tools.util.DiffDataKeys
import com.intellij.diff.util.Side
import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.PlatformCoreDataKeys
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.LogicalPosition
import com.intellij.openapi.editor.ScrollType
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vcs.changes.ui.ChangesTree
import io.github.agadek.smartdiff.engine.api.ApiGuard
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.ui.ItemKind
import io.github.agadek.smartdiff.ui.OutlineController
import io.github.agadek.smartdiff.ui.OutlineItem
import io.github.agadek.smartdiff.ui.OutlinePath
import io.github.agadek.smartdiff.ui.changes.CodeReviewTreeAdapter
import io.github.agadek.smartdiff.ui.changes.DeclarationNode
import io.github.agadek.smartdiff.ui.changes.ReviewTreeSummaries
import io.github.agadek.smartdiff.ui.changes.reviewFileNode
import javax.swing.Timer

/**
 * "Comment on This Change" (outline/27): opens the GitHub or GitLab plugin's own new-comment editor over the first changed
 * lines of the selected declaration, through [ReviewCommentsAdapter]. In a diff it takes the outline's selected row, or
 * the row at the caret when none is selected (R9, R10); on a declaration row of a pull or merge request tree it opens the
 * file's diff and comments once the plugin has made it a review diff (R11, R12). It is hidden everywhere else (R3), and
 * the review buttons of outline/26 hide their button with it.
 */
class CommentOnChangeAction : DumbAwareAction() {

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.EDT

    override fun update(e: AnActionEvent) {
        val presentation = e.presentation
        val tree = treeTarget(e)
        if (tree != null) {
            presentation.isEnabledAndVisible = true
            return
        }
        val target = diffTarget(e)
        presentation.isVisible = target != null
        presentation.isEnabled = target?.lines != null
        presentation.description = if (target != null && target.lines == null) NOT_IN_CHANGES else templatePresentation.description
    }

    override fun actionPerformed(e: AnActionEvent) {
        treeTarget(e)?.let { open(it); return }
        diffTarget(e)?.let(::comment)
    }

    /** The diff, row, editor and lines the action comments on; [lines] is null when the plugin accepts no line (R7). */
    internal class Target(val controller: OutlineController, val item: OutlineItem, val editor: Editor, val lines: IntRange?)

    private fun diffTarget(e: AnActionEvent): Target? {
        val controller = e.getData(CommonDataKeys.EDITOR)?.getUserData(OutlineController.EDITOR_KEY)
            ?: OutlineController.of(e.getData(DiffDataKeys.DIFF_VIEWER))
            ?: return null
        return target(controller, e.getData(CommonDataKeys.EDITOR))
    }

    internal class TreeTarget(val tree: ChangesTree, val summaries: ReviewTreeSummaries, val node: DeclarationNode)

    /** A single declaration row of a pull or merge request tree (R11). */
    private fun treeTarget(e: AnActionEvent): TreeTarget? {
        val tree = e.getData(PlatformCoreDataKeys.CONTEXT_COMPONENT) as? ChangesTree ?: return null
        val node = tree.selectionPaths?.singleOrNull()?.lastPathComponent as? DeclarationNode ?: return null
        return treeTargetFor(tree, node)
    }

    companion object {
        /** [node] of [tree] as the action's target, when the tree is a pull or merge request tree (R11, outline/26 R4). */
        internal fun treeTargetFor(tree: ChangesTree, node: DeclarationNode): TreeTarget? {
            if (!ReviewCommentsAdapter.reviewPluginEnabled()) return null
            val summaries = ReviewTreeSummaries.of(tree) ?: return null
            if (summaries.adapter !is CodeReviewTreeAdapter) return null
            if (node.item.kind != ItemKind.CHANGE || node.reviewFileNode == null) return null
            return TreeTarget(tree, summaries, node)
        }

        /** Opens the file's diff from a review tree row and comments once it is a review diff (R11, R12). */
        internal fun open(target: TreeTarget) {
            val file = target.node.reviewFileNode ?: return
            val path = target.node.path
            PendingComments.arm(path)
            val opened = ApiGuard.run(GuardedFeature.REVIEW_TREE_HOOK, fallback = { false }) {
                target.summaries.adapter.open(target.tree, file.node, file.change, path)
            }
            if (!opened) PendingComments.take(path)
        }

        const val ID = "SmartDiff.CommentOnChange"
        const val NOT_IN_CHANGES = "Not part of the pull request's changes"

        /** How long a diff opened from a review tree may take to become a review diff (R12). */
        internal const val WAIT_MILLIS = 10_000L

        /** How long a row opened from a review tree waits for the review model (R12); tests shorten it. */
        @Volatile
        internal var waitMillis: Long = WAIT_MILLIS
        private const val POLL_MILLIS = 250

        private val LOG = logger<CommentOnChangeAction>()

        /**
         * What the action comments on in [controller]'s diff: the outline's selected row, or the row at [editor]'s caret
         * when none is selected; null outside a review diff or on a row with no range in a review editor (R3).
         */
        internal fun target(controller: OutlineController, editor: Editor? = null): Target? {
            val item = controller.panel.selectedItem() ?: caretRow(controller, editor) ?: return null
            return targetFor(controller, item)
        }

        /** What the action comments on for [item] in [controller]'s diff, whether or not the row is selected (outline/26 R4). */
        internal fun targetFor(controller: OutlineController, item: OutlineItem): Target? {
            if (item.kind !in COMMENTABLE) return null
            val newEditor = controller.newEditor
            val oldEditor = controller.oldEditor
            val (side, range, sideEditor) = when {
                item.newRange != null && newEditor != null -> Triple(Side.RIGHT, item.newRange, newEditor)
                item.oldRange != null && oldEditor != null -> Triple(Side.LEFT, item.oldRange, oldEditor)
                else -> return null
            }
            if (!ReviewCommentsAdapter.isReviewEditor(sideEditor)) return null
            val rowLines = lines(sideEditor, range)
            val candidates = CommentTarget.candidates(rowLines, fragments(controller, side))
            val lines = CommentTarget.pick(candidates) { ReviewCommentsAdapter.canComment(sideEditor, it) }
            return Target(controller, item, sideEditor, lines)
        }

        /** Puts the caret on the target's first line and opens the comment editor once the editor has scrolled (R8). */
        internal fun comment(target: Target) {
            val lines = target.lines ?: return
            val editor = target.editor
            editor.caretModel.moveToLogicalPosition(LogicalPosition(lines.first, 0))
            val scrolling = editor.scrollingModel
            scrolling.scrollToCaret(ScrollType.MAKE_VISIBLE)
            scrolling.runActionOnScrollingFinished {
                try {
                    ReviewCommentsAdapter.requestComment(editor, lines)
                } catch (e: RuntimeException) {
                    if (e is com.intellij.openapi.progress.ProcessCanceledException) throw e
                    LOG.warn("SMART Diff could not open the review comment editor", e)
                }
            }
        }

        /**
         * Called when [controller] has selected [revealed], the row a review tree asked it to show. When that row was
         * opened by this action, waits up to [waitMillis] for the plugin to make the diff a review diff, then comments
         * on the selected row once (R11, R12).
         */
        internal fun revealed(controller: OutlineController, revealed: OutlinePath) {
            val armedAt = PendingComments.take(revealed) ?: return
            val stop = Disposer.newDisposable("SMART Diff pending review comment")
            if (!Disposer.tryRegister(controller, stop)) return
            val timer = Timer(POLL_MILLIS, null)
            timer.addActionListener {
                val target = target(controller)
                when {
                    target != null -> {
                        Disposer.dispose(stop)
                        comment(target)
                    }
                    System.currentTimeMillis() - armedAt > waitMillis -> Disposer.dispose(stop)
                }
            }
            Disposer.register(stop, Disposable { timer.stop() })
            timer.initialDelay = 0
            timer.start()
        }

        private val COMMENTABLE = setOf(ItemKind.CHANGE, ItemKind.RELATIONSHIP, ItemKind.CODE_MOVE)

        private fun caretRow(controller: OutlineController, editor: Editor?): OutlineItem? {
            val side = when {
                editor == null -> return null
                editor === controller.newEditor -> OutlineController.CaretSide.NEW
                editor === controller.oldEditor -> OutlineController.CaretSide.OLD
                else -> return null
            }
            return controller.rowAt(side, editor.caretModel.offset)
        }

        /** The 0-based lines of [range] in [editor]'s document; an end on a line start leaves that line out. */
        private fun lines(editor: Editor, range: TextRange): IntRange {
            val document = editor.document
            val length = document.textLength
            val start = range.start.coerceIn(0, length)
            val end = maxOf(start, minOf(range.end, length) - 1)
            return document.getLineNumber(start)..document.getLineNumber(end)
        }

        /** The diff's changes on [side], in order; none when the viewer is not a side-by-side viewer. */
        private fun fragments(controller: OutlineController, side: Side): List<CommentTarget.Fragment> {
            val viewer = controller.viewer as? SimpleDiffViewer ?: return emptyList()
            return viewer.diffChanges.map { CommentTarget.Fragment(it.getStartLine(side), it.getEndLine(side)) }
        }
    }
}

/**
 * The outline paths that "Comment on This Change" opened from a review tree and will comment on once their diff shows
 * them (outline/27 R11). A path is matched by identity, as the review tree hands the same object to the diff it opens
 * through [io.github.agadek.smartdiff.ui.PendingOutlineReveal]; an entry older than the wait is dropped.
 */
internal object PendingComments {
    private val armed = java.util.IdentityHashMap<OutlinePath, Long>()

    @Synchronized
    fun arm(path: OutlinePath) {
        armed.entries.removeIf { System.currentTimeMillis() - it.value > CommentOnChangeAction.waitMillis }
        armed[path] = System.currentTimeMillis()
    }

    /** When [path] was armed, removing it; null when it was not, or too long ago. */
    @Synchronized
    fun take(path: OutlinePath): Long? {
        val at = armed.remove(path) ?: return null
        return at.takeIf { System.currentTimeMillis() - it <= CommentOnChangeAction.waitMillis }
    }
}
