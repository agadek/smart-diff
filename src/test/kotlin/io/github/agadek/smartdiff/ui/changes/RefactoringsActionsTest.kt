package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.openapi.command.CommandEvent
import com.intellij.openapi.command.CommandListener
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.vcs.changes.Change
import com.intellij.testFramework.TestActionEvent
import com.intellij.testFramework.fixtures.BasePlatformTestCase

/** Registration of Copy and Insert Refactorings and the commit message edit (changes-tree/11). */
class RefactoringsActionsTest : BasePlatformTestCase() {

    // changes-tree/11 R1
    fun `test R1 Copy Refactorings follows Copy Structural Summary in the shared menu group`() {
        val manager = ActionManager.getInstance()
        val group = manager.getAction(CopySummaryMenus.GROUP_ID) as DefaultActionGroup
        val ids = group.childActionsOrStubs.mapNotNull { manager.getId(it) }
        val copy = ids.indexOf("SmartDiff.ChangesTree.CopyStructuralSummary")
        assertTrue(copy >= 0)
        assertEquals("SmartDiff.ChangesTree.CopyRefactorings", ids[copy + 1])
        assertTrue(manager.getAction("SmartDiff.ChangesTree.CopyRefactorings") is CopyRefactoringsAction)
    }

    // changes-tree/11 R3, R4
    fun `test R3 R4 Insert Refactorings is in the commit message toolbar and hidden outside a commit`() {
        val manager = ActionManager.getInstance()
        val action = manager.getAction("SmartDiff.Commit.InsertRefactorings") as InsertRefactoringsAction
        val toolbar = manager.getAction("Vcs.MessageActionGroup") as DefaultActionGroup
        val toolbarIds = toolbar.childActionsOrStubs.map { manager.getId(it) }
        assertTrue("toolbar has $toolbarIds", "SmartDiff.Commit.InsertRefactorings" in toolbarIds)
        val event = TestActionEvent.createTestEvent(action, SimpleDataContext.getProjectContext(project))
        action.update(event)
        assertFalse(event.presentation.isEnabledAndVisible)
        val document = EditorFactory.getInstance().createDocument("Fix")
        val onlyDocument = TestActionEvent.createTestEvent(
            action,
            SimpleDataContext.builder().add(CommonDataKeys.PROJECT, project).add(CommitMessageData.MESSAGE_DOCUMENT, document).build(),
        )
        action.update(onlyDocument)
        assertFalse("no commit workflow, no action", onlyDocument.presentation.isEnabledAndVisible)
    }

    fun `test outline 34 R4 Insert Refactorings has the plugin's own icon`() {
        // outline/34-consistent-action-names R4; changes-tree/11 R3
        val action = ActionManager.getInstance().getAction("SmartDiff.Commit.InsertRefactorings")
        val icon = action.templatePresentation.icon
        assertNotNull(icon)
        assertNotSame("not the platform's generic list icon", com.intellij.icons.AllIcons.Actions.ListFiles, icon)
        assertNotNull(javaClass.getResource("/icons/insertRefactorings.svg"))
        assertNotNull(javaClass.getResource("/icons/insertRefactorings_dark.svg"))
    }

    // changes-tree/11 R3, R4: the keys keep the platform's names, and the included changes come from the public method.
    fun `test R3 R4 the commit message data reads the platform keys and the included changes`() {
        assertEquals("Vcs.CommitWorkflowUI", CommitMessageData.WORKFLOW_UI.name)
        assertEquals("COMMIT_MESSAGE_DOCUMENT", CommitMessageData.MESSAGE_DOCUMENT.name)
        assertEquals(emptyList<Change>(), CommitMessageData.includedChanges(FakeWorkflowUi()))
        assertNull(CommitMessageData.includedChanges(Any()))
    }

