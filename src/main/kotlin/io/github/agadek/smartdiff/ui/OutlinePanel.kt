package io.github.agadek.smartdiff.ui

import com.intellij.icons.AllIcons
import com.intellij.ide.BrowserUtil
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionToolbar
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonShortcuts
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.actionSystem.IdeActions
import com.intellij.openapi.actionSystem.Separator
import com.intellij.openapi.actionSystem.ex.ComboBoxAction
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.keymap.KeymapUtil
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.DumbAwareToggleAction
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.MessageType
import com.intellij.openapi.ui.popup.Balloon
import com.intellij.openapi.ui.popup.IconButton
import com.intellij.openapi.ui.popup.JBPopup
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.openapi.wm.IdeFocusManager
import com.intellij.ui.ColorUtil
import com.intellij.ui.ColoredTreeCellRenderer
import com.intellij.ui.DocumentAdapter
import com.intellij.ui.DoubleClickListener
import com.intellij.ui.HyperlinkLabel
import com.intellij.ui.InplaceButton
import com.intellij.ui.PopupHandler
import com.intellij.ui.ScrollPaneFactory
import com.intellij.ui.SearchTextField
import com.intellij.ui.SimpleColoredComponent
import com.intellij.ui.SimpleListCellRenderer
import com.intellij.ui.SimpleTextAttributes
import com.intellij.ui.awt.RelativePoint
import com.intellij.ui.components.ActionLink
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.panels.VerticalLayout
import com.intellij.ui.treeStructure.Tree
import com.intellij.util.ui.JBFont
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import io.github.agadek.smartdiff.engine.api.AnalysisNote
import io.github.agadek.smartdiff.engine.api.ComparisonEngine
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Confidence
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.registry.EngineSelection
import io.github.agadek.smartdiff.ui.changes.CopyOutlineSummaryAction
import io.github.agadek.smartdiff.ui.review.CommentMarks
import io.github.agadek.smartdiff.ui.review.ReviewCommentsAdapter
import io.github.agadek.smartdiff.ui.review.ReviewThreadInfo
import io.github.agadek.smartdiff.ui.review.ReviewThreadPreview
import java.awt.BorderLayout
import java.awt.CardLayout
import java.awt.Color
import java.awt.Cursor
import java.awt.Component
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Graphics
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import java.awt.Point
import java.awt.Rectangle
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.MouseWheelEvent
import javax.accessibility.AccessibleContext
import javax.swing.JComponent
import javax.swing.JList
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTree
import javax.swing.SwingConstants
import javax.swing.SwingUtilities
import javax.swing.Timer
import javax.swing.ToolTipManager
import javax.swing.event.DocumentEvent
import javax.swing.plaf.basic.BasicHTML
import javax.swing.plaf.basic.BasicTreeUI
import javax.swing.text.Position
import javax.swing.text.View
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.DefaultTreeModel
import javax.swing.tree.TreePath
import javax.swing.tree.TreeSelectionModel
import kotlin.math.ceil

/**
 * The structural outline beside the diff editors (technical specification §10): a file summary, the engine dropdown
 * and refresh action, and the tree of changes or a status message in its place, with one status line under it.
 */
class OutlinePanel internal constructor(private val controller: OutlineController) : JPanel(BorderLayout()) {

    /** The header's summary line, wrapped and colored (outline/15 R3 to R5). */
    internal val summary = SummaryLabel()
    internal val usageNote = JBLabel()
    internal val engines = ComboBox<ComparisonEngine>()
    internal val tree: Tree = object : Tree(DefaultTreeModel(DefaultMutableTreeNode())) {
        // outline/17 R10: quiet rows fit the viewport, so it never scrolls sideways.
        override fun getScrollableTracksViewportWidth(): Boolean = quietRows || super.getScrollableTracksViewportWidth()

        // outline/26: the hovered row's buttons take their mouse events before the tree, paint over the rows and
        // have their own tooltips.
        override fun processMouseEvent(e: MouseEvent) {
            if (rowButtons?.handle(e) != true) super.processMouseEvent(e)
        }

        override fun processMouseMotionEvent(e: MouseEvent) {
            rowButtons?.handle(e)
            super.processMouseMotionEvent(e)
        }

        override fun paintComponent(g: Graphics) {
            super.paintComponent(g)
            rowButtons?.paint(g)
        }

        override fun getToolTipText(event: MouseEvent): String? = rowButtons?.tooltip(event) ?: super.getToolTipText(event)
    }

    /** The buttons of the row under the pointer (outline/26 R1 to R15); set once the tree exists. */
    private var rowButtons: RowButtons? = null
    internal val message = WrappedLabel().apply { horizontalAlignment = SwingConstants.CENTER }

    /** The links under a fallback message, such as "Analyze This File Anyway" (outline/05 R13 to R15). */
    internal val messageLinks = JPanel(FlowLayout(FlowLayout.CENTER, 16, 0)).apply { isOpaque = false }

    /** The message card: the message, then its links, centred in the outline (outline/05). */
    private val messageCard = JPanel(GridBagLayout()).apply {
        add(
            JPanel(BorderLayout()).apply {
                isOpaque = false
                add(message, BorderLayout.NORTH)
                add(messageLinks, BorderLayout.SOUTH)
            },
            GridBagConstraints().apply { fill = GridBagConstraints.HORIZONTAL; weightx = 1.0 },
        )
    }

    /** Opens the Analysis settings page; replaced in tests so no modal dialog is shown (outline/05 R13). */
    internal var limitsOpener: () -> Unit = {
        ShowSettingsUtil.getInstance().showSettingsDialog(controller.project, AnalysisSettingsPage::class.java)
    }

    /** Opens a URL in the browser; replaced in tests (outline/05 R15). */
    internal var browser: (String) -> Unit = { BrowserUtil.browse(it) }

    /** Which side the selected item is absent from (§10), shown in the status line; empty when it is on both (outline/53 R5). */
    internal var absence = ""
        private set

    /** Hides the outline from this diff window, as the toolbar toggle off does (outline/02 R7). */
    internal val hideAction = object : DumbAwareAction("Hide", "Hide the outline from this diff window", AllIcons.General.HideToolWindow) {
        override fun actionPerformed(e: AnActionEvent) = controller.setOutlineVisible(false)
    }

    /** Minimises the outline to its strip without stopping the comparison (outline/02 R8). */
    internal val minimiseAction = object : DumbAwareAction(
        "Minimize",
        "Minimize the outline to a strip at the right edge",
        AllIcons.General.CollapseComponent,
    ) {
        override fun actionPerformed(e: AnActionEvent) = controller.setMinimised(true)
    }

    /**
     * Switches between the container tree and the refactorings view (relationships/06 R1): a dropdown whose text names
     * the shown view (outline/32 R5, R6).
     */
    internal val viewAction = ViewSwitcherAction()

