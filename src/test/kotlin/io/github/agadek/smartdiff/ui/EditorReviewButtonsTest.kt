package io.github.agadek.smartdiff.ui

import com.intellij.diff.DiffContext
import com.intellij.diff.DiffExtension
import com.intellij.diff.DiffManager
import com.intellij.diff.FrameDiffTool
import com.intellij.diff.requests.DiffRequest
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.diff.tools.fragmented.UnifiedDiffViewer
import com.intellij.diff.tools.util.side.TwosideTextDiffViewer
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.ExtensionTestUtil
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.TestActionEvent
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.ComparisonEngine
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Content
import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.api.Presence
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.engine.registry.ComparisonEngineFactory
import java.awt.event.InputEvent
import java.awt.event.MouseEvent

/** The review buttons of outline/26 R37 to R44 in the editors of an open diff. */
class EditorReviewButtonsTest : BasePlatformTestCase() {

    private val created = mutableListOf<Pair<DiffRequest, FrameDiffTool.DiffViewer>>()
    private val contexts = mutableListOf<DiffContext>()
    private val settings get() = SmartDiffSettings.getInstance()
    private var savedSettings: SmartDiffSettings.SettingsState? = null

    override fun setUp() {
        super.setUp()
        savedSettings = settings.state
        settings.loadState(SmartDiffSettings.SettingsState())
        ReviewedMarks.getInstance(project).loadState(ReviewedMarksState())
        val extension = object : DiffExtension() {
            override fun onViewerCreated(viewer: FrameDiffTool.DiffViewer, context: DiffContext, request: DiffRequest) {
                created += request to viewer
                contexts += context
            }
        }
        ExtensionTestUtil.addExtensions(DiffExtension.EP_NAME, listOf(extension), testRootDisposable)
        ExtensionTestUtil.maskExtensions(
            ComparisonEngineFactory.EP_NAME,
            listOf(object : ComparisonEngineFactory {
                override fun create(p: com.intellij.openapi.project.Project?) = ButtonEngine()
            }),
            testRootDisposable,
        )
    }

    override fun tearDown() {
        try {
            savedSettings?.let(settings::loadState)
            ReviewedMarks.getInstance(project).loadState(ReviewedMarksState())
        } catch (e: Throwable) {
            addSuppressedException(e)
        } finally {
            super.tearDown()
        }
    }

    fun `test outline 26 R39 the innermost markable declaration under the pointer gets the buttons`() {
        // outline/26-review-buttons R39
        val shown = open(history()).awaitResult()
        val buttons = shown.outline.editorButtons
        val inner = buttons.rowAt(EditorReviewButtons.Side.NEW, NEW.indexOf("return 20"))
        assertEquals("method inner()", inner?.title)
        assertEquals("the class around it when the pointer is outside the method", "class Inner", buttons.rowAt(EditorReviewButtons.Side.NEW, NEW.indexOf("class Inner") + 2)?.title)
        assertNull("no declaration at the top", buttons.rowAt(EditorReviewButtons.Side.NEW, 0))
    }

    fun `test outline 26 R37 R39 the pointer past the end of a one-line declaration stays on it`() {
        // outline/26-review-buttons R37, R39: inner() fits on one line inside the changed class Inner.
        val shown = open(history()).awaitResult()
        val buttons = shown.outline.editorButtons
        val editor = shown.viewer.editor2
        val lineEnd = lineEnd(editor, NEW, INNER_NEW)
        assertEquals("method inner()", buttons.rowAt(EditorReviewButtons.Side.NEW, lineEnd, NEW)?.title)
        buttons.hover(editor, EditorReviewButtons.Side.NEW, NEW.indexOf("return 20"))
        val inlay = buttons.shown
        buttons.hover(editor, EditorReviewButtons.Side.NEW, lineEnd)
        assertSame("moving to the end of the line keeps the buttons where they are", inlay, buttons.shown)
        assertEquals("method inner()", (buttons.shown?.renderer as? EditorReviewButtons.ButtonsRenderer)?.item?.title)
    }

