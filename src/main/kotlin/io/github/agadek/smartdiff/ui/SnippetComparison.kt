package io.github.agadek.smartdiff.ui

import com.intellij.diff.contents.DocumentContent
import com.intellij.diff.util.DiffUserDataKeysEx
import com.intellij.openapi.util.Key
import com.intellij.openapi.vcs.changes.Change
import io.github.agadek.smartdiff.ui.changes.ChangesDiff

/**
 * Whether a two-sided diff compares two pieces of code rather than two versions of one file (outline/63 R1, R5), such as
 * a selection against the clipboard or Compare Files.
 */
internal object SnippetComparison {

    /** The file name the platform gives the clipboard's side of Compare with Clipboard. */
    private const val CLIPBOARD_FILE_NAME = "Clipboard.txt"

    /**
     * A diff of [change] or of a pull request, a side that is a version control revision (Compare with Revision or
     * Branch), and two sides of one file that is not the clipboard's (Local History) are versions of one file.
     */
    fun of(old: DocumentContent, new: DocumentContent, change: Change?, pullRequest: Boolean): Boolean {
        if (change != null || pullRequest) return false
        val revision = revisionInfo
        if (revision != null && (old.getUserData(revision) != null || new.getUserData(revision) != null)) return false
        val file = old.highlightFile
        return file == null || file != new.highlightFile || isClipboard(old) || isClipboard(new)
    }

    private fun isClipboard(content: DocumentContent) = content.getUserData(DiffUserDataKeysEx.FILE_NAME) == CLIPBOARD_FILE_NAME

    /**
     * `DiffVcsDataKeys.REVISION_INFO`, which the platform puts on a revision's content. It lives in a VCS module the
     * plugin does not compile against, as `ChangeDiffRequestProducer.CHANGE_KEY` does, so it is read by reflection; null
     * when it cannot be found, and then only the other rules apply.
     */
    internal val revisionInfo: Key<Any>? by lazy {
        ChangesDiff.classLoaders().firstNotNullOfOrNull { loader ->
            try {
                @Suppress("UNCHECKED_CAST")
                Class.forName(VCS_DATA_KEYS, false, loader).getField("REVISION_INFO").get(null) as? Key<Any>
            } catch (e: Exception) {
                null
            } catch (e: LinkageError) {
                null
            }
        }
    }

    private const val VCS_DATA_KEYS = "com.intellij.diff.DiffVcsDataKeys"
}
