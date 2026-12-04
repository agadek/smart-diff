package io.github.agadek.smartdiff.ui

import com.intellij.ide.DataManager
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionUiKind
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.EmptyAction
import com.intellij.openapi.actionSystem.ex.ActionUtil
import com.intellij.openapi.diagnostic.logger
import io.github.agadek.smartdiff.engine.api.ApiGuard
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import java.awt.Component
import javax.swing.JComponent

/**
 * The [file list](docs/GLOSSARY.md#file-list) of the diff window that holds a component (outline/21 R12, R16): the
 * window's own "Compare Next File" and "Compare Previous File", which each kind of diff window implements over its own
 * list of files. The plugin never reads that list; it asks those two actions whether they can go, and performs them.
 *
 * It uses only public classes: the window registers its own copies of the two actions on its panel for their shortcuts,
 * found by their action id or by the name of the platform class they extend, or else the IDE's registered actions of
 * those ids read the window from the component's data context (details, "The file list"). Updating an action goes
 * through [ActionUtil.performDumbAwareUpdate], listed in docs/PLATFORM-API.md under [GuardedFeature.REVIEW_ACROSS_FILES].
 */
internal object DiffWindowFiles {

    /** The place the actions are updated and performed at; not a keyboard shortcut, so the window checks its list. */
    const val PLACE = "SmartDiff.ReviewAcrossFiles"

    const val NEXT_FILE_ID = "Diff.NextChange"
    const val PREVIOUS_FILE_ID = "Diff.PrevChange"

    /** The platform classes the window's own copies of the actions extend in the builds that have them. */
    private const val NEXT_FILE_CLASS = "com.intellij.diff.actions.impl.NextChangeAction"
    private const val PREVIOUS_FILE_CLASS = "com.intellij.diff.actions.impl.PrevChangeAction"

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
     * `DiffManager.createRequestPanel`, or when the platform's file navigation cannot be reached.
     */
    fun of(component: Component?): Steps? {
        if (component == null) return null
        return guarded {
            val next = action(component, NEXT_FILE_ID, NEXT_FILE_CLASS) ?: return@guarded null
            val previous = action(component, PREVIOUS_FILE_ID, PREVIOUS_FILE_CLASS) ?: return@guarded null
            ActionSteps(component, next, previous)
        }
    }

    /** The window's own copy of the action, registered on the component or a parent, or else the IDE's own action. */
    private fun action(component: Component, id: String, platformClass: String): AnAction? {
        val manager = ActionManager.getInstance()
        var parent: Component? = component
        while (parent != null) {
            if (parent is JComponent) {
                ActionUtil.getActions(parent).firstOrNull { manager.getId(it) == id || extends(it, platformClass) }?.let { return it }
            }
            parent = parent.parent
        }
        return manager.getAction(id)?.takeUnless { it is EmptyAction }
    }

    private fun extends(action: AnAction, className: String): Boolean =
        generateSequence<Class<*>>(action.javaClass) { it.superclass }.any { it.name == className }

    private class ActionSteps(
        private val component: Component,
        private val next: AnAction,
        private val previous: AnAction,
    ) : Steps {

        override fun canGo(forward: Boolean): Boolean = guarded {
            val action = if (forward) next else previous
            val context = DataManager.getInstance().getDataContext(component)
            val event = AnActionEvent.createEvent(action, context, null, PLACE, ActionUiKind.NONE, null)
            // A plain update: the update before performing can be turned off by a registry option, which would leave
            // the action enabled in a one-file diff.
            @Suppress("DEPRECATION")
            ActionUtil.performDumbAwareUpdate(action, event, false)
            event.presentation.isEnabled
        } ?: false

        override fun go(forward: Boolean) {
            guarded {
                // The window's action checks again that the file exists before it goes.
                ActionManager.getInstance().tryToExecute(if (forward) next else previous, null, component, PLACE, true)
            }
        }
    }

    /**
     * Runs [block] under [GuardedFeature.REVIEW_ACROSS_FILES]; a missing API turns the feature off (platform/01 R10), and
     * any other platform failure is treated as no file list and logged once as a warning.
     */
    private fun <T> guarded(block: () -> T?): T? = ApiGuard.run(GuardedFeature.REVIEW_ACROSS_FILES, fallback = { null }) {
        try {
            block()
        } catch (e: RuntimeException) {
            if (e is com.intellij.openapi.progress.ProcessCanceledException) throw e
            warn(e)
            null
        }
    }

    private fun warn(e: Throwable) {
        if (warned) return
        warned = true
        LOG.warn("The diff window's file navigation cannot be reached; review navigation stays inside each file (outline/21)", e)
    }
}