    fun `test outline 26 R37 R38 R40 the buttons end the header line on the sides the declaration has`() {
        // outline/26-review-buttons R37, R38, R40
        val shown = open(history()).awaitResult()
        val buttons = shown.outline.editorButtons
        val oldTitles = OLD.indices.mapNotNull { buttons.rowAt(EditorReviewButtons.Side.OLD, it)?.title }.toSet()
        val newTitles = NEW.indices.mapNotNull { buttons.rowAt(EditorReviewButtons.Side.NEW, it)?.title }.toSet()
        assertTrue("a removed declaration has buttons only on the old side", "method eps()" in oldTitles && "method eps()" !in newTitles)
        assertTrue("an added declaration only on the new side", "method delta()" in newTitles && "method delta()" !in oldTitles)
        assertTrue("a matched one on both", "method beta()" in oldTitles && "method beta()" in newTitles)

        // beta has a doc comment that names it: the buttons go on the line with the header, as a code label does.
        buttons.hover(shown.viewer.editor2, EditorReviewButtons.Side.NEW, NEW.indexOf("return 2"))
        val inlay = buttons.shown
        assertNotNull(inlay)
        assertEquals(lineEnd(shown.viewer.editor2, NEW, "int beta()"), inlay!!.offset)

        // R38: the same header line with code labels off.
        settings.labelsInCode = false
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
        buttons.hover(shown.viewer.editor2, EditorReviewButtons.Side.NEW, NEW.indexOf("return 2"))
        assertEquals("with code labels off", lineEnd(shown.viewer.editor2, NEW, "int beta()"), buttons.shown?.offset)
        assertEquals("the documents are unchanged", listOf(OLD, NEW), listOf(shown.viewer.editor1.document.text, shown.viewer.editor2.document.text))
    }

    fun `test outline 26 R41 a click marks and flags without moving the caret`() {
        // outline/26-review-buttons R41
        val shown = open(history()).awaitResult()
        val outline = shown.outline
        val editor = shown.viewer.editor2
        editor.caretModel.moveToOffset(0)
        val scroll = editor.scrollingModel.verticalScrollOffset
        val buttons = outline.editorButtons
        buttons.hover(editor, EditorReviewButtons.Side.NEW, NEW.indexOf("return 4"))

        buttons.click(RowButtons.Button.REVIEWED)
        assertTrue("the declaration is reviewed: ${rows(outline)}", rows(outline).any { it.startsWith("method delta()") && it.endsWith("reviewed") })
        assertEquals("the outline selects its row", "method delta()", outline.panel.selectedItem()?.title)
        assertEquals("the caret stays", 0, editor.caretModel.offset)
        assertEquals("the scroll position stays", scroll, editor.scrollingModel.verticalScrollOffset)
        assertNotNull("the buttons stay on the declaration", buttons.shown)

        buttons.click(RowButtons.Button.LATER)
        assertTrue("flagging replaces the mark: ${rows(outline)}", rows(outline).any { it.startsWith("method delta()") && it.endsWith("review later") })
        assertEquals(0, editor.caretModel.offset)
    }

    fun `test outline 26 R41 in the refactorings view the selection stays`() {
        // outline/26-review-buttons R41
        val shown = open(history()).awaitResult()
        val outline = shown.outline
        outline.setOutlineView(OutlineView.REFACTORINGS)
        outline.panel.tree.clearSelection()
        val buttons = outline.editorButtons
        buttons.hover(shown.viewer.editor2, EditorReviewButtons.Side.NEW, NEW.indexOf("return 4"))
        buttons.click(RowButtons.Button.REVIEWED)
        assertNull("the selection stays as it is", outline.panel.selectedItem())
        assertTrue("the declaration is marked", outline.reviewed.reviewed.isNotEmpty())
    }

    fun `test outline 26 R39 a declaration hidden by the filter gets no buttons`() {
        // outline/26-review-buttons R39
        val shown = open(history()).awaitResult()
        val outline = shown.outline
        // delta() is labelled added and changed, so both types are hidden.
        outline.setHidden(ChangeType.ADDED, true)
        outline.setHidden(ChangeType.CHANGED, true)
        assertNull(outline.editorButtons.rowAt(EditorReviewButtons.Side.NEW, NEW.indexOf("return 4")))
        outline.setHidden(ChangeType.ADDED, false)
        outline.setHidden(ChangeType.CHANGED, false)
        outline.editorButtons.hover(shown.viewer.editor2, EditorReviewButtons.Side.NEW, NEW.indexOf("return 4"))
        outline.editorButtons.click(RowButtons.Button.REVIEWED)
        outline.setHideReviewed(true)
        assertNull("Hide Reviewed hides its buttons", outline.editorButtons.rowAt(EditorReviewButtons.Side.NEW, NEW.indexOf("return 4")))
    }

