package io.github.agadek.smartdiff.ui

import com.intellij.diff.util.TextDiffType
import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.ActionToolbar
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.actionSystem.Separator
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.DumbAwareToggleAction
import com.intellij.openapi.keymap.KeymapUtil
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.MessageType
import com.intellij.openapi.ui.popup.Balloon
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.openapi.util.IconLoader
import com.intellij.ui.ColorUtil
import com.intellij.ui.ColoredTreeCellRenderer
import com.intellij.ui.PopupHandler
import com.intellij.ui.DoubleClickListener
import com.intellij.ui.ScrollPaneFactory
import com.intellij.ui.SimpleColoredComponent
import com.intellij.ui.SimpleListCellRenderer
import com.intellij.ui.SimpleTextAttributes
import com.intellij.ui.awt.RelativePoint
import com.intellij.ui.components.JBLabel
import com.intellij.ui.treeStructure.Tree
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import io.github.agadek.smartdiff.engine.api.AnalysisNote
import io.github.agadek.smartdiff.engine.api.ComparisonEngine
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.registry.EngineSelection
import java.awt.BorderLayout
import java.awt.CardLayout
import java.awt.Color
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.event.MouseEvent
import java.awt.event.MouseWheelEvent
import javax.swing.JList
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTree
import javax.swing.SwingConstants
import javax.swing.SwingUtilities
import javax.swing.Timer
import javax.swing.plaf.basic.BasicHTML
import javax.swing.text.View
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.DefaultTreeModel
import javax.swing.tree.TreePath
import javax.swing.tree.TreeSelectionModel
import kotlin.math.ceil

/**
 * The structural outline beside the diff editors (technical specification §10): a file summary, the engine dropdown
 * and refresh action, a banner for partial results, and the tree of changes or a status message in its place.
 */
class OutlinePanel internal constructor(private val controller: OutlineController) : JPanel(BorderLayout()) {

    /** The classic header's summary line. */
    internal val summary = JBLabel()

    /** The compact header's summary line: the same text, wrapped and colored (outline/15 R3 to R5). */
    internal val compactSummary = SummaryLabel()
    internal val usageNote = JBLabel()
    internal val banner = JBLabel("Some source was not analyzed; see the Unanalyzed group.", AllIcons.General.Warning, SwingConstants.LEADING)
    internal val engines = ComboBox<ComparisonEngine>()
    internal val tree = Tree(DefaultTreeModel(DefaultMutableTreeNode()))
    internal val message = JBLabel("", SwingConstants.CENTER)

    /** Says which side the selected item is absent from (§10). */
    internal val absence = JBLabel()

    /** Hides the outline from this diff window, as the toolbar toggle off does (outline/02 R7). */
    internal val hideAction = object : DumbAwareAction("Hide", "Hide the outline from this diff window", AllIcons.General.HideToolWindow) {
        override fun actionPerformed(e: AnActionEvent) = controller.setOutlineVisible(false)
    }

    /** Minimises the outline to its strip without stopping the comparison (outline/02 R8). */
    internal val minimiseAction = object : DumbAwareAction(
        "Minimise",
        "Minimise the outline to a strip at the right edge",
        AllIcons.General.CollapseComponent,
    ) {
        override fun actionPerformed(e: AnActionEvent) = controller.setMinimised(true)
    }

