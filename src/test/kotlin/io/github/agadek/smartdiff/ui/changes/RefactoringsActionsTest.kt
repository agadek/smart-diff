package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.openapi.command.CommandEvent
import com.intellij.openapi.command.CommandListener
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

    // changes-tree/11 R3, R4: the keys keep the platform's names, and the included changes come from the public method.
    fun `test outline 34 R4 Insert Refactorings has the plugin's own icon`() {
        // outline/34-consistent-action-names R4; changes-tree/11 R3
        val action = ActionManager.getInstance().getAction("SmartDiff.Commit.InsertRefactorings")
        val icon = action.templatePresentation.icon
        assertNotNull(icon)
        assertNotSame("not the platform's generic list icon", com.intellij.icons.AllIcons.Actions.ListFiles, icon)
        assertNotNull(javaClass.getResource("/icons/insertRefactorings.svg"))
        assertNotNull(javaClass.getResource("/icons/insertRefactorings_dark.svg"))
        assertEquals(16, icon!!.iconWidth)
    }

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
}

/** Stands in for the platform's commit workflow UI, which has a public `getIncludedChanges()`. */
class FakeWorkflowUi {
    fun getIncludedChanges(): List<Change> = emptyList()
}