    fun `test outline 26 R39 Show Only Review Later leaves buttons only on flagged declarations`() {
        // outline/26-review-buttons R39
        val shown = open(history()).awaitResult()
        val outline = shown.outline
        outline.editorButtons.hover(shown.viewer.editor2, EditorReviewButtons.Side.NEW, NEW.indexOf("return 4"))
        outline.editorButtons.click(RowButtons.Button.LATER)
        outline.setShowOnly(ShowOnly.REVIEW_LATER)
        assertNull("an unflagged declaration has none", outline.editorButtons.rowAt(EditorReviewButtons.Side.NEW, NEW.indexOf("return 2")))
        assertEquals("method delta()", outline.editorButtons.rowAt(EditorReviewButtons.Side.NEW, NEW.indexOf("return 4"))?.title)
    }

    fun `test outline 26 R41 with find hiding the row a click marks it and keeps the selection`() {
        // outline/26-review-buttons R41
        val shown = open(history()).awaitResult()
        val outline = shown.outline
        val panel = outline.panel
        panel.findAction.actionPerformed(TestActionEvent.createTestEvent(panel.findAction))
        panel.findField.text = "beta"
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        panel.tree.clearSelection()
        outline.editorButtons.hover(shown.viewer.editor2, EditorReviewButtons.Side.NEW, NEW.indexOf("return 4"))
        outline.editorButtons.click(RowButtons.Button.REVIEWED)
        assertNull("the selection stays as it is", panel.selectedItem())
        assertEquals("delta() is marked", 1, outline.reviewed.reviewed.size)
    }

    fun `test outline 26 R41 a press on the inlay through the editor keeps the caret`() {
        // outline/26-review-buttons R41: the press goes through the editor's own mouse handling.
        val shown = open(history()).awaitResult()
        val editor = shown.viewer.editor2
        editor.caretModel.moveToOffset(0)
        val buttons = shown.outline.editorButtons
        buttons.hover(editor, EditorReviewButtons.Side.NEW, NEW.indexOf("return 4"))
        val bounds = buttons.shown?.bounds ?: return
        val area = RowButtons.areas(bounds, RowButtons.buttons(false)).first { it.first == RowButtons.Button.REVIEWED }.second
        val x = area.x + area.width / 2
        val y = area.y + area.height / 2
        val component = editor.contentComponent
        for (id in listOf(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED, MouseEvent.MOUSE_CLICKED)) {
            val modifiers = if (id == MouseEvent.MOUSE_PRESSED) InputEvent.BUTTON1_DOWN_MASK else 0
            component.dispatchEvent(MouseEvent(component, id, System.currentTimeMillis(), modifiers, x, y, 1, false, MouseEvent.BUTTON1))
        }
        assertEquals("the caret stays", 0, editor.caretModel.offset)
        assertEquals("the press marked delta()", 1, shown.outline.reviewed.reviewed.size)
    }

    fun `test outline 26 R44 no buttons in the unified viewer`() {
        // outline/26-review-buttons R44: the buttons listen only on the side-by-side viewer.
        val shown = open(history())
        val context = contexts.last()
        val unified = UnifiedDiffViewer(context, history())
        Disposer.register(testRootDisposable) { unified.dispose() }
        val target = object : EditorReviewButtons.Target {
            override val enabled = true
            override fun isMarkable(item: OutlineItem) = true
            override fun allReviewed(item: OutlineItem) = false
            override fun allLater(item: OutlineItem) = false
            override fun selectQuietly(item: OutlineItem) {}
            override fun toggleReviewed(item: OutlineItem) {}
            override fun toggleLater(item: OutlineItem) {}
        }
        assertFalse("the unified viewer", EditorReviewButtons(unified, target, testRootDisposable).listening)
        assertTrue("the side-by-side viewer", EditorReviewButtons(shown.viewer, target, testRootDisposable).listening)
    }

