package io.github.agadek.smartdiff.ui

import com.intellij.diff.util.DiffUtil
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CustomShortcutSet
import com.intellij.openapi.actionSystem.PlatformCoreDataKeys
import com.intellij.openapi.actionSystem.ex.ActionUtil
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.DumbAwareAction
import io.github.agadek.smartdiff.engine.api.ApiGuard
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import java.awt.event.InputEvent
import javax.swing.KeyStroke

/**
 * Space, Shift+Space, J and K in the read-only editors of a diff (outline/54 R5 to R7). Each key is a shortcut of the
 * editor's own component, so the platform runs it before the editor would type, and leaves the key to the editor while
 * the action is disabled.
 */
internal object EditorReviewKeys {

    /** Adds the keys to [editor] until [controller] is disposed. */
    fun install(controller: OutlineController, editor: Editor) {
        // An old revision's editor is no viewer, only its document is read-only, so the platform would take J and K for typing.
        if (!DiffUtil.canMakeWritable(editor.document)) {
            // Guarded, as a rename that corrects the platform's spelling would take only these two keys away.
            ApiGuard.run(GuardedFeature.EDITOR_LETTER_KEYS, fallback = {}) {
                editor.contentComponent.putClientProperty(ActionUtil.ALLOW_PlAIN_LETTER_SHORTCUTS, true)
            }
        }
        for (key in OutlineKeys.EDITOR_KEYS) {
            val stroke = KeyStroke.getKeyStroke(key.keyCode, if (key.shift) InputEvent.SHIFT_DOWN_MASK else 0)
            KeyAction(controller, editor, key).registerCustomShortcutSet(CustomShortcutSet(stroke), editor.contentComponent, controller)
        }
    }

    internal class KeyAction(
        private val controller: OutlineController,
        private val editor: Editor,
        val key: OutlineKeys.Key,
    ) : DumbAwareAction(key.description) {

        override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.EDT

        override fun update(e: AnActionEvent) {
            // R7: a comment field the pull request plugins put into the editor keeps its letters.
            val inText = e.getData(PlatformCoreDataKeys.CONTEXT_COMPONENT) === editor.contentComponent
            e.presentation.isEnabledAndVisible = inText && OutlineKeys.workIn(editor) && controller.takesReviewKeys()
        }

        override fun actionPerformed(e: AnActionEvent) = controller.panel.runKey(key)
    }
}
