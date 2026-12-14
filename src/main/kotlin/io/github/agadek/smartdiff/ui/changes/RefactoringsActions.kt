package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.DataKey
import com.intellij.openapi.actionSystem.PlatformDataKeys
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.openapi.editor.Document
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.vcs.changes.Change
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import javax.swing.JTree

/** Collection, status text and commit message editing of Copy and Insert Refactorings (changes-tree/11). */
internal object RefactoringsCopy {

    /** The formatted list and how many listed files were left out because they were not analyzed (R18, R26). */
    class Result(val output: RefactoringsMarkdown.Output, val notAnalyzed: Int)

    /**
     * Formats the refactorings of the files at [paths] from their [summaries], in that order (R5, R15). A file with no
     * summary has no engine and is skipped silently; a generated, failed, timed-out or too-large file adds no bullet
     * and is counted (R18, R26).
     */
    fun format(
        paths: List<String>,
        summaries: List<FileSummary?>,
        crossFile: Boolean = SmartDiffSettings.getInstance().linkCrossFileMoves,
        cancellation: Cancellation = Cancellation.NONE,
    ): Result {
        val entries = mutableListOf<RefactoringsMarkdown.FileEntry>()
        var notAnalyzed = 0
        for ((path, summary) in paths.zip(summaries).take(SummaryMarkdown.MAX_FILES)) {
            when {
                summary == null -> {}
                !summary.analyzed -> notAnalyzed++
                else -> entries += RefactoringsMarkdown.FileEntry(path, summary.relationships, summary.candidates)
            }
        }
        return Result(RefactoringsMarkdown.format(entries, crossFile, cancellation), notAnalyzed)
    }

    /** `Refactorings copied (4)`, `No refactorings found`, with `, 2 files not analyzed` when any were (R22, R25, R26). */
    fun status(verb: String, result: Result): String {
        val count = result.output.bullets + result.output.omittedBullets
        val head = if (count == 0) "No refactorings found" else "Refactorings $verb ($count)"
        val tail = when (result.notAnalyzed) {
            0 -> ""
            1 -> ", 1 file not analyzed"
            else -> ", ${result.notAnalyzed} files not analyzed"
        }
        return head + tail
    }

    /**
     * The commit message with [list] after its last line and one blank line between them, its trailing white space
     * otherwise kept; an empty or blank message becomes the list alone (R23, R24).
     */
    fun appended(message: String, list: String): String {
        if (message.isBlank()) return list
        val tail = message.substring(message.trimEnd().length)
        val breaks = tail.count { it == '\n' }
        // A line that only has spaces counts as blank; the list starts on a line of its own.
        val lineEnd = if (message.endsWith('\n')) "" else "\n"
        return message + when (breaks) {
            0 -> "\n\n"
            1 -> lineEnd + if (lineEnd.isEmpty()) "\n" else ""
            else -> lineEnd
        } + list
    }

    /** Appends [list] to [document]'s text as one undoable command, changing nothing before it (R23, R24). */
    fun insert(project: Project, document: Document, list: String) {
        WriteCommandAction.runWriteCommandAction(project, "Insert Refactorings", null, {
            val text = document.text
            if (text.isBlank()) document.setText(list)
            else document.insertString(text.length, appended(text, list).substring(text.length))
        })
    }

    /** Runs [collect] under cancellable background progress and hands its result to [done] on the UI thread (R21). */
    fun run(project: Project, title: String, collect: (Cancellation) -> Result, done: (Result) -> Unit) {
        var result: Result? = null
        ProgressManager.getInstance().run(object : Task.Backgroundable(project, title, true) {
            override fun run(indicator: ProgressIndicator) {
                result = collect(Cancellation { indicator.checkCanceled() })
            }

            override fun onSuccess() {
                result?.let(done)
            }
        })
    }
}

