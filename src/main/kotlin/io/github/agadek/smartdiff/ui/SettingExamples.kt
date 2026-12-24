package io.github.agadek.smartdiff.ui

import com.intellij.diff.util.TextDiffType
import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.editor.colors.EditorColors
import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.openapi.editor.colors.EditorFontType
import com.intellij.openapi.keymap.KeymapUtil
import com.intellij.openapi.ui.popup.JBPopup
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.ui.JBColor
import com.intellij.ui.SimpleColoredComponent
import com.intellij.ui.SimpleTextAttributes
import com.intellij.ui.awt.RelativePoint
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.panels.VerticalLayout
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import io.github.agadek.smartdiff.engine.api.TextRange
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Component
import java.awt.FlowLayout
import java.awt.Font
import java.awt.Graphics
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import java.awt.MouseInfo
import java.awt.Point
import java.awt.Rectangle
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.Icon
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.SwingConstants
import javax.swing.Timer

/**
 * One line of a [SettingExample]: [fragments] drawn as the plugin draws them, after a row [icon] or a [toolbar] of icons.
 * An editor line has a line [number], an optional [gutterIcon], and a [background] when the whole line is highlighted.
 */
internal class ExampleLine(
    val fragments: List<RowLabel>,
    val icon: Icon? = null,
    val indent: Int = 0,
    val number: Int? = null,
    val gutterIcon: Icon? = null,
    val background: Color? = null,
    val toolbar: List<Icon> = emptyList(),
    val toolbarAfter: Boolean = false,
) {
    val text: String get() = fragments.joinToString("") { it.text }

    /** What the line shows, icons included, so two pictures can be told apart (settings/03 R3). */
    val signature: String
        get() = listOf(
            "  ".repeat(indent) + text,
            icon?.let { "icon" },
            gutterIcon?.let { "gutter $it" },
            background?.let { "highlighted ${hex(it)}" },
            toolbar.takeIf { it.isNotEmpty() }?.let { "toolbar ${it.size}" + if (toolbarAfter) " after" else "" },
            fragments.filter { it.attributes.bgColor != null }.takeIf { it.isNotEmpty() }?.joinToString { "[${it.text} ${hex(it.attributes.bgColor)}]" },
        ).filterNotNull().joinToString(" | ")

    /** A color in the signature, so pictures that differ only in their colors differ (settings/03 R3, outline/41). */
    private fun hex(color: Color?): String = color?.let { "#%08x".format(it.rgb) } ?: "none"
}

/** A picture of a view: rows of a tree, or lines of an [editor] with their gutter. */
internal class ExampleView(val editor: Boolean, val lines: List<ExampleLine>) {
    val signature: String get() = lines.joinToString("\n") { it.signature }
}

/** How a view looks with a setting on and with it off (settings/03 R2). */
internal class SettingExample(val on: ExampleView, val off: ExampleView)

/** The pictures in the help of the settings whose effect can be seen (settings/03). */
internal object SettingExamples {

    /** The checkbox texts that have a picture (settings/03 R1). */
    val TEXTS: List<String> = listOf(
        "Show structural summary in the Changes tree",
        "Show declarations in the Changes tree",
        "Mark generated files",
        "Summarize generated files in the Changes tree",
        "Mark comment-only changes",
        "Mark rewrite-only changes",
        "Detect code moved inside declarations",
        "Mark moved code in the editors",
        "Highlight changed tokens in the SMART Diff viewer",
        "Color changes by kind",
        "Compact outline header",
        "Quieter outline rows",
        "Review navigation in the outline",
        "Mention hidden unreviewed changes when all shown ones are reviewed",
        "List behaviour changes first",
        "Group relationship markers in the editor gutter",
    )

