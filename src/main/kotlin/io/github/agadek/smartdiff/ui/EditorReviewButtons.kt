package io.github.agadek.smartdiff.ui

import com.intellij.diff.FrameDiffTool
import com.intellij.diff.tools.util.side.TwosideTextDiffViewer
import com.intellij.ide.IdeTooltip
import com.intellij.ide.IdeTooltipManager
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorCustomElementRenderer
import com.intellij.openapi.editor.Inlay
import com.intellij.openapi.editor.InlayProperties
import com.intellij.openapi.editor.event.CaretEvent
import com.intellij.openapi.editor.event.CaretListener
import com.intellij.openapi.editor.event.EditorMouseEvent
import com.intellij.openapi.editor.event.EditorMouseListener
import com.intellij.openapi.editor.event.EditorMouseMotionListener
import com.intellij.openapi.editor.markup.TextAttributes
import com.intellij.openapi.keymap.KeymapUtil
import com.intellij.openapi.util.Disposer
import com.intellij.ui.components.JBLabel
import com.intellij.util.Alarm
import com.intellij.util.ui.JBUI
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Point
import java.awt.Rectangle
import java.awt.RenderingHints

/**
 * The review buttons on the declaration under the pointer, or at the caret, in the diff editors, shown while the outline,
 * which has the same buttons, is minimized (outline/26 R37 to R44, outline/54 R10 to R12): one
 * after-line-end inlay at the end of the declaration's header line, after its code label, holding "Mark as Reviewed" and
 * "Review Later". The rows come from the container tree the code labels use, so the filter, Hide Reviewed and Show
 * Only Review Later hide a declaration's buttons as they hide its label.
 */
