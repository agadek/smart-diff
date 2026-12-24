package io.github.agadek.smartdiff.ui

import com.intellij.ide.BrowserUtil
import com.intellij.ide.DataManager
import com.intellij.openapi.ui.popup.JBPopup
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.ui.HyperlinkLabel
import com.intellij.ui.ScrollPaneFactory
import com.intellij.ui.SimpleColoredComponent
import com.intellij.ui.SimpleTextAttributes
import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.JBFont
import com.intellij.util.ui.JBUI
import io.github.agadek.smartdiff.engine.api.Confidence
import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.Relationship
import io.github.agadek.smartdiff.engine.api.RelationshipEndpoint
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import com.intellij.ui.JBColor
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Component
import java.awt.Graphics
import javax.swing.Icon
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import javax.swing.JComponent
import javax.swing.JPanel

/**
 * The label legend: what each label, confidence word and row color of the outline means (outline/20). Its entries are
 * keyed by the enums the rows are drawn from, so a new label cannot be without one.
 */
internal object LabelLegend {

    const val TITLE = "What the Labels Mean"
    const val DOCUMENTATION = "More in the documentation"
    const val DOCUMENTATION_URL = "https://github.com/agadek/smart-diff#features"

    /** The note after an opt-in label whose setting is off (R6). */
    const val OPT_IN = "(opt-in)"

    /** The kinds of changes whose rows have a color of their own (R5). */
    val ROW_COLORS: List<ChangeType> = listOf(ChangeType.CHANGED, ChangeType.ADDED, ChangeType.REMOVED)

    /** The entry of the `reviewed` label, which is not one of [Tag]. */
    data object ReviewedLabel

    /** The entry of the `review later` label, which is not one of [Tag] (outline/26 R18). */
    data object ReviewLaterLabel

    /** The entry of the `changed since review` label, which is not one of [Tag] (outline/39 R3). */
    data object ChangedSinceReviewLabel

    /** The entry of the color [type]'s rows have. */
    data class RowColor(val type: ChangeType)

    /**
     * One line: [fragments] draw the label as the rows do (R4), [explanation] is one sentence, and [term] is the heading of
     * its entry in the dictionary (R7). [key] is the value of the renderer's enum it explains.
     */
    class Entry(
        val key: Any,
        val fragments: List<RowLabel>,
        val explanation: String,
        val term: String,
        val optIn: Boolean = false,
        /** The change kind whose color this entry's swatch shows while "Color changes by kind" is on (outline/41 R19). */
        val kind: ChangeKind? = null,
    ) {
        val label: String get() = fragments.joinToString("") { it.text }
    }

    /** The sub-heading before the quiet kinds while "Color changes by kind" is on (outline/41 R19). */
    const val CAN_SKIM = "Can skim"

    /** The link to the kinds' colors while "Color changes by kind" is on (outline/41 R19). */
    const val CHANGE_COLORS = "Change colors…"

    /**
     * The legend's lines, in the order it shows them. While "Color changes by kind" is on, the added, removed and changed
     * entries come first, then the quiet kinds' entries, then the rest (outline/41 R19).
     */
    fun entries(settings: SmartDiffSettings): List<Entry> {
        val all = fileOrder(settings)
        if (!settings.colorChangesByKind) return all
        val strong = listOf(ChangeKind.ADDED, ChangeKind.REMOVED, ChangeKind.CHANGED).mapNotNull { kind -> all.firstOrNull { it.kind == kind && it.key is RowColor } }
        val quiet = all.filter { it.kind?.quiet == true }.sortedByDescending { it.kind!!.rank }
        return strong + quiet + all.filter { it !in strong && it !in quiet }
    }

    /** The kind whose color [tag]'s entry shows, for the quiet labels (outline/41 R19). */
    private fun kindOf(tag: Tag): ChangeKind? = when (tag) {
        Tag.MOVED -> ChangeKind.MOVED
        Tag.USAGES_RENAMED, Tag.RENAMED -> ChangeKind.USAGES_RENAMED
        Tag.REWRITE_ONLY -> ChangeKind.REWRITE_ONLY
        Tag.COMMENT_ONLY -> ChangeKind.COMMENT_ONLY
        Tag.FORMATTING_ONLY -> ChangeKind.FORMATTING_ONLY
        else -> null
    }