    /**
     * The picture of the checkbox with [text], or null for a setting a picture would not explain. It is built when it is
     * shown, so it takes the current theme's and editor scheme's colors (settings/03 R4).
     */
    fun of(text: String): SettingExample? = when (text) {
        "Show structural summary in the Changes tree" -> example(
            tree(file(JAVA_FILE, grey(SUMMARY))),
            tree(file(JAVA_FILE)),
        )
        "Show declarations in the Changes tree" -> example(
            tree(file(JAVA_FILE, grey(SUMMARY)), declaration("place(Order)", Tag.CHANGED), declaration("cancel()", Tag.ADDED)),
            tree(file(JAVA_FILE, grey(SUMMARY))),
        )
        "Mark generated files" -> example(
            tree(file(GENERATED_FILE, grey(GENERATED)), file(JAVA_FILE, grey(SUMMARY))),
            tree(file(GENERATED_FILE, grey("3 changed")), file(JAVA_FILE, grey(SUMMARY))),
        )
        "Summarize generated files in the Changes tree" -> example(
            tree(file(GENERATED_FILE, grey("$GENERATED · 3 changed"))),
            tree(file(GENERATED_FILE, grey(GENERATED))),
        )
        "Mark comment-only changes" -> example(
            tree(row("total()", Tag.COMMENT_ONLY), row("place(Order)", Tag.CHANGED)),
            tree(row("total()", Tag.CHANGED), row("place(Order)", Tag.CHANGED)),
        )
        "Mark rewrite-only changes" -> example(
            tree(row("names()", Tag.REWRITE_ONLY), row("place(Order)", Tag.CHANGED)),
            tree(row("names()", Tag.CHANGED), row("place(Order)", Tag.CHANGED)),
        )
        "Detect code moved inside declarations" -> example(
            tree(row("process()", Tag.CHANGED), codeMoveRow()),
            tree(row("process()", Tag.CHANGED)),
        )
        "Mark moved code in the editors" -> example(
            editor(code(40, "fun cancel() {", gutter = AllIcons.Actions.MoveTo2), code(41, "    state = CANCELLED")),
            editor(code(40, "fun cancel() {"), code(41, "    state = CANCELLED")),
        )
        "Group relationship markers in the editor gutter" -> example(
            editor(code(40, "fun cancel() {", gutter = RelationshipCountIcon.of(2)), code(41, "    state = CANCELLED")),
            editor(code(40, "fun cancel() {", gutter = AllIcons.Actions.MoveTo2), code(41, "    state = CANCELLED")),
        )
        "Highlight changed tokens in the SMART Diff viewer" -> highlightTokens()
        "Color changes by kind" -> colorsByKind()
        "Compact outline header" -> example(
            tree(
                ExampleLine(emptyList(), toolbar = listOf(AllIcons.General.Filter, AllIcons.Actions.ShowAsTree, AllIcons.Actions.More)),
                ExampleLine(summary()),
            ),
            tree(
                ExampleLine(
                    summary(),
                    toolbarAfter = true,
                    toolbar = listOf(
                        AllIcons.General.Filter, AllIcons.Actions.ShowAsTree, AllIcons.Actions.Refresh, AllIcons.General.GearPlain,
                        AllIcons.General.CollapseComponent, AllIcons.General.HideToolWindow,
                    ),
                ),
            ),
        )
        "Quieter outline rows" -> example(
            tree(ExampleLine(listOf(plain(RENAME)), AllIcons.Nodes.Related)),
            tree(
                ExampleLine(listOf(plain(RENAME), grey("  high")), AllIcons.Nodes.Related),
                ExampleLine(listOf(grey("name  total → sum")), indent = 1),
                ExampleLine(listOf(grey("content  18 of 20 tokens")), indent = 1),
            ),
        )
        "Review navigation in the outline" -> example(
            tree(reviewedRow(), row("cancel()", Tag.ADDED), status(reviewStatus())),
            tree(reviewedRow(), row("cancel()", Tag.ADDED)),
        )
        "Mention hidden unreviewed changes when all shown ones are reviewed" -> example(
            tree(reviewedRow(), status(OutlinePanel.allReviewedText(2))),
            tree(reviewedRow(), status(OutlinePanel.allReviewedText(0))),
        )
        "List behaviour changes first" -> example(
            tree(row("total()", Tag.CHANGED), row("cancel()", Tag.MOVED), row("place(Order)", Tag.FORMATTING_ONLY)),
            tree(row("cancel()", Tag.MOVED), row("place(Order)", Tag.FORMATTING_ONLY), row("total()", Tag.CHANGED)),
        )
        else -> null
    }

    /** The help popup's content: the On and Off texts, then the two pictures side by side (settings/03 R2, R5). */
    fun panel(help: ToggleHelp, example: SettingExample?): JComponent {
        val content = JPanel(VerticalLayout(JBUI.scale(8))).apply {
            isOpaque = false
            border = JBUI.Borders.empty(10, 12)
        }
        content.add(paragraph("On:", help.on))
        content.add(paragraph("Off:", help.off))
        if (example != null) {
            val pictures = JPanel(GridBagLayout()).apply { isOpaque = false }
            listOf(ON to example.on, OFF to example.off).forEachIndexed { i, (caption, view) ->
                val c = GridBagConstraints().apply {
                    gridx = i
                    anchor = GridBagConstraints.FIRST_LINE_START
                    insets = JBUI.insetsRight(if (i == 0) 12 else 0)
                }
                pictures.add(
                    JPanel(VerticalLayout(JBUI.scale(4))).apply {
                        isOpaque = false
                        add(JBLabel(caption).apply { font = font.deriveFont(Font.BOLD) })
                        add(render(view))
                    },
                    c,
                )
            }
            // An empty last column takes the spare width, so the pictures start at the texts' left edge.
            pictures.add(JPanel().apply { isOpaque = false }, GridBagConstraints().apply { gridx = 2; weightx = 1.0 })
            content.add(pictures)
        }
        return JPanel(BorderLayout()).apply {
            background = UIUtil.getToolTipBackground()
            add(content, BorderLayout.CENTER)
        }
    }