internal class EditorReviewButtons(
    private val viewer: FrameDiffTool.DiffViewer,
    private val target: Target,
    parent: Disposable,
) : Disposable {

    /** What the buttons read and change, so they can be tried without an outline. */
    internal interface Target {
        /** Whether the buttons are on: the setting, and an outline minimized to its strip (R44, outline/54 R10). */
        val enabled: Boolean
        fun isMarkable(item: OutlineItem): Boolean
        fun allReviewed(item: OutlineItem): Boolean
        fun allLater(item: OutlineItem): Boolean
        /** Selects the row in the outline without moving the editors, when the outline shows it (R41). */
        fun selectQuietly(item: OutlineItem)
        fun toggleReviewed(item: OutlineItem)
        fun toggleLater(item: OutlineItem)
        /** Whether "Comment on This Change" (outline/27) is enabled for [item], so its button shows (R4). */
        fun canComment(item: OutlineItem): Boolean = false
        /** Runs "Comment on This Change" on [item] (R10). */
        fun comment(item: OutlineItem) = Unit
    }

    private var rows: List<OutlineItem> = emptyList()

    /** Set by an edit: no buttons until the next result (R43). */
    private var frozen = true

    private var inlay: Inlay<ButtonsRenderer>? = null

    /** Takes the buttons away or moves them to the caret, after a moment. */
    private val removal = Alarm(this)

    /** The editor the caret last moved in, where the buttons rest while the pointer is on no declaration (outline/54 R11). */
    private var caret: Pair<Editor, Side>? = null
    private var tooltip: IdeTooltip? = null
    private var swallowClick = false

    /** Whether the buttons listen to the editors: only in a two-sided text diff (R44). */
    internal val listening: Boolean = viewer is TwosideTextDiffViewer

    init {
        Disposer.register(parent, this)
        val two = viewer as? TwosideTextDiffViewer
        if (two != null) {
            listen(two.editor1, Side.OLD)
            listen(two.editor2, Side.NEW)
        }
    }

    /** The container tree rows of the result just shown; the buttons come back after an edit (R43). */
    fun show(rows: List<OutlineItem>) {
        val current = inlay?.takeIf { it.isValid }
        val kept = current?.let { Triple(it.editor, placedSide, it.renderer.item) }
        this.rows = rows
        frozen = false
        remove()
        // A click rebuilds the outline: the buttons stay on the same declaration, with its new state (R9).
        if (kept != null && target.enabled) {
            val (editor, side, item) = kept
            val same = flatten(rows).firstOrNull { ReviewNavigation.same(it, item) }
            if (same != null && side != null && target.isMarkable(same)) {
                place(editor, side, same)
                return
            }
        }
        rest()
    }

    /**
     * The outline was minimized or restored: the buttons show at the caret, or go (outline/54 R10, R11). It can come
     * from a plain resize event, which holds no lock, so the caret's row is read in a read action.
     */
    fun outlineChanged() = ApplicationManager.getApplication().runReadAction(Runnable { rest() })

    /** Puts the buttons on the declaration at the caret, or takes them away without one (outline/54 R11). */
    internal fun rest() {
        val (editor, side) = caret ?: return remove()
        if (frozen || !target.enabled) return remove()
        val item = rowAt(side, editor.caretModel.offset, editor.document.immutableCharSequence) ?: return remove()
        removal.cancelAllRequests()
        put(editor, side, item)
    }

    /** The caret moved in [editor]: the buttons follow it once it stays for a moment (outline/54 R11). */
    internal fun caretMoved(editor: Editor, side: Side) {
        caret = editor to side
        if (frozen || !target.enabled) return
        removal.cancelAllRequests()
        removal.addRequest(::rest, CARET_DELAY_MILLIS)
    }

    private fun flatten(items: List<OutlineItem>): List<OutlineItem> = items.flatMap { listOf(it) + flatten(it.children) }

    /** The side of the editor the buttons are on. */
    private var placedSide: Side? = null

    /** Takes the buttons away until the next result, after an edit or while no result is shown (R43). */
    fun clear() {
        frozen = true
        rows = emptyList()
        remove()
    }

    /** The buttons' inlay, for tests. */
    internal val shown: Inlay<*>? get() = inlay?.takeIf { it.isValid }

    override fun dispose() {
        remove()
    }

    private fun listen(editor: Editor, side: Side) {
        editor.addEditorMouseMotionListener(object : EditorMouseMotionListener {
            override fun mouseMoved(e: EditorMouseEvent) = moved(editor, side, e)
        }, this)
        editor.addEditorMouseListener(object : EditorMouseListener {
            override fun mousePressed(e: EditorMouseEvent) = pressed(e)
            override fun mouseReleased(e: EditorMouseEvent) {
                if (swallowClick) e.consume()
            }
            override fun mouseClicked(e: EditorMouseEvent) {
                if (swallowClick) {
                    e.consume()
                    swallowClick = false
                }
            }
            override fun mouseExited(e: EditorMouseEvent) = removeLater()
        }, this)
        editor.caretModel.addCaretListener(object : CaretListener {
            override fun caretPositionChanged(event: CaretEvent) = caretMoved(editor, side)
        }, this)
    }

    /** Puts the buttons on the declaration under the pointer, or keeps them while the pointer is on them (R37, R39). */
    internal fun moved(editor: Editor, side: Side, e: EditorMouseEvent) {
        if (frozen || !target.enabled) {
            remove()
            return
        }
        val current = inlay
        if (current != null && current.isValid && e.inlay === current) {
            removal.cancelAllRequests()
            updateTooltip(current, e)
            return
        }
        hideTooltip()
        hover(editor, side, editor.logicalPositionToOffset(editor.xyToLogicalPosition(e.mouseEvent.point)))
    }

    /** The pointer is over [offset] of [editor]'s text, not over the buttons. */
    internal fun hover(editor: Editor, side: Side, offset: Int) {
        if (frozen || !target.enabled) {
            remove()
            return
        }
        val item = rowAt(side, offset, editor.document.immutableCharSequence)
        if (item == null) {
            removeLater()
            return
        }
        removal.cancelAllRequests()
        put(editor, side, item)
    }

    /** Places the buttons on [item], unless they are there. */
    private fun put(editor: Editor, side: Side, item: OutlineItem) {
        val current = inlay
        if (current != null && current.isValid && current.editor === editor && current.renderer.item === item) return
        place(editor, side, item)
    }

    /**
     * The innermost markable row whose range on [side] holds [offset] (R39, R40). With [text], the blank rest of the line
     * after a range's end counts as the range's, so the pointer past the end of a one-line declaration is on it (R37).
     */
    internal fun rowAt(side: Side, offset: Int, text: CharSequence? = null): OutlineItem? {
        var found: OutlineItem? = null
        fun holds(range: TextRange): Boolean {
            if (offset >= range.start && offset < range.end) return true
            if (text == null || offset < range.end || offset > text.length) return false
            return (range.end until offset).all { text[it] == ' ' || text[it] == '\t' || text[it] == '\r' }
        }
        fun visit(level: List<OutlineItem>) {
            for (item in level) {
                val range = side.range(item)
                if (range != null && holds(range)) {
                    if (item.kind == ItemKind.CHANGE && target.isMarkable(item)) found = item
                    visit(item.children)
                } else if (range == null) {
                    visit(item.children)
                }
            }
        }
        visit(rows)
        return found
    }

    /** Adds the buttons' inlay at the end of [item]'s header line on [side] (R37, R38). */
    internal fun place(editor: Editor, side: Side, item: OutlineItem) {
        remove()
        val range = side.range(item) ?: return
        val document = editor.document
        val name = side.name(item)
        val header = CodeLabels.headerOffset(document.immutableCharSequence, range, name).coerceIn(0, document.textLength)
        val line = document.getLineNumber(header)
        val properties = InlayProperties().relatesToPrecedingText(true).priority(PRIORITY)
        inlay = editor.inlayModel.addAfterLineEndElement(document.getLineEndOffset(line), properties, ButtonsRenderer(item, RowButtons.buttons(target.canComment(item))))
        placedSide = side
    }

    private fun pressed(e: EditorMouseEvent) {
        // A press dragged off the buttons gets no click, so the flag never outlives the next press.
        swallowClick = false
        val current = inlay ?: return
        if (!current.isValid || e.inlay !== current) return
        // R41: the editor never sees the press, so the caret and the scroll position stay.
        e.consume()
        swallowClick = true
        buttonAt(current, e.mouseEvent.point)?.let(::click)
    }

    /** Does [button]'s action on the declaration that shows the buttons (R41). */
    internal fun click(button: RowButtons.Button) {
        val current = inlay?.takeIf { it.isValid } ?: return
        val item = current.renderer.item
        target.selectQuietly(item)
        when (button) {
            RowButtons.Button.REVIEWED -> target.toggleReviewed(item)
            RowButtons.Button.LATER -> target.toggleLater(item)
            RowButtons.Button.COMMENT -> target.comment(item)
        }
        inlay?.takeIf { it.isValid }?.repaint()
    }

    /** The button under [point] in [inlay]'s bounds. */
    internal fun buttonAt(inlay: Inlay<*>, point: Point): RowButtons.Button? {
        val bounds = inlay.bounds ?: return null
        val buttons = (inlay.renderer as? ButtonsRenderer)?.buttons ?: return null
        return RowButtons.areas(bounds, buttons).firstOrNull { (_, area) -> point.x >= area.x && point.x < area.x + area.width }?.first
    }

    /** The text of R5 for [button] on [item], with a key only where it works in [editor] (outline/54 R12). */
    internal fun tooltipText(button: RowButtons.Button, item: OutlineItem, editor: Editor? = inlay?.editor): String {
        val (text, key) = when (button) {
            RowButtons.Button.REVIEWED -> {
                val reviewed = target.allReviewed(item)
                (if (reviewed) "Unmark Reviewed" else "Mark as Reviewed") to when {
                    editor != null && OutlineKeys.workIn(editor) -> OutlineKeys.Key.TOGGLE.text
                    reviewed || !SmartDiffSettings.getInstance().reviewNavigation -> ""
                    // An editable editor types a space, and the shortcut that works there also goes to the next change.
                    else -> KeymapUtil.getFirstKeyboardShortcutText(OutlineKeys.Key.MARK_AND_NEXT.actionId!!)
                        .let { if (it.isEmpty()) it else "$it marks and goes to the next" }
                }
            }
            RowButtons.Button.LATER -> if (target.allLater(item)) {
                "Remove Review Later" to RowButtons.removeLaterShortcut(KeymapUtil::getFirstKeyboardShortcutText)
            } else {
                "Review Later" to KeymapUtil.getFirstKeyboardShortcutText(OutlinePanel.REVIEW_LATER_ACTION)
            }
            RowButtons.Button.COMMENT -> RowButtons.COMMENT_TEXT to KeymapUtil.getFirstKeyboardShortcutText(RowButtons.COMMENT_ACTION)
        }
        return if (key.isEmpty()) text else "$text ($key)"
    }

    private fun updateTooltip(inlay: Inlay<ButtonsRenderer>, e: EditorMouseEvent) {
        val button = buttonAt(inlay, e.mouseEvent.point)
        if (button == null) {
            hideTooltip()
            return
        }
        val text = tooltipText(button, inlay.renderer.item, inlay.editor)
        val shown = tooltip
        if (shown != null && (shown.tipComponent as? JBLabel)?.text == text) return
        hideTooltip()
        val tip = IdeTooltip(inlay.editor.contentComponent, e.mouseEvent.point, JBLabel(text))
        tooltip = tip
        IdeTooltipManager.getInstance().show(tip, false)
    }

    private fun hideTooltip() {
        tooltip?.let { IdeTooltipManager.getInstance().hide(it) }
        tooltip = null
    }

    /** Takes the buttons away, or back to the caret, after a moment, so the pointer can travel from the code to them. */
    private fun removeLater() {
        if (inlay == null) return
        removal.cancelAllRequests()
        removal.addRequest(::rest, REMOVE_DELAY_MILLIS)
    }

    private fun remove() {
        removal.cancelAllRequests()
        hideTooltip()
        inlay?.let { if (it.isValid) Disposer.dispose(it) }
        inlay = null
    }

    internal enum class Side {
        OLD, NEW;

        fun range(item: OutlineItem): TextRange? = if (this == OLD) item.oldRange else item.newRange

        fun name(item: OutlineItem): String? {
            val node = item.node
            val newName = (node?.subject as? Subject.Declaration)?.name
            return if (this == NEW) newName else (node?.renamedFrom as? Subject.Declaration)?.name ?: newName
        }
    }

    /** Draws the buttons as the outline does, with the toggled background of R9 (R42). */
    internal inner class ButtonsRenderer(
        val item: OutlineItem,
        /** The buttons shown, "Comment on This Change" only where that action is enabled for the row (R4). */
        val buttons: List<RowButtons.Button> = RowButtons.buttons(false),
    ) : EditorCustomElementRenderer {

        override fun calcWidthInPixels(inlay: Inlay<*>): Int = RowButtons.width(buttons.size)

        override fun calcHeightInPixels(inlay: Inlay<*>): Int = inlay.editor.lineHeight

        override fun paint(inlay: Inlay<*>, g: Graphics, targetRegion: Rectangle, textAttributes: TextAttributes) {
            val graphics = g.create() as Graphics2D
            try {
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                for ((button, area) in RowButtons.areas(targetRegion, buttons)) {
                    val set = when (button) {
                        RowButtons.Button.REVIEWED -> target.allReviewed(item)
                        RowButtons.Button.LATER -> target.allLater(item)
                        RowButtons.Button.COMMENT -> false
                    }
                    if (set) {
                        graphics.color = JBUI.CurrentTheme.ActionButton.pressedBackground()
                        val arc = JBUI.scale(4)
                        graphics.fillRoundRect(area.x, area.y, area.width, area.height, arc, arc)
                    }
                    val icon = button.icon
                    icon.paintIcon(inlay.editor.contentComponent, graphics, area.x + (area.width - icon.iconWidth) / 2, area.y + (area.height - icon.iconHeight) / 2)
                }
            } finally {
                graphics.dispose()
            }
        }
    }

    companion object {
        /** Lower than a code label's priority, so the buttons come after it (R37). */
        const val PRIORITY = -10

        const val REMOVE_DELAY_MILLIS = 300

        /** How long the caret stays before the buttons follow it, so they do not flicker while it runs over lines. */
        const val CARET_DELAY_MILLIS = 150
    }
}