    fun `test outline 26 R4 R10 the comment button shows where the action is enabled and runs it on the declaration`() {
        // outline/26-review-buttons R4, R10 in the diff editors
        val shown = open(history()).awaitResult()
        val outline = shown.outline
        val commented = mutableListOf<OutlineItem>()
        val buttons = EditorReviewButtons(shown.viewer, object : EditorReviewButtons.Target {
            override val enabled = true
            override fun isMarkable(item: OutlineItem) = outline.reviewed.nodesOf(item).isNotEmpty()
            override fun allReviewed(item: OutlineItem) = false
            override fun allLater(item: OutlineItem) = false
            override fun selectQuietly(item: OutlineItem) = Unit
            override fun toggleReviewed(item: OutlineItem) = Unit
            override fun toggleLater(item: OutlineItem) = Unit
            override fun canComment(item: OutlineItem) = item.title == "method delta()"
            override fun comment(item: OutlineItem) {
                commented += item
            }
        }, testRootDisposable)
        buttons.show((outline.state as OutlineState.Shown).items)
        val editor = shown.viewer.editor2

        buttons.hover(editor, EditorReviewButtons.Side.NEW, NEW.indexOf("return 2"))
        assertEquals("beta() has no comment button", RowButtons.buttons(false), (buttons.shown?.renderer as? EditorReviewButtons.ButtonsRenderer)?.buttons)
        buttons.hover(editor, EditorReviewButtons.Side.NEW, NEW.indexOf("return 4"))
        val renderer = buttons.shown?.renderer as? EditorReviewButtons.ButtonsRenderer
        assertEquals(RowButtons.buttons(true), renderer?.buttons)
        assertEquals(RowButtons.width(3), renderer!!.calcWidthInPixels(buttons.shown!!))
        val key = com.intellij.openapi.keymap.KeymapUtil.getFirstKeyboardShortcutText(RowButtons.COMMENT_ACTION)
        assertEquals("the action's name and its shortcut", if (key.isEmpty()) "Comment on This Change" else "Comment on This Change ($key)", buttons.tooltipText(RowButtons.Button.COMMENT, renderer.item))

        buttons.click(RowButtons.Button.COMMENT)
        assertEquals(listOf("method delta()"), commented.map { it.title })
    }

    fun `test outline 26 R43 an edit removes the buttons`() {
        // outline/26-review-buttons R43
        val local = myFixture.addFileToProject("local/Fixture.java", NEW).virtualFile
        val shown = open(
            SimpleDiffRequest("local", DiffContents.vcsRevision(project, OLD, "/repo/Fixture.java"), DiffContents.localFile(project, local), "HEAD", "Current"),
        ).awaitResult()
        val buttons = shown.outline.editorButtons
        buttons.hover(shown.viewer.editor2, EditorReviewButtons.Side.NEW, NEW.indexOf("return 4"))
        assertNotNull(buttons.shown)

        WriteCommandAction.runWriteCommandAction(project) {
            shown.viewer.editor2.document.insertString(0, "// edited\n")
        }
        assertNull("no buttons until the next result", buttons.shown)
        buttons.hover(shown.viewer.editor2, EditorReviewButtons.Side.NEW, shown.viewer.editor2.document.text.indexOf("return 4"))
        assertNull(buttons.shown)
    }

    fun `test outline 26 R44 no buttons with the setting off or the outline hidden`() {
        // outline/26-review-buttons R44
        val shown = open(history()).awaitResult()
        val buttons = shown.outline.editorButtons
        settings.showReviewButtons = false
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
        buttons.hover(shown.viewer.editor2, EditorReviewButtons.Side.NEW, NEW.indexOf("return 4"))
        assertNull(buttons.shown)
        settings.showReviewButtons = true
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
        buttons.hover(shown.viewer.editor2, EditorReviewButtons.Side.NEW, NEW.indexOf("return 4"))
        assertNotNull(buttons.shown)
        shown.outline.setOutlineVisible(false)
        buttons.hover(shown.viewer.editor2, EditorReviewButtons.Side.NEW, NEW.indexOf("return 4"))
        assertNull(buttons.shown)
    }