    /** One help paragraph, wrapped at the popup's width. */
    private fun paragraph(label: String, text: String): JComponent =
        JBLabel("<html><div style='width:${JBUI.scale(PARAGRAPH_WIDTH)}px'><b>$label</b> ${OutlinePanel.escape(text)}</div></html>").apply {
            foreground = UIUtil.getToolTipForeground()
        }

    /** Draws [view] in a frame with the tree's or the editor's background. */
    fun render(view: ExampleView): JComponent {
        val scheme = EditorColorsManager.getInstance().globalScheme
        val frame = JPanel(VerticalLayout(0)).apply {
            isOpaque = true
            background = if (view.editor) scheme.defaultBackground else UIUtil.getTreeBackground()
            border = JBUI.Borders.compound(JBUI.Borders.customLine(JBColor.border(), 1), JBUI.Borders.empty(4, if (view.editor) 0 else 6, 4, 8))
        }
        for (line in view.lines) frame.add(if (view.editor) editorLine(line) else treeLine(line))
        return frame
    }

    private fun treeLine(line: ExampleLine): JComponent {
        val text = SimpleColoredComponent().apply {
            isOpaque = false
            icon = line.icon
            ipad = JBUI.insets(1, 0)
            line.fragments.forEach { append(it.text, it.attributes) }
        }
        if (line.toolbar.isEmpty()) return text.apply { border = JBUI.Borders.emptyLeft(line.indent * INDENT) }
        // The classic outline header has the summary on the left and the buttons on the right (outline/15).
        val buttons = JPanel(FlowLayout(FlowLayout.LEADING, JBUI.scale(4), JBUI.scale(1))).apply {
            isOpaque = false
            line.toolbar.forEach { add(JBLabel(it)) }
        }
        return JPanel(BorderLayout(JBUI.scale(8), 0)).apply {
            isOpaque = false
            add(buttons, if (line.toolbarAfter) BorderLayout.EAST else BorderLayout.WEST)
            if (line.fragments.isNotEmpty()) add(text, BorderLayout.CENTER)
        }
    }

    private fun editorLine(line: ExampleLine): JComponent {
        val scheme = EditorColorsManager.getInstance().globalScheme
        val font = scheme.getFont(EditorFontType.PLAIN)
        val gutter = JPanel(BorderLayout()).apply {
            isOpaque = true
            background = scheme.getColor(EditorColors.GUTTER_BACKGROUND) ?: scheme.defaultBackground
            border = JBUI.Borders.empty(0, 6, 0, 4)
            add(
                JBLabel(line.number?.toString() ?: "", SwingConstants.TRAILING).apply {
                    this.font = font
                    foreground = scheme.getColor(EditorColors.LINE_NUMBERS_COLOR) ?: UIUtil.getContextHelpForeground()
                },
                BorderLayout.CENTER,
            )
            // The icon's place is kept on every line, so the code stays aligned.
            add(JBLabel(line.gutterIcon ?: EmptyGutterIcon).apply { border = JBUI.Borders.emptyLeft(4) }, BorderLayout.EAST)
        }
        val code = SimpleColoredComponent().apply {
            this.font = font
            isOpaque = line.background != null
            line.background?.let { background = it }
            ipad = JBUI.insets(1, 6, 1, 0)
            line.fragments.forEach { append(it.text, it.attributes) }
        }
        return JPanel(BorderLayout()).apply {
            isOpaque = false
            add(gutter, BorderLayout.WEST)
            add(code, BorderLayout.CENTER)
        }
    }

    /** Re-indented code is not highlighted, and only the tokens that changed are (declarations/10). */
    private fun highlightTokens(): SettingExample {
        val changed = TextDiffType.MODIFIED.getColor(null)
        val line = TextDiffType.MODIFIED.getIgnoredColor(null)
        fun token(text: String) = RowLabel(text, SimpleTextAttributes(changed, null, null, SimpleTextAttributes.STYLE_PLAIN or SimpleTextAttributes.STYLE_OPAQUE))
        val indented = "    if (order.isOpen()) {"
        return example(
            editor(
                ExampleLine(listOf(plain(indented)), number = 12, background = line),
                ExampleLine(listOf(plain("        total = price * qty "), token("* rate"), plain(";")), number = 13, background = line),
            ),
            editor(
                ExampleLine(listOf(token("    "), plain(indented.trimStart())), number = 12, background = line),
                ExampleLine(listOf(plain("        total = "), token("price * qty * rate"), plain(";")), number = 13, background = line),
            ),
        )
    }