    /** Switches between the container tree and the refactorings view (relationships/06 R1). */
    internal val viewAction = object : DumbAwareToggleAction(
        "Refactorings view",
        "Show relationships first, then the changes no relationship covers",
        AllIcons.Actions.ShowAsTree,
    ) {
        override fun isSelected(e: AnActionEvent): Boolean = SmartDiffSettings.getInstance().outlineView == OutlineView.REFACTORINGS
        override fun setSelected(e: AnActionEvent, state: Boolean) =
            controller.setOutlineView(if (state) OutlineView.REFACTORINGS else OutlineView.CONTAINER_TREE)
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

    /** The context menu's mark actions; enabled from the selected row's markable nodes (outline/12 R2, R11, R14). */
    internal val markReviewedAction = object : DumbAwareAction("Mark as Reviewed", "Mark the selected change as reviewed", null) {
        override fun actionPerformed(e: AnActionEvent) = controller.markSelected(true)
        override fun update(e: AnActionEvent) {
            val nodes = selectedItem()?.let(controller.reviewed::nodesOf).orEmpty()
            e.presentation.isEnabledAndVisible = nodes.any { it !in controller.reviewed.reviewed }
        }
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    internal val unmarkReviewedAction = object : DumbAwareAction("Unmark Reviewed", "Remove the selected change's reviewed mark", null) {
        override fun actionPerformed(e: AnActionEvent) = controller.markSelected(false)
        override fun update(e: AnActionEvent) {
            val nodes = selectedItem()?.let(controller.reviewed::nodesOf).orEmpty()
            e.presentation.isEnabledAndVisible = nodes.any { it in controller.reviewed.reviewed }
        }
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    internal val clearReviewedAction = object : DumbAwareAction("Clear Reviewed Marks", "Remove every reviewed mark of this file", null) {
        override fun actionPerformed(e: AnActionEvent) = controller.clearReviewedMarks()
        override fun update(e: AnActionEvent) {
            e.presentation.isEnabledAndVisible = controller.hasReviewedMarks()
        }
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    /**
     * The tree's context menu: Expand Declaration first, then a separator, the reviewed-mark actions (outline/14 R1) and
     * the review navigation actions (outline/12 R17, outline/16 R7).
     */
    internal val reviewedActionGroup = DefaultActionGroup(
        expandDeclarationAction, Separator.getInstance(),
        markReviewedAction, unmarkReviewedAction, ActionManager.getInstance().getAction(REVIEW_NAVIGATION_GROUP),
        Separator.getInstance(), clearReviewedAction,
    ).apply { isPopup = true }

    /** The header with one row of buttons beside the summary, shown while the compact header is off (outline/15 R10). */
    internal lateinit var classicHeader: JPanel
        private set
    internal lateinit var classicToolbar: ActionToolbar
        private set

    /** The header with the buttons on its first row and the summary on its second (outline/15 R2, R3). */
    internal lateinit var compactHeader: JPanel
        private set
    internal lateinit var compactToolbar: ActionToolbar
        private set

    /** The compact header's "More" menu (outline/15 R6). */
    internal lateinit var overflowAction: DefaultActionGroup
        private set

    private val classicActions = JPanel(FlowLayout(FlowLayout.RIGHT, 0, 0)).apply { isOpaque = false }
    private val classicText = JPanel(BorderLayout()).apply { isOpaque = false }
    private val compactActions = JPanel(FlowLayout(FlowLayout.RIGHT, 0, 0)).apply { isOpaque = false }
    private val compactText = JPanel(BorderLayout()).apply { isOpaque = false }

    /** The width [compactSummary] was last wrapped for. */
    private var wrappedWidth = -1

    /** The review progress and the navigation actions' shortcuts under the tree (outline/16 R12, R13). */
    internal val statusLine = WrappedLabel().apply {
        setComponentStyle(UIUtil.ComponentStyle.SMALL)
        border = JBUI.Borders.empty(2, 6)
        isVisible = false
    }

    /** While it runs, the status line says that all changes are reviewed (outline/16 R4). */
    internal val statusMessage = Timer(STATUS_MESSAGE_MILLIS) { updateStatusLine() }.apply { isRepeats = false }

    /** Shows [ALL_REVIEWED] while there is no status line to show it in; a test seam. */
    internal var balloonShower: (String) -> Unit = ::showBalloon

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
        // The comment-only entry shows only while comment-only changes are marked (outline/11 R8, R9); the option itself
        // ends the menu (R2). "Hide Reviewed" comes last, after a separator (outline/12 R12).
        val filterActions = ChangeType.entries.map(::HideAction) + Separator.getInstance() + MarkCommentOnlyAction() + MarkRewriteOnlyAction() +
            Separator.getInstance() + HideReviewedAction()
        val filter = DefaultActionGroup("Hide Change Types", filterActions).apply {
            templatePresentation.description = "Hide types of changes from the outline"
            templatePresentation.icon = AllIcons.General.Filter
            isPopup = true
        }
        kindsAction = object : DefaultActionGroup("Hide Relationship Kinds", RelationshipKind.entries.map(::HideKindAction)) {
            override fun update(e: AnActionEvent) {
                val refactorings = SmartDiffSettings.getInstance().outlineView == OutlineView.REFACTORINGS
                e.presentation.isVisible = refactorings
                e.presentation.isEnabled = refactorings
                super.update(e)
            }
        }.apply {
            templatePresentation.description = "Hide kinds of relationships from the refactorings view"
            templatePresentation.icon = IconLoader.getIcon(RELATIONSHIP_KIND_FILTER_ICON_PATH, OutlinePanel::class.java)
            isPopup = true
        }
        val settingsAction = OpenSmartDiffSettingsAction()
        classicToolbar = ActionManager.getInstance().createActionToolbar(
            "SmartDiffOutline",
            DefaultActionGroup(viewAction, filter, kindsAction, refresh, settingsAction, minimiseAction, hideAction),
            true,
        )
        classicToolbar.targetComponent = this
        overflowAction = DefaultActionGroup("More", listOf(refresh, settingsAction, Separator.getInstance(), minimiseAction, hideAction)).apply {
            templatePresentation.icon = AllIcons.Actions.More
            isPopup = true
        }
        compactToolbar = ActionManager.getInstance().createActionToolbar(
            "SmartDiffOutlineCompact",
            DefaultActionGroup(viewAction, filter, kindsAction, overflowAction),
            true,
        )
        compactToolbar.targetComponent = this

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

        // useCompactHeader() adds the engine dropdown, the usage note and the banner to the header that is shown.
        classicActions.add(classicToolbar.component)
        classicText.add(summary, BorderLayout.NORTH)
        classicHeader = JPanel(BorderLayout()).apply {
            border = JBUI.Borders.empty(2, 6, 2, 0)
            add(classicText, BorderLayout.CENTER)
            add(classicActions, BorderLayout.EAST)
        }

        compactActions.add(compactToolbar.component)
        compactText.add(compactSummary, BorderLayout.NORTH)
        compactSummary.border = JBUI.Borders.emptyRight(6)
        // The first row's minimum is its whole width, so the panel never gets too narrow for its buttons (outline/15 R8).
        val firstRow = object : JPanel(BorderLayout()) {
            override fun getMinimumSize(): Dimension = preferredSize
        }.apply {
            isOpaque = false
            add(compactActions, BorderLayout.EAST)
        }
        compactHeader = JPanel(BorderLayout()).apply {
            border = JBUI.Borders.empty(2, 6, 2, 0)
            add(firstRow, BorderLayout.NORTH)
            add(compactText, BorderLayout.CENTER)
        }
        // A border layout leaves out a hidden component, so only the header that is shown takes part in the size.
        val headers = JPanel(BorderLayout()).apply {
            add(classicHeader, BorderLayout.NORTH)
            add(compactHeader, BorderLayout.CENTER)
        }
        useCompactHeader(SmartDiffSettings.getInstance().compactOutlineHeader)
        banner.isVisible = false
        banner.border = JBUI.Borders.emptyTop(2)
        usageNote.foreground = UIUtil.getContextHelpForeground()
        usageNote.isVisible = false

        tree.isRootVisible = false
        tree.showsRootHandles = true
        tree.selectionModel.selectionMode = TreeSelectionModel.SINGLE_TREE_SELECTION
        tree.cellRenderer = Renderer()
        tree.accessibleContext.accessibleName = "Structural outline"
        tree.addTreeSelectionListener {
            if (!wheelSelectionChange) wheelAccumulator = 0.0
            select(selectedItem())
        }
        tree.addKeyListener(object : KeyAdapter() {
            override fun keyPressed(e: KeyEvent) {
                if (e.keyCode == KeyEvent.VK_ENTER) selectedItem()?.let { controller.navigator.navigate(it); e.consume() }
                // The outline tree has no speed search, so Space only toggles the mark (outline/12 R2).
                if (e.keyCode == KeyEvent.VK_SPACE) {
                    selectedItem()?.let { controller.toggleReviewed(it) }
                    e.consume()
                }
            }
        })
        PopupHandler.installPopupMenu(tree, reviewedActionGroup, "SmartDiffOutlineReviewed")
        object : DoubleClickListener() {
            override fun onDoubleClick(event: MouseEvent): Boolean {
                val item = selectedItem() ?: return false
                controller.navigator.navigate(item)
                return true
            }
        }.installOn(tree)
        tree.addMouseWheelListener(::onTreeWheel)

        message.foreground = UIUtil.getContextHelpForeground()
        message.border = JBUI.Borders.empty(8)
        absence.foreground = UIUtil.getContextHelpForeground()
        absence.border = JBUI.Borders.empty(2, 6)

        body.add(scrollPane, TREE)
        body.add(message, MESSAGE)
        add(headers, BorderLayout.NORTH)
        add(body, BorderLayout.CENTER)
        add(JPanel(BorderLayout()).apply {
            add(statusLine, BorderLayout.NORTH)
            add(absence, BorderLayout.SOUTH)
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

    /** Swaps the header without touching the rows; does nothing when it is already shown (outline/15 R10, R11). */
    internal fun useCompactHeader(compact: Boolean) {
        val header = if (compact) compactHeader else classicHeader
        if (banner.parent === header) return
        (if (compact) compactActions else classicActions).add(engines, 0)
        (if (compact) compactText else classicText).add(usageNote, BorderLayout.SOUTH)
        header.add(banner, BorderLayout.SOUTH)
        classicHeader.isVisible = !compact
        compactHeader.isVisible = compact
        revalidate()
        repaint()
    }

    /** Colors the compact summary again after the editor color scheme changed (outline/15 R5). */
    internal fun updateSummaryColors() = compactSummary.render()

    /** Wraps the compact summary for a new width before the header's height is asked for (outline/15 R3). */
    override fun doLayout() {
        if (width != wrappedWidth) {
            wrappedWidth = width
            compactSummary.invalidate()
            statusLine.invalidate()
        }
        super.doLayout()
    }

    /** Whether the outline shows a row the review navigation stops at (outline/16 R12, R14). */
    internal fun hasChangeRows(): Boolean = changeRows().any { it.isChange }

    /** The tree's rows in their visible order, whatever the tree shows at the moment (outline/16 R10, R16). */
    internal fun changeRows(): List<ReviewNavigation.Row> = ReviewNavigation.rows(
        (tree.model.root as DefaultMutableTreeNode).children().toList().map { (it as DefaultMutableTreeNode).userObject as OutlineItem },
    )

    /** Selects the row that shows [item], or its nearest shown ancestor's, as a click does (outline/16 R6). */
    internal fun selectRow(item: OutlineItem) {
        val nodes = (tree.model.root as DefaultMutableTreeNode).preorderEnumeration().toList()
            .map { it as DefaultMutableTreeNode }.filter { it.userObject is OutlineItem }
        val index = ReviewNavigation.find(changeRows(), item) ?: return
        val path = TreePath(nodes[index].path)
        tree.selectionPath = path
        tree.scrollPathToVisible(path)
    }

    /** Says that no unreviewed change is left: in the status line for a while, or in a balloon without one (outline/16 R4). */
    internal fun showAllReviewed() {
        updateStatusLine()
        if (!statusLine.isVisible || controller.isMinimised) {
            balloonShower(ALL_REVIEWED)
            return
        }
        statusLine.text = ALL_REVIEWED
        statusMessage.restart()
    }

    internal fun stopStatusMessage() = statusMessage.stop()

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
        val shown = SmartDiffSettings.getInstance().reviewNavigation && hasChangeRows()
        statusLine.isVisible = shown
        if (!shown) {
            statusMessage.stop()
            statusLine.text = ""
            return
        }
        if (statusMessage.isRunning) return
        val reviewed = controller.reviewed
        val count = reviewed.markable.count { it in reviewed.reviewed }
        val progress = if (count > 0) "$count of ${reviewed.markable.size} reviewed" else null
        val shortcuts = REVIEW_NAVIGATION_ACTIONS.mapNotNull { id ->
            val shortcut = KeymapUtil.getFirstKeyboardShortcutText(id).ifEmpty { return@mapNotNull null }
            val name = ActionManager.getInstance().getAction(id)?.templatePresentation?.text ?: return@mapNotNull null
            "$name $shortcut"
        }
        val text = (listOfNotNull(progress) + shortcuts).joinToString(" · ")
        statusLine.foreground = UIUtil.getContextHelpForeground()
        statusLine.text = if (text.isEmpty()) "" else "<html>${escape(text)}</html>"
        statusLine.accessibleContext.accessibleName = text
    }

    /** A label whose height follows the panel's width, so a long line wraps (outline/15 R3, outline/16 R13). */
    internal open inner class WrappedLabel : JBLabel() {

        init {
            setAllowAutoWrapping(true)
        }

        /** The width this label has in the panel, or 0 before the panel is laid out. */
        protected open fun outerWidth(): Int = panelWidth()

        protected fun panelWidth(): Int = this@OutlinePanel.let { (it.width - it.insets.left - it.insets.right).coerceAtLeast(0) }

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

    /** The compact header's summary line. Its height follows the panel's width, so a long line wraps (outline/15 R3). */
    internal inner class SummaryLabel : WrappedLabel() {
        // Nullable: the superclass constructor calls updateUI() before this class's fields are set.
        private var parts: List<SummaryPart>? = null

        override fun outerWidth(): Int = (panelWidth() - compactHeader.insets.left - compactHeader.insets.right).coerceAtLeast(0)

        fun show(parts: List<SummaryPart>) {
            this.parts = parts
            render()
        }

        fun render() {
            val parts = parts.orEmpty()
            foreground = UIUtil.getContextHelpForeground()
            text = if (parts.isEmpty()) "" else summaryHtml(parts)
            getAccessibleContext().accessibleName = OutlineModel.summaryText(parts)
        }

        override fun updateUI() {
            super.updateUI()
            if (parts != null) render()
        }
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
        absence.text = ""
        banner.isVisible = false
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
                    banner.isVisible = state.result.status == Status.PARTIAL
                    usageNote.text = state.usageNote.orEmpty()
                    usageNote.isVisible = state.usageNote != null
                    setTree(state.items)
                    tree.emptyText.text = structureViewEmptyText(state.result, state.hiddenCount)
                    tree.toolTipText = structureViewTooltip(state.result)
                    (body.layout as CardLayout).show(body, TREE)
                }
            }
        }
        updateStatusLine()
        revalidate()
        repaint()
    }

    private fun showFallback(title: String, state: OutlineState.Shown) {
        val reason = state.result.fallbackReason?.let { ": $it" } ?: ""
        showMessage("$title$reason. The native diff shows every change.")
    }

    private fun showSummary(parts: List<SummaryPart>) {
        summary.text = OutlineModel.summaryText(parts)
        compactSummary.show(parts)
    }

    private fun showMessage(text: String) {
        showSummary(emptyList())
        setTree(emptyList())
        message.text = "<html><div style='text-align:center'>${escape(text)}</div></html>"
        message.accessibleContext.accessibleName = text
        (body.layout as CardLayout).show(body, MESSAGE)
    }

    private fun setTree(items: List<OutlineItem>) {
        val root = DefaultMutableTreeNode()
        fun add(parent: DefaultMutableTreeNode, item: OutlineItem) {
            val node = DefaultMutableTreeNode(item)
            parent.add(node)
            item.children.forEach { add(node, it) }
        }
        items.forEach { add(root, it) }
        tree.model = DefaultTreeModel(root)
        expand(root)
    }

    /** Expands everything except the formatting-only groups and the relationship rows, which start collapsed (§10, R9). */
    private fun expand(node: DefaultMutableTreeNode) {
        for (child in node.children()) {
            child as DefaultMutableTreeNode
            val item = child.userObject as OutlineItem
            if (item.kind == ItemKind.FORMATTING_GROUP || item.kind == ItemKind.RELATIONSHIP || child.isLeaf) continue
            tree.expandPath(TreePath(child.path))
            expand(child)
        }
    }

    /** Selects the row of [path], or the nearest row above it that is shown, and scrolls it into view. */
    internal fun reveal(path: OutlinePath, scrollEditors: Boolean = true) {
        val root = tree.model.root as DefaultMutableTreeNode
        val items = root.children().toList().map { (it as DefaultMutableTreeNode).userObject as OutlineItem }
        var node = root
        for (item in path.find(items)) {
            node = node.children().toList().map { it as DefaultMutableTreeNode }.firstOrNull { it.userObject === item } ?: break
        }
        if (node === root) return
        val treePath = TreePath(node.path)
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

    private fun select(item: OutlineItem?) {
        controller.navigator.select(item, scrollEditorsOnSelection)
        absence.text = when {
            item == null || item.isGroup -> ""
            item.oldRange == null && item.newRange == null -> ""
            item.oldRange == null -> "Not present on the old side"
            item.newRange == null -> "Not present on the new side"
            else -> ""
        }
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

    /** The filter menu's "Mark Comment-Only Changes" checkbox, the same setting as on the settings page (outline/11 R2). */
    private inner class MarkCommentOnlyAction : DumbAwareToggleAction(MARK_COMMENT_ONLY) {
        override fun isSelected(e: AnActionEvent): Boolean = SmartDiffSettings.getInstance().markCommentOnly
        override fun setSelected(e: AnActionEvent, state: Boolean) = controller.setMarkCommentOnly(state)
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    /** The filter menu's "Mark Rewrite-Only Changes" checkbox, the same setting as on the settings page (declarations/08 R2). */
    private inner class MarkRewriteOnlyAction : DumbAwareToggleAction(MARK_REWRITE_ONLY) {
        override fun isSelected(e: AnActionEvent): Boolean = SmartDiffSettings.getInstance().markRewriteOnly
        override fun setSelected(e: AnActionEvent, state: Boolean) = controller.setMarkRewriteOnly(state)
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    /** The filter menu's "Hide Reviewed" checkbox (outline/12 R12). */
    private inner class HideReviewedAction : DumbAwareToggleAction(HIDE_REVIEWED) {
        override fun isSelected(e: AnActionEvent): Boolean = SmartDiffSettings.getInstance().hideReviewed
        override fun setSelected(e: AnActionEvent, state: Boolean) = controller.setHideReviewed(state)
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    /** One entry of the relationship menu: checked while relationships of [kind] are hidden (relationships/06 R14). */
    private inner class HideKindAction(private val kind: RelationshipKind) : DumbAwareToggleAction(relationshipKindText(kind)) {
        override fun isSelected(e: AnActionEvent): Boolean = kind in SmartDiffSettings.getInstance().hiddenRelationshipKinds
        override fun setSelected(e: AnActionEvent, state: Boolean) = controller.setHiddenRelationshipKind(kind, state)
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    /** Draws an item as [appendItem] does. */
    private class Renderer : ColoredTreeCellRenderer() {
        override fun customizeCellRenderer(tree: JTree, value: Any?, selected: Boolean, expanded: Boolean, leaf: Boolean, row: Int, hasFocus: Boolean) {
            val item = (value as? DefaultMutableTreeNode)?.userObject as? OutlineItem ?: return
            appendItem(this, item)
        }
    }

    internal companion object {
        const val TREE = "tree"
        const val MESSAGE = "message"
        const val RELATIONSHIP_KIND_FILTER_ICON_PATH = "/icons/relationshipKindFilter.svg"

        /** The review navigation actions, their group in the context menu, and how long the last message stays (outline/16). */
        const val REVIEW_NAVIGATION_GROUP = "SmartDiff.ReviewNavigation"
        val REVIEW_NAVIGATION_ACTIONS = listOf("SmartDiff.MarkReviewedAndNext", "SmartDiff.NextChange", "SmartDiff.PreviousChange")
        const val ALL_REVIEWED = "All changes reviewed"
        const val STATUS_MESSAGE_MILLIS = 3000

        /** The filter menu checkbox and settings page label for outline/11 R2. */
        const val MARK_COMMENT_ONLY = "Mark Comment-Only Changes"

        /** The filter menu checkbox for declarations/08 R2. */
        const val MARK_REWRITE_ONLY = "Mark Rewrite-Only Changes"

        /** The filter menu checkbox for outline/12 R12. */
        const val HIDE_REVIEWED = "Hide Reviewed"

        /**
         * [parts] as HTML, each in the color of its label's rows; the separators and the rest stay grey. A line breaks
         * only at a separator, never inside a part (outline/15 R12).
         */
        fun summaryHtml(parts: List<SummaryPart>): String = parts.joinToString(" · ", "<html>", "</html>") { part ->
            val color = if (part.tag == null) UIUtil.getContextHelpForeground() else tagColor(part.tag) ?: UIUtil.getLabelForeground()
            "<span style='color:#${ColorUtil.toHex(color)};white-space:nowrap'>${escape(part.text)}</span>"
        }

        fun escape(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    }
}

/** The empty-text line of the outline tree (languages/06 R8); the tooltip says where the outline came from. */
internal fun structureViewEmptyText(result: ComparisonResult, hiddenCount: Int): String {
    val empty = if (hiddenCount > 0) "All changes are hidden by the filter" else "No structural changes"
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
internal fun appendItem(component: SimpleColoredComponent, item: OutlineItem) {
    val titleAttributes = when {
        item.reviewed -> SimpleTextAttributes.GRAYED_ATTRIBUTES
        item.isGroup -> SimpleTextAttributes.REGULAR_BOLD_ATTRIBUTES
        else -> SimpleTextAttributes.REGULAR_ATTRIBUTES
    }
    component.append(item.title, titleAttributes)
    val hasLabels = item.tags.isNotEmpty() || item.note != null || item.confidence != null || item.reviewed
    if (!hasLabels) return
    component.append("  ")
    item.tags.forEachIndexed { i, tag ->
        if (i > 0) component.append(", ", SimpleTextAttributes.GRAYED_ATTRIBUTES)
        component.append(tag.text, attributes(tag))
    }
    var hasMore = item.tags.isNotEmpty()
    item.note?.let {
        component.append((if (hasMore) ", " else "") + it, SimpleTextAttributes.GRAYED_ATTRIBUTES)
        hasMore = true
    }
    item.confidence?.let {
        component.append((if (hasMore) ", " else "") + it.name.lowercase(), SimpleTextAttributes.GRAYED_ATTRIBUTES)
        hasMore = true
    }
    if (item.reviewed) component.append((if (hasMore) ", " else "") + "reviewed", SimpleTextAttributes.GRAYED_ATTRIBUTES)
}

private fun attributes(tag: Tag): SimpleTextAttributes =
    if (tag in OutlineModel.COLORED_TAGS) SimpleTextAttributes(SimpleTextAttributes.STYLE_PLAIN, tagColor(tag)) else SimpleTextAttributes.GRAYED_ATTRIBUTES

/** The IDE's diff color of a change label, in the rows and in the summary line; only [OutlineModel.COLORED_TAGS] have one (outline/15 R5). */
internal fun tagColor(tag: Tag): Color? = when (tag) {
    Tag.ADDED -> TextDiffType.INSERTED
    Tag.REMOVED -> TextDiffType.DELETED
    Tag.CHANGED, Tag.SIGNATURE_CHANGED -> TextDiffType.MODIFIED
    else -> null
}?.getMarkerColor(null)
