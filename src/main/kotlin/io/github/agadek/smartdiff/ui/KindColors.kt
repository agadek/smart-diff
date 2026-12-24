package io.github.agadek.smartdiff.ui

import com.intellij.application.options.colors.ColorAndFontOptions
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.diff.DiffColors
import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.openapi.editor.colors.EditorColorsScheme
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.fileTypes.PlainSyntaxHighlighter
import com.intellij.openapi.fileTypes.SyntaxHighlighter
import com.intellij.openapi.options.colors.AttributesDescriptor
import com.intellij.openapi.options.colors.ColorDescriptor
import com.intellij.openapi.options.colors.ColorSettingsPage
import java.awt.Color
import javax.swing.Icon

/**
 * The color keys of the change kinds, one per [ChangeKind], of which only the background is read (outline/41 R14).
 * A scheme without its own value falls back to the diff's own colors, as High contrast does by default (R17).
 */
object KindColors {

    /** The name of the Color Scheme page (R14), which "Change Colors…" opens (R3, R18, R19). */
    const val PAGE = "SMART Diff"

    /** The group of the eight keys on the page (R14). */
    const val GROUP = "Diff by kind of change"

    private val keys: Map<ChangeKind, TextAttributesKey> = ChangeKind.entries.associateWith { kind ->
        TextAttributesKey.createTextAttributesKey(
            "SMARTDIFF_KIND_" + kind.name,
            when (kind) {
                ChangeKind.ADDED -> DiffColors.DIFF_INSERTED
                ChangeKind.REMOVED -> DiffColors.DIFF_DELETED
                else -> DiffColors.DIFF_MODIFIED
            },
        )
    }

    fun key(kind: ChangeKind): TextAttributesKey = keys.getValue(kind)

    /** The key's name on the page, the kind's label in sentence case, such as "Usages renamed" (R14, R27). */
    fun displayName(kind: ChangeKind): String = kind.label.replaceFirstChar { it.uppercaseChar() }

    /** The line color of [kind] in [scheme], or null when the scheme has none. */
    fun line(kind: ChangeKind, scheme: EditorColorsScheme = EditorColorsManager.getInstance().globalScheme): Color? =
        scheme.getAttributes(key(kind))?.backgroundColor

    /** The line color of [kind] in [scheme], or the diff's own color when the scheme has none (outline/41 R9, R17). */
    fun fill(kind: ChangeKind, scheme: EditorColorsScheme = EditorColorsManager.getInstance().globalScheme): Color =
        line(kind, scheme) ?: KindDiffType.base(kind).getColor(null)

    /**
     * Opens Settings | Editor | Color Scheme | SMART Diff from [context], in the open settings dialog when there is one;
     * replaced in tests so no dialog is shown (R3, R18, R19).
     */
    internal var opener: (DataContext) -> Unit = { context -> ColorAndFontOptions.selectOrEditColor(context, null, PAGE) }
}

/**
 * Settings | Editor | Color Scheme | SMART Diff: the eight colors of the change kinds, those of the labels and markers
 * (outline/51 R8), and a preview of each (R14, R15).
 */
class SmartDiffColorSettingsPage : ColorSettingsPage {

    override fun getDisplayName(): String = KindColors.PAGE

    override fun getIcon(): Icon? = null

    override fun getHighlighter(): SyntaxHighlighter = PlainSyntaxHighlighter()

    override fun getAttributeDescriptors(): Array<AttributesDescriptor> = (
        ChangeKind.entries.map { AttributesDescriptor("${KindColors.GROUP}//${KindColors.displayName(it)}", KindColors.key(it)) } +
            MarkerColors.PAGE_KEYS.map { (name, key) -> AttributesDescriptor("${MarkerColors.GROUP}//$name", key) }
        ).toTypedArray()

    override fun getColorDescriptors(): Array<ColorDescriptor> = ColorDescriptor.EMPTY_ARRAY

    override fun getAdditionalHighlightingTagToDescriptorMap(): Map<String, TextAttributesKey> =
        ChangeKind.entries.associate { tag(it) to KindColors.key(it) } + MarkerColors.PAGE_KEYS.associate { (_, key) -> tag(key) to key }

    override fun getDemoText(): String = DEMO

    companion object {
        internal fun tag(kind: ChangeKind): String = kind.name.lowercase()

        /** The preview tag of a label's or marker's key. */
        internal fun tag(key: TextAttributesKey): String = key.externalName.removePrefix("SMARTDIFF_").lowercase()

        private fun wrap(key: TextAttributesKey, text: String) = "<${tag(key)}>$text</${tag(key)}>"

        private fun wrap(kind: ChangeKind, text: String) = "<${tag(kind)}>$text</${tag(kind)}>"

        /** A short class with one change of each kind and one use of each label or marker, each in its color (R15; outline/51 R8). */
        internal val DEMO: String = """
            |class Cart {
            |${wrap(ChangeKind.CHANGED, "    int total() { return items.sum() + shipping; }  // changed")}
            |${wrap(ChangeKind.ADDED, "    boolean isEmpty() { return items.isEmpty(); }  // added")}
            |${wrap(ChangeKind.REMOVED, "    void clear() { items = List.of(); }  // removed")}
            |${wrap(ChangeKind.MOVED, "    String name() { return name; }  // moved")}
            |${wrap(ChangeKind.COMMENT_ONLY, "    /** The items, in the order they were added. */  // comment-only")}
            |${wrap(ChangeKind.REWRITE_ONLY, "    var count = items.size();  // rewrite-only")}
            |${wrap(ChangeKind.FORMATTING_ONLY, "    void  reset( ) { }  // formatting-only")}
            |${wrap(ChangeKind.USAGES_RENAMED, "    int weight() { return totalWeight(items); }  // usages renamed")}
            |}
            |
            |int price() { … }  ${wrap(MarkerColors.RELATED, "extracted from total")}  ${wrap(MarkerColors.BADGE, "3")}
            |${wrap(MarkerColors.FRAME, "int selected() { … }")}
            |${wrap(MarkerColors.REVIEWED, "int reviewed() { … }")}
            |int again() { … }  ${wrap(MarkerColors.CHANGED_SINCE_REVIEW, "▲ changed since review")}
            |${(0 until MarkerColors.USAGES).joinToString(" ") { wrap(MarkerColors.usage(it), "renamed${it + 1}") }}
        """.trimMargin()
    }
}
