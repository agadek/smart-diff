package io.github.agadek.smartdiff.ui

import com.intellij.diff.actions.impl.NextChangeAction as NextFileAction
import com.intellij.diff.actions.impl.PrevChangeAction as PreviousFileAction
import com.intellij.diff.impl.DiffRequestProcessor
import com.intellij.openapi.actionSystem.ActionUiKind
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.ex.ActionUtil
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.project.Project
import javax.swing.SwingUtilities
import java.awt.Component

/**
 * The [file list](docs/GLOSSARY.md#file-list) of the diff window that holds a component (outline/21 R12, R16): the
 * window's own "Compare Next File" and "Compare Previous File", which each kind of diff window implements over its own
 * list of files. The plugin never reads that list; it asks those two actions whether they can go, and performs them.
 */
internal object DiffWindowFiles {

    /** The place the actions are updated and performed at; not a keyboard shortcut, so the processor checks its list. */
    const val PLACE = "SmartDiff.ReviewAcrossFiles"

    private val LOG = logger<DiffWindowFiles>()
    private var warned = false

    /** Steps through the file list of one diff window. */
    interface Steps {
        /** Whether the window has a file after this one ([forward]) or before it. */
        fun canGo(forward: Boolean): Boolean

        /** Shows the next or previous file, as "Compare Next File" or "Compare Previous File" does. */
        fun go(forward: Boolean)
    }

    /**
     * The file list of the diff window [component] is in, or null when it is in none, such as a diff opened through
     * `DiffManager.createRequestPanel`, or when the platform's file navigation cannot be reached (details, "The file list").
     */
    fun of(component: Component?, project: Project?): Steps? = guarded {
        val panel = component?.let { SwingUtilities.getAncestorOfClass(DiffRequestProcessor.MyPanel::class.java, it) as? DiffRequestProcessor.MyPanel }
            ?: return@guarded null
        val actions = ActionUtil.getActions(panel)
        val next = actions.firstOrNull { it is NextFileAction } ?: return@guarded null
        val previous = actions.firstOrNull { it is PreviousFileAction } ?: return@guarded null
        ProcessorSteps(panel, project, next, previous)
    }

    private class ProcessorSteps(
        private val panel: DiffRequestProcessor.MyPanel,
        private val project: Project?,
        private val next: AnAction,
        private val previous: AnAction,
    ) : Steps {

        override fun canGo(forward: Boolean): Boolean = guarded {
            val action = if (forward) next else previous
            if (panel.processor.isDisposed) return@guarded false
            // A plain update: the before-performed update may be skipped by a registry option, which would leave the
            // action enabled in a one-file diff.
            val event = event(action)
            ActionUtil.performDumbAwareUpdate(action, event, false)
            event.presentation.isEnabled
        } ?: false

        override fun go(forward: Boolean) {
            guarded {
                val action = if (forward) next else previous
                // The processor's action checks again that the file exists before it goes.
                ActionUtil.performActionDumbAwareWithCallbacks(action, event(action))
            }
        }

        private fun event(action: AnAction): AnActionEvent {
            val context = SimpleDataContext.builder().add(CommonDataKeys.PROJECT, project).build()
            return AnActionEvent.createEvent(action, context, null, PLACE, ActionUiKind.NONE, null)
        }
    }

    /** Runs [block], treating any platform failure as no file list; the first one is logged as a warning. */
    private fun <T> guarded(block: () -> T?): T? = try {
        block()
    } catch (e: LinkageError) {
        warn(e)
        null
    } catch (e: RuntimeException) {
        if (e is com.intellij.openapi.progress.ProcessCanceledException) throw e
        warn(e)
        null
    }

    private fun warn(e: Throwable) {
        if (warned) return
        warned = true
        LOG.warn("The diff window's file navigation cannot be reached; review navigation stays inside each file (outline/21)", e)
    }
}