    fun `test outline 26 R5 R9 the tooltips name the action that undoes a set state`() {
        // outline/26-review-buttons R5, R9, R42
        val shown = open(history()).awaitResult()
        val buttons = shown.outline.editorButtons
        buttons.hover(shown.viewer.editor2, EditorReviewButtons.Side.NEW, NEW.indexOf("return 4"))
        val item = buttons.rowAt(EditorReviewButtons.Side.NEW, NEW.indexOf("return 4"))!!
        // outline/54 R12: both editors are read-only, where Shift+Space toggles the mark.
        val key = OutlineKeys.Key.TOGGLE.text
        assertFalse("the editor is read-only", com.intellij.diff.util.DiffUtil.isEditable(shown.viewer.editor2))
        assertEquals("Mark as Reviewed ($key)", buttons.tooltipText(RowButtons.Button.REVIEWED, item))
        assertTrue(buttons.tooltipText(RowButtons.Button.LATER, item).startsWith("Review Later"))
        buttons.click(RowButtons.Button.REVIEWED)
        val after = buttons.rowAt(EditorReviewButtons.Side.NEW, NEW.indexOf("return 4"))!!
        assertEquals("Unmark Reviewed ($key)", buttons.tooltipText(RowButtons.Button.REVIEWED, after))
    }

    fun `test outline 54 R12 the tooltip in an editable editor names no key that types there`() {
        // outline/54-one-key-per-action R12
        val shown = open(localRequest()).awaitResult()
        val editor = shown.viewer.editor2
        assertTrue("the working copy can be edited", com.intellij.diff.util.DiffUtil.isEditable(editor))
        val buttons = shown.outline.editorButtons
        val item = buttons.rowAt(EditorReviewButtons.Side.NEW, NEW.indexOf("return 4"))!!
        val shortcut = com.intellij.openapi.keymap.KeymapUtil.getFirstKeyboardShortcutText("SmartDiff.MarkReviewedAndNext")
        assertTrue(shortcut.isNotEmpty())
        assertEquals("Mark as Reviewed ($shortcut marks and goes to the next)", buttons.tooltipText(RowButtons.Button.REVIEWED, item, editor))
        settings.reviewNavigation = false
        assertEquals("without that action, no key", "Mark as Reviewed", buttons.tooltipText(RowButtons.Button.REVIEWED, item, editor))
        settings.reviewNavigation = true
        shown.outline.toggleReviewed(item)
        val after = buttons.rowAt(EditorReviewButtons.Side.NEW, NEW.indexOf("return 4"))!!
        assertEquals("nothing there unmarks", "Unmark Reviewed", buttons.tooltipText(RowButtons.Button.REVIEWED, after, editor))
    }

    fun `test outline 54 R10 R11 the buttons show only while the outline is minimized, also at the caret`() {
        // outline/54-one-key-per-action R10, R11
        val shown = open(history()).awaitResult()
        val outline = shown.outline
        val editor = shown.viewer.editor2
        val buttons = outline.editorButtons
        fun title() = (buttons.shown?.renderer as? EditorReviewButtons.ButtonsRenderer)?.item?.title

        editor.caretModel.moveToOffset(NEW.indexOf("return 4"))
        PlatformTestUtil.waitWithEventsDispatching("no buttons at the caret", { title() == "method delta()" }, 10)
        buttons.hover(editor, EditorReviewButtons.Side.NEW, NEW.indexOf("return 2"))
        assertEquals("the pointer's declaration comes first", "method beta()", title())
        buttons.hover(editor, EditorReviewButtons.Side.NEW, 0)
        PlatformTestUtil.waitWithEventsDispatching("the buttons go back to the caret", { title() == "method delta()" }, 10)

        outline.setMinimised(false)
        assertNull("the open outline has the buttons", buttons.shown)
        buttons.hover(editor, EditorReviewButtons.Side.NEW, NEW.indexOf("return 2"))
        assertNull(buttons.shown)
        outline.setMinimised(true)
        assertEquals("minimized again, they are at the caret", "method delta()", title())

        editor.caretModel.moveToOffset(0)
        PlatformTestUtil.waitWithEventsDispatching("no declaration at the caret", { buttons.shown == null }, 10)
    }

    fun `test outline 54 R9 the keys act on the declaration at the caret while the outline is minimized`() {
        // outline/54-one-key-per-action R9
        val shown = open(history()).awaitResult()
        val outline = shown.outline
        outline.editorFocusedOverride = true
        outline.outlineFocusedOverride = false
        shown.viewer.editor2.caretModel.moveToOffset(NEW.indexOf("return 4"))
        outline.fireCaretFollow()
        assertEquals("method delta()", outline.panel.selectedItem()?.title)
        outline.panel.runKey(OutlineKeys.Key.TOGGLE)
        assertTrue(rows(outline).toString(), rows(outline).any { it.startsWith("method delta()") && it.endsWith("reviewed") })
    }

