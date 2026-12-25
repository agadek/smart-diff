package io.github.agadek.smartdiff.ui.merge

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Computable
import com.intellij.openapi.vcs.FileStatus
import com.intellij.openapi.vcs.changes.ChangeListManager
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.openapi.vfs.VirtualFile

/**
 * Counts the conflicts left in the project's other files in conflict (merge/09-step-through-conflicts R7): the files the
 * VCS reports as merged with conflicts, the merged one left out, and in each the conflict blocks Git wrote into its text.
 */
internal object MergeOtherConflicts {

    private const val MARKER = "<<<<<<<"

    /** Counts on the calling thread, which must not be the EDT; null when the project's changes cannot be read. */
    fun count(project: Project, merged: VirtualFile?): OtherConflicts? = try {
        val files = ChangeListManager.getInstance(project).allChanges
            .filter { it.fileStatus == FileStatus.MERGED_WITH_CONFLICTS }
            .mapNotNull { it.virtualFile }
            .filter { it != merged && it.isValid && !it.fileType.isBinary }
            .distinct()
        val counts = files.map { blocks(text(it)) }.filter { it > 0 }
        OtherConflicts(counts.sum(), counts.size)
    } catch (e: RuntimeException) {
        if (e is com.intellij.openapi.progress.ProcessCanceledException) throw e
        null
    }

    /** The conflict blocks in [text]: its lines that start with the marker Git writes. */
    fun blocks(text: CharSequence): Int = text.lineSequence().count { it.startsWith(MARKER) }

    private fun text(file: VirtualFile): CharSequence = ApplicationManager.getApplication().runReadAction(Computable {
        FileDocumentManager.getInstance().getCachedDocument(file)?.immutableCharSequence ?: VfsUtilCore.loadText(file)
    })
}
