package io.github.agadek.smartdiff.ui.review

import com.intellij.openapi.editor.Editor
import com.intellij.openapi.extensions.ExtensionPointName
import com.intellij.openapi.util.text.HtmlBuilder
import com.intellij.openapi.util.text.HtmlChunk

/**
 * One review thread on an editor, as the GitHub or GitLab plugin knows it, shown or hidden (outline/29 R3 to R5, R9;
 * details §2). Plugin-neutral: a [ReviewThreadSource] fills it from the plugin's own view models.
 */
data class ReviewThreadInfo(
    /** The 0-based editor line of the thread's inlay. */
    val line: Int,
    val resolved: Boolean,
    /** The first comment's author, or null when the plugin gives none. */
    val author: String?,
    /** The first comment's first line, shortened (R9), or null when the text cannot be read. */
    val firstLine: String?,
    /** The published comments after the first, collapsed ones included (R5, R9). */
    val replies: Int,
    /** Whether the plugin shows the thread in the editor, or why not (outline/64 R12, R24; details §2). */
    val visibility: ReviewThreadVisibility = ReviewThreadVisibility.SHOWN,
    /** Whether the plugin lets the user resolve or reopen the thread now: allowed and not busy (outline/64 R7). */
    val canChangeState: Boolean = false,
    /** Whether the plugin lets the user reply to the thread (outline/64 R11). */
    val canReply: Boolean = false,
    /** What resolves, shows and starts a reply, or null when the plugin's writing members are missing (outline/64 R19). */
    val handle: ReviewThreadHandle? = null,
)

/** Whether the plugin shows a thread in its editor (outline/64 details §1, §2). */
enum class ReviewThreadVisibility {
    SHOWN,

    /** Hidden with the gutter icon or "Show Review Threads": showing it again shows it. */
    HIDDEN_BY_TOGGLE,

    /** Hidden by the plugin's own view options, such as resolved threads while it shows only unresolved ones (R24). */
    HIDDEN_BY_VIEW,
}

/**
 * The writes one thread allows, through the plugin's own view model and inlay (outline/64 R8, R12; details §2, ADR 0019).
 * A handle equals another only for the same view model, so a poll that reads the same threads stays equal.
 */
interface ReviewThreadHandle {
    /** Resolves an unresolved thread or reopens a resolved one, as the plugin's own button does (R8). */
    fun changeResolvedState()

    /** Shows the thread when it was hidden with its gutter icon, and tells whether the plugin now shows it (R12, R24). */
    fun show(): Boolean

    /** Opens the plugin's own reply editor on the thread, which asks for the focus (R12, R13). */
    fun startReply()
}

/**
 * Reads the review threads of one plugin from an editor (outline/29 details §2, ADR 0018). One implementation each is
 * registered in `smartdiff-github.xml` and `smartdiff-gitlab.xml`, so the plugins' classes are loaded only with the
 * plugin (R24).
 */
interface ReviewThreadSource {
    /**
     * The threads on [editor], or null when its review model is not this source's plugin's or the plugin's thread
     * classes are missing or changed (R22). It only reads: it never resolves, replies or posts (R21).
     */
    fun threads(editor: Editor): List<ReviewThreadInfo>?

    companion object {
        val EP_NAME: ExtensionPointName<ReviewThreadSource> = ExtensionPointName.create("io.github.agadek.smartdiff.reviewThreadSource")
    }
}

/** Asks each registered [ReviewThreadSource] for an editor's threads, and takes the first answer (outline/29 details §2). */
internal object ReviewThreadsAdapter {

    /** The threads on [editor], or null without thread details, when the outline falls back to outline/28 (R22). */
    fun threads(editor: Editor): List<ReviewThreadInfo>? {
        if (!ReviewCommentsAdapter.reviewPluginEnabled()) return null
        return ReviewThreadSource.EP_NAME.extensionList.firstNotNullOfOrNull { it.threads(editor) }
    }
}

/** The first line of a thread's first comment, as the preview shows it (outline/29 R9; details §3). Pure. */
internal object ReviewThreadText {