    fun `test outline 54 R5 R6 R7 the review keys work in a read-only editor only`() {
        // outline/54-one-key-per-action R5, R6, R7
        val shown = open(localRequest()).awaitResult()
        val outline = shown.outline
        val readOnly = shown.viewer.editor1
        val editable = shown.viewer.editor2
        fun actions(editor: Editor) = com.intellij.openapi.actionSystem.ex.ActionUtil.getActions(editor.contentComponent)
            .filterIsInstance<EditorReviewKeys.KeyAction>()
        fun event(action: EditorReviewKeys.KeyAction, component: java.awt.Component) = TestActionEvent.createTestEvent(
            action,
            com.intellij.openapi.actionSystem.impl.SimpleDataContext.builder()
                .add(com.intellij.openapi.actionSystem.PlatformCoreDataKeys.CONTEXT_COMPONENT, component).build(),
        )
        fun enabled(editor: Editor, component: java.awt.Component = editor.contentComponent): Boolean {
            val states = actions(editor).map { action -> event(action, component).also(action::update).presentation.isEnabled }.toSet()
            return states.single()
        }
        assertEquals("Space, Shift+Space, J and K", OutlineKeys.EDITOR_KEYS, actions(readOnly).map { it.key })
        for (action in actions(readOnly)) {
            val stroke = (action.shortcutSet.shortcuts.single() as com.intellij.openapi.actionSystem.KeyboardShortcut).firstKeyStroke
            assertEquals(action.key, OutlineKeys.of(stroke.keyCode, stroke.modifiers and InputEvent.SHIFT_DOWN_MASK))
        }
        assertTrue("on the read-only side", enabled(readOnly))
        val letters = com.intellij.openapi.actionSystem.ex.ActionUtil.ALLOW_PlAIN_LETTER_SHORTCUTS
        assertEquals("the platform lets J and K through there", true, readOnly.contentComponent.getClientProperty(letters))
        assertNull("and takes them for typing where the file is edited", editable.contentComponent.getClientProperty(letters))
        assertFalse("not where typing edits the file", enabled(editable))
        assertFalse("not in a field inside the editor", enabled(readOnly, javax.swing.JTextField()))

        OutlineKeys.vimForTests = true
        try {
            assertFalse("not with IdeaVim", enabled(readOnly))
        } finally {
            OutlineKeys.vimForTests = null
        }
        settings.singleKeyReview = false
        assertFalse("not with the single keys off", enabled(readOnly))
        settings.singleKeyReview = true
        settings.reviewNavigation = false
        assertFalse("not with review navigation off", enabled(readOnly))
        settings.reviewNavigation = true

        outline.panel.tree.clearSelection()
        fun press(key: OutlineKeys.Key) = actions(readOnly).single { it.key == key }.let { it.actionPerformed(event(it, readOnly.contentComponent)) }
        press(OutlineKeys.Key.NEXT)
        val first = outline.panel.selectedItem()!!.title
        press(OutlineKeys.Key.MARK_AND_NEXT)
        assertEquals("Space marks the change", 1, outline.reviewed.reviewed.size)
        assertFalse("and goes on", outline.panel.selectedItem()!!.title == first)
        press(OutlineKeys.Key.PREVIOUS)
        press(OutlineKeys.Key.TOGGLE)
        assertTrue("Shift+Space takes the mark off", outline.reviewed.reviewed.isEmpty())

        outline.setOutlineVisible(false)
        assertFalse("not without the outline", enabled(readOnly))
    }

    private fun localRequest(): SimpleDiffRequest {
        val local = myFixture.addFileToProject("local/Fixture.java", NEW).virtualFile
        return SimpleDiffRequest(
            "local", DiffContents.vcsRevision(project, OLD, "/repo/Fixture.java"), DiffContents.localFile(project, local), "HEAD", "Current",
        )
    }