    private fun fileOrder(settings: SmartDiffSettings): List<Entry> =
        Tag.entries.map { tag(it, settings) } +
            Entry(
                ReviewedLabel, listOf(RowLabel(REVIEWED_MARK, SimpleTextAttributes.GRAYED_ATTRIBUTES)),
                "You marked this change as reviewed, and its text has not changed since.", "Reviewed mark",
            ) +
            Entry(
                ReviewLaterLabel, listOf(RowLabel(REVIEW_LATER_LABEL, SimpleTextAttributes.REGULAR_ATTRIBUTES)),
                "You flagged this change to review later, and its text has not changed since.", "Review-later flag",
            ) +
            Entry(
                ChangedSinceReviewLabel, listOf(RowLabel(CHANGED_SINCE_REVIEW_LABEL, tagAttributes(Tag.CHANGED), separate = true)),
                "You reviewed this change, and its text has changed since, so it needs another look.", "Changed since review",
            ) +
            ROW_COLORS.map(::rowColor) +
            RelationshipKind.entries.map(::relationship) +
            Confidence.entries.map(::confidence)

    private fun tag(tag: Tag, settings: SmartDiffSettings): Entry {
        val (explanation, term) = when (tag) {
            Tag.ADDED -> "The declaration is only on the new side." to "Added"
            Tag.REMOVED -> "The declaration is only on the old side." to "Removed"
            Tag.UNCERTAIN -> "Which declaration of the other side this one belongs to is not clear, so no guess is made." to "Uncertain"
            Tag.RENAME_CANDIDATE -> "A removed and an added declaration with similar content, shown as one; the pairing may be wrong." to "Rename candidate"
            Tag.RENAMED -> "A rename candidate whose uses in the file follow the new name, which confirms the pairing." to "Renamed"
            Tag.MOVED -> "The declaration is in another container, or in another place among its siblings." to "Moved"
            Tag.CHANGED -> "The declaration's own source differs in more than formatting." to "Changed"
            Tag.FORMATTING_ONLY -> "Only whitespace the language ignores differs." to "Formatting-only"
            Tag.COMMENT_ONLY -> "Only comments differ, and possibly formatting." to "Comment-only"
            Tag.REWRITE_ONLY -> "Only rewrites named by the enabled rules differ, and possibly formatting." to "Rewrite-only"
            Tag.UNANALYZED -> "The source could not be parsed reliably, so its content was not classified." to "Unanalyzed"
            Tag.SIGNATURE_CHANGED -> "The declaration's signature differs, such as its parameters." to "Signature changed"
            Tag.USAGES_RENAMED -> "Only uses of a renamed declaration's name differ, following the rename." to "Usage"
        }
        val optIn = when (tag) {
            Tag.COMMENT_ONLY -> !settings.markCommentOnly
            Tag.REWRITE_ONLY -> !settings.markRewriteOnly
            else -> false
        }
        return Entry(tag, listOf(RowLabel(tag.text, tagAttributes(tag))), explanation, term, optIn, kindOf(tag))
    }

    private fun rowColor(type: ChangeType): Entry {
        val tag = type.tags.first()
        return Entry(
            RowColor(type), listOf(RowLabel("■ $COLOR_OF ${type.text.lowercase()}", tagAttributes(tag))),
            "The diff color of ${type.text.lowercase()} rows' labels and of their count in the summary.", "Change type",
            kind = when (type) {
                ChangeType.ADDED -> ChangeKind.ADDED
                ChangeType.REMOVED -> ChangeKind.REMOVED
                else -> ChangeKind.CHANGED
            },
        )
    }

    /** A relationship is drawn with the title its row would have. */
    private fun relationship(kind: RelationshipKind): Entry {
        val (explanation, term) = when (kind) {
            RelationshipKind.RENAME -> "A declaration whose name changed, with the uses that changed only to follow it." to "Rename candidate"
            RelationshipKind.MOVE -> "A declaration that is in another place." to "Moved"
            RelationshipKind.KIND_CHANGE -> "A declaration that became another kind, such as a trait turned into a class." to "Kind change"
            RelationshipKind.EXTRACT -> "A new declaration whose code came out of a changed one." to "Extraction"
            RelationshipKind.INLINE -> "A removed declaration whose code is now inside a changed one." to "Inlining"
            RelationshipKind.CODE_MOVE -> "Statements moved inside a declaration or to another one." to "Code move"
        }
        fun endpoint(kind: DeclarationKind, name: String) =
            listOf(RelationshipEndpoint(Subject.Declaration(kind, name, null), TextRange(0, 1)))
        val (old, new) = when (kind) {
            RelationshipKind.MOVE -> endpoint(DeclarationKind.METHOD, "a()") to endpoint(DeclarationKind.METHOD, "a()")
            RelationshipKind.KIND_CHANGE -> endpoint(DeclarationKind.TRAIT, "A") to endpoint(DeclarationKind.CLASS, "A")
            else -> endpoint(DeclarationKind.METHOD, "a()") to endpoint(DeclarationKind.METHOD, "b()")
        }
        val title = RefactoringsModel.title(Relationship(setOf(kind), old, new, Confidence.HIGH, emptyList()))
        return Entry(kind, listOf(RowLabel(title, SimpleTextAttributes.REGULAR_ATTRIBUTES)), explanation, term)
    }