    internal inner class ViewSwitcherAction : ComboBoxAction(), DumbAware {
        init {
            templatePresentation.text = VIEW_SWITCHER
            templatePresentation.description = "Choose the structure view or the refactorings view"
        }

        override fun createPopupActionGroup(button: JComponent, dataContext: DataContext): DefaultActionGroup = choiceGroup()

        /** The dropdown's menu: both views, the shown one checked (R5). */
        internal fun choiceGroup(): DefaultActionGroup =
            DefaultActionGroup(ViewChoiceAction(OutlineView.CONTAINER_TREE), ViewChoiceAction(OutlineView.REFACTORINGS))

        override fun update(e: AnActionEvent) {
            super.update(e)
            e.presentation.text = viewText(SmartDiffSettings.getInstance().outlineView)
        }

        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    /** One entry of the view switcher's menu, checked for the shown view (outline/32 R5). */
    private inner class ViewChoiceAction(private val view: OutlineView) : DumbAwareToggleAction(viewText(view)) {
        override fun isSelected(e: AnActionEvent): Boolean = SmartDiffSettings.getInstance().outlineView == view
        override fun setSelected(e: AnActionEvent, state: Boolean) {
            if (state) controller.setOutlineView(view)
        }
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    /** The relationship-kind filter; it is only shown in the refactorings view (relationships/06). */
    internal lateinit var kindsAction: DefaultActionGroup
        private set

    /** The context menu's first entry: expand the selected row's collapsed unchanged fragments (outline/14 R1, R3, R8). */
    internal val expandDeclarationAction = object : DumbAwareAction(
        "Expand Declaration", "Show the whole declaration by expanding its collapsed unchanged fragments", null,
    ) {
        override fun actionPerformed(e: AnActionEvent) {
            selectedItem()?.let(controller::expandDeclaration)
        }
        override fun update(e: AnActionEvent) {
            val item = selectedItem()
            e.presentation.isEnabledAndVisible = item != null && ExpandDeclaration.wouldExpand(controller.oldEditor, controller.newEditor, item)
        }
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    /**
     * Opens the other file's diff of the selected row's cross-file move or extraction (relationships/09 R14, R19,
     * relationships/10 R12). Its text names the other end: the moved, the extracted or the original declaration.
     */
    internal val goToCrossFileMoveAction = object : DumbAwareAction(
        GO_TO_MOVED_DECLARATION, "Open the diff of the other file with the other declaration selected", null,
    ) {
        override fun actionPerformed(e: AnActionEvent) {
            // relationships/15 R10: a group's target lists its sources to choose from.
            chooseCrossFileLink(e, selectedItem()?.crossFileLinks.orEmpty().flatMap { it.choices() }) { controller.goToCrossFileMove(it) }
        }
        override fun update(e: AnActionEvent) {
            val links = selectedItem()?.crossFileLinks.orEmpty()
            e.presentation.isEnabledAndVisible = links.isNotEmpty()
            if (links.isNotEmpty()) e.presentation.text = goToText(links)
        }
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    /** Shows the selected row's cross-file move or extraction side by side with its original (relationships/09 R15, R19, relationships/10 R13). */
    internal val compareCrossFileMoveAction = object : DumbAwareAction(
        COMPARE_WITH_ORIGINAL, "Compare the original code with the code in the other file", null,
    ) {
        override fun actionPerformed(e: AnActionEvent) {
            chooseCrossFileLink(e, selectedItem()?.crossFileLinks.orEmpty()) { controller.compareCrossFileMove(it) }
        }
        override fun update(e: AnActionEvent) {
            e.presentation.isEnabledAndVisible = selectedItem()?.crossFileLinks.orEmpty().isNotEmpty()
        }
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    /**
     * Opens one diff window over every move and extraction of the outline's change set, at the selected row's when it
     * has one (relationships/12 R1 to R3).
     */
    internal val compareMovedCodeAction = object : DumbAwareAction(
        CompareWithOriginal.COMPARE_MOVED_CODE, "Step through every declaration moved or extracted to another file of the change set", null,
    ) {
        override fun actionPerformed(e: AnActionEvent) {
            controller.compareMovedCode(selectedItem()?.crossFileLinks?.firstOrNull())
        }
        override fun update(e: AnActionEvent) {
            e.presentation.isEnabledAndVisible = controller.movedCodeChain().isNotEmpty()
        }
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    /** Runs [action] on the only one of [links], or on the one chosen from their labels (relationships/10 R15, relationships/15 R10). */
    private fun chooseCrossFileLink(e: AnActionEvent, links: List<CrossFileLink>, action: (CrossFileLink) -> Unit) {
        when {
            links.isEmpty() -> return
            links.size == 1 -> action(links.single())
            else -> {
                // relationships/10 R15: chosen by position, as two links can share a note, such as overloads.
                val popup = JBPopupFactory.getInstance().createPopupChooserBuilder(links.indices.toList())
                    // A subclass, not SimpleListCellRenderer.create, which Plugin Verifier reports (platform/01 R9).
                    .setRenderer(object : SimpleListCellRenderer<Int>() {
                        override fun customize(list: JList<out Int>, value: Int?, index: Int, selected: Boolean, hasFocus: Boolean) {
                            text = value?.let { links[it].label } ?: ""
                        }
                    })
                    .setTitle(CHOOSE_CROSS_FILE_LINK)
                    .setItemChosenCallback { index -> action(links[index]) }
                    .createPopup()
                val mouse = e.inputEvent as? MouseEvent
                if (mouse != null) popup.show(RelativePoint(mouse)) else popup.showInBestPositionFor(e.dataContext)
            }
        }
    }

    /** The context menu's mark actions; enabled from the selected row's markable nodes (outline/12 R2, R11, R14). */
    internal val markReviewedAction = object : DumbAwareAction("Mark as Reviewed", "Mark the selected change as reviewed", null) {
        override fun actionPerformed(e: AnActionEvent) = controller.markSelected(true)
        override fun update(e: AnActionEvent) {
            e.presentation.isEnabledAndVisible = selectedNodes().any { it !in controller.reviewed.reviewed }
        }
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    internal val unmarkReviewedAction = object : DumbAwareAction("Unmark Reviewed", "Remove the selected change's reviewed mark", null) {
        override fun actionPerformed(e: AnActionEvent) = controller.markSelected(false)
        override fun update(e: AnActionEvent) {
            e.presentation.isEnabledAndVisible = selectedNodes().any { it in controller.reviewed.reviewed }
        }
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    /** Turns off everything that hides rows; enabled while something does (outline/52 R3). */
    internal val clearFilterAction = object : DumbAwareAction(CLEAR_FILTER, "Show every change again", null) {
        override fun actionPerformed(e: AnActionEvent) = controller.clearFilter()
        override fun update(e: AnActionEvent) {
            e.presentation.isEnabled = filterActive()
        }
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    /** The nodes a mark of the selected row is put on; empty without a selection. */
    private fun selectedNodes() = selectedItem()?.let(controller.reviewed::nodesOf).orEmpty()

    internal val clearReviewedAction = object : DumbAwareAction(CLEAR_REVIEWED, "Remove every reviewed mark and review-later flag of this file", null) {
        override fun actionPerformed(e: AnActionEvent) = controller.askAndClearReviewedMarks()
        override fun update(e: AnActionEvent) {
            e.presentation.isEnabledAndVisible = controller.hasReviewedMarks()
        }
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    /** "Start This Review Over…": every mark of this diff's review, in every file (outline/57 R1). */
    internal val startReviewOverAction = object : DumbAwareAction(START_REVIEW_OVER, "Remove every reviewed mark and review-later flag of this review, in every file", null) {
        override fun actionPerformed(e: AnActionEvent) = controller.askAndStartReviewOver()
        override fun update(e: AnActionEvent) {
            e.presentation.isEnabledAndVisible = controller.canStartReviewOver()
        }
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    /** Copies this file's unfiltered summary from the kept result (changes-tree/10 R3, R10). */
    internal val copySummaryAction = CopyOutlineSummaryAction(controller)

    /** The context menu's "Go To" submenu: every action that moves to another row (outline/33 R2). */
    internal val goToGroup = DefaultActionGroup(GO_TO_MENU, GO_TO_ACTIONS.map { ActionManager.getInstance().getAction(it) }).apply {
        isPopup = true
    }

    /**
     * The row's context menu: the row's own actions, the move actions while they apply, the "Go To" submenu and Copy
     * Structural Summary, then Clear Reviewed Marks (outline/33 R1 to R3).
     */
    internal val reviewedActionGroup = DefaultActionGroup(
        markReviewedAction, unmarkReviewedAction, ActionManager.getInstance().getAction(REVIEW_LATER_ACTION),
        ActionManager.getInstance().getAction(REMOVE_REVIEW_LATER_ACTION), ActionManager.getInstance().getAction(COMMENT_ON_CHANGE_ACTION),
        ActionManager.getInstance().getAction(SHOW_REVIEW_THREADS_ACTION), ActionManager.getInstance().getAction(REPLY_OR_RESOLVE_ACTION),
        expandDeclarationAction,
        Separator.getInstance(),
        goToCrossFileMoveAction, compareCrossFileMoveAction, compareMovedCodeAction,
        Separator.getInstance(),
        goToGroup, copySummaryAction,
        Separator.getInstance(), clearReviewedAction, startReviewOverAction,
    ).apply { isPopup = true }

    /** The header with the buttons on its first row and the summary on its second (outline/15 R2, R3). */
    internal lateinit var header: JPanel
        private set
    internal lateinit var toolbar: ActionToolbar
        private set

    /** The header's "More" menu (outline/15 R6). */
    internal lateinit var overflowAction: DefaultActionGroup
        private set

    private val headerActions = JPanel(FlowLayout(FlowLayout.RIGHT, 0, 0)).apply { isOpaque = false }
    private val headerText = JPanel(BorderLayout()).apply { isOpaque = false }

    /** The width [summary] was last wrapped for. */
    private var wrappedWidth = -1

    /** Whether rows are drawn quieter, with their evidence in tooltips (outline/17 R1). */
    internal var quietRows: Boolean = SmartDiffSettings.getInstance().quieterOutlineRows
        set(value) {
            if (field == value) return
            field = value
            updateRowTooltips()
            measureRows()
        }

    /** The viewport's and the vertical scrollbar's width the rows were last measured for. */
    private var measuredWidth = -1

    /** The review progress and the navigation actions' shortcuts under the tree (outline/16 R12, R13). */
    internal val statusLine = WrappedLabel().apply {
        setComponentStyle(UIUtil.ComponentStyle.SMALL)
        border = JBUI.Borders.empty(2, 6)
        isVisible = false
    }

    /** "Show Key Hints", in the More menu and the status line's context menu (outline/35 R4, R5). */
    internal val showKeyHintsAction = object : DumbAwareToggleAction(SHOW_KEY_HINTS, SHOW_KEY_HINTS_DESCRIPTION, null) {
        override fun isSelected(e: AnActionEvent): Boolean = SmartDiffSettings.getInstance().showKeyHints
        override fun setSelected(e: AnActionEvent, state: Boolean) = setShowKeyHints(state)
        override fun update(e: AnActionEvent) {
            super.update(e)
            e.presentation.isEnabledAndVisible = SmartDiffSettings.getInstance().reviewNavigation
        }
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    /** While it runs, the status line says that all changes are reviewed (outline/16 R4). */
    internal val statusMessage = Timer(STATUS_MESSAGE_MILLIS) { updateStatusLine() }.apply { isRepeats = false }

    /** Shows [ALL_REVIEWED] while there is no status line to show it in; a test seam. */
    internal var balloonShower: (String) -> Unit = ::showBalloon

    /** The outline's rows, which the find field may show only some of (outline/18 R11). */
    private var items: List<OutlineItem> = emptyList()

    /** What the tree shows of [items]. */
    private var shownRows: List<OutlineFind.Row> = emptyList()

    /** The text of an outline without rows, when no find text hides them. */
    private var emptyText = ""

    /** What the filter hides, shown under [emptyText] while it hides every row (outline/52 R2). */
    private var emptyFilter = emptyList<String>()

    /** The row last selected while the find field is open; the field may hide it for a while (outline/18 R10). */
    private var findSelection: Pair<OutlineItem, OutlinePath>? = null

    internal val findField = SearchTextField(false)

    /** How many rows match, at the find field's right end (outline/18 R7). */
    internal val findCount = JBLabel()

    internal val findPanel = object : JPanel(BorderLayout()) {
        // The field shrinks with the outline, so it never widens the panel's minimum (outline/09 R1).
        override fun getMinimumSize(): Dimension = Dimension(0, preferredSize.height)
    }.apply {
        isOpaque = false
        isVisible = false
        border = JBUI.Borders.empty(0, 6, 2, 6)
    }

    private val top = JPanel(BorderLayout())

    /** What the help button last showed: whether the legend is on, and whether it was never opened (outline/20 R9, R12). */
    private var legendShown: Pair<Boolean, Boolean>? = null

    /** Holds the notice about the SMART Diff viewer under the header; it never widens the panel's minimum (outline/48 R1). */
    private val viewerNoticeHolder = object : JPanel(BorderLayout()) {
        override fun getMinimumSize(): Dimension = Dimension(0, preferredSize.height)
    }.apply { isVisible = false }

    /** The notice about the SMART Diff viewer while it shows (outline/48 R1). */
    internal var viewerNotice: JPanel? = null
        private set

    /** Holds the end-of-review panel in the status line's place; it never widens the outline's minimum (outline/40 R2). */
    private val endOfReviewHolder = object : JPanel(BorderLayout()) {
        override fun getMinimumSize(): Dimension = Dimension(0, preferredSize.height)
    }.apply { isVisible = false }

    /** Opens the label legend, while its setting is on (outline/20 R2, R11). */
    internal val legendAction = object : DumbAwareAction(LabelLegend.TITLE, null, AllIcons.Actions.Help) {
        override fun actionPerformed(e: AnActionEvent) = showLegend(e.inputEvent?.component as? JComponent ?: this@OutlinePanel)
        override fun update(e: AnActionEvent) {
            // The tooltip is the text alone; a description would repeat it.
            // outline/20 R9: until the legend was opened once, a dot on the button points to it.
            // outline/56 R3, R4: not before the third diff, and not while the viewer notice shows.
            val new = !SmartDiffSettings.getInstance().labelLegendHintShown && FirstRunTips.legendDotAllowed(viewerNotice != null)
            e.presentation.text = if (new) LEGEND_NEW_TOOLTIP else LEGEND_TOOLTIP
            e.presentation.icon = if (new) DotIcon.HELP else AllIcons.Actions.Help
            e.presentation.isEnabledAndVisible = SmartDiffSettings.getInstance().labelLegend
        }
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    /** Shows the legend's popup under a component; a test seam. */
    internal var legendShower: (JBPopup, JComponent) -> Unit = { popup, under -> popup.showUnderneathOf(under) }

    /** Opens the find field; it has the Find action's shortcut in the tree only (outline/18 R2, R3). */
    internal val findAction = findFieldAction(::openFind)
    internal val findUpAction = findFieldAction { stepFind(-1) }
    internal val findDownAction = findFieldAction { stepFind(1) }
    internal val findEnterAction = findFieldAction { IdeFocusManager.getGlobalInstance().requestFocus(tree, true) }
    internal val findCloseAction = findFieldAction { closeFind(focusTree = true) }
    private var findEnabled = false

    private val body = JPanel(CardLayout())
    private var updatingEngines = false
    /** Whether a selection made by this panel's own tree change scrolls the editors (outline/07). */
    private var scrollEditorsOnSelection = true
    private val scrollPane: JScrollPane = ScrollPaneFactory.createScrollPane(tree, true)
    private var wheelAccumulator = 0.0
    private var wheelSelectionChange = false

    init {
        name = "smartdiff.outline"

        val refresh = object : DumbAwareAction("Refresh", "Compare the two sides again", AllIcons.Actions.Refresh) {
            override fun actionPerformed(e: AnActionEvent) = controller.refresh()
            override fun getActionUpdateThread() = ActionUpdateThread.BGT
        }
        // outline/32 R1, R2: one menu with headed sections. The comment-only entry shows only while comment-only changes
        // are marked (outline/11 R8, R9); the relationship kinds only in the refactorings view (relationships/06 R1).
        // Every entry hides or shows rows, and "Clear Filter" turns them all off again (outline/52 R3, R7).
        // The section's header is the group's first child, so it hides with the group in the container tree.
        kindsAction = object : DefaultActionGroup(RELATIONSHIP_KINDS_SECTION, listOf(Separator(RELATIONSHIP_KINDS_SECTION)) + RelationshipKind.entries.map(::HideKindAction)) {
            override fun update(e: AnActionEvent) {
                val refactorings = SmartDiffSettings.getInstance().outlineView == OutlineView.REFACTORINGS
                e.presentation.isVisible = refactorings
                e.presentation.isEnabled = refactorings
                super.update(e)
            }
            override fun getActionUpdateThread() = ActionUpdateThread.EDT
        }.apply {
            templatePresentation.description = "Hide kinds of relationships from the refactorings view"
            isPopup = false
        }
        val filterActions = listOf(Separator(CHANGE_TYPES_SECTION)) + ChangeType.entries.map(::HideAction) +
            kindsAction +
            Separator(REVIEW_STATE_SECTION) + HideReviewedAction() + OnlyUnresolvedCommentsAction() +
            Separator(SHOW_ONLY_SECTION) + ShowOnly.entries.map(::ShowOnlyAction) +
            Separator(SHARED_FILTER) + clearFilterAction
        val filter = object : DefaultActionGroup(FILTER, filterActions) {
            // outline/32 R4: a dot on the icon and a tooltip while anything hides rows.
            override fun update(e: AnActionEvent) {
                super.update(e)
                val active = filterActive()
                e.presentation.icon = if (active) DotIcon.FILTER else AllIcons.General.Filter
                e.presentation.description = if (active) FILTER_ACTIVE else FILTER_DESCRIPTION
            }
            override fun getActionUpdateThread() = ActionUpdateThread.EDT
        }.apply {
            templatePresentation.description = FILTER_DESCRIPTION
            templatePresentation.icon = AllIcons.General.Filter
            isPopup = true
        }
        val settingsAction = OpenSmartDiffSettingsAction()
        // outline/41 R18: right after the settings action.
        val colorsAction = OpenColorSettingsAction()
        // outline/52 R8: folding hides no row, so it is not in the filter menu.
        val foldAction = FoldQuietDeclarationsAction()
        overflowAction = DefaultActionGroup(
            MORE,
            listOf(
                copySummaryAction, foldAction, Separator.getInstance(), refresh, settingsAction, colorsAction, showKeyHintsAction, Separator.getInstance(),
                minimiseAction,
            ),
        ).apply {
            templatePresentation.icon = AllIcons.Actions.More
            isPopup = true
        }
        toolbar = ActionManager.getInstance().createActionToolbar(
            "SmartDiffOutline",
            // outline/15 R2, outline/02 R7: Hide last, where a tool window's header has it.
            DefaultActionGroup(viewAction, filter, legendAction, overflowAction, hideAction),
            true,
        )
        toolbar.targetComponent = this

        engines.renderer = object : SimpleListCellRenderer<ComparisonEngine>() {
            override fun customize(list: JList<out ComparisonEngine>, value: ComparisonEngine?, index: Int, selected: Boolean, hasFocus: Boolean) {
                text = value?.displayName ?: ""
            }
        }
        engines.accessibleContext.accessibleName = "Comparison engine"
        engines.isVisible = false
        engines.addActionListener {
            val engine = engines.selectedItem as? ComparisonEngine
            if (!updatingEngines && engine != null) controller.chooseEngine(engine.id)
        }

        headerActions.add(engines)
        headerActions.add(toolbar.component)
        headerText.add(summary, BorderLayout.NORTH)
        headerText.add(usageNote, BorderLayout.SOUTH)
        summary.border = JBUI.Borders.emptyRight(6)
        // The first row's minimum is its whole width, so the panel never gets too narrow for its buttons (outline/15 R8).
        val firstRow = object : JPanel(BorderLayout()) {
            override fun getMinimumSize(): Dimension = preferredSize
        }.apply {
            isOpaque = false
            add(headerActions, BorderLayout.EAST)
        }
        header = JPanel(BorderLayout()).apply {
            border = JBUI.Borders.empty(2, 6, 2, 0)
            add(firstRow, BorderLayout.NORTH)
            add(headerText, BorderLayout.CENTER)
        }
        usageNote.foreground = UIUtil.getContextHelpForeground()
        usageNote.isVisible = false

        tree.isRootVisible = false
        tree.showsRootHandles = true
        tree.selectionModel.selectionMode = TreeSelectionModel.SINGLE_TREE_SELECTION
        tree.cellRenderer = Renderer()
        // outline/53 R9: a row can have a second line, so each row's height is its own; without one it is the theme's.
        tree.rowHeight = 0
        rowButtons = RowButtons(tree, object : RowButtons.Target {
            override val enabled: Boolean get() = SmartDiffSettings.getInstance().showReviewButtons
            override fun isMarkable(item: OutlineItem) = controller.reviewed.nodesOf(item).isNotEmpty()
            override fun allReviewed(item: OutlineItem) = !controller.isUnreviewed(item)
            override fun allLater(item: OutlineItem) = !controller.hasUnflagged(item)
            override fun toggleReviewed(item: OutlineItem) = controller.toggleReviewed(item)
            override fun toggleLater(item: OutlineItem) = controller.toggleLater(item)
            override fun canComment(item: OutlineItem) = controller.canComment(item)
            override fun comment(item: OutlineItem) = controller.commentOn(item)
        }, singleKeys = OutlineKeys::enabled, toggleKey = OutlineKeys::toggleKey)
        tree.accessibleContext.accessibleName = "Structural outline"
        tree.addTreeSelectionListener {
            if (!wheelSelectionChange) wheelAccumulator = 0.0
            // outline/26 R41: a row selected from an editor's review buttons leaves the editors as they are.
            select(selectedItem(), navigate = !quietSelection)
            controller.rowSelected(selectedItem())
        }
        // outline/38 R9: a click or key press in the tree is the reviewer's own use of the outline.
        tree.addMouseListener(object : MouseAdapter() {
            override fun mousePressed(e: MouseEvent) = controller.outlineUsed()

            // outline/64 R1, R20: with thread details, a click on a comment mark opens the row's thread popup.
            override fun mouseClicked(e: MouseEvent) {
                if (e.clickCount != 1 || !SwingUtilities.isLeftMouseButton(e) || !controller.showsThreadDetails) return
                val item = commentMarkAt(e.point) ?: return
                selectRow(item)
                controller.showThreadPopup(item, markPoint(item, e.x) ?: RelativePoint(e))
            }
        })
        tree.addKeyListener(object : KeyAdapter() {
            override fun keyPressed(e: KeyEvent) {
                controller.outlineUsed()
                if (e.keyCode == KeyEvent.VK_ENTER) selectedItem()?.let { controller.navigator.navigate(it); e.consume() }
                // outline/31 R2, outline/54 R1: single keys, Space among them, while the setting is on.
                val key = if (OutlineKeys.enabled()) OutlineKeys.of(e) else null
                // outline/54 R4: with review navigation off, Space toggles the mark as Shift+Space does.
                val plainSpace = key == OutlineKeys.Key.MARK_AND_NEXT && !SmartDiffSettings.getInstance().reviewNavigation
                if (key != null && !plainSpace) {
                    runKey(key)
                    e.consume()
                    return
                }
                // The outline tree has no speed search, so Space toggles the mark (outline/12 R2, outline/54 R4).
                if (e.keyCode == KeyEvent.VK_SPACE) {
                    selectedItem()?.let { controller.toggleReviewed(it) }
                    e.consume()
                }
            }

            override fun keyTyped(e: KeyEvent) {
                // outline/31 R6: a typed character, so every keyboard layout reaches it.
                if (e.keyChar == OutlineKeys.HELP_CHAR && OutlineKeys.enabled()) {
                    showKeys()
                    e.consume()
                }
            }
        })
        PopupHandler.installPopupMenu(tree, reviewedActionGroup, "SmartDiffOutlineReviewed")
        object : DoubleClickListener() {
            override fun onDoubleClick(event: MouseEvent): Boolean {
                // outline/28 R13: a double-click on a row's comment mark shows or hides its threads instead; with thread
                // details its first click has opened the thread popup, so the second does nothing (outline/64 R1).
                commentMarkAt(event.point)?.let {
                    if (!controller.showsThreadDetails) controller.showReviewThreads(it)
                    return true
                }
                val item = selectedItem() ?: return false
                controller.navigator.navigate(item)
                return true
            }
        }.installOn(tree)
        tree.addMouseWheelListener(::onTreeWheel)
        val resized = object : ComponentAdapter() {
            override fun componentResized(e: ComponentEvent) = rowWidthChanged()
            override fun componentShown(e: ComponentEvent) = rowWidthChanged()
            override fun componentHidden(e: ComponentEvent) = rowWidthChanged()
        }
        scrollPane.viewport.addComponentListener(resized)
        scrollPane.verticalScrollBar.addComponentListener(resized)
        updateRowTooltips()

        message.foreground = UIUtil.getContextHelpForeground()
        message.border = JBUI.Borders.empty(8)

        body.add(scrollPane, TREE)
        body.add(messageCard, MESSAGE)
        findCount.foreground = UIUtil.getContextHelpForeground()
        findCount.border = JBUI.Borders.emptyLeft(6)
        findField.textEditor.accessibleContext.accessibleName = "Find in the outline"
        findField.addDocumentListener(object : DocumentAdapter() {
            override fun textChanged(e: DocumentEvent) = findTextChanged()
        })
        findUpAction.registerCustomShortcutSet(CommonShortcuts.getMoveUp(), findField.textEditor)
        findDownAction.registerCustomShortcutSet(CommonShortcuts.getMoveDown(), findField.textEditor)
        findEnterAction.registerCustomShortcutSet(CommonShortcuts.ENTER, findField.textEditor)
        findCloseAction.registerCustomShortcutSet(CommonShortcuts.ESCAPE, findField.textEditor)
        findPanel.add(findField, BorderLayout.CENTER)
        findPanel.add(findCount, BorderLayout.EAST)
        setFindEnabled(SmartDiffSettings.getInstance().findInOutline)

        top.add(header, BorderLayout.NORTH)
        // The notice about the SMART Diff viewer (outline/48 R1); the find field is south.
        top.add(viewerNoticeHolder, BorderLayout.CENTER)
        add(top, BorderLayout.NORTH)
        add(body, BorderLayout.CENTER)
        // outline/35 R5: a right-click on the status line offers to hide the key hints.
        PopupHandler.installPopupMenu(statusLine, DefaultActionGroup(showKeyHintsAction), "SmartDiffOutlineStatusLine")
        add(JPanel(BorderLayout()).apply {
            add(endOfReviewHolder, BorderLayout.NORTH)
            add(statusLine, BorderLayout.CENTER)
        }, BorderLayout.SOUTH)
    }

    /**
     * The panel, not the tree, is the splitter's component, and a scroll pane does not pass the tree's minimum on. The
     * splitter honors this minimum, so the header and rows stay readable (outline/09 R1 to R3).
     */
    override fun getMinimumSize(): Dimension {
        val computed = super.getMinimumSize()
        return Dimension(maxOf(computed.width, outlineMinimumWidth()), computed.height)
    }

    /** Colors the summary again after the editor color scheme changed (outline/15 R5). */
    internal fun updateSummaryColors() = summary.render()

    /** Fits the summary, the status line and the end-of-review panel to a new width before their heights are asked for (outline/15 R3, outline/53 R4). */
    override fun doLayout() {
        if (width != wrappedWidth) {
            wrappedWidth = width
            summary.invalidate()
            renderStatusLine()
            statusLine.invalidate()
            endOfReviewWrapped.forEach { it.invalidate() }
        }
        super.doLayout()
    }

    private var commentMarksModel: Any? = null
    private var commentMarksLines: Pair<Set<Int>, Set<Int>>? = null
    private var commentMarksThreads: Any? = null
    private var commentMarksResult: CommentMarks.Result = CommentMarks.Result.EMPTY

    /**
     * The comment marks of the rows the tree shows, worked out again only when the rows, the commented lines or the
     * review threads change (outline/28 R2 to R4, outline/29 R3, R4).
     */
    internal fun commentMarks(): CommentMarks.Result {
        val lines = controller.commentedLines ?: return CommentMarks.Result.EMPTY
        val threads = controller.reviewThreads
        val model = tree.model
        if (model === commentMarksModel && lines === commentMarksLines && threads === commentMarksThreads) return commentMarksResult
        fun node(tree: DefaultMutableTreeNode): CommentMarks.Node = CommentMarks.Node(
            tree.userObject as OutlineItem,
            tree.children().toList().map { it as DefaultMutableTreeNode }.filter { it.userObject is OutlineItem }.map(::node),
        )
        val root = model.root as DefaultMutableTreeNode
        val roots = root.children().toList().map { it as DefaultMutableTreeNode }.filter { it.userObject is OutlineItem }.map(::node)
        commentMarksResult = CommentMarks.count(roots, lines.first, lines.second, threads?.first, threads?.second, controller::lineRange)
        commentMarksModel = model
        commentMarksLines = lines
        commentMarksThreads = threads
        return commentMarksResult
    }

    /** Redraws the rows and the status line for new commented lines, without comparing again (outline/28 R7, R18). */
    internal fun commentMarksChanged() {
        measureRows()
        tree.repaint()
        updateStatusLine()
        updateRowTooltips()
    }

    /**
     * The row whose comment mark is at [point] of the tree, or null (outline/28 R13). The row is drawn by the renderer
     * to find out where its mark is.
     */
    internal fun commentMarkAt(point: Point): OutlineItem? {
        val path = tree.getPathForLocation(point.x, point.y) ?: return null
        val node = path.lastPathComponent as? DefaultMutableTreeNode ?: return null
        val item = node.userObject as? OutlineItem ?: return null
        if (commentMarks().count(item) == 0) return null
        val bounds = tree.getPathBounds(path) ?: return null
        val row = tree.getRowForPath(path)
        val renderer = tree.cellRenderer.getTreeCellRendererComponent(
            tree, node, tree.isRowSelected(row), tree.isExpanded(row), node.isLeaf, row, false,
        ) as? Renderer ?: return null
        renderer.setBounds(0, 0, bounds.width, bounds.height)
        return item.takeIf { renderer.isOnMark(point.x - bounds.x, point.y - bounds.y) }
    }

    /**
     * Where the thread popup of [item] opens: below the row, at [x] of the tree or at the row's start, or null when the
     * tree does not show the row (outline/64 R1, R2).
     */
    internal fun markPoint(item: OutlineItem, x: Int? = null): RelativePoint? {
        val index = ReviewNavigation.find(changeRows(), item) ?: return null
        val bounds = tree.getPathBounds(TreePath(rowNodes()[index].path)) ?: return null
        return RelativePoint(tree, Point(x ?: bounds.x, bounds.y + bounds.height))
    }

    /** Whether the outline shows a row the review navigation stops at (outline/16 R12, R14). */
    internal fun hasChangeRows(): Boolean = changeRows().any { it.isChange }

    /** The tree's rows in their visible order, whatever the tree shows at the moment (outline/16 R10, R16). */
    internal fun changeRows(): List<ReviewNavigation.Row> = rowNodes().map { ReviewNavigation.row(it.userObject as OutlineItem) }

    /** The tree's nodes that hold a row, depth first. */
    private fun rowNodes(): List<DefaultMutableTreeNode> = (tree.model.root as DefaultMutableTreeNode).preorderEnumeration().toList()
        .map { it as DefaultMutableTreeNode }.filter { it.userObject is OutlineItem }

    /** Set while [selectRowQuietly] selects a row, so the selection does not move the editors. */
    private var quietSelection = false

    /** Selects the row that shows [item], when the tree shows it, without moving the editors (outline/26 R41). */
    internal fun selectRowQuietly(item: OutlineItem) {
        val nodes = rowNodes()
        val index = ReviewNavigation.find(changeRows(), item) ?: return
        val path = TreePath(nodes[index].path)
        quietSelection = true
        try {
            tree.selectionPath = path
        } finally {
            quietSelection = false
        }
        tree.scrollPathToVisible(path)
    }

    /** Selects no row, so a step from the top starts at the first row (outline/40 R5). */
    internal fun clearSelection() = tree.clearSelection()

    /** Selects the row that shows [item] as a click does, when the tree shows it (outline/16 R6). */
    internal fun selectRow(item: OutlineItem) {
        val nodes = rowNodes()
        val index = ReviewNavigation.find(changeRows(), item) ?: return
        val path = TreePath(nodes[index].path)
        tree.selectionPath = path
        tree.scrollPathToVisible(path)
    }

    /**
     * Shows a review navigation message, such as that no unreviewed change is left: in the status line for a while, or
     * in a balloon without one (outline/16 R4, R20, outline/21 R2, R6).
     */
    internal fun showStatusMessage(text: String) {
        updateStatusLine()
        // outline/35 R2: a line hidden only because it has no hints left still takes the message.
        if (!statusLineShown() || controller.isMinimised) {
            balloonShower(text)
            return
        }
        statusLine.isVisible = true
        statusLine.text = text
        statusLine.accessibleContext.accessibleName = text
        statusMessage.restart()
    }

    internal fun stopStatusMessage() = statusMessage.stop()

    /** Shows [text], plain, in a balloon over the outline. */
    internal fun showMessageBalloon(text: String) = showBalloon(escape(text))

    private fun showBalloon(text: String) {
        val target = if (isShowing) this else controller.viewer.component
        if (!target.isShowing) return
        JBPopupFactory.getInstance().createHtmlTextBalloonBuilder(text, MessageType.INFO, null)
            .setFadeoutTime(STATUS_MESSAGE_MILLIS.toLong())
            .createBalloon()
            .show(RelativePoint.getCenterOf(target), Balloon.Position.above)
    }

    /** Shows the review progress and each action's current shortcut, while the outline shows a change (outline/16 R12 to R14). */
    internal fun updateStatusLine() {
        // outline/52 R11: the header leaves out the progress the status line shows.
        summary.render()
        renderStatusLine()
    }

    /** Fills the status line, or leaves the message that shows in it. */
    private fun renderStatusLine() {
        val shown = statusLineShown()
        if (!shown) statusMessage.stop()
        if (statusMessage.isRunning) return
        // outline/53 R6: the end-of-review panel stands in the line's place.
        val parts = if (endOfReview != null) emptyList() else (if (shown) progressParts() else emptyList()) + listOf(absence).filter { it.isNotEmpty() }
        val hints = if (shown && endOfReview == null) keyHints() else emptyList()
        val all = (parts + hints).joinToString(SEPARATOR)
        val available = panelWidth() - statusLine.insets.left - statusLine.insets.right
        val metrics = statusLine.getFontMetrics(statusLine.font)
        val text = if (available <= 0) all else StatusHints.fit(parts, hints, keepLast = OutlineKeys.enabled()) { metrics.stringWidth(it) <= available }
        statusLine.foreground = UIUtil.getContextHelpForeground()
        statusLine.text = if (text.isEmpty()) "" else "<html>${escape(text)}</html>"
        // Hints left out for want of room are still read out.
        statusLine.accessibleContext.accessibleName = all
        // outline/35 R2: with the hints hidden and nothing else to say, the line takes no room.
        statusLine.isVisible = text.isNotEmpty()
    }

    /** The review progress and the comment counts of the status line. */
    private fun progressParts(): List<String> {
        val reviewed = controller.reviewed
        val count = reviewed.markable.count { it in reviewed.reviewed }
        // outline/26 R28: `K to review later` right after the reviewed count, or in its place.
        val progress = OutlineModel.reviewParts(
            count, reviewed.markable.size, reviewed.markable.count { it in reviewed.later }, reviewed.markable.count { it in reviewed.changed },
        )
        // outline/28 R8: the commented lines follow the reviewed count.
        return progress + listOfNotNull(CommentMarks.statusText(commentMarks()))
    }

    /**
     * The status line's key hints: the single keys in place of the actions' names and shortcuts while they are on
     * (outline/31 R9), and none while the hints are hidden (outline/35 R2).
     */
    private fun keyHints(): List<String> = when {
        !SmartDiffSettings.getInstance().showKeyHints -> emptyList()
        // outline/56 R3: the first two diffs show no key hints.
        !FirstRunTips.keyHintsAllowed() -> emptyList()
        OutlineKeys.enabled() -> OutlineKeys.statusHints()
        else -> REVIEW_NAVIGATION_ACTIONS.mapNotNull { id ->
            val shortcut = KeymapUtil.getFirstKeyboardShortcutText(id).ifEmpty { return@mapNotNull null }
            val name = ActionManager.getInstance().getAction(id)?.templatePresentation?.text ?: return@mapNotNull null
            "$name $shortcut"
        }
    }

    /** The room the panel's parts share, or 0 before it is laid out. */
    private fun panelWidth(): Int = (width - insets.left - insets.right).coerceAtLeast(0)

    /** Whether the outline has a status line at all: review navigation is on and a change is shown (outline/16 R12). */
    private fun statusLineShown(): Boolean = SmartDiffSettings.getInstance().reviewNavigation && hasChangeRows()

    /** Shows or hides the key hints in every open outline, without comparing again (outline/35 R4 to R7). */
    internal fun setShowKeyHints(show: Boolean) {
        val settings = SmartDiffSettings.getInstance()
        if (settings.showKeyHints == show) return
        settings.showKeyHints = show
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
    }


    /** A label whose height follows the panel's width, so a long line wraps (outline/15 R3, outline/16 R13). */
    internal open inner class WrappedLabel : JBLabel() {

        init {
            setAllowAutoWrapping(true)
        }

        /** The width this label has in the panel, or 0 before the panel is laid out. */
        protected open fun outerWidth(): Int = panelWidth()

        override fun getPreferredSize(): Dimension {
            val view = getClientProperty(BasicHTML.propertyKey) as? View
            val available = outerWidth() - insets.left - insets.right
            if (view == null || available <= 0) return super.getPreferredSize()
            // Height 0 lets the view choose its own; the spans are then those of the wrapped lines.
            view.setSize(available.toFloat(), 0f)
            return Dimension(available + insets.left + insets.right, ceil(view.getPreferredSpan(View.Y_AXIS)).toInt() + insets.top + insets.bottom)
        }

        /** The text wraps, so it never widens the panel's minimum (outline/09 R1, outline/15 R8). */
        override fun getMinimumSize(): Dimension = Dimension(0, preferredSize.height)
    }

    /**
     * The header's summary line. Its height follows the panel's width, so a long line wraps (outline/15 R3). It
     * shows [headerSummary] of the summary; its tooltip and its accessible name have the whole summary (outline/52 R10).
     * `Show all` and `N not analyzed` in it are links (outline/52 R1, outline/53 R2).
     */
    internal inner class SummaryLabel : WrappedLabel() {
        // Nullable: the superclass constructor calls updateUI() before this class's fields are set.
        private var parts: List<SummaryPart>? = null

        /** The whole summary, unfolded, as the accessible name has it (outline/15 R4). */
        internal val fullText: String get() = OutlineModel.summaryText(parts.orEmpty())

        init {
            val mouse = object : MouseAdapter() {
                override fun mouseClicked(e: MouseEvent) {
                    if (!SwingUtilities.isLeftMouseButton(e)) return
                    if (showAllBounds()?.contains(e.point) == true) controller.clearFilter()
                    else if (notAnalyzedBounds()?.contains(e.point) == true) goToUnanalyzed()
                }
                override fun mouseMoved(e: MouseEvent) {
                    cursor = if (showAllBounds()?.contains(e.point) == true || notAnalyzedBounds()?.contains(e.point) == true) Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) else null
                }
            }
            addMouseListener(mouse)
            addMouseMotionListener(mouse)
        }

        override fun outerWidth(): Int = (panelWidth() - header.insets.left - header.insets.right).coerceAtLeast(0)

        fun show(parts: List<SummaryPart>) {
            this.parts = parts
            render()
        }

        fun render() {
            val parts = parts.orEmpty()
            // outline/53 R7: with hidden changes left, the panel in the status line's place names no progress.
            val inStatusLine = statusLineShown() && (endOfReviewShown?.hidden?.count ?: 0) == 0
            val shown = headerSummary(parts, progressInStatusLine = inStatusLine, progressInToolbar = controller.showsToolbarCount())
            val full = fullText
            foreground = UIUtil.getContextHelpForeground()
            text = if (shown.isEmpty()) "" else summaryHtml(shown)
            toolTipText = full.takeIf { shown != parts }
            getAccessibleContext().accessibleName = full
        }

        /** Where "Show all" is drawn, or null while the summary has none (outline/52 R1). */
        internal fun showAllBounds(): Rectangle? = boundsOf { text -> text.lastIndexOf(SHOW_ALL).takeIf { it >= 0 }?.let { it until it + SHOW_ALL.length } }

        /** Where `N not analyzed` is drawn, or null while all source was analyzed (outline/53 R2). */
        internal fun notAnalyzedBounds(): Rectangle? = boundsOf { NOT_ANALYZED_PART.find(it)?.range }

        /** Where the part of the drawn text that [find] picks is. */
        private fun boundsOf(find: (String) -> IntRange?): Rectangle? {
            val view = getClientProperty(BasicHTML.propertyKey) as? View ?: return null
            val range = find(view.document.getText(0, view.document.length)) ?: return null
            val area = Rectangle(insets.left, insets.top, width - insets.left - insets.right, height - insets.top - insets.bottom)
            return view.modelToView(range.first, Position.Bias.Forward, range.last + 1, Position.Bias.Backward, area).bounds
        }

        override fun getToolTipText(event: MouseEvent): String? =
            if (notAnalyzedBounds()?.contains(event.point) == true) NOT_ANALYZED_TOOLTIP else super.getToolTipText(event)

        override fun updateUI() {
            super.updateUI()
            if (parts != null) render()
        }
    }

    /**
     * Registers the tree for tooltips while rows have them; setting the tree's own tooltip, the fallback beside the rows,
     * registers it only when there is one (outline/17 R3, R8).
     */
    private fun updateRowTooltips() {
        val manager = ToolTipManager.sharedInstance()
        if (quietRows || tree.toolTipText != null || controller.showsCommentMarks || SmartDiffSettings.getInstance().showReviewButtons) manager.registerComponent(tree) else manager.unregisterComponent(tree)
    }

    /** Measures the rows again for the outline's new width, once per width (outline/17 R9). */
    private fun rowWidthChanged() {
        val width = rowAreaWidth()
        if (!quietRows || width == measuredWidth) return
        measuredWidth = width
        measureRows()
    }

    /** Drops the tree's cached row sizes: setting the indent is Swing's way to do so, also with an unchanged value. */
    private fun measureRows() {
        (tree.ui as? BasicTreeUI)?.let { it.setLeftChildIndent(it.leftChildIndent) }
        tree.revalidate()
        tree.repaint()
    }

    /** The width rows are visible in: the viewport without a scrollbar drawn over it. */
    private fun rowAreaWidth(): Int {
        val bar = scrollPane.verticalScrollBar
        val overlay = if (bar.isVisible && !bar.isOpaque) (scrollPane.viewport.x + scrollPane.viewport.width - bar.x).coerceIn(0, bar.width) else 0
        return scrollPane.viewport.width - overlay
    }

    /** Lists the candidate engines in the dropdown, which is shown only when there is a choice (§4). */
    internal fun showEngines(selection: EngineSelection) {
        updatingEngines = true
        try {
            engines.removeAllItems()
            selection.candidates.forEach(engines::addItem)
            engines.selectedItem = selection.selected
            engines.isVisible = selection.offersChoice
        } finally {
            updatingEngines = false
        }
    }

    internal fun show(state: OutlineState) {
        controller.navigator.clear()
        absence = ""
        usageNote.isVisible = false
        when (state) {
            OutlineState.Hidden -> {
                showSummary(emptyList())
                setTree(emptyList())
            }
            OutlineState.Loading -> showMessage("Comparing…")
            is OutlineState.NoEngine -> showMessage("No comparison engine supports ${state.languageName} files. The native diff shows every change.")
            OutlineState.NoMovedLines -> showMessage("No moved lines found. The native diff shows every change.")
            is OutlineState.Shown -> when (state.result.status) {
                Status.UNSUPPORTED -> showFallback("Not supported", state)
                Status.TOO_LARGE -> showFallback("Too large to analyze", state)
                Status.FAILED -> showFallback("Analysis failed", state)
                Status.ANALYZED, Status.PARTIAL -> {
                    showSummary(state.summaryParts)
                    // relationships/09 R26: the note on moves gives way to one on usages.
                    val singleFile = if (state.usageNote == null) controller.singleFileNote() else null
                    usageNote.text = state.usageNote ?: singleFile.orEmpty()
                    usageNote.toolTipText = singleFile?.let { OutlineController.SINGLE_FILE_TOOLTIP }
                    usageNote.isVisible = usageNote.text.isNotEmpty()
                    setTree(state.items)
                    // outline/29 R18, R25: "No unresolved comments" wins while that filter hides something.
                    emptyText = if (controller.hidesWithoutUnresolved) NO_UNRESOLVED_COMMENTS else structureViewEmptyText(state.result, state.hiddenCount)
                    emptyFilter = if (state.hiddenCount > 0) filterLines() else emptyList()
                    updateEmptyText()
                    tree.toolTipText = structureViewTooltip(state.result)
                    updateRowTooltips()
                    showCard(TREE)
                }
            }
        }
        updateStatusLine()
        revalidate()
        repaint()
    }

    private fun showFallback(title: String, state: OutlineState.Shown) {
        val reason = state.result.fallbackReason?.let { ": $it" } ?: ""
        showMessage("$title$reason. The native diff shows every change.", fallbackLinks(state.result))
    }

    /** The links under a fallback message (outline/05 R13 to R15). */
    private fun fallbackLinks(result: ComparisonResult): List<Pair<String, () -> Unit>> {
        val timedOut = result.status == Status.FAILED && result.fallbackReason?.startsWith(ComparisonResult.TIMEOUT_REASON) == true
        return when {
            result.status == Status.TOO_LARGE || timedOut -> buildList {
                // R14: once is enough; a second refusal points to the settings only.
                if (!controller.analyzeAnyway) add(ANALYZE_ANYWAY to { controller.analyzeAnyway() })
                add(CHANGE_LIMITS to { limitsOpener() })
            }
            // R15: a file that could not be parsed is the file's problem, not the plugin's.
            result.status == Status.FAILED && result.fallbackReason?.contains("could not be parsed") != true ->
                listOf(REPORT_PROBLEM to { browser(FallbackReport.url(result, controller.languageName())) })
            else -> emptyList()
        }
    }

    private fun showSummary(parts: List<SummaryPart>) {
        summary.show(parts)
    }

    private fun showMessage(text: String, links: List<Pair<String, () -> Unit>> = emptyList()) {
        showSummary(emptyList())
        setTree(emptyList())
        message.text = "<html><div style='text-align:center'>${escape(text)}</div></html>"
        message.accessibleContext.accessibleName = text
        messageLinks.removeAll()
        links.forEach { (label, run) -> messageLinks.add(ActionLink(label) { run() }) }
        messageLinks.isVisible = links.isNotEmpty()
        showCard(MESSAGE)
    }

    private fun showCard(name: String) = (body.layout as CardLayout).show(body, name)

    private fun setTree(items: List<OutlineItem>) {
        this.items = items
        rowButtons?.clear()
        showRows()
    }

    /** Shows [items], or those of them the find text leaves (outline/18 R4, R12). */
    private fun showRows() {
        val query = findQuery()
        shownRows = OutlineFind.filter(items, query, quietRows)
        val root = DefaultMutableTreeNode()
        fun add(parent: DefaultMutableTreeNode, row: OutlineFind.Row) {
            val node = DefaultMutableTreeNode(row.item)
            parent.add(node)
            row.children.forEach { add(node, it) }
        }
        shownRows.forEach { add(root, it) }
        tree.model = DefaultTreeModel(root)
        expand(root, all = query != null)
        val count = if (query == null) null else OutlineFind.count(shownRows)
        findCount.text = when (count) {
            null -> ""
            1 -> "1 match"
            else -> "$count matches"
        }
    }

    /** What the open find field looks for; null when it is closed or blank. */
    private fun findQuery(): OutlineFind.Query? = if (findPanel.isVisible) OutlineFind.Query.of(findField.text) else null

    private fun findFieldAction(action: () -> Unit) = object : DumbAwareAction() {
        override fun actionPerformed(e: AnActionEvent) = action()
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    /** Shows the `?` popup over the tree; a test seam (outline/31 R6). */
    internal var keysShower: (JBPopup, JComponent) -> Unit = { popup, over -> popup.showInCenterOf(over) }

    /**
     * Does what the key's action does, on the selected row, the way the action would find this outline (outline/31 R2 to
     * R5): each branch checks what the action's update checks, so a key does nothing where its action is hidden.
     * The controller is called directly because the platform's action runner waits for the focus to settle first.
     */
    internal fun runKey(key: OutlineKeys.Key) {
        val settings = SmartDiffSettings.getInstance()
        val item = selectedItem()
        when (key) {
            OutlineKeys.Key.MARK_AND_NEXT -> if (settings.reviewNavigation && hasChangeRows()) controller.markAndNext()
            OutlineKeys.Key.TOGGLE -> item?.let(controller::toggleReviewed)
            OutlineKeys.Key.NEXT -> if (settings.reviewNavigation && hasChangeRows()) controller.goToChange(forward = true)
            OutlineKeys.Key.PREVIOUS -> if (settings.reviewNavigation && hasChangeRows()) controller.goToChange(forward = false)
            OutlineKeys.Key.LATER -> item?.takeIf { controller.reviewed.nodesOf(it).isNotEmpty() }?.let(controller::toggleLater)
            OutlineKeys.Key.COMMENT -> item?.takeIf(controller::canComment)?.let(controller::commentOn)
            OutlineKeys.Key.NEXT_UNRESOLVED, OutlineKeys.Key.PREVIOUS_UNRESOLVED ->
                if (controller.showsThreadDetails && commentMarks().hasUnresolved) {
                    controller.goToCommentedChange(forward = key == OutlineKeys.Key.NEXT_UNRESOLVED, unresolvedOnly = true)
                }
            OutlineKeys.Key.EXPAND ->
                item?.takeIf { ExpandDeclaration.wouldExpand(controller.oldEditor, controller.newEditor, it) }?.let(controller::expandDeclaration)
        }
    }

    /** The `?` popup: every key and what it does (outline/31 R6). */
    internal fun showKeys() {
        val rows = OutlineKeys.help().joinToString("") { (key, text) ->
            "<tr><td style='padding-right:16px'>${escape(text)}</td><td><b>${escape(key)}</b></td></tr>"
        }
        val label = JBLabel("<html><table>$rows</table></html>").apply { border = JBUI.Borders.empty(6, 10) }
        // outline/35 R6: the popup ends with a link that hides or shows the key hints in the status line.
        val shown = SmartDiffSettings.getInstance().showKeyHints
        val toggle = HyperlinkLabel(if (shown) HIDE_KEY_HINTS_LINK else SHOW_KEY_HINTS_LINK).apply {
            border = JBUI.Borders.empty(0, 10, 8, 10)
        }
        val content = JPanel(BorderLayout()).apply {
            add(label, BorderLayout.CENTER)
            if (SmartDiffSettings.getInstance().reviewNavigation) add(toggle, BorderLayout.SOUTH)
        }
        val popup = JBPopupFactory.getInstance().createComponentPopupBuilder(content, null)
            .setTitle(OutlineKeys.HELP_TITLE)
            .setRequestFocus(false)
            .setCancelOnClickOutside(true)
            .setCancelKeyEnabled(true)
            .createPopup()
        toggle.addHyperlinkListener {
            setShowKeyHints(!shown)
            popup.cancel()
        }
        keysShower(popup, tree)
    }

    /** Opens the label legend under [component], after which the button never has a dot again (outline/20 R3, R10). */
    private fun showLegend(component: JComponent) {
        if (!SmartDiffSettings.getInstance().labelLegend) return
        legendShower(LabelLegend.popup(SmartDiffSettings.getInstance()), component)
        legendOpened()
    }

    /** Takes the dot off the button of every open outline, for good (outline/20 R10). */
    private fun legendOpened() {
        val settings = SmartDiffSettings.getInstance()
        if (settings.labelLegendHintShown) return
        settings.labelLegendHintShown = true
        updateLegend()
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
    }

    /** Updates the help button after the legend's setting or its dot changed (outline/20 R9 to R12). */
    internal fun updateLegend() {
        val settings = SmartDiffSettings.getInstance()
        val wanted = settings.labelLegend to (!settings.labelLegendHintShown && FirstRunTips.legendDotAllowed(viewerNotice != null))
        if (legendShown == wanted) return
        legendShown = wanted
        toolbar.updateActionsAsync()
    }

    /** Shows the notice about the SMART Diff viewer with [text], or takes it away for null (outline/48 R1, R8). */
    internal fun showViewerNotice(text: String?) {
        if (text == viewerNotice?.accessibleContext?.accessibleName) return
        viewerNotice?.let(viewerNoticeHolder::remove)
        viewerNotice = text?.let { createViewerNotice(it).also { notice -> viewerNoticeHolder.add(notice, BorderLayout.CENTER) } }
        viewerNoticeHolder.isVisible = text != null
        // outline/56 R4: the legend's dot waits while the notice shows.
        if (::toolbar.isInitialized) updateLegend()
        revalidate()
        repaint()
    }

    /** The links of the notice about the SMART Diff viewer, in order, for the tests. */
    internal val viewerNoticeLinks: List<HyperlinkLabel>
        get() = viewerNotice?.let { UIUtil.findComponentsOfType(it, HyperlinkLabel::class.java) }.orEmpty()

    /** In the look of an editor notification, with its two links on a line of their own (outline/48 R1). */
    private fun createViewerNotice(text: String) = JPanel(BorderLayout()).apply {
        name = VIEWER_NOTICE_NAME
        background = JBUI.CurrentTheme.Banner.INFO_BACKGROUND
        border = JBUI.Borders.empty(4, 6)
        accessibleContext.accessibleName = text
        val links = JPanel(FlowLayout(FlowLayout.LEFT, 0, 0)).apply {
            isOpaque = false
            add(HyperlinkLabel(VIEWER_NOTICE_SWITCH).apply { addHyperlinkListener { controller.switchToSmartDiffViewer() } })
            add(HyperlinkLabel(VIEWER_NOTICE_NOT_NOW).apply {
                border = JBUI.Borders.emptyLeft(12)
                addHyperlinkListener { controller.dismissViewerNotice() }
            })
        }
        add(JBLabel("<html>$text</html>"), BorderLayout.NORTH)
        add(links, BorderLayout.SOUTH)
    }

    /** The end-of-review panel while it shows (outline/40 R2). */
    internal var endOfReview: JPanel? = null
        private set

    /** What the shown end-of-review panel says, or null while none is shown. */
    internal var endOfReviewShown: EndOfReview? = null
        private set

    /** Its links, in order, for the tests. */
    internal val endOfReviewLinks: List<ActionLink>
        get() = endOfReview?.let { panel -> UIUtil.findComponentsOfType(panel, ActionLink::class.java) }.orEmpty()

    /** The panel's lines that wrap at the outline's width. */
    private var endOfReviewWrapped: List<WrappedLabel> = emptyList()

    /** Shows or replaces the end-of-review panel with [state] (outline/40 R2 to R6). */
    internal fun showEndOfReview(state: EndOfReview) {
        statusMessage.stop()
        endOfReview?.let(endOfReviewHolder::remove)
        endOfReview = createEndOfReview(state).also { endOfReviewHolder.add(it, BorderLayout.CENTER) }
        endOfReviewShown = state
        endOfReviewHolder.isVisible = true
        updateStatusLine()
        revalidate()
        repaint()
    }

    /** Takes the end-of-review panel away, which brings the status line back (outline/40 R7, R8). */
    internal fun hideEndOfReview() {
        val shown = endOfReview ?: return
        endOfReviewHolder.remove(shown)
        endOfReview = null
        endOfReviewShown = null
        endOfReviewWrapped = emptyList()
        endOfReviewHolder.isVisible = false
        updateStatusLine()
        revalidate()
        repaint()
    }

    /** The panel in the look of an editor notification: the title, a line for each thing left with its links, and the copy link. */
    private fun createEndOfReview(state: EndOfReview) = JPanel(BorderLayout()).apply {
        background = JBUI.CurrentTheme.Banner.SUCCESS_BACKGROUND
        border = JBUI.Borders.empty(4, 6)
        accessibleContext.accessibleName = state.title
        val lines = JPanel(VerticalLayout(JBUI.scale(2))).apply { isOpaque = false }
        val close = InplaceButton(IconButton("Close", AllIcons.Actions.Close, AllIcons.Actions.CloseHovered)) { hideEndOfReview() }
        close.accessibleContext.accessibleName = "Close"
        // outline/53 R7: the title and the sentence about hidden changes wrap, so they are whole in a narrow outline too.
        val around = insets.left + insets.right + close.preferredSize.width
        fun wrapped(text: String): WrappedLabel = object : WrappedLabel() {
            override fun outerWidth(): Int = (super.outerWidth() - around).coerceAtLeast(0)
        }.also {
            it.text = "<html>${escape(text)}</html>"
            it.accessibleContext.accessibleName = text
            endOfReviewWrapped = endOfReviewWrapped + it
            lines.add(it)
        }
        endOfReviewWrapped = emptyList()
        wrapped(state.title).font = JBFont.label().asBold()
        fun row(vararg parts: JComponent) = lines.add(JPanel(FlowLayout(FlowLayout.LEFT, 0, 0)).apply {
            isOpaque = false
            parts.forEach(::add)
        })
        fun goToFirst(text: String, action: () -> Unit) = row(JBLabel("$text "), ActionLink(GO_TO_FIRST) { action() })
        if (state.later > 0) goToFirst(EndOfReview.laterText(state.later)) { controller.goToFirstLater() }
        if (state.unresolved > 0) goToFirst(EndOfReview.unresolvedText(state.unresolved)) { controller.goToFirstUnresolved() }
        if (state.hidden.count > 0) {
            wrapped(state.hidden.text)
            if (state.hidden.canShow) row(ActionLink(EndOfReview.showThemText(state.hidden.count)) { controller.showHidden() })
            row(ActionLink(EndOfReview.markThemText(state.hidden.count)) { controller.markHiddenReviewed() })
        }
        if (state.canCopy) row(ActionLink(copySummaryAction.templatePresentation.text) { controller.copyStructuralSummary() })
        add(lines, BorderLayout.CENTER)
        add(JPanel(BorderLayout()).apply { isOpaque = false; add(close, BorderLayout.NORTH) }, BorderLayout.EAST)
    }

    /** Selects what was not analyzed: the Unanalyzed group, or the first unanalyzed change; a filter or find text that hides it goes (outline/53 R2, R3). */
    private fun goToUnanalyzed() {
        fun find(): DefaultMutableTreeNode? {
            val nodes = rowNodes()
            return nodes.firstOrNull { (it.userObject as OutlineItem).kind == ItemKind.UNANALYZED_GROUP }
                ?: nodes.firstOrNull { Tag.UNANALYZED in (it.userObject as OutlineItem).tags }
        }
        if (find() == null) controller.showEverything()
        find()?.let { selectPath(TreePath(it.path), scrollEditors = true) }
    }

    /** Whether the filter or the find field may hide a change. */
    internal fun mayHideRows(): Boolean = filterActive() || findQuery() != null

    /** Adds or removes the find field and its shortcut (outline/18 R14, R15). */
    internal fun setFindEnabled(enabled: Boolean) {
        if (enabled == findEnabled) return
        findEnabled = enabled
        if (enabled) {
            ActionManager.getInstance().getAction(IdeActions.ACTION_FIND)?.let { findAction.registerCustomShortcutSet(it.shortcutSet, tree) }
            top.add(findPanel, BorderLayout.SOUTH)
        } else {
            closeFind(focusTree = false)
            findAction.unregisterCustomShortcutSet(tree)
            top.remove(findPanel)
        }
    }

    private fun openFind() {
        if (!findEnabled) return
        if (!findPanel.isVisible) {
            findSelection = null
            findPanel.isVisible = true
            revalidate()
            repaint()
        }
        IdeFocusManager.getGlobalInstance().requestFocus(findField.textEditor, true)
        findField.selectText()
    }

    /** Clears and closes the find field and shows every row again, with the selection kept (outline/18 R10). */
    internal fun closeFind(focusTree: Boolean) {
        if (!findPanel.isVisible) return
        val filtered = findQuery() != null
        rememberFindSelection()
        findPanel.isVisible = false
        findField.text = ""
        if (filtered) {
            showRows()
            restoreFindSelection()
            updateEmptyText()
            updateStatusLine()
            controller.updateEndOfReview()
        }
        findSelection = null
        if (focusTree) IdeFocusManager.getGlobalInstance().requestFocus(tree, true)
        revalidate()
        repaint()
    }

    /** Shows the rows the new find text leaves; a row it hides is selected again once it is back. */
    private fun findTextChanged() {
        if (!findPanel.isVisible) return
        rememberFindSelection()
        showRows()
        restoreFindSelection()
        updateEmptyText()
        updateStatusLine()
        controller.updateEndOfReview()
    }

    /** The empty outline's text; with rows hidden by the filter, also what the filter hides and a link that clears it (outline/52 R2). */
    private fun updateEmptyText() {
        if (findQuery() != null) {
            tree.emptyText.text = NO_MATCHING_ROWS
            return
        }
        tree.emptyText.text = emptyText
        if (emptyFilter.isEmpty()) return
        emptyFilter.forEach { tree.emptyText.appendLine(it) }
        tree.emptyText.appendLine(CLEAR_FILTER, SimpleTextAttributes.LINK_PLAIN_ATTRIBUTES) { controller.clearFilter() }
    }

    private fun rememberFindSelection() {
        val item = selectedItem() ?: return
        findSelection = item to (selectedPath() ?: return)
    }

    private fun restoreFindSelection() {
        val (item, path) = findSelection ?: return
        val node = rowNodes().firstOrNull { it.userObject === item }
        if (node != null) selectPath(TreePath(node.path), scrollEditors = false) else reveal(path, scrollEditors = false, exact = true)
    }

    /** Selects the next ([step] 1) or previous (-1) matching row and shows it as a click does (outline/18 R8). */
    private fun stepFind(step: Int) {
        val query = findQuery()
        val nodes = rowNodes()
        val selected = tree.selectionPath?.lastPathComponent
        var i = nodes.indexOfFirst { it === selected }
        if (i < 0) i = if (step > 0) -1 else nodes.size
        i += step
        while (i in nodes.indices) {
            val item = nodes[i].userObject as OutlineItem
            if (query == null || query.matches(item, quietRows)) return selectPath(TreePath(nodes[i].path), scrollEditors = true)
            i += step
        }
    }

    /** Whether the tree shows [item]; the find field may hide it. */
    internal fun isShown(item: OutlineItem): Boolean = rowNodes().any { it.userObject === item }

    /** Expands everything except the formatting-only groups and the relationship rows, which start collapsed (§10, R9). */
    private fun expand(node: DefaultMutableTreeNode, all: Boolean = false) {
        for (child in node.children()) {
            child as DefaultMutableTreeNode
            val item = child.userObject as OutlineItem
            if (child.isLeaf) continue
            if (!all && (item.kind == ItemKind.FORMATTING_GROUP || item.kind == ItemKind.RELATIONSHIP)) continue
            tree.expandPath(TreePath(child.path))
            expand(child, all)
        }
    }

    /**
     * Selects the row of [path], or the nearest row above it that is shown, and scrolls it into view. With [exact] it
     * selects only the row itself. Returns whether it selected a row.
     */
    internal fun reveal(path: OutlinePath, scrollEditors: Boolean = true, exact: Boolean = false): Boolean {
        val root = tree.model.root as DefaultMutableTreeNode
        val items = root.children().toList().map { (it as DefaultMutableTreeNode).userObject as OutlineItem }
        var node = root
        for (item in path.find(items)) {
            node = node.children().toList().map { it as DefaultMutableTreeNode }.firstOrNull { it.userObject === item } ?: break
        }
        if (node === root || (exact && node.level != path.steps.size)) return false
        selectPath(TreePath(node.path), scrollEditors)
        return true
    }

    private fun selectPath(treePath: TreePath, scrollEditors: Boolean) {
        val previous = this.scrollEditorsOnSelection
        this.scrollEditorsOnSelection = scrollEditors
        try {
            tree.selectionPath = treePath
        } finally {
            this.scrollEditorsOnSelection = previous
        }
        tree.scrollPathToVisible(treePath)
    }

    internal fun selectedItem(): OutlineItem? =
        (tree.selectionPath?.lastPathComponent as? DefaultMutableTreeNode)?.userObject as? OutlineItem

    /** The selected row by title and ancestors, so it can be selected again after the grouped result replaces the model. */
    internal fun selectedPath(): OutlinePath? {
        val path = tree.selectionPath ?: return null
        val items = path.path.drop(1).mapNotNull { (it as? DefaultMutableTreeNode)?.userObject as? OutlineItem }
        return if (items.isEmpty()) null else OutlinePath.of(items)
    }

    private fun select(item: OutlineItem?, navigate: Boolean = true) {
        if (navigate) controller.navigator.select(item, scrollEditorsOnSelection)
        val absent = when {
            item == null || item.isGroup || (item.oldRange == null && item.newRange == null) -> ""
            item.oldRange == null -> "Not present on the old side"
            item.newRange == null -> "Not present on the new side"
            else -> ""
        }
        if (absent == absence) return
        absence = absent
        renderStatusLine()
    }

    private fun onTreeWheel(event: MouseWheelEvent) {
        if (event.isShiftDown || tree.selectionPath == null) {
            forwardWheel(event)
            return
        }
        event.consume()
        val rotation = event.preciseWheelRotation
        if (rotation == 0.0) return
        if (wheelAccumulator != 0.0 && rotation * wheelAccumulator < 0.0) wheelAccumulator = 0.0
        wheelAccumulator += rotation
        while (wheelAccumulator >= 1.0) {
            if (stepSelection(1)) wheelAccumulator -= 1.0 else {
                wheelAccumulator = 1.0
                break
            }
        }
        while (wheelAccumulator <= -1.0) {
            if (stepSelection(-1)) wheelAccumulator += 1.0 else {
                wheelAccumulator = -1.0
                break
            }
        }
    }

    private fun stepSelection(direction: Int): Boolean {
        val current = tree.selectionPath ?: return false
        val row = tree.getRowForPath(current)
        if (row < 0) return false
        var i = row + direction
        while (i in 0 until tree.rowCount) {
            val path = tree.getPathForRow(i) ?: break
            val item = (path.lastPathComponent as? DefaultMutableTreeNode)?.userObject as? OutlineItem
            if (item != null && !item.isGroup) {
                wheelSelectionChange = true
                try {
                    tree.selectionPath = path
                    tree.scrollPathToVisible(path)
                } finally {
                    wheelSelectionChange = false
                }
                return true
            }
            i += direction
        }
        return false
    }

    private fun forwardWheel(event: MouseWheelEvent) {
        scrollPane.dispatchEvent(SwingUtilities.convertMouseEvent(tree, event, scrollPane))
    }

    /** Whether a filter of the menu hides rows of this outline (outline/32 R4). */
    internal fun filterActive(): Boolean = filterLines().isNotEmpty()

    /** What the filter hides or shows only, in short lines in the menu's order (outline/52 R2). */
    internal fun filterLines(): List<String> {
        val settings = SmartDiffSettings.getInstance()
        val types = ChangeType.forOutline(settings.markCommentOnly, settings.markRewriteOnly).filter { it in settings.hiddenChangeTypes }
        val kinds = if (settings.outlineView == OutlineView.REFACTORINGS) settings.hiddenRelationshipKinds else emptySet()
        return hiddenLines(types.map { it.text }) + hiddenLines(kinds.map(::relationshipKindText)) + listOfNotNull(
            "Hidden: reviewed changes".takeIf { settings.hideReviewed },
            "Only unresolved comments".takeIf { controller.onlyUnresolvedComments },
            when (settings.showOnly) {
                ShowOnly.ALL -> null
                ShowOnly.REVIEW_LATER -> "Only review later"
                ShowOnly.CHANGED_SINCE_REVIEW -> "Only changed since review"
            },
        )
    }

    /** One entry of the filter menu: checked while changes of [type] are hidden. */
    private inner class HideAction(private val type: ChangeType) : DumbAwareToggleAction(type.text) {
        override fun isSelected(e: AnActionEvent): Boolean = type in SmartDiffSettings.getInstance().hiddenChangeTypes
        override fun setSelected(e: AnActionEvent, state: Boolean) = controller.setHidden(type, state)
        override fun update(e: AnActionEvent) {
            super.update(e)
            if (type == ChangeType.COMMENT_ONLY) e.presentation.isEnabledAndVisible = SmartDiffSettings.getInstance().markCommentOnly
            if (type == ChangeType.REWRITE_ONLY) e.presentation.isEnabledAndVisible = SmartDiffSettings.getInstance().markRewriteOnly
        }
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    /** The filter menu's "Hide Reviewed" checkbox (outline/12 R12). */
    private inner class HideReviewedAction : DumbAwareToggleAction(HIDE_REVIEWED) {
        override fun isSelected(e: AnActionEvent): Boolean = SmartDiffSettings.getInstance().hideReviewed
        override fun setSelected(e: AnActionEvent, state: Boolean) = controller.setHideReviewed(state)
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    /** One of the filter menu's choices of which changes to show by their review state (outline/52 R5). */
    private inner class ShowOnlyAction(private val only: ShowOnly) : DumbAwareToggleAction(showOnlyText(only)) {
        override fun isSelected(e: AnActionEvent): Boolean = SmartDiffSettings.getInstance().showOnly == only
        // Choosing the selected one again keeps it: one of them is always on.
        override fun setSelected(e: AnActionEvent, state: Boolean) {
            if (state) controller.setShowOnly(only)
        }
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    /**
     * The filter menu's "Show Only Unresolved Comments" checkbox, after "Hide Reviewed", for this diff window
     * only and shown only while the outline has thread details (outline/29 R15 to R17).
     */
    private inner class OnlyUnresolvedCommentsAction : DumbAwareToggleAction(ONLY_UNRESOLVED_COMMENTS) {
        override fun isSelected(e: AnActionEvent): Boolean = controller.onlyUnresolvedComments
        override fun setSelected(e: AnActionEvent, state: Boolean) = controller.setOnlyUnresolvedComments(state)
        override fun update(e: AnActionEvent) {
            super.update(e)
            e.presentation.isEnabledAndVisible = controller.showsThreadDetails
        }
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    /** The "More" menu's "Fold Minor Declarations in Editors" checkbox, for this diff window only (outline/25 R2, R3). */
    private inner class FoldQuietDeclarationsAction : DumbAwareToggleAction(FOLD_QUIET_DECLARATIONS) {
        override fun isSelected(e: AnActionEvent): Boolean = controller.isFoldingQuietDeclarations
        override fun setSelected(e: AnActionEvent, state: Boolean) = controller.setFoldQuietDeclarations(state)
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    /** One entry of the relationship menu: checked while relationships of [kind] are hidden (relationships/06 R14). */
    private inner class HideKindAction(private val kind: RelationshipKind) : DumbAwareToggleAction(relationshipKindText(kind)) {
        override fun isSelected(e: AnActionEvent): Boolean = kind in SmartDiffSettings.getInstance().hiddenRelationshipKinds
        override fun setSelected(e: AnActionEvent, state: Boolean) = controller.setHiddenRelationshipKind(kind, state)
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    /** Draws an item as [appendItem] does; while rows are quiet, shortened to the outline's width (outline/17 R7 to R9). */
    private inner class Renderer : ColoredTreeCellRenderer(), SecondLine {

        /** The full text of a shortened or a relationship row; null when the drawn text is the accessible name. */
        private var fullText: String? = null

        /** Whether the row's indent is being looked up, which may draw the same row to measure it. */
        private var lookingUpIndent = false

        /** The number of commented lines, or with thread details of threads, of the drawn row, 0 without a comment mark (outline/28 R2, outline/29 R3). */
        private var markCount = 0

        /** The drawn row's unresolved threads, 0 without thread details (outline/29 R6). */
        private var markUnresolved = 0

        /** What the drawn row's mark says, for its tooltip and the accessible name (outline/28 R5, outline/29 R8). */
        private var markText = ""

        /** The drawn row's threads, for the tooltip's preview; empty without thread details (outline/29 R9). */
        private var markThreads: List<ReviewThreadInfo> = emptyList()

        /** The row's text without its comment mark, for the accessible name (outline/28 R5). */
        private var unmarkedText: String? = null

        override fun customizeCellRenderer(tree: JTree, value: Any?, selected: Boolean, expanded: Boolean, leaf: Boolean, row: Int, hasFocus: Boolean) {
            val node = value as? DefaultMutableTreeNode
            val item = node?.userObject as? OutlineItem
            val marks = commentMarks()
            markCount = item?.let { marks.count(it) } ?: 0
            markUnresolved = item?.let { marks.unresolved(it) } ?: 0
            markText = if (item != null && markCount > 0) CommentMarks.text(marks, item) else ""
            markThreads = if (item != null && marks.details) marks.rows[item]?.threads.orEmpty() else emptyList()
            icon = null
            hasSecondLine = false
            try {
                customizeRow(node, item)
            } finally {
                appendMark()
            }
        }

        /** Whether the drawn row is reviewed, for its accessible name (outline/12 R4). */
        private var drawnReviewed = false

        /** [drawn] as a screen reader reads it: a reviewed row says `reviewed` in words, not with its check mark (outline/12 R4). */
        private fun reviewedName(row: String): String {
            // outline/51 R7: the marker of `changed since review` is only for the eye.
            val drawn = row.replace("$CHANGED_SINCE_REVIEW_MARK $CHANGED_SINCE_REVIEW_LABEL", CHANGED_SINCE_REVIEW_LABEL)
            return if (drawnReviewed) drawn.removePrefix("$REVIEWED_MARK ").let { if (it.contains("  ")) "$it, $REVIEWED_LABEL" else "$it  $REVIEWED_LABEL" } else drawn
        }

        private fun customizeRow(node: DefaultMutableTreeNode?, item: OutlineItem?) {
            drawnReviewed = item?.reviewed == true
            if (node == null || item == null || !quietRows) {
                fullText = null
                toolTipText = null
                if (item != null) appendItem(this, item, query = findQuery())
                return
            }
            val available = if (lookingUpIndent) 0 else rowAreaWidth() - indent(node) - markWidth()
            // Looking up the indent may have drawn the row into this component.
            clear()
            var labels = rowLabels(item, quiet = true)
            val query = findQuery()
            var drawn = RowShortener.Row(SignatureTitles.shown(item), labels.map { it.text })
            appendRow(this, item, drawn, labels, query, drawn.title)
            var full = drawn
            var noteCut = false
            val note = labels.firstOrNull { it.isNote }
            if (available > 0 && firstLineWidth() > available && note != null) {
                // outline/53 R8: what the row is related to goes on a line of its own, which has the comment mark's room too.
                noteCut = !showSecondLine(note, available + markWidth(), query)
                labels = labels - note
                drawn = RowShortener.Row(full.title, labels.map { it.text })
                full = drawn
                clear()
                appendRow(this, item, drawn, labels, query, full.title)
            }
            if (available > 0 && firstLineWidth() > available) {
                drawn = RowShortener.shorten(full.title, full.labels) { shorter ->
                    clear()
                    appendRow(this, item, shorter, labels, query, full.title)
                    firstLineWidth() <= available
                }
                clear()
                appendRow(this, item, drawn, labels, query, full.title)
            }
            val hasText = drawn != full || noteCut || item.kind == ItemKind.RELATIONSHIP
            // The second line is not in the drawn text, so a row that has one is read out in full.
            fullText = if (hasText || hasSecondLine) rowDescription(item) else null
            toolTipText = if (hasText) rowTooltip(item) else null
        }

        /** The row's second line, for what it is related to while the row does not fit on one line (outline/53 R8). */
        private val secondLine = SimpleColoredComponent().apply { isOpaque = false }

        /** Whether the drawn row has a [secondLine]. */
        private var hasSecondLine = false

        /** Set while the first line is painted, which then sees only its own height. */
        private var paintingFirstLine = false

        override val secondLineText: String? get() = if (hasSecondLine) secondLine.getCharSequence(false).toString() else null

        /** Where the title starts after a reviewed row's check mark; the second line starts there too. */
        override var secondLineStart: Int = 0
            private set

        private fun firstLineWidth(): Int = super.getPreferredSize().width

        /** The theme's row height, which every other tree gives its rows, and a row without a second line has. */
        private fun firstLineHeight(): Int = JBUI.CurrentTheme.Tree.rowHeight()

        /** Draws [note] into the second line, shortened to [available]; returns whether it fits whole. */
        private fun showSecondLine(note: RowLabel, available: Int, query: OutlineFind.Query?): Boolean {
            hasSecondLine = true
            secondLineStart = if (drawnReviewed) getFontMetrics(font).stringWidth("$REVIEWED_MARK ") else 0
            secondLine.font = font
            secondLine.background = background
            fun draw(text: String) {
                secondLine.clear()
                val attributes = readableOn(this, note.attributes)
                val smaller = attributes.derive(attributes.style or SimpleTextAttributes.STYLE_SMALLER, null, null, null)
                secondLine.append(SECOND_LINE_START, smaller)
                secondLine.appendMatched(note.text, text, smaller, query)
            }
            fun fits(text: String): Boolean {
                draw(text)
                return secondLineStart + secondLine.preferredSize.width <= available
            }
            if (fits(note.text)) return true
            draw(RowShortener.shorten(note.text, emptyList()) { fits(it.title) }.title)
            return false
        }

        override fun getPreferredSize(): Dimension {
            val first = super.getPreferredSize()
            if (!hasSecondLine) return Dimension(first.width, firstLineHeight())
            val second = secondLine.preferredSize
            return Dimension(maxOf(first.width, secondLineStart + second.width), firstLineHeight() + second.height)
        }

        override fun getHeight(): Int = if (paintingFirstLine) minOf(firstLineHeight(), super.getHeight()) else super.getHeight()

        override fun paintComponent(g: Graphics) {
            if (!hasSecondLine) return super.paintComponent(g)
            paintingFirstLine = true
            try {
                super.paintComponent(g)
            } finally {
                paintingFirstLine = false
            }
            val top = firstLineHeight()
            secondLine.setSize(width - secondLineStart, height - top)
            val graphics = g.create(secondLineStart, top, width - secondLineStart, height - top)
            try {
                secondLine.paint(graphics)
            } finally {
                graphics.dispose()
            }
        }

        /** Ends the row with its comment mark: the number of commented lines, then the comment icon (outline/28 R2). */
        private fun appendMark() {
            unmarkedText = null
            if (markCount == 0) return
            unmarkedText = getCharSequence(false).toString()
            append("  ")
            // outline/29 R6, R7: the unresolved threads in the accent colour, then `/N` in grey while some are resolved.
            if (markUnresolved > 0) {
                append(markUnresolved.toString(), readableOn(this, colored(JBUI.CurrentTheme.Link.Foreground.ENABLED)), COMMENT_MARK_TAG)
                if (markUnresolved < markCount) append("/$markCount", readableOn(this, secondaryAttributes()), COMMENT_MARK_TAG)
            } else {
                append(markCount.toString(), readableOn(this, secondaryAttributes()), COMMENT_MARK_TAG)
            }
            ReviewCommentsAdapter.commentIcon()?.let {
                icon = it
                isIconOnTheRight = true
            }
        }

        /** The width [appendMark] adds, which a shortened row leaves free (outline/17 R7). */
        private fun markWidth(): Int {
            if (markCount == 0) return 0
            val icon = ReviewCommentsAdapter.commentIcon()
            return getFontMetrics(font).stringWidth("  " + markLabel()) + (icon?.let { it.iconWidth + iconTextGap } ?: 0)
        }

        /** The mark's number as drawn: `N`, `K` or `K/N` (outline/29 R6, R7). */
        private fun markLabel(): String = when {
            markUnresolved in 1 until markCount -> "$markUnresolved/$markCount"
            markUnresolved > 0 -> markUnresolved.toString()
            else -> markCount.toString()
        }

        /** Whether [x] and [y], from the row's top left corner, are on the drawn row's comment mark (outline/28 R13). */
        fun isOnMark(x: Int, y: Int): Boolean {
            if (markCount == 0 || (hasSecondLine && y >= firstLineHeight())) return false
            val index = findFragmentAt(x)
            return index == SimpleColoredComponent.FRAGMENT_ICON || (index >= 0 && getFragmentTag(index) === COMMENT_MARK_TAG)
        }

        /** Over the comment mark, says what it counts (outline/28 R5), and with thread details previews the threads (outline/29 R8 to R10). */
        override fun getToolTipText(event: MouseEvent): String? = when {
            !isOnMark(event.x, event.y) -> super.getToolTipText(event)
            markThreads.isNotEmpty() -> ReviewThreadPreview.html(markThreads, ColorUtil.toHex(UIUtil.getContextHelpForeground()))
            else -> markText
        }

        /** Where the row starts, in the tree. Only a row whose size is not cached is drawn again for it. */
        private fun indent(node: DefaultMutableTreeNode): Int {
            lookingUpIndent = true
            return try {
                tree.getPathBounds(TreePath(node.path))?.x ?: 0
            } finally {
                lookingUpIndent = false
            }
        }

        override fun getAccessibleContext(): AccessibleContext {
            val context = accessibleContext ?: object : AccessibleColoredTreeCellRenderer() {
                override fun getAccessibleName(): String {
                    val name = fullText ?: reviewedName(unmarkedText ?: super.getAccessibleName())
                    return if (markCount == 0) name else "$name, $markText"
                }
            }
            accessibleContext = context
            return context
        }
    }

    /** A row's component, whose text is its first line alone (outline/53 R8). */
    internal interface SecondLine {
        /** The text of the row's second line, or null without one. */
        val secondLineText: String?

        /** Where the second line starts, from the row's left edge. */
        val secondLineStart: Int
    }

    internal companion object {
        const val TREE = "tree"
        const val LEGEND_TOOLTIP = "What the labels mean"
        /** The help button's tooltip until the legend was opened once (outline/20 R9). */
        const val LEGEND_NEW_TOOLTIP = "New to SMART Diff? See what the labels mean"

        /** What the notice about the SMART Diff viewer says for what the viewer would add, or null for nothing (outline/48 R8). */
        fun viewerNoticeText(colors: Boolean, titles: Boolean): String? = when {
            colors && titles -> "See changes colored by kind, with Before and After titles."
            colors -> "See changes colored by kind."
            titles -> "See Before and After titles above the code."
            else -> null
        }

        /** The notice's links (outline/48 R1). */
        const val VIEWER_NOTICE_SWITCH = "Switch to SMART Diff viewer"
        const val VIEWER_NOTICE_NOT_NOW = "Not now"
        const val VIEWER_NOTICE_NAME = "smartdiff.outline.viewerNotice"
        const val NO_MATCHING_ROWS = "No matching rows"

        /** Tags the fragment of a row's comment mark (outline/28 R13). */
        val COMMENT_MARK_TAG = Any()
        const val MESSAGE = "message"
        const val ANALYZE_ANYWAY = "Analyze This File Anyway"
        const val CHANGE_LIMITS = "Change Limits…"
        const val REPORT_PROBLEM = "Report a Problem"

        /** The view switcher's name in Keymap and lists; the toolbar shows the view instead (outline/32 R5). */
        const val VIEW_SWITCHER = "Outline View"
        const val TREE_VIEW = "Structure"
        const val REFACTORINGS_VIEW = "Refactorings"

        fun viewText(view: OutlineView): String = if (view == OutlineView.REFACTORINGS) REFACTORINGS_VIEW else TREE_VIEW

        /** The filter menu and its sections (outline/32 R1, R2). */
        const val FILTER = "SMART Diff Filter"
        const val FILTER_DESCRIPTION = "Hide types of changes, relationships or reviewed changes from the outline"
        const val FILTER_ACTIVE = "$FILTER: some changes are hidden"
        const val CHANGE_TYPES_SECTION = "Hide Change Types"
        const val RELATIONSHIP_KINDS_SECTION = "Hide Relationship Kinds"
        const val REVIEW_STATE_SECTION = "Hide by Review State"
        const val SHOW_ONLY_SECTION = "Show"
        const val CLEAR_FILTER = "Clear Filter"

        /** The header above "Clear Filter", which says where else the filter applies (outline/32 R8). */
        const val SHARED_FILTER = "Shared with the Changes Tree"

        /** The link after `N hidden` in the header (outline/52 R1). */
        const val SHOW_ALL = "Show all"
        const val MORE = "More"

        /** The review navigation actions, their group in the context menu, and how long the last message stays (outline/16). */
        const val REVIEW_NAVIGATION_GROUP = "SmartDiff.ReviewNavigation"

        /** The review-later actions, after "Unmark Reviewed" in the context menu (outline/26 R21). */
        const val REVIEW_LATER_ACTION = "SmartDiff.ReviewLater"
        const val REMOVE_REVIEW_LATER_ACTION = "SmartDiff.RemoveReviewLater"

        /** "Comment on This Change", after review navigation in the context menu (outline/27 R1). */
        const val REVIEW_COMMENTS_GROUP = "SmartDiff.ReviewComments"
        const val COMMENT_ON_CHANGE_ACTION = "SmartDiff.CommentOnChange"
        const val SHOW_REVIEW_THREADS_ACTION = "SmartDiff.ShowReviewThreads"
        const val REPLY_OR_RESOLVE_ACTION = "SmartDiff.ReplyOrResolveThreads"
        const val GO_TO_MENU = "Go To"

        /** The context menu's last entry, which asks before it clears (outline/54 R15). */
        const val CLEAR_REVIEWED = "Clear Reviewed Marks in This File…"
        const val START_REVIEW_OVER = "Start This Review Over…"

        /** The "Go To" submenu's actions, in order (outline/33 R2). */
        val GO_TO_ACTIONS = listOf(
            "SmartDiff.MarkReviewedAndNext", "SmartDiff.NextChange", "SmartDiff.PreviousChange",
            "SmartDiff.NextCommentedChange", "SmartDiff.PreviousCommentedChange",
            "SmartDiff.NextUnresolvedComment", "SmartDiff.PreviousUnresolvedComment",
        )
        val REVIEW_NAVIGATION_ACTIONS = listOf("SmartDiff.MarkReviewedAndNext", "SmartDiff.NextChange", "SmartDiff.PreviousChange")
        const val ALL_REVIEWED = "All changes reviewed"
        const val SHOW_KEY_HINTS = "Show Key Hints"
        const val SHOW_KEY_HINTS_DESCRIPTION = "Show the review keys and shortcuts at the bottom of the outline"
        const val HIDE_KEY_HINTS_LINK = "Hide key hints"
        const val SHOW_KEY_HINTS_LINK = "Show key hints"

        /** What the outline says when no shown change is left unreviewed, [hidden] are hidden and [later] are flagged (outline/16 R4, R20; outline/26 R26). */
        fun allReviewedText(hidden: Int, later: Int = 0): String =
            (if (hidden > 0) "All shown changes reviewed ($hidden hidden)" else ALL_REVIEWED) +
                if (later > 0) ", $later to review later" else ""
        const val STATUS_MESSAGE_MILLIS = 3000

        /** Between the parts of the status line. */
        const val SEPARATOR = " · "

        /** The link after each thing left in the end-of-review panel (outline/40 R4, R5). */
        const val GO_TO_FIRST = "Go to First"

        /** The filter menu checkbox for outline/12 R12. */
        const val HIDE_REVIEWED = "Hide Reviewed"

        /** The text of each choice of the filter menu's "Show" section (outline/52 R5). */
        fun showOnlyText(only: ShowOnly): String = when (only) {
            ShowOnly.ALL -> "All Changes"
            ShowOnly.REVIEW_LATER -> "Review Later Only"
            ShowOnly.CHANGED_SINCE_REVIEW -> "Changed Since Review Only"
        }

        /** The filter menu checkbox and the empty outline's message for outline/29 R15, R18. */
        const val ONLY_UNRESOLVED_COMMENTS = "Show Only Unresolved Comments"
        const val NO_UNRESOLVED_COMMENTS = "No unresolved comments"
        const val FOLD_QUIET_DECLARATIONS = "Fold Minor Declarations in Editors"

        /** The most characters of a line under the empty outline's message, so it fits a narrow outline: that text does not wrap. */
        internal const val EMPTY_LINE_LENGTH = 28

        /** `Hidden: Changed, Added`, with as many of [names] in each line as fit (outline/52 R2). */
        internal fun hiddenLines(names: List<String>): List<String> = names.fold(emptyList()) { lines, name ->
            val joined = lines.lastOrNull()?.let { "$it, $name" }
            if (joined != null && joined.length <= EMPTY_LINE_LENGTH) lines.dropLast(1) + joined else lines + "Hidden: $name"
        }

        /**
         * The parts of a summary the header shows, as a file row of the trees orders them: the changes since the review,
         * the counts in reading order, with many minor ones folded, then the rest. It is without the progress the status line or the toolbar already shows (outline/52 R9 to R11).
         */
        internal fun headerSummary(parts: List<SummaryPart>, progressInStatusLine: Boolean, progressInToolbar: Boolean): List<SummaryPart> {
            val ordered = SummaryOrder.order(parts)
            val rest = ordered.rest.filterNot { part ->
                if (REVIEWED_PART.matches(part.text)) progressInToolbar || progressInStatusLine
                else progressInStatusLine && FLAGGED_PART.matches(part.text)
            }
            val (since, others) = rest.partition { it.role == SummaryRole.CHANGED_SINCE_REVIEW }
            return since + ordered.behaviour.map(::notAnalyzed) + ordered.minor + others
        }

        /** `1 unanalyzed` as the header's link says it, `1 not analyzed`; any other part as it is (outline/53 R2). */
        private fun notAnalyzed(part: SummaryPart): SummaryPart {
            val count = part.text.removeSuffix(" ${Tag.UNANALYZED.text}")
            return if (count == part.text) part else part.copy(text = "$count $NOT_ANALYZED")
        }

        private const val NOT_ANALYZED = "not analyzed"
        const val NOT_ANALYZED_TOOLTIP = "Some source could not be parsed, so its changes are not listed. Click to see where."
        private val NOT_ANALYZED_PART = Regex("""\d+ $NOT_ANALYZED""")

        private val REVIEWED_PART = Regex("""\d+/\d+ reviewed""")
        private val FLAGGED_PART = Regex("""\d+ (to review later|$CHANGED_SINCE_REVIEW_LABEL)""")
        private val HIDDEN_PART = Regex("""\d+ hidden""")

        /**
         * [parts] as HTML, each in the color of its label's rows; the rest is secondary. A line breaks
         * only at a separator, never inside a part (outline/15 R12). `Show all` follows the hidden count (outline/52 R1),
         * and it and `N not analyzed` have the color of a link (outline/53 R2).
         */
        fun summaryHtml(parts: List<SummaryPart>): String = parts.joinToString(" · ", "<html>", "</html>") { part ->
            val link = LabelColors.readable(JBUI.CurrentTheme.Link.Foreground.ENABLED, UIUtil.getTreeBackground())
            val color = if (NOT_ANALYZED_PART.matches(part.text)) link else summaryColor(part) ?: LabelColors.secondary()
            span(color, part.text) + if (HIDDEN_PART.matches(part.text)) " · " + span(link, SHOW_ALL) else ""
        }

        private fun span(color: Color, text: String): String = "<span style='color:#${ColorUtil.toHex(color)};white-space:nowrap'>${escape(text)}</span>"

        const val GO_TO_MOVED_DECLARATION = "Go to Moved Declaration"
        const val GO_TO_EXTRACTED_DECLARATION = "Go to Extracted Declaration"
        const val CHOOSE_CROSS_FILE_LINK = "Choose the Code in Another File"
        const val GO_TO_ORIGINAL_DECLARATION = "Go to Original Declaration"

        /** The Go to action's text for [links]: the one of their kind and end, or the move's when they differ (relationships/10 R12). */
        fun goToText(links: List<CrossFileLink>): String = links.map(::goToText).distinct().singleOrNull() ?: GO_TO_MOVED_DECLARATION

        fun goToText(link: CrossFileLink): String = when {
            link.kind == CrossFileKind.MOVE -> GO_TO_MOVED_DECLARATION
            link.removed -> GO_TO_EXTRACTED_DECLARATION
            else -> GO_TO_ORIGINAL_DECLARATION
        }
        const val COMPARE_WITH_ORIGINAL = "Compare with Original"

        fun escape(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    }
}

/** The empty-text line of the outline tree (languages/06 R8); the tooltip says where the outline came from. */
internal fun structureViewEmptyText(result: ComparisonResult, hiddenCount: Int): String {
    val empty = if (hiddenCount > 0) "The filter hides every change" else "No structural changes"
    return if (result.analysisNote == AnalysisNote.STRUCTURE_VIEW) {
        "$empty. The outline comes from the IDE's structure view."
    } else {
        empty
    }
}

internal fun structureViewTooltip(result: ComparisonResult): String? =
    if (result.analysisNote == AnalysisNote.STRUCTURE_VIEW) "The outline comes from the IDE's structure view." else null

/**
 * Draws an outline item's title, then its change labels in the IDE's diff colors and its note in grey; the text alone
 * carries the meaning (§10). The outline and the Changes tree (§9.4) draw their rows with it.
 */
internal fun appendItem(
    component: SimpleColoredComponent,
    item: OutlineItem,
    quiet: Boolean = false,
    query: OutlineFind.Query? = null,
    /** A title in place of the row's own, such as the overview's `SettingsState.treeSignature` (changes-tree/17 R20). */
    title: String = SignatureTitles.shown(item),
) {
    val labels = rowLabels(item, quiet)
    appendRow(component, item, RowShortener.Row(title, labels.map { it.text }), labels, query, full = title)
}

/** What a reviewed row means, in its accessible name, its full text and the label legend (outline/12 R4). */
internal const val REVIEWED_LABEL = "reviewed"

/** The check mark a reviewed row starts with, in place of a `reviewed` label (outline/12 R4). */
internal const val REVIEWED_MARK = "✓"

/** The label of a row flagged for later (outline/26 R18). */
internal const val REVIEW_LATER_LABEL = "review later"

/** The label of a reviewed change whose text has changed since (outline/39 R3). */
internal const val CHANGED_SINCE_REVIEW_LABEL = "changed since review"

/** What [CHANGED_SINCE_REVIEW_LABEL] starts with in a row (outline/51 R7). */
internal const val CHANGED_SINCE_REVIEW_MARK = "▲"

/**
 * One label after a row's title. A [separate] label is drawn after a grey comma, as the change labels are; any other
 * label carries its comma in its own attributes.
 */
internal class RowLabel(
    val text: String,
    val attributes: SimpleTextAttributes,
    val separate: Boolean = false,
    /** The label in a tooltip or an accessible name, without a marker that only the eye needs. */
    val spoken: String = text,
    /** Whether it says what the row is related to, which has a line of its own when the row does not fit (outline/53 R8). */
    val isNote: Boolean = false,
)

/** The labels of [item] in order; a [quiet] row leaves out high confidence (outline/17 R6, R11). */
internal fun rowLabels(item: OutlineItem, quiet: Boolean): List<RowLabel> =
    item.tags.map { RowLabel(it.text, tagAttributes(it), separate = true) } +
        listOfNotNull(ChangesInside.label(item)?.let { RowLabel(it, tagAttributes(Tag.CHANGED), separate = true) }) +
        listOfNotNull(item.note).map { RowLabel(it, noteAttributes(it), isNote = true) } +
        confidenceLabels(item, quiet).map { RowLabel(it, secondaryAttributes()) } +
        listOfNotNull(if (item.later) RowLabel(REVIEW_LATER_LABEL, SimpleTextAttributes.REGULAR_ATTRIBUTES) else null) +
        listOfNotNull(if (item.changedSinceReview) changedSinceReviewLabel() else null)

/** The texts of [rowLabels], without markers. */
internal fun rowLabelTexts(item: OutlineItem, quiet: Boolean): List<String> =
    item.tags.map { it.text } + listOfNotNull(ChangesInside.label(item)) + listOfNotNull(item.note) + confidenceLabels(item, quiet) +
    listOfNotNull(if (item.later) REVIEW_LATER_LABEL else null) +
    listOfNotNull(if (item.changedSinceReview) CHANGED_SINCE_REVIEW_LABEL else null)

private fun confidenceLabels(item: OutlineItem, quiet: Boolean): List<String> =
    listOfNotNull(item.confidence?.takeUnless { quiet && it == Confidence.HIGH }?.name?.lowercase())

/** The text of a quiet [item] in full (outline/17 R8). */
private fun quietText(item: OutlineItem): String {
    val labels = rowLabels(item, quiet = true)
    val title = SignatureTitles.shown(item)
    val texts = labels.map { it.spoken } + listOfNotNull(if (item.reviewed) REVIEWED_LABEL else null)
    return if (texts.isEmpty()) title else title + "  " + texts.joinToString(", ")
}

/** The accessible name of a shortened or a relationship row: its full text, its evidence and its confidence (outline/17 R3, R8). */
internal fun rowDescription(item: OutlineItem): String = descriptionLines(item).joinToString("\n")

/** [rowDescription] as a tooltip. */
internal fun rowTooltip(item: OutlineItem): String =
    descriptionLines(item).joinToString("<br>", "<html>", "</html>") { OutlinePanel.escape(it) }

private fun descriptionLines(item: OutlineItem): List<String> = listOf(quietText(item)) + evidenceLines(item)

private fun evidenceLines(item: OutlineItem): List<String> {
    if (item.kind != ItemKind.RELATIONSHIP) return emptyList()
    return (if (item.evidence.isEmpty()) emptyList() else listOf("Evidence") + item.evidence) +
        listOfNotNull(item.confidence?.let { "confidence ${it.name.lowercase()}" })
}

/**
 * Draws [item] with [row]'s text, the whole text or a shortened one; [labels] are the whole labels with their attributes.
 * The parts that match [query] are highlighted as the platform's speed search does (outline/18 R6).
 */
private fun appendRow(
    component: SimpleColoredComponent,
    item: OutlineItem,
    row: RowShortener.Row,
    labels: List<RowLabel>,
    query: OutlineFind.Query?,
    /** The row's whole title, which [row] may show shortened. */
    full: String,
) {
    fun append(text: String, drawn: String, wanted: SimpleTextAttributes, prefix: String = "") =
        component.appendMatched(text, drawn, readableOn(component, wanted), query, prefix)
    val titleAttributes = when {
        item.reviewed -> SimpleTextAttributes.GRAYED_ATTRIBUTES
        item.isGroup -> SimpleTextAttributes.REGULAR_BOLD_ATTRIBUTES
        else -> SimpleTextAttributes.REGULAR_ATTRIBUTES
    }
    // outline/12 R4: a reviewed row starts with a check mark instead of ending with a `reviewed` label.
    if (item.reviewed) appendReviewedMark(component)
    append(full, row.title, titleAttributes)
    if (row.labels.isEmpty()) return
    component.append("  ")
    row.labels.forEachIndexed { i, text ->
        val attributes = labels[i].attributes
        when {
            i == 0 -> append(labels[i].text, text, attributes)
            // A grey label after the tags is one fragment with its separator.
            !labels[i].separate -> append(labels[i].text, text, attributes, prefix = ", ")
            else -> {
                component.append(", ", readableOn(component, secondaryAttributes()))
                append(labels[i].text, text, attributes)
            }
        }
    }
}

/** A reviewed row's start: a grey check mark, readable on the row's background, in place of a `reviewed` label (outline/12 R4). */
internal fun appendReviewedMark(component: SimpleColoredComponent) {
    component.append("$REVIEWED_MARK ", readableOn(component, SimpleTextAttributes.GRAYED_ATTRIBUTES))
}

/** What a row's second line starts with (outline/53 R8). */
private const val SECOND_LINE_START = "↳ "

/** Appends [drawn], the whole text [full] or a shortened one, after [prefix], with what matches [query] highlighted (outline/18 R6). */
private fun SimpleColoredComponent.appendMatched(full: String, drawn: String, attributes: SimpleTextAttributes, query: OutlineFind.Query?, prefix: String = "") {
    val ranges = query?.let { OutlineFind.drawnRanges(it, full, drawn) }.orEmpty()
    if (ranges.isEmpty()) return append(prefix + drawn, attributes)
    if (prefix.isNotEmpty()) append(prefix, attributes)
    val match = SimpleTextAttributes(attributes.bgColor, attributes.fgColor, attributes.waveColor, attributes.style or SimpleTextAttributes.STYLE_SEARCH_MATCH)
    var end = 0
    for (range in ranges) {
        if (range.first > end) append(drawn.substring(end, range.first), attributes)
        append(drawn.substring(range), match)
        end = range.last + 1
    }
    if (end < drawn.length) append(drawn.substring(end), attributes)
}

/** How a row draws a change label; the label legend draws it the same way (outline/20 R4). */
internal fun tagAttributes(tag: Tag): SimpleTextAttributes = tagColor(tag)?.let(::colored) ?: secondaryAttributes()

/** How a row draws a label that says nothing about the kind of change, such as a confidence (outline/51 R4). */
internal fun secondaryAttributes(): SimpleTextAttributes = colored(LabelColors.secondary())

/** The label of a change whose text changed after its review: a marker and a warning color of its own (outline/51 R7). */
internal fun changedSinceReviewLabel(): RowLabel =
    RowLabel("$CHANGED_SINCE_REVIEW_MARK $CHANGED_SINCE_REVIEW_LABEL", colored(LabelColors.changedSinceReview()), separate = true, spoken = CHANGED_SINCE_REVIEW_LABEL)

/**
 * [attributes] with a text color that can be read on the background [component] has now: a tree's renderer has the
 * selection's background while it draws a selected row, and otherwise the tree's (outline/51 R2).
 */
internal fun readableOn(component: Component, attributes: SimpleTextAttributes): SimpleTextAttributes {
    val color = attributes.fgColor ?: return attributes
    val readable = LabelColors.readable(color, component.background ?: UIUtil.getTreeBackground())
    return if (readable == color) attributes else SimpleTextAttributes(attributes.bgColor, readable, attributes.waveColor, attributes.style)
}

private fun colored(color: Color) = SimpleTextAttributes(SimpleTextAttributes.STYLE_PLAIN, color)

/** The attributes of a row's [note]: extracted, inlined and moved code in their colors (outline/51 R3). */
private fun noteAttributes(note: String): SimpleTextAttributes = when (CodeLabels.noteKind(note)) {
    CodeLabelKind.LINK -> colored(LabelColors.related())
    CodeLabelKind.MOVE -> colored(LabelColors.kind(ChangeKind.MOVED))
    else -> secondaryAttributes()
}

/**
 * The color of a change label, in the rows and in the summary line: its change kind's, readable on the tree's background
 * (outline/15 R5, outline/51 R1, R2). Only [OutlineModel.COLORED_TAGS] have one.
 */
internal fun tagColor(tag: Tag): Color? = tag.changeKind?.let(LabelColors::kind)

/** The color of [part] of a summary, or null for the secondary one. */
internal fun summaryColor(part: SummaryPart): Color? = when (part.role) {
    SummaryRole.RELATED -> LabelColors.related()
    SummaryRole.CHANGED_SINCE_REVIEW -> LabelColors.changedSinceReview()
    null -> part.tag?.let(::tagColor)
}