    fun `test outline 37 R2 R3 R5 R7 a reviewed method fades in both editors until it is unmarked`() {
        // outline/37-reviewed-code-fades R2, R3, R5, R7
        val shown = open(history()).awaitResult()
        val outline = shown.outline
        val fades = outline.reviewedFades
        assertTrue("nothing fades before a mark (R10)", fades.shown.isEmpty())

        outline.toggleReviewed(item(outline, "method beta()"))
        val faded = fades.shown
        assertEquals("one fade on each side", 2, faded.size)
        val byEditor = faded.associateBy { it.document }
        val newFade = byEditor.getValue(shown.viewer.editor2.document)
        val oldFade = byEditor.getValue(shown.viewer.editor1.document)
        assertEquals("the new side from the doc comment to the end", NEW.indexOf(BETA_NEW) to NEW.indexOf(BETA_NEW) + BETA_NEW.length, newFade.startOffset to newFade.endOffset)
        assertEquals(OLD.indexOf(BETA_OLD), oldFade.startOffset)
        assertEquals("grey text", MarkerColors.REVIEWED, newFade.textAttributesKey)
        assertNull("the diff fill stays", newFade.getTextAttributes(shown.viewer.editor2.colorsScheme)?.backgroundColor)
        assertEquals("method beta(): reviewed", newFade.gutterIconRenderer?.tooltipText)
        assertEquals(com.intellij.icons.AllIcons.Actions.Checked, newFade.gutterIconRenderer?.icon)

        outline.setHideReviewed(true)
        assertEquals("a row hidden by Hide Reviewed still fades (R5)", 2, fades.shown.size)
        outline.setHideReviewed(false)

        outline.toggleReviewed(item(outline, "method beta()"))
        assertTrue("unmarking removes the fade (R7)", fades.shown.isEmpty())
        assertTrue("the old fades are disposed", faded.none { it.isValid })
    }

    fun `test outline 37 R4 a reviewed class fades whole and a reviewed member alone`() {
        // outline/37-reviewed-code-fades R4
        val shown = open(history()).awaitResult()
        val outline = shown.outline
        outline.toggleReviewed(item(outline, "method inner()"))
        val member = outline.reviewedFades.shown.filter { it.document === shown.viewer.editor2.document }
        assertEquals(listOf(NEW.indexOf(INNER_NEW)), member.map { it.startOffset })

        outline.toggleReviewed(item(outline, "class Inner"))
        val whole = outline.reviewedFades.shown.filter { it.document === shown.viewer.editor2.document }
        assertEquals("the class is one fade", listOf(NEW.indexOf(CLASS_NEW)), whole.map { it.startOffset })
    }

    fun `test outline 37 R8 R9 R10 the setting, an edit and hiding the outline remove the fades`() {
        // outline/37-reviewed-code-fades R8, R9, R10
        val local = myFixture.addFileToProject("local/Fixture.java", NEW).virtualFile
        val shown = open(
            SimpleDiffRequest("local", DiffContents.vcsRevision(project, OLD, "/repo/Fixture.java"), DiffContents.localFile(project, local), "HEAD", "Current"),
        ).awaitResult()
        val outline = shown.outline
        outline.toggleReviewed(item(outline, "method delta()"))
        assertEquals("an added method fades on the new side only", 1, outline.reviewedFades.shown.size)

        settings.fadeReviewedCode = false
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
        assertTrue("the setting off removes it (R8, R10)", outline.reviewedFades.shown.isEmpty())
        settings.fadeReviewedCode = true
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
        assertEquals("the setting on brings it back without a new comparison", 1, outline.reviewedFades.shown.size)

        WriteCommandAction.runWriteCommandAction(project) {
            shown.viewer.editor2.document.insertString(0, "// edited\n")
        }
        assertTrue("an edit removes the fades (R9)", outline.reviewedFades.shown.isEmpty())

        outline.reviewedFades.show(listOf(ReviewedTarget(null, rangeOf(NEW, DELTA), "method delta()")))
        outline.setOutlineVisible(false)
        assertTrue("hiding the outline removes them (R9)", outline.reviewedFades.shown.isEmpty())
    }

    private fun item(outline: OutlineController, title: String): OutlineItem {
        fun find(items: List<OutlineItem>): OutlineItem? = items.firstNotNullOfOrNull { if (it.title == title) it else find(it.children) }
        return find((outline.state as OutlineState.Shown).items) ?: error("no row $title in ${rows(outline)}")
    }