    private fun confidence(confidence: Confidence): Entry = Entry(
        confidence, listOf(RowLabel(confidence.name.lowercase(), SimpleTextAttributes.GRAYED_ATTRIBUTES)),
        when (confidence) {
            Confidence.HIGH -> "The evidence for the relationship is strong; a row may leave this word out."
            Confidence.MEDIUM -> "The evidence for the relationship is weaker; its row starts with \"candidate\"."
            Confidence.LOW -> "The evidence for the relationship is weak; its row starts with \"possible\"."
        },
        "Confidence",
    )

    /**
     * The legend's content; [browse] opens the documentation (R8). While "Color changes by kind" is on, each kind's entry
     * starts with a swatch of its current line color, the quiet kinds follow "Can skim", and "Change colors…" opens the
     * colors (outline/41 R19).
     */
    fun panel(settings: SmartDiffSettings, browse: (String) -> Unit = { BrowserUtil.browse(it) }): JComponent {
        val grid = JPanel(GridBagLayout()).apply { border = JBUI.Borders.empty(8, 12) }
        val byKind = settings.colorChangesByKind
        val entries = entries(settings)
        var row = 0
        var skimShown = false
        for (entry in entries) {
            if (byKind && !skimShown && entry.kind?.quiet == true) {
                skimShown = true
                grid.add(JBLabel(CAN_SKIM).apply { font = JBFont.label().asBold() }, constraints(0, row++).apply { gridwidth = 2; insets = JBUI.insetsTop(6) })
            }
            val label = SimpleColoredComponent().apply {
                isOpaque = false
                val color = entry.kind?.takeIf { byKind }?.let { KindColors.line(it) }
                if (color != null) icon = Swatch(color)
                entry.fragments.forEach { append(it.text, it.attributes) }
                if (entry.optIn) append(" $OPT_IN", SimpleTextAttributes.GRAYED_ATTRIBUTES)
            }
            grid.add(label, constraints(0, row))
            grid.add(JBLabel(entry.explanation).apply { border = JBUI.Borders.emptyLeft(12) }, constraints(1, row))
            row++
        }
        if (byKind) {
            val colors = HyperlinkLabel(CHANGE_COLORS)
            colors.addHyperlinkListener { KindColors.opener(DataManager.getInstance().getDataContext(colors)) }
            grid.add(colors, constraints(0, row++).apply { gridwidth = 2; insets = JBUI.insetsTop(8) })
        }
        val link = HyperlinkLabel(DOCUMENTATION).apply { addHyperlinkListener { browse(DOCUMENTATION_URL) } }
        grid.add(link, constraints(0, row).apply { gridwidth = 2; insets = JBUI.insetsTop(if (byKind) 2 else 8) })
        return JPanel(BorderLayout()).apply { add(ScrollPaneFactory.createScrollPane(grid, true), BorderLayout.CENTER) }
    }

    private fun constraints(x: Int, y: Int) = GridBagConstraints().apply {
        gridx = x
        gridy = y
        weightx = if (x == 1) 1.0 else 0.0
        anchor = GridBagConstraints.LINE_START
        insets = JBUI.insets(1, 0)
    }

    /** The popup with the legend, which Esc and a click outside close (R3). */
    fun popup(settings: SmartDiffSettings, browse: (String) -> Unit = { BrowserUtil.browse(it) }): JBPopup {
        val content = panel(settings, browse)
        return JBPopupFactory.getInstance().createComponentPopupBuilder(content, content)
            .setTitle(TITLE)
            .setMovable(true)
            .setResizable(true)
            .setRequestFocus(true)
            .setCancelOnClickOutside(true)
            .setCancelKeyEnabled(true)
            .createPopup()
    }

    private const val COLOR_OF = "color of"
}

/**
 * A kind's swatch in the legend: its line color with a 1 px grey border at least 3:1 against the popup in light and dark
 * themes, so a faint color, such as formatting-only's light grey on a light popup, is still seen (outline/41 R19).
 */
internal class Swatch(val color: Color) : Icon {
    val border: Color get() = BORDER

    override fun paintIcon(c: Component?, g: Graphics, x: Int, y: Int) {
        val size = iconWidth
        g.color = color
        g.fillRect(x, y, size, size)
        g.color = border
        g.drawRect(x, y, size - 1, size - 1)
    }

    override fun getIconWidth(): Int = JBUI.scale(SIZE)

    override fun getIconHeight(): Int = JBUI.scale(SIZE)

    companion object {
        private const val SIZE = 10
        internal const val LIGHT_BORDER = 0x878787
        internal const val DARK_BORDER = 0x8c8f94
        private val BORDER = JBColor(Color(LIGHT_BORDER), Color(DARK_BORDER))
    }
}