    /**
     * The color page's preview (outline/41 R15) with each change in its kind's color and the changed words at the current
     * word highlight contrast, against the same lines in the diff's own colors (outline/41 R1, R2, R9, R10).
     */
    private fun colorsByKind(): SettingExample {
        val contrast = SmartDiffSettings.getInstance().wordHighlightContrast
        fun kindLine(number: Int, kind: ChangeKind, text: String, word: String = ""): ExampleLine {
            val type = KindDiffType.of(kind, contrast)
            val fragments = listOf(plain(text)) + if (word.isEmpty()) emptyList() else listOf(fill(word, type.wordColor(null)), plain("; }"))
            return ExampleLine(fragments, number = number, background = type.lineColor(null))
        }
        fun diffLine(number: Int, kind: ChangeKind, text: String, word: String = ""): ExampleLine {
            val base = KindDiffType.base(kind)
            if (word.isEmpty()) return ExampleLine(listOf(plain(text)), number = number, background = base.getColor(null))
            return ExampleLine(listOf(plain(text), fill(word, base.getColor(null)), plain("; }")), number = number, background = base.getIgnoredColor(null))
        }
        fun lines(line: (Int, ChangeKind, String, String) -> ExampleLine) = editor(
            line(2, ChangeKind.CHANGED, "    int total() { return items.sum()", " + shipping"),
            line(3, ChangeKind.ADDED, "    boolean isEmpty() { return items.isEmpty(); }", ""),
            line(4, ChangeKind.REMOVED, "    void clear() { items = List.of(); }", ""),
            line(5, ChangeKind.MOVED, "    String name() { return name; }  // moved", ""),
            line(6, ChangeKind.COMMENT_ONLY, "    /** The items, in the order they were added. */", ""),
            line(7, ChangeKind.FORMATTING_ONLY, "    void  reset( ) { }  // formatting-only", ""),
        )
        return example(lines(::kindLine), lines(::diffLine))
    }

    private fun fill(text: String, color: Color) =
        RowLabel(text, SimpleTextAttributes(color, null, null, SimpleTextAttributes.STYLE_PLAIN or SimpleTextAttributes.STYLE_OPAQUE))

    private fun example(on: ExampleView, off: ExampleView) = SettingExample(on, off)
    private fun tree(vararg lines: ExampleLine) = ExampleView(editor = false, lines.toList())
    private fun editor(vararg lines: ExampleLine) = ExampleView(editor = true, lines.toList())
    private fun plain(text: String) = RowLabel(text, SimpleTextAttributes.REGULAR_ATTRIBUTES)
    private fun grey(text: String) = RowLabel(text, SimpleTextAttributes.GRAYED_ATTRIBUTES)

    private fun file(name: String, vararg summary: RowLabel) =
        ExampleLine(listOf(plain(name)) + summary.map { RowLabel("  ${it.text}", it.attributes) }, AllIcons.FileTypes.Java)

    private fun declaration(title: String, tag: Tag) = row(title, tag).let { ExampleLine(it.fragments, it.icon, indent = 1) }

    /** An outline row as `appendItem` draws it: the title, two spaces, then the label in its color. */
    private fun row(title: String, tag: Tag) =
        ExampleLine(listOf(plain(title), RowLabel("  ", SimpleTextAttributes.REGULAR_ATTRIBUTES), RowLabel(tag.text, tagAttributes(tag))), AllIcons.Nodes.Method)

    /** A code move row as the outline draws it: the lines it moved between, then `moved` (relationships/08 R12). */
    private fun codeMoveRow(): ExampleLine {
        val text = "x\n".repeat(30)
        fun lines(first: Int, last: Int) = TextRange((first - 1) * 2, last * 2 - 1)
        val title = OutlineModel.codeMoveTitle(lines(12, 14), lines(18, 20), text, text)
        return ExampleLine(listOf(plain(title), plain("  "), RowLabel(Tag.MOVED.text, tagAttributes(Tag.MOVED))), indent = 1)
    }

