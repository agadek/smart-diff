package io.github.agadek.smartdiff.ui

import com.intellij.openapi.fileTypes.FileTypeManager

/** How SMART Diff tells a Markdown file by its name, for the Markdown Review notice and the tree's section counts. */
internal object MarkdownFiles {

    /** The IDE's Markdown language id and file type name (languages/14 R1). */
    const val MARKDOWN = "Markdown"

    private val EXTENSIONS = listOf(".md", ".markdown")

    /** Whether [name] ends in `.md` or `.markdown`, case ignored (languages/21 R1). */
    fun hasMarkdownExtension(name: String?): Boolean =
        name != null && EXTENSIONS.any { name.endsWith(it, ignoreCase = true) }

    /**
     * Whether a file named [name] is Markdown: its extension, or the file type the IDE maps the name to (languages/14
     * R2). The lookup is by name only, without reading the file, so it is cheap enough for a tree node.
     */
    fun isMarkdown(name: String): Boolean =
        hasMarkdownExtension(name) || FileTypeManager.getInstance().getFileTypeByFileName(name).name == MARKDOWN
}