    private fun rows(outline: OutlineController): List<String> {
        val out = mutableListOf<String>()
        fun visit(items: List<OutlineItem>) {
            for (item in items) {
                out += item.label
                visit(item.children)
            }
        }
        visit((outline.state as OutlineState.Shown).items)
        return out
    }

    private fun lineEnd(editor: Editor, text: String, marker: String): Int =
        editor.document.getLineEndOffset(editor.document.getLineNumber(text.indexOf(marker)))

    private inner class Shown(val viewer: TwosideTextDiffViewer) {
        val outline: OutlineController = OutlineController.of(viewer) ?: error("no outline attached")

        /** Waits for the outline and minimizes it, as the editors show the buttons only then (outline/54 R10). */
        fun awaitResult(): Shown = apply {
            PlatformTestUtil.waitWithEventsDispatching("no result", { outline.state is OutlineState.Shown }, 10)
            outline.setMinimised(true)
        }
    }

    private fun open(request: SimpleDiffRequest): Shown {
        val disposable: Disposable = Disposer.newDisposable(testRootDisposable)
        val panel = DiffManager.getInstance().createRequestPanel(project, disposable, null)
        panel.setRequest(request)
        PlatformTestUtil.waitWithEventsDispatching("no viewer", { created.any { it.first === request } }, 10)
        return Shown(created.last { it.first === request }.second as TwosideTextDiffViewer)
    }

    private fun history(): SimpleDiffRequest = SimpleDiffRequest(
        "Fixture.java",
        DiffContents.vcsRevision(project, OLD, "/repo/Fixture.java"),
        DiffContents.vcsRevision(project, NEW, "/repo/Fixture.java"),
        "old",
        "new",
    )

    /** A changed method with a doc comment, a removed one, an added one and a class with a changed method in it. */
    private class ButtonEngine : ComparisonEngine {
        override val id = EngineId("smartdiff.test.editorButtons")
        override val displayName = "Editor buttons (test)"
        override val version = "1"
        override fun supports(languageId: String) = languageId == "JAVA"

        override fun compare(request: ComparisonRequest, cancellation: Cancellation): ComparisonResult {
            val old = request.oldText
            val new = request.newText
            fun method(name: String, oldRange: TextRange?, newRange: TextRange?, presence: Presence, content: Content) = ChangeNode(
                Subject.Declaration(DeclarationKind.METHOD, name, ""), oldRange, newRange, presence, content = content,
            )
            val inner = method("inner", rangeOf(old, INNER_OLD), rangeOf(new, INNER_NEW), Presence.MATCHED, Content.CHANGED)
            val innerClass = ChangeNode(
                Subject.Declaration(DeclarationKind.CLASS, "Inner", null),
                rangeOf(old, CLASS_OLD), rangeOf(new, CLASS_NEW), Presence.MATCHED, content = Content.CHANGED,
                children = listOf(inner),
            )
            return ComparisonResult(
                id, version, Status.ANALYZED,
                changes = listOf(
                    method("beta", rangeOf(old, BETA_OLD), rangeOf(new, BETA_NEW), Presence.MATCHED, Content.CHANGED),
                    method("eps", rangeOf(old, EPS), null, Presence.REMOVED, Content.CHANGED),
                    innerClass,
                    method("delta", null, rangeOf(new, DELTA), Presence.ADDED, Content.CHANGED),
                ),
            )
        }
    }

    companion object {
        const val BETA_OLD = "int beta() { return 1; }"
        const val BETA_NEW = "/** Returns what beta() returns. */\n    int beta() { return 2; }"
        const val EPS = "int eps() { return 5; }"
        const val DELTA = "int delta() { return 4; }"
        const val INNER_OLD = "int inner() { return 10; }"
        const val INNER_NEW = "int inner() { return 20; }"
        const val CLASS_OLD = "class Inner {\n        $INNER_OLD\n    }"
        const val CLASS_NEW = "class Inner {\n        $INNER_NEW\n    }"

        val OLD = "class Fixture {\n    $BETA_OLD\n    $EPS\n    $CLASS_OLD\n}\n"
        val NEW = "class Fixture {\n    $BETA_NEW\n    $CLASS_NEW\n    $DELTA\n}\n"

        fun rangeOf(text: CharSequence, declaration: String): TextRange? {
            val start = text.indexOf(declaration).takeIf { it >= 0 } ?: return null
            return TextRange(start, start + declaration.length)
        }
    }
}