    /** The review status line: the progress, then the first navigation action with its shortcut (outline/16 R13). */
    private fun reviewStatus(): String {
        val id = OutlinePanel.REVIEW_NAVIGATION_ACTIONS.first()
        val name = ActionManager.getInstance().getAction(id)?.templatePresentation?.text ?: "Mark Reviewed and Next"
        val shortcut = KeymapUtil.getFirstKeyboardShortcutText(id)
        return "1/2 reviewed · " + if (shortcut.isEmpty()) name else "$name $shortcut"
    }

    private fun reviewedRow() = ExampleLine(
        listOf(grey("$REVIEWED_MARK "), grey("place(Order)"), grey("  "), RowLabel(Tag.CHANGED.text, tagAttributes(Tag.CHANGED))),
        AllIcons.Nodes.Method,
    )

    private fun status(text: String) = ExampleLine(listOf(RowLabel(text, SimpleTextAttributes(SimpleTextAttributes.STYLE_SMALLER, UIUtil.getContextHelpForeground()))))

    /** The outline's summary line, each count in its label's color. */
    private fun summary() = listOf(
        RowLabel("2 changed", tagAttributes(Tag.CHANGED)), grey(" · "), RowLabel("1 added", tagAttributes(Tag.ADDED)),
    )

    private fun code(number: Int, text: String, gutter: Icon? = null) = ExampleLine(listOf(plain(text)), number = number, gutterIcon = gutter)

    /** An empty icon of a gutter icon's size. */
    private object EmptyGutterIcon : Icon {
        override fun paintIcon(c: Component?, g: Graphics?, x: Int, y: Int) = Unit
        override fun getIconWidth(): Int = AllIcons.Actions.MoveTo2.iconWidth
        override fun getIconHeight(): Int = AllIcons.Actions.MoveTo2.iconHeight
    }

    const val ON = "On"
    const val OFF = "Off"
    private const val JAVA_FILE = "OrderService.java"
    private const val GENERATED_FILE = "OrderMapperImpl.java"
    private const val GENERATED = "generated"
    private const val SUMMARY = "2 changed · 1 added"
    private const val RENAME = "rename total() → sum()"
    private const val INDENT = 16
    private const val PARAGRAPH_WIDTH = 380
}

/**
 * The help icon of the checkbox with the text [setting], which has a [SettingExample]: hovering it shows a popup with
 * the On and Off texts and the two pictures (settings/03 R2, R5). It carries the help as [SettingHelp.KEY] as the
 * platform's context help icon does (settings/02 R8).
 */
internal class SettingHelpIcon(val help: ToggleHelp, val setting: String) : JBLabel(AllIcons.General.ContextHelp) {

    private var popup: JBPopup? = null
    private var content: JComponent? = null

    private val showTimer = Timer(SHOW_DELAY_MILLIS) { showPopup() }.apply { isRepeats = false }

    /** While the popup is open, closes it once the pointer is neither on the icon nor on the popup. */
    private val hideTimer = Timer(HIDE_CHECK_MILLIS) { if (!pointerInside()) hidePopup() }

    init {
        putClientProperty(SettingHelp.KEY, help)
        getAccessibleContext().accessibleDescription = "On: ${help.on} Off: ${help.off}"
        addMouseListener(object : MouseAdapter() {
            override fun mouseEntered(e: MouseEvent) {
                if (popup?.isVisible != true) showTimer.restart()
            }

            override fun mouseExited(e: MouseEvent) {
                showTimer.stop()
            }
        })
    }

    /** The popup's content, built anew each time so it follows the current theme (settings/03 R4). */
    fun popupContent(): JComponent = SettingExamples.panel(help, SettingExamples.of(setting))

    private fun showPopup() {
        if (!isShowing) return
        val panel = popupContent()
        content = panel
        popup = JBPopupFactory.getInstance().createComponentPopupBuilder(panel, null)
            .setRequestFocus(false)
            .setFocusable(false)
            .setResizable(false)
            .setMovable(false)
            .setCancelOnClickOutside(true)
            .setCancelKeyEnabled(true)
            .createPopup()
            .also { it.show(RelativePoint(this, Point(0, height + JBUI.scale(2)))) }
        hideTimer.restart()
    }

    private fun pointerInside(): Boolean {
        val pointer = MouseInfo.getPointerInfo()?.location ?: return false
        return listOfNotNull(this, content).any { it.isShowing && Rectangle(it.locationOnScreen, it.size).contains(pointer) }
    }

    private fun hidePopup() {
        hideTimer.stop()
        popup?.cancel()
        popup = null
        content = null
    }

    override fun removeNotify() {
        showTimer.stop()
        hidePopup()
        super.removeNotify()
    }

    private companion object {
        const val SHOW_DELAY_MILLIS = 300
        const val HIDE_CHECK_MILLIS = 250
    }
}
