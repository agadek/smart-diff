package io.github.agadek.smartdiff.ui

import com.intellij.diff.util.DiffUtil
import com.intellij.ide.plugins.PluginManagerCore
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.extensions.PluginId
import com.intellij.openapi.keymap.KeymapUtil
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import javax.swing.KeyStroke

/**
 * The single keys that run the review actions while the outline's tree has the focus (outline/31). The tree has no speed
 * search, so its key listener sees plain letters; [of] says which entry a key event is, and the panel runs it.
 */
internal object OutlineKeys {

    /** One key of outline/31 R2: its key code, whether it needs Shift, and the action it runs (null: the panel's own). */
    enum class Key(val keyCode: Int, val shift: Boolean, val actionId: String?, val description: String) {
        MARK_AND_NEXT(KeyEvent.VK_SPACE, false, "SmartDiff.MarkReviewedAndNext", "Mark reviewed and go to the next unreviewed change"),
        TOGGLE(KeyEvent.VK_SPACE, true, null, "Mark or unmark reviewed"),
        NEXT(KeyEvent.VK_J, false, "SmartDiff.NextChange", "Next change"),
        PREVIOUS(KeyEvent.VK_K, false, "SmartDiff.PreviousChange", "Previous change"),
        LATER(KeyEvent.VK_L, false, null, "Review later, or remove the flag"),
        COMMENT(KeyEvent.VK_C, false, RowButtons.COMMENT_ACTION, "Comment on this change"),
        NEXT_UNRESOLVED(KeyEvent.VK_N, false, "SmartDiff.NextUnresolvedComment", "Next unresolved comment"),
        PREVIOUS_UNRESOLVED(KeyEvent.VK_N, true, "SmartDiff.PreviousUnresolvedComment", "Previous unresolved comment"),
        EXPAND(KeyEvent.VK_E, false, null, "Expand the declaration");

        /** The key as the platform writes it, such as `J` or `Shift+Space` (`⇧Space` on macOS). */
        val text: String
            get() = KeymapUtil.getKeystrokeText(KeyStroke.getKeyStroke(keyCode, if (shift) InputEvent.SHIFT_DOWN_MASK else 0))
    }

    /** The character typed to open the list of keys (R6). */
    const val HELP_CHAR = '?'

    const val HELP_TITLE = "Outline keys"

    /** Whether the keys are on; true without an application, so plain unit tests see them (R1). */
    fun enabled(): Boolean =
        if (ApplicationManager.getApplication() == null) true else SmartDiffSettings.getInstance().singleKeyReview

    private const val OTHER_MODIFIERS = InputEvent.CTRL_DOWN_MASK or InputEvent.ALT_DOWN_MASK or
        InputEvent.META_DOWN_MASK or InputEvent.ALT_GRAPH_DOWN_MASK

    /** The entry [keyCode] with [modifiers] (`InputEvent` extended masks) runs, or null (R2, R4). */
    fun of(keyCode: Int, modifiers: Int): Key? {
        if (modifiers and OTHER_MODIFIERS != 0) return null
        val shift = modifiers and InputEvent.SHIFT_DOWN_MASK != 0
        return Key.entries.firstOrNull { it.keyCode == keyCode && it.shift == shift }
    }

    fun of(event: KeyEvent): Key? = of(event.keyCode, event.modifiersEx)

    /** Whether the actions J, K and Space run are there: the review navigation setting (outline/54 R4). */
    private fun navigation(): Boolean =
        if (ApplicationManager.getApplication() == null) true else SmartDiffSettings.getInstance().reviewNavigation

    /**
     * The key that marks or unmarks a change in the outline: Shift+Space, or Space while the single keys or review
     * navigation are off, as then nothing goes to the next change (outline/54 R1, R4).
     */
    fun toggleKey(): String = if (enabled() && navigation()) Key.TOGGLE.text else Key.MARK_AND_NEXT.text

    /** The rows of the `?` popup: each key's text and what it does, Enter first (R6, outline/54 R1, R4). */
    fun help(navigation: Boolean = navigation()): List<Pair<String, String>> {
        val keys = if (navigation) {
            Key.entries.map { it.text to it.description }
        } else {
            listOf(Key.MARK_AND_NEXT.text to Key.TOGGLE.description) +
                Key.entries.filter { it !in NAVIGATION && it != Key.TOGGLE }.map { it.text to it.description }
        }
        val enter = KeymapUtil.getKeystrokeText(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0)) to "Go to the code"
        return listOf(enter) + keys + (HELP_CHAR.toString() to "Show these keys")
    }

    private val NAVIGATION = setOf(Key.MARK_AND_NEXT, Key.NEXT, Key.PREVIOUS)

    /** The keys that also work in a read-only editor of the diff, where no key types anything (outline/54 R5). */
    val EDITOR_KEYS = listOf(Key.MARK_AND_NEXT, Key.TOGGLE, Key.NEXT, Key.PREVIOUS)

    /** Tests set it to stand for the IdeaVim plugin; null asks the plugin manager. */
    @Volatile
    internal var vimForTests: Boolean? = null

    /**
     * Whether [EDITOR_KEYS] work in [editor]: a read-only one, while the single keys and review navigation are on, and
     * without IdeaVim, whose J, K and Space move the caret in read-only editors too (outline/54 R5, R6).
     */
    fun workIn(editor: Editor): Boolean = !DiffUtil.isEditable(editor) && enabled() && navigation() && !vimEnabled()

    private fun vimEnabled(): Boolean = vimForTests ?: PluginId.getId("IdeaVIM").let {
        PluginManagerCore.isPluginInstalled(it) && !PluginManagerCore.isDisabled(it)
    }

    /** The status line's hints while the keys are on (R9). */
    fun statusHints(): List<String> =
        listOf(
            "${Key.MARK_AND_NEXT.text} next unreviewed",
            "${Key.NEXT.text}/${Key.PREVIOUS.text} move",
            "${Key.LATER.text} later",
            "$HELP_CHAR keys",
        )
}