/** Copy the selected files' refactorings as a Markdown list (changes-tree/11 R1, R2, R22). */
class CopyRefactoringsAction : DumbAwareAction(
    "Copy Refactorings",
    "Copy the refactorings of the selected files as a Markdown list",
    null,
) {
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.EDT

    override fun update(e: AnActionEvent) {
        val tree = e.getData(PlatformDataKeys.CONTEXT_COMPONENT) as? JTree
        e.presentation.isEnabledAndVisible = e.project != null && StructuralSummaryCopy.hasSelectedFile(tree)
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val tree = e.getData(PlatformDataKeys.CONTEXT_COMPONENT) as? JTree ?: return
        val selected = StructuralSummaryCopy.selectedFiles(tree)
        if (selected.isEmpty()) return
        RefactoringsCopy.run(project, "Copying Refactorings", { cancellation ->
            val summaries = StructuralSummaryCopy.summaries(project, tree, selected, cancellation)
            RefactoringsCopy.format(selected.map { StructuralSummaryCopy.path(project, it.change) }, summaries, cancellation = cancellation)
        }) { result ->
            // R25: an empty list leaves the clipboard as it was.
            if (result.output.text.isNotEmpty()) StructuralSummaryCopy.clipboardWriter(result.output.text)
            StructuralSummaryCopy.statusWriter(project, RefactoringsCopy.status("copied", result))
        }
    }
}

/**
 * The commit workflow's data, read without the platform's `VcsDataKeys` and `CommitWorkflowUi`: in 2026.3 they are in the
 * `intellij.platform.vcs` content module, which the `com.intellij.modules.vcs` dependency does not resolve for Plugin
 * Verifier. The keys are taken by the names `VcsDataKeys` gives them, and the public `getIncludedChanges` is called by
 * reflection (changes-tree/11 details, Platform APIs).
 */
internal object CommitMessageData {
    val WORKFLOW_UI: DataKey<Any> = DataKey.create("Vcs.CommitWorkflowUI")
    val MESSAGE_DOCUMENT: DataKey<Document> = DataKey.create("COMMIT_MESSAGE_DOCUMENT")

    @Volatile
    private var warned = false

    /** The changes included for commit in [ui], or null when it has no public `getIncludedChanges()`. */
    fun includedChanges(ui: Any): List<Change>? = try {
        val method = ui.javaClass.getMethod("getIncludedChanges")
        method.trySetAccessible()
        (method.invoke(ui) as? Collection<*>)?.filterIsInstance<Change>()
    } catch (e: ReflectiveOperationException) {
        if (!warned) {
            warned = true
            thisLogger().warn("The commit workflow has no getIncludedChanges(); Insert Refactorings stays hidden", e)
        }
        null
    }
}

/** Append the refactorings of the changes included for commit to the commit message (changes-tree/11 R3, R4, R23). */
class InsertRefactoringsAction : DumbAwareAction(
    "Insert Refactorings",
    "Add the refactorings of the changes included for commit to the end of the commit message",
    null,
) {
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.EDT

    override fun update(e: AnActionEvent) {
        val included = e.getData(CommitMessageData.WORKFLOW_UI)?.let(CommitMessageData::includedChanges)
        val document = e.getData(CommitMessageData.MESSAGE_DOCUMENT)
        e.presentation.isVisible = e.project != null && included != null && document != null
        e.presentation.isEnabled = e.presentation.isVisible && document!!.isWritable && included!!.isNotEmpty()
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val document = e.getData(CommitMessageData.MESSAGE_DOCUMENT) ?: return
        val included = e.getData(CommitMessageData.WORKFLOW_UI)?.let(CommitMessageData::includedChanges).orEmpty()
        if (included.isEmpty()) return
        val changes = sorted(project, included).take(SummaryMarkdown.MAX_FILES)
        RefactoringsCopy.run(project, "Collecting Refactorings", { cancellation ->
            val summaries = ChangesSummaryService.getInstance(project).awaitSummaries(changes, cancellation)
            RefactoringsCopy.format(changes.map { StructuralSummaryCopy.path(project, it) }, summaries, cancellation = cancellation)
        }) { result ->
            if (result.output.text.isNotEmpty() && document.isWritable) RefactoringsCopy.insert(project, document, result.output.text)
            StructuralSummaryCopy.statusWriter(project, RefactoringsCopy.status("inserted", result))
        }
    }

    /** The included changes in path order (R15). */
    private fun sorted(project: Project, changes: Collection<Change>): List<Change> =
        changes.sortedBy { StructuralSummaryCopy.path(project, it) }
}
