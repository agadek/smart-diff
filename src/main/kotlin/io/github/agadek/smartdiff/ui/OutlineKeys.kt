package io.github.agadek.smartdiff.ui

import com.intellij.openapi.application.ApplicationManager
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
        MARK_AND_NEXT(KeyEvent.VK_SPACE, true, "SmartDiff.MarkReviewedAndNext", "Mark reviewed and go to the next unreviewed change"),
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

    /** The rows of the `?` popup: each key's text and what it does, Space and Enter first (R6). */
    fun help(): List<Pair<String, String>> =
        listOf(
            KeymapUtil.getKeystrokeText(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0)) to "Mark or unmark reviewed",
            KeymapUtil.getKeystrokeText(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0)) to "Go to the code",
        ) + Key.entries.map { it.text to it.description } + (HELP_CHAR.toString() to "Show these keys")

    /** The status line's hints while the keys are on (R9). */
    fun statusHints(): List<String> =
        listOf(
            "${Key.MARK_AND_NEXT.text} next unreviewed",
            "${Key.NEXT.text}/${Key.PREVIOUS.text} move",
            "${Key.LATER.text} later",
            "$HELP_CHAR keys",
        )
}