    // changes-tree/11 R23, R24
    fun `test R23 R24 the list is appended in one command and an empty message gets the list alone`() {
        val list = "- Rename `a` to `b` in `A.java`"
        var commands = 0
        com.intellij.openapi.application.ApplicationManager.getApplication().messageBus.connect(testRootDisposable).subscribe(
            CommandListener.TOPIC,
            object : CommandListener {
                override fun commandFinished(event: CommandEvent) {
                    commands++
                }
            },
        )
        val document = EditorFactory.getInstance().createDocument("Fix order lookup\n")
        RefactoringsCopy.insert(project, document, list)
        assertEquals("Fix order lookup\n\n$list", document.text)
        assertEquals(1, commands)

        val empty = EditorFactory.getInstance().createDocument("")
        RefactoringsCopy.insert(project, empty, list)
        assertEquals(list, empty.text)
    }

    /** A balloon stand-in: what it said, its undo, and whether it was hidden. */
    private class Said(val text: String, val undo: (() -> Unit)?) {
        var hidden = false
    }

    private fun finish(message: String, list: String, bullets: Int, readOnly: Boolean = false): Pair<Document, Said> {
        val oldShower = InsertRefactoringsBalloon.shower
        val oldStatus = StructuralSummaryCopy.statusWriter
        var status = ""
        lateinit var said: Said
        try {
            StructuralSummaryCopy.statusWriter = { _, text -> status = text }
            InsertRefactoringsBalloon.shower = { _, _, _, text, undo ->
                Said(text, undo).also { said = it }.let { Disposable { it.hidden = true } }
            }
            val document = EditorFactory.getInstance().createDocument(message)
            document.setReadOnly(readOnly)
            val result = RefactoringsCopy.Result(RefactoringsMarkdown.Output(list, bullets, 0), 0)
            InsertRefactoringsAction().finish(project, document, null, result)
            assertEquals("the balloon and the status bar say the same", status, said.text)
            return document to said
        } finally {
            InsertRefactoringsBalloon.shower = oldShower
            StructuralSummaryCopy.statusWriter = oldStatus
        }
    }

    // changes-tree/11 R28
    fun `test R28 the balloon's Undo gives the message back`() {
        val list = "- Rename `a` to `b` in `A.java`"
        val (document, said) = finish("Fix order lookup\n", list, 1)
        assertEquals("Fix order lookup\n\n$list", document.text)
        assertEquals("Refactorings inserted (1)", said.text)
        assertFalse(said.hidden)
        said.undo!!()
        assertEquals("Fix order lookup\n", document.text)
        assertTrue("nothing is left to undo", said.hidden)
    }

    // changes-tree/11 R28
    fun `test R28 an edit ends the offer to undo and is never lost`() {
        val list = "- Rename `a` to `b` in `A.java`"
        val (document, said) = finish("", list, 1)
        WriteCommandAction.runWriteCommandAction(project) { document.insertString(0, "Tidy up\n\n") }
        assertTrue("the balloon goes", said.hidden)
        said.undo!!()
        assertEquals("Tidy up\n\n$list", document.text)
    }

    // changes-tree/11 R25, R29
    fun `test R25 R29 no refactorings are said without an Undo`() {
        val (document, said) = finish("Fix order lookup", "", 0)
        assertEquals("Fix order lookup", document.text)
        assertEquals("No refactorings found", said.text)
        assertNull(said.undo)
    }

    // changes-tree/11 R29
    fun `test R29 a read-only commit message is said to be why nothing was inserted`() {
        val (document, said) = finish("Fix order lookup", "- Rename `a` to `b` in `A.java`", 1, readOnly = true)
        assertEquals("Fix order lookup", document.text)
        assertEquals("Refactorings not inserted: the commit message is read-only", said.text)
        assertNull(said.undo)

        val (_, none) = finish("Fix order lookup", "", 0, readOnly = true)
        assertEquals("No refactorings found", none.text)
    }
}

/** Stands in for the platform's commit workflow UI, which has a public `getIncludedChanges()`. */
class FakeWorkflowUi {
    fun getIncludedChanges(): List<Change> = emptyList()
}
