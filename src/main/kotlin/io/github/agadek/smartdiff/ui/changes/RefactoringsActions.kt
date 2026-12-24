package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.DataKey
import com.intellij.openapi.actionSystem.PlatformDataKeys
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.event.DocumentEvent
import com.intellij.openapi.editor.event.DocumentListener
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.MessageType
import com.intellij.openapi.ui.popup.Balloon
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vcs.changes.Change
import com.intellij.ui.awt.RelativePoint
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import java.awt.Component
import java.awt.Point
import javax.swing.JTree
import javax.swing.event.HyperlinkEvent

/** Collection, status text and commit message editing of Copy and Insert Refactorings (changes-tree/11). */
internal object RefactoringsCopy {

    /** Said in place of the count when the commit message cannot be edited (R29). */
    const val READ_ONLY = "Refactorings not inserted: the commit message is read-only"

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

    /**
     * Takes an insertion back while the commit message is still [after], its text right after it: the message becomes
     * [before] again, as one undoable command (R28). Returns whether it did.
     */
    fun undoInsert(project: Project, document: Document, before: String, after: String): Boolean {
        if (!document.isWritable || document.text != after) return false
        WriteCommandAction.runWriteCommandAction(project, "Undo Insert Refactorings", null, { document.setText(before) })
        return true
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

/** The balloon that says what Insert Refactorings did, above the commit message (changes-tree/11 R28, R29). */
internal object InsertRefactoringsBalloon {

    const val UNDO = "Undo"
    private const val FADE_MILLIS = 15_000L

    /**
     * Test seam: shows a balloon with [text], and an Undo link when there is something to undo, and returns it,
     * so that disposing it hides it; null when no commit message editor is showing.
     */
    internal var shower: (Project, Document, Component?, String, (() -> Unit)?) -> Disposable? = ::showBalloon

    /** Says [text]; with [undo], a link that runs it, until the commit message changes again. */
    fun show(project: Project, document: Document, context: Component?, text: String, undo: (() -> Unit)?) {
        val balloon = shower(project, document, context, text, undo) ?: return
        if (undo == null) return
        // An edit makes the link's promise false, so the balloon goes with it, and the listener with the balloon.
        document.addDocumentListener(object : DocumentListener {
            override fun documentChanged(event: DocumentEvent) = Disposer.dispose(balloon)
        }, balloon)
    }

    private fun showBalloon(project: Project, document: Document, context: Component?, text: String, undo: (() -> Unit)?): Disposable? {
        val editor = EditorFactory.getInstance().getEditors(document, project).firstOrNull { it.component.isShowing }?.component
        val target = editor ?: context?.takeIf { it.isShowing } ?: return null
        val html = if (undo == null) "$text." else "$text. <a href=\"undo\">$UNDO</a>"
        var balloon: Balloon? = null
        val shown = JBPopupFactory.getInstance().createHtmlTextBalloonBuilder(html, MessageType.INFO) { event ->
            if (event.eventType == HyperlinkEvent.EventType.ACTIVATED) {
                balloon?.hide()
                undo?.invoke()
            }
        }.setFadeoutTime(FADE_MILLIS).createBalloon()
        balloon = shown
        shown.show(RelativePoint(target, Point(target.width / 2, 0)), Balloon.Position.above)
        return shown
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
        val context = e.getData(PlatformDataKeys.CONTEXT_COMPONENT)
        val changes = sorted(project, included).take(SummaryMarkdown.MAX_FILES)
        RefactoringsCopy.run(project, "Collecting Refactorings", { cancellation ->
            val summaries = ChangesSummaryService.getInstance(project).awaitSummaries(changes, cancellation)
            RefactoringsCopy.format(changes.map { StructuralSummaryCopy.path(project, it) }, summaries, cancellation = cancellation)
        }) { result ->
            finish(project, document, context, result)
        }
    }

    /** Inserts the list and says so in the status bar and in a balloon that can take it back (R22, R25, R28, R29). */
    internal fun finish(project: Project, document: Document, context: Component?, result: RefactoringsCopy.Result) {
        val before = document.text
        val found = result.output.text.isNotEmpty()
        val inserts = found && document.isWritable
        if (inserts) RefactoringsCopy.insert(project, document, result.output.text)
        val after = document.text
        val status = if (found && !inserts) RefactoringsCopy.READ_ONLY else RefactoringsCopy.status("inserted", result)
        StructuralSummaryCopy.statusWriter(project, status)
        val undo: (() -> Unit)? = if (inserts) ({ RefactoringsCopy.undoInsert(project, document, before, after) }) else null
        InsertRefactoringsBalloon.show(project, document, context, status, undo)
    }

    /** The included changes in path order (R15). */
    private fun sorted(project: Project, changes: Collection<Change>): List<Change> =
        changes.sortedBy { StructuralSummaryCopy.path(project, it) }
}