    /** The longest first line, in characters, `…` included (R9). */
    const val MAX_LENGTH = 80

    private val BLOCK_TAG = Regex("<\\s*/?\\s*(p|br|li|pre|div|h[1-6]|blockquote|ul|ol|tr)\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val TAG = Regex("<[^>]*>")
    private val ENTITY = Regex("&(#[0-9]+|#[xX][0-9a-fA-F]+|[a-zA-Z]+);")
    private val NAMED = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ")

    /** The first line of the GitHub plugin's HTML comment body: block-level tags break lines, other tags are dropped. */
    fun fromHtml(html: String): String? = fromText(decode(TAG.replace(BLOCK_TAG.replace(html, "\n"), "")))

    /** The first line of the GitLab plugin's Markdown comment body, as it is. */
    fun fromMarkdown(markdown: String): String? = fromText(markdown)

    /** The first non-blank line of [text], trimmed and cut to [MAX_LENGTH] characters with `…`. */
    fun fromText(text: String): String? {
        val line = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return null
        return if (line.length <= MAX_LENGTH) line else line.take(MAX_LENGTH - 1).trimEnd() + "…"
    }

    private fun decode(text: String): String = ENTITY.replace(text) { match ->
        val name = match.groupValues[1]
        when {
            name.startsWith("#x") || name.startsWith("#X") -> name.substring(2).toIntOrNull(16)?.let(::codePoint)
            name.startsWith("#") -> name.substring(1).toIntOrNull()?.let(::codePoint)
            else -> NAMED[name]
        } ?: match.value
    }

    private fun codePoint(code: Int): String? = if (Character.isValidCodePoint(code)) String(Character.toChars(code)) else null
}

/** What a comment mark's tooltip and the row's accessible name say about the row's threads (outline/29 R8 to R10; details §5). Pure. */
internal object ReviewThreadPreview {

    /** The most threads the tooltip lists before `+N more` (R10). */
    const val MAX_THREADS = 5

    /** The first line: `N review threads, K unresolved`, `N review threads, all resolved`, or the one-thread forms (R8). */
    fun header(total: Int, unresolved: Int): String = when {
        total == 1 -> if (unresolved > 0) "1 review thread, unresolved" else "1 review thread, resolved"
        unresolved == 0 -> "$total review threads, all resolved"
        else -> "$total review threads, $unresolved unresolved"
    }

    /** One listed thread: `author: first line`, then its grey notes, `resolved` and `+N replies` when they apply (R9). */
    data class Line(val text: String, val notes: List<String>)

    /** The threads in the tooltip's order, unresolved first and then by line (R9). */
    fun ordered(threads: List<ReviewThreadInfo>): List<ReviewThreadInfo> =
        threads.sortedWith(compareBy<ReviewThreadInfo> { it.resolved }.thenBy { it.line })

    /** The listed lines: at most [MAX_THREADS] threads, then `+N more` (R9, R10). */
    fun lines(threads: List<ReviewThreadInfo>): List<Line> {
        val ordered = ordered(threads)
        val shown = ordered.take(MAX_THREADS).map { thread ->
            val text = listOfNotNull(thread.author, thread.firstLine).joinToString(": ").ifEmpty { "Review thread" }
            Line(text, listOfNotNull(if (thread.resolved) "resolved" else null, if (thread.replies > 0) "+${thread.replies} replies" else null))
        }
        val more = ordered.size - shown.size
        return if (more > 0) shown + Line("+$more more", emptyList()) else shown
    }

    /** The tooltip as HTML, every text escaped, with the notes in [greyHex], such as `808080` (R8 to R10). */
    fun html(threads: List<ReviewThreadInfo>, greyHex: String): String {
        val builder = HtmlBuilder().append(header(threads.size, threads.count { !it.resolved }))
        for (line in lines(threads)) {
            builder.br().append(line.text)
            if (line.notes.isNotEmpty()) {
                builder.append(HtmlChunk.span("color:#$greyHex").addText(line.notes.joinToString("") { " · $it" }))
            }
        }
        return builder.wrapWithHtmlBody().toString()
    }
}
