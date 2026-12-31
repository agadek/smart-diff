package io.github.agadek.smartdiff.ui.merge

import com.intellij.diff.util.TextDiffType
import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.actionSystem.Separator
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.DumbAwareToggleAction
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.MessageType
import com.intellij.openapi.ui.popup.Balloon
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.ui.ColorUtil
import com.intellij.ui.ColoredTreeCellRenderer
import com.intellij.ui.DoubleClickListener
import com.intellij.ui.ScrollPaneFactory
import com.intellij.ui.SimpleColoredComponent
import com.intellij.ui.SimpleListCellRenderer
import com.intellij.ui.SimpleTextAttributes
import com.intellij.ui.awt.RelativePoint
import com.intellij.ui.components.ActionLink
import com.intellij.ui.components.JBLabel
import com.intellij.ui.treeStructure.Tree
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import io.github.agadek.smartdiff.engine.api.ComparisonEngine
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.engine.registry.EngineSelection
import io.github.agadek.smartdiff.ui.ChangeType
import io.github.agadek.smartdiff.ui.DotIcon
import io.github.agadek.smartdiff.ui.LabelLegend
import io.github.agadek.smartdiff.ui.OutlinePanel
import io.github.agadek.smartdiff.ui.OpenSmartDiffSettingsAction
import io.github.agadek.smartdiff.ui.LabelColors
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import io.github.agadek.smartdiff.ui.Tag
import io.github.agadek.smartdiff.ui.changeKind
import io.github.agadek.smartdiff.ui.outlineMinimumWidth
import io.github.agadek.smartdiff.ui.readableOn
import io.github.agadek.smartdiff.ui.secondaryAttributes
import io.github.agadek.smartdiff.ui.tagAttributes
import java.awt.BorderLayout
import java.awt.CardLayout
import java.awt.Color
import java.awt.Component
import java.awt.Container
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.LayoutManager
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.event.MouseEvent
import javax.swing.JComponent
import javax.swing.JList
import javax.swing.JPanel
import javax.swing.JTree
import javax.swing.SwingConstants
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.DefaultTreeModel
import javax.swing.tree.TreePath
import javax.swing.tree.TreeSelectionModel

/**
 * The merge outline panel for a three-sided diff (merge outline spec 02): summary, engine dropdown, layout toggle,
 * change type filter, refresh, the merge rows and the three-pane selection.
 */
class MergeOutlinePanel internal constructor(private val controller: MergeOutlineController) : JPanel(BorderLayout()) {

    internal val summary = JBLabel()

    /** `Show all` after `N hidden` in the summary line, which clears the merge outline's filter (merge/08 R6). */
    internal val showAll = ActionLink(OutlinePanel.SHOW_ALL) { controller.clearFilter() }

    /** `N notes` at the summary line's end, in place of a banner (merge/08 R8, R9). */
    internal val notesLink = ActionLink("") { showNotes() }

    /** ` · ` between `Show all` and the notes link, shown only while both are (merge/08 R6, R8). */
    internal val linkSeparator = JBLabel(" · ")

    /** What clicking the notes link shows them in; a test seam. */
    internal var notesShower: (String, JComponent) -> Unit = { text, under ->
        JBPopupFactory.getInstance().createHtmlTextBalloonBuilder(escape(text).replace("\n", "<br>"), MessageType.WARNING, null)
            .setHideOnClickOutside(true)
            .createBalloon()
            .show(RelativePoint.getSouthOf(under), Balloon.Position.below)
    }

    /** Shows the label legend's popup under a component; a test seam. */
    internal var legendShower: (com.intellij.openapi.ui.popup.JBPopup, JComponent) -> Unit = { popup, under -> popup.showUnderneathOf(under) }

    private var notes: List<String> = emptyList()

    /** `Conflict 1 of 2 in this file · 5 left in 3 other files` under the summary line (merge/09 R6, R7). */
    internal val conflictLine = JBLabel()

    /** The key hints under the rows (merge/09 R8). */
    internal val keyHints = JBLabel(MergeConflictSteps.KEY_HINTS)

    /** The conflicts in the project's other files, counted once when the merge window opened (merge/09 R7). */
    internal var otherConflicts: OtherConflicts? = null
        set(value) {
            field = value
            updateConflictLine()
        }
    internal val engines = ComboBox<ComparisonEngine>()
    internal val tree = Tree(DefaultTreeModel(DefaultMutableTreeNode()))
    internal val message = JBLabel("", SwingConstants.CENTER)
    internal val absence = JBLabel()

    private val body = JPanel(CardLayout())
    private var updatingEngines = false
    private var restoring = false

    /** Turns the outline toggle off for this window (merge/08 R19, outline/02 R7). */
    internal val hideAction = object : DumbAwareAction(HIDE, HIDE_DESCRIPTION, AllIcons.General.HideToolWindow) {
        override fun actionPerformed(e: AnActionEvent) = controller.setOutlineVisible(false)
    }

    init {
        name = "smartdiff.merge.outline"

        val refresh = object : DumbAwareAction("Refresh", "Compare the three versions again", AllIcons.Actions.Refresh) {
            override fun actionPerformed(e: AnActionEvent) = controller.refresh()
            override fun getActionUpdateThread() = ActionUpdateThread.BGT
        }
        val layout = LayoutAction()
        // merge/08 R3: the outline's filter name, a headed section, and Clear Filter last.
        val clearFilter = object : DumbAwareAction(OutlinePanel.CLEAR_FILTER) {
            override fun actionPerformed(e: AnActionEvent) = controller.clearFilter()
            override fun update(e: AnActionEvent) {
                e.presentation.isEnabled = controller.filterActive()
            }
            override fun getActionUpdateThread() = ActionUpdateThread.EDT
        }
        val filterActions = listOf<com.intellij.openapi.actionSystem.AnAction>(Separator(OutlinePanel.CHANGE_TYPES_SECTION)) +
            ChangeType.withoutCommentOnly.map(::HideAction) + HideBothSidesAction() + Separator.getInstance() + clearFilter
        val filter = object : DefaultActionGroup(OutlinePanel.FILTER, filterActions) {
            // merge/08 R5: a dot on the icon and a tooltip while anything hides rows.
            override fun update(e: AnActionEvent) {
                super.update(e)
                val active = controller.filterActive()
                e.presentation.icon = if (active) DotIcon.FILTER else AllIcons.General.Filter
                e.presentation.description = if (active) FILTER_ACTIVE else FILTER_DESCRIPTION
            }
            override fun getActionUpdateThread() = ActionUpdateThread.EDT
        }.apply {
            templatePresentation.description = FILTER_DESCRIPTION
            templatePresentation.icon = AllIcons.General.Filter
            isPopup = true
        }
        // merge/08 R10: the label legend, with its dot until it was opened once (outline/20 R9).
        val legend = object : DumbAwareAction(LabelLegend.TITLE, null, AllIcons.Actions.Help) {
            override fun actionPerformed(e: AnActionEvent) = showLegend(e.inputEvent?.component as? JComponent ?: this@MergeOutlinePanel)
            override fun update(e: AnActionEvent) {
                val settings = SmartDiffSettings.getInstance()
                val new = !settings.labelLegendHintShown
                e.presentation.text = if (new) OutlinePanel.LEGEND_NEW_TOOLTIP else OutlinePanel.LEGEND_TOOLTIP
                e.presentation.icon = if (new) DotIcon.HELP else AllIcons.Actions.Help
                e.presentation.isEnabledAndVisible = settings.labelLegend
            }
            override fun getActionUpdateThread() = ActionUpdateThread.EDT
        }
        val settingsAction = OpenSmartDiffSettingsAction()
        val toolbarActions = DefaultActionGroup(layout, filter, legend).apply {
            if (controller.showsRefresh) add(refresh)
            add(settingsAction)
            // merge/08 R19: Hide last, where a tool window's header has it, as in the two-sided outline (outline/02 R7).
            add(hideAction)
        }
        val toolbar = ActionManager.getInstance()
            .createActionToolbar("SmartDiffMergeOutline", toolbarActions, true)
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

        val actions = JPanel(FlowLayout(FlowLayout.RIGHT, 0, 0)).apply {
            isOpaque = false
            add(engines)
            add(toolbar.component)
        }
        val summaryLine = JPanel(FlowLayout(FlowLayout.LEFT, 0, 0)).apply {
            isOpaque = false
            add(summary)
            add(showAll)
            add(linkSeparator)
            add(notesLink)
        }
        showAll.isVisible = false
        linkSeparator.isVisible = false
        notesLink.isVisible = false
        conflictLine.foreground = UIUtil.getContextHelpForeground()
        conflictLine.isVisible = false
        val header = JPanel(HeaderLayout(summaryLine, actions, conflictLine)).apply {
            border = JBUI.Borders.empty(2, 6, 2, 0)
            add(summaryLine)
            add(actions)
            add(conflictLine)
        }

        tree.isRootVisible = false
        tree.showsRootHandles = true
        tree.selectionModel.selectionMode = TreeSelectionModel.SINGLE_TREE_SELECTION
        tree.cellRenderer = Renderer()
        tree.accessibleContext.accessibleName = "Merge outline"
        tree.addTreeSelectionListener {
            if (!restoring) select(selectedItem())
            updateConflictLine()
        }
        tree.addKeyListener(object : KeyAdapter() {
            override fun keyPressed(e: KeyEvent) {
                if (e.keyCode == KeyEvent.VK_ENTER) selectedItem()?.let { controller.selection.navigate(it); e.consume() }
                if (stepKey(e.keyCode, e.modifiersEx)) e.consume()
            }

            // The tree's type-ahead would jump to a row starting with the letter (merge/09 R1).
            override fun keyTyped(e: KeyEvent) {
                if (e.modifiersEx == 0 && e.keyChar in STEP_CHARS && keysOn() && conflictRows().isNotEmpty()) e.consume()
            }
        })
        object : DoubleClickListener() {
            override fun onDoubleClick(event: MouseEvent): Boolean {
                val item = selectedItem() ?: return false
                controller.selection.navigate(item)
                return true
            }
        }.installOn(tree)

        message.foreground = UIUtil.getContextHelpForeground()
        message.border = JBUI.Borders.empty(8)
        absence.foreground = UIUtil.getContextHelpForeground()
        absence.border = JBUI.Borders.empty(2, 6)

        keyHints.foreground = UIUtil.getContextHelpForeground()
        keyHints.border = JBUI.Borders.empty(2, 6)
        keyHints.isVisible = false
        body.add(ScrollPaneFactory.createScrollPane(tree, true), TREE)
        body.add(message, MESSAGE)
        add(header, BorderLayout.NORTH)
        add(body, BorderLayout.CENTER)
        add(JPanel(BorderLayout()).apply {
            isOpaque = false
            add(absence, BorderLayout.NORTH)
            add(keyHints, BorderLayout.SOUTH)
        }, BorderLayout.SOUTH)
    }

    internal fun showEngines(selection: EngineSelection) {
        updatingEngines = true
        try {
            engines.removeAllItems()
            selection.candidates.forEach(engines::addItem)
            engines.selectedItem = selection.selected
            engines.isVisible = controller.showsEngineChoice && selection.offersChoice
        } finally {
            updatingEngines = false
        }
    }

    internal fun show(state: MergeOutlineState) {
        // A rebuild after an edit keeps the selected row (merge/07-conflict-marks R16).
        val reselect = selectedItem()?.takeIf { state is MergeOutlineState.Shown }?.let(::selectionKey)
        // While the same row is selected again, the panes keep their frames and scroll position.
        restoring = reselect != null
        if (!restoring) controller.selection.clear()
        absence.text = ""
        showNotesLink(emptyList())
        showAll.isVisible = false
        when (state) {
            MergeOutlineState.Hidden -> {
                summary.text = ""
                setTree(emptyList())
            }
            MergeOutlineState.Loading -> showMessage("Comparing…")
            is MergeOutlineState.NoEngine -> showMessage("No comparison engine supports ${state.languageName} files. The native diff shows every change.")
            is MergeOutlineState.Failed -> showMessage("${state.reason}. The native diff shows every change.")
            is MergeOutlineState.Shown -> {
                summary.text = summaryText(state)
                summary.accessibleContext.accessibleName = state.summary
                // merge/08 R6: `N hidden` ends the model's summary; `Show all` follows it.
                showAll.isVisible = state.hiddenCount > 0
                showNotesLink(state.notes)
                setTree(state.items)
                if (state.hiddenCount > 0) {
                    tree.emptyText.text = HIDES_EVERY_CHANGE
                    // merge/08 R7: the empty outline offers the way back.
                    tree.emptyText.appendSecondaryText(OutlinePanel.CLEAR_FILTER, SimpleTextAttributes.LINK_PLAIN_ATTRIBUTES) { controller.clearFilter() }
                } else {
                    tree.emptyText.text = "No structural changes"
                }
                (body.layout as CardLayout).show(body, TREE)
                if (reselect != null && !reselect(reselect)) controller.selection.clear()
            }
        }
        linkSeparator.isVisible = showAll.isVisible && notesLink.isVisible
        if (restoring) {
            restoring = false
            refreshAbsence()
        }
        updateConflictLine()
        revalidate()
        repaint()
    }

    /** The rows that hold a conflict, as the tree shows them now (merge/09 R1). */
    private fun conflictRows(): List<MergeOutlineItem> =
        (controller.state as? MergeOutlineState.Shown)?.items?.let(MergeConflictSteps::rows).orEmpty()

    /** Whether the review keys step through conflicts here and now (merge/09 R1, R9). */
    private fun keysOn(): Boolean = controller.stepsThroughConflicts && SmartDiffSettings.getInstance().singleKeyReview

    /** Handles J, K and Space without modifiers; true when it moved or kept the selection for them (merge/09 R1 to R5). */
    internal fun stepKey(keyCode: Int, modifiers: Int): Boolean {
        if (modifiers != 0 || !keysOn()) return false
        val rows = conflictRows()
        if (rows.isEmpty()) return false
        val target = when (keyCode) {
            KeyEvent.VK_J -> MergeConflictSteps.step(rows, selectedItem(), forward = true)
            KeyEvent.VK_K -> MergeConflictSteps.step(rows, selectedItem(), forward = false)
            KeyEvent.VK_SPACE -> MergeConflictSteps.nextUnresolved(rows, selectedItem())
            else -> return false
        }
        target?.let(::selectRow)
        return true
    }

    /** Selects [item]'s tree row, which frames it as a click does. */
    private fun selectRow(item: MergeOutlineItem) {
        val root = tree.model.root as DefaultMutableTreeNode
        val node = root.depthFirstEnumeration().asSequence()
            .map { it as DefaultMutableTreeNode }
            .firstOrNull { it.userObject == item } ?: return
        tree.selectionPath = TreePath(node.path)
        tree.scrollPathToVisible(tree.selectionPath)
    }

    /** Updates the conflict line and the key hints (merge/09 R6 to R8). */
    private fun updateConflictLine() {
        val rows = if (controller.stepsThroughConflicts) conflictRows() else emptyList()
        val text = MergeConflictSteps.status(rows, selectedItem(), otherConflicts)
        conflictLine.text = text.orEmpty()
        conflictLine.isVisible = text != null
        keyHints.isVisible = rows.isNotEmpty() && keysOn() && SmartDiffSettings.getInstance().showKeyHints
    }

    /** Shows `N notes` after the summary, or nothing without notes (merge/08 R8, R9). */
    private fun showNotesLink(notes: List<String>) {
        this.notes = notes
        notesLink.isVisible = notes.isNotEmpty()
        if (notes.isEmpty()) return
        notesLink.text = if (notes.size == 1) "1 note" else "${notes.size} notes"
        val text = notes.joinToString("; ")
        notesLink.toolTipText = text
        notesLink.accessibleContext.accessibleName = "${notesLink.text}: $text"
    }

    private fun showNotes() {
        if (notes.isNotEmpty()) notesShower(notes.joinToString("\n"), notesLink)
    }

    /** Opens the label legend under [component]; the dot goes from every outline's button for good (outline/20 R3, R10). */
    private fun showLegend(component: JComponent) {
        val settings = SmartDiffSettings.getInstance()
        if (!settings.labelLegend) return
        legendShower(LabelLegend.popup(settings), component)
        if (!settings.labelLegendHintShown) {
            settings.labelLegendHintShown = true
            ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
        }
    }

    private fun showMessage(text: String) {
        summary.text = ""
        setTree(emptyList())
        message.text = "<html><div style='text-align:center'>${escape(text)}</div></html>"
        message.accessibleContext.accessibleName = text
        (body.layout as CardLayout).show(body, MESSAGE)
    }

    private fun setTree(items: List<MergeOutlineItem>) {
        val root = DefaultMutableTreeNode()
        fun add(parent: DefaultMutableTreeNode, item: MergeOutlineItem) {
            val node = DefaultMutableTreeNode(item)
            parent.add(node)
            item.children.forEach { add(node, it) }
        }
        items.forEach { add(root, it) }
        tree.model = DefaultTreeModel(root)
        expand(root)
    }

    /** Expands every row and group; merge rows are few and the tree is the only outline for the diff. */
    private fun expand(node: DefaultMutableTreeNode) {
        for (child in node.children()) {
            child as DefaultMutableTreeNode
            if (child.isLeaf) continue
            tree.expandPath(TreePath(child.path))
            expand(child)
        }
    }

    /** What identifies a row across rebuilds: its kind, title and base range, which a conflict mark never changes. */
    private fun selectionKey(item: MergeOutlineItem) = SelectionKey(item.kind, item.title, item.baseRange)

    private data class SelectionKey(val kind: MergeOutlineItem.Kind, val title: String, val baseRange: TextRange?)

    private fun reselect(key: SelectionKey): Boolean {
        val root = tree.model.root as DefaultMutableTreeNode
        val node = root.depthFirstEnumeration().asSequence()
            .map { it as DefaultMutableTreeNode }
            .firstOrNull { (it.userObject as? MergeOutlineItem)?.let(::selectionKey) == key }
            ?: return false
        tree.selectionPath = TreePath(node.path)
        tree.scrollPathToVisible(tree.selectionPath)
        return true
    }

    /**
     * The summary line, with the conflict count in the conflict colour (merge/07-conflict-marks R7), and ` · ` before the
     * links that follow it (merge/08 R6, R8).
     */
    private fun summaryText(state: MergeOutlineState.Shown): String {
        val separator = if (state.hiddenCount > 0 || state.notes.isNotEmpty()) " · " else ""
        val count = state.unresolvedConflicts
        val first = count?.let(MergeOutlineModel::conflictCount)
        if (count == null || first == null || !state.summary.startsWith(first)) {
            return if (separator.isEmpty()) state.summary else "<html>${escape(state.summary)}$separator</html>"
        }
        val rest = state.summary.removePrefix(first)
        val color = if (count > 0) conflictColor() else LabelColors.secondary()
        return "<html><font color='${ColorUtil.toHtmlColor(color)}'>${escape(first)}</font>${escape(rest)}$separator</html>"
    }

    internal fun selectedItem(): MergeOutlineItem? =
        (tree.selectionPath?.lastPathComponent as? DefaultMutableTreeNode)?.userObject as? MergeOutlineItem

    private fun select(item: MergeOutlineItem?) {
        controller.selection.select(item)
        refreshAbsence()
    }

    /** Updates the note for the selected row after an edit; the merge window's result pane calls this. */
    internal fun refreshAbsence() {
        absence.text = controller.noteFor(selectedItem())
    }

    private inner class LayoutAction : DumbAwareToggleAction("Group by side") {
        override fun isSelected(e: AnActionEvent): Boolean =
            (controller.state as? MergeOutlineState.Shown)?.layout == MergeOutlineLayout.GROUPED_BY_SIDE ||
                (controller.state !is MergeOutlineState.Shown && SmartDiffSettings.getInstance().mergeGroupedBySide)

        override fun setSelected(e: AnActionEvent, state: Boolean) {
            controller.setLayout(if (state) MergeOutlineLayout.GROUPED_BY_SIDE else MergeOutlineLayout.CONTAINER_TREE)
        }

        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    /** One entry of the filter menu: checked while changes of [type] are hidden. */
    private inner class HideAction(private val type: ChangeType) : DumbAwareToggleAction(type.text) {
        override fun isSelected(e: AnActionEvent): Boolean = SmartDiffSettings.getInstance().mergeHiddenChangeTypes.contains(type)

        override fun setSelected(e: AnActionEvent, state: Boolean) = controller.setHidden(type, state)

        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    /** The merge-only filter entry for rows changed on both sides (merge outline spec 02 R15). */
    private inner class HideBothSidesAction : DumbAwareToggleAction("Changed on both sides") {
        override fun update(e: AnActionEvent) {
            super.update(e)
            val layout = (controller.state as? MergeOutlineState.Shown)?.layout
                ?: if (SmartDiffSettings.getInstance().mergeGroupedBySide) MergeOutlineLayout.GROUPED_BY_SIDE else MergeOutlineLayout.CONTAINER_TREE
            e.presentation.isEnabledAndVisible = layout == MergeOutlineLayout.CONTAINER_TREE
        }

        override fun isSelected(e: AnActionEvent): Boolean = SmartDiffSettings.getInstance().mergeHideBothSides

        override fun setSelected(e: AnActionEvent, state: Boolean) = controller.setHideBothSides(state)

        override fun getActionUpdateThread() = ActionUpdateThread.EDT
    }

    /** The merge outline keeps the two-sided outline's minimum width, so its rows stay readable (outline/09 R4). */
    override fun getMinimumSize(): Dimension {
        val computed = super.getMinimumSize()
        return Dimension(maxOf(computed.width, outlineMinimumWidth()), computed.height)
    }

    private class Renderer : ColoredTreeCellRenderer() {
        override fun customizeCellRenderer(tree: JTree, value: Any?, selected: Boolean, expanded: Boolean, leaf: Boolean, row: Int, hasFocus: Boolean) {
            val item = (value as? DefaultMutableTreeNode)?.userObject as? MergeOutlineItem ?: return
            appendMergeItem(this, item)
            icon = if (item.conflict?.resolved == true) AllIcons.Actions.Checked else null
            toolTipText = item.rowTooltip
            accessibleContext?.let { it.accessibleName = item.accessibleName }
        }
    }

    internal companion object {
        const val TREE = "tree"
        const val MESSAGE = "message"
        const val HIDES_EVERY_CHANGE = "The filter hides every change"
        const val HIDE = "Hide"
        const val HIDE_DESCRIPTION = "Hide the outline from this window"
        val STEP_CHARS = setOf('j', 'k', 'J', 'K', ' ')
        const val FILTER_DESCRIPTION = "Hide types of changes from the merge outline"
        const val FILTER_ACTIVE = "${OutlinePanel.FILTER}: some changes are hidden"

        fun escape(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    }
}

/** Draws a merge row: its title, then each side's name and labels, with the same text colors as the two-sided outline. */
internal fun appendMergeItem(component: SimpleColoredComponent, item: MergeOutlineItem) {
    // A resolved conflict greys out the whole row, like a reviewed mark (merge/07-conflict-marks R13).
    val grey = item.conflict?.resolved == true
    val titleAttributes = when {
        item.isGroup -> SimpleTextAttributes.REGULAR_BOLD_ATTRIBUTES
        grey -> readableOn(component, SimpleTextAttributes.GRAYED_ATTRIBUTES)
        else -> SimpleTextAttributes.REGULAR_ATTRIBUTES
    }
    component.append(item.title, titleAttributes)
    item.conflict?.let { mark ->
        component.append("  ")
        val attributes = if (mark.resolved) {
            SimpleTextAttributes.GRAYED_ATTRIBUTES
        } else {
            SimpleTextAttributes(SimpleTextAttributes.STYLE_BOLD, conflictColor())
        }
        component.append(mark.text, readableOn(component, attributes))
    }
    if (item.sideNames) {
        item.left?.let { appendSide(component, it, grey) }
        item.right?.let { appendSide(component, it, grey) }
    } else if (item.twoSided) {
        // merge/08 R12, R13: the heading names the sides; the row draws `left | right`, `–` for a side without labels.
        component.append("  ")
        appendValue(component, item.left, grey)
        component.append(" | ", readableOn(component, if (grey) SimpleTextAttributes.GRAYED_ATTRIBUTES else secondaryAttributes()))
        appendValue(component, item.right, grey)
    } else {
        // merge/08 R14: a one-side group's heading names its side.
        listOfNotNull(item.left, item.right).forEach {
            component.append("  ")
            appendValue(component, it, grey)
        }
    }
    item.note?.let {
        component.append("  ")
        component.append(it, readableOn(component, secondaryAttributes()))
    }
}

/** The diff's conflict color, readable on the tree's background (outline/51 R2). */
private fun conflictColor(): Color = LabelColors.onTree(TextDiffType.CONFLICT.getColor(null))

private fun appendValue(component: SimpleColoredComponent, label: MergeSideLabel?, grey: Boolean) {
    if (label == null) {
        component.append("–", readableOn(component, if (grey) SimpleTextAttributes.GRAYED_ATTRIBUTES else secondaryAttributes()))
        return
    }
    component.append(label.value, readableOn(component, if (grey) SimpleTextAttributes.GRAYED_ATTRIBUTES else attributes(label.tags)))
}

private fun appendSide(component: SimpleColoredComponent, label: MergeSideLabel, grey: Boolean) {
    component.append("  ")
    component.append("${label.name}: ", readableOn(component, if (grey) SimpleTextAttributes.GRAYED_ATTRIBUTES else secondaryAttributes()))
    component.append(label.value, readableOn(component, if (grey) SimpleTextAttributes.GRAYED_ATTRIBUTES else attributes(label.tags)))
}

private fun attributes(tags: List<Tag>): SimpleTextAttributes = when {
    Tag.ADDED in tags -> tagAttributes(Tag.ADDED)
    Tag.REMOVED in tags -> tagAttributes(Tag.REMOVED)
    else -> (tags.firstOrNull { it.changeKind?.quiet == false } ?: tags.firstOrNull())?.let(::tagAttributes) ?: secondaryAttributes()
}

/**
 * The merge outline's header: the summary line beside the buttons when it fits, otherwise below them across the whole
 * width, so it is never cut off (merge/08 R18); the conflict line under both.
 */
internal class HeaderLayout(
    private val summaryLine: Component,
    private val actions: Component,
    private val conflictLine: Component,
) : LayoutManager {

    override fun addLayoutComponent(name: String?, comp: Component) = Unit

    override fun removeLayoutComponent(comp: Component) = Unit

    /** Whether the summary line fits beside the buttons in [width]. */
    internal fun oneRow(width: Int): Boolean = summaryLine.preferredSize.width + actions.preferredSize.width <= width

    override fun preferredLayoutSize(parent: Container): Dimension {
        val insets = parent.insets
        val summary = summaryLine.preferredSize
        val buttons = actions.preferredSize
        val width = if (parent.width > 0) parent.width - insets.left - insets.right else summary.width + buttons.width
        val rows = if (oneRow(width)) maxOf(summary.height, buttons.height) else summary.height + buttons.height
        val conflict = if (conflictLine.isVisible) conflictLine.preferredSize.height else 0
        return Dimension(summary.width + buttons.width + insets.left + insets.right, rows + conflict + insets.top + insets.bottom)
    }

    override fun minimumLayoutSize(parent: Container): Dimension {
        val preferred = preferredLayoutSize(parent)
        return Dimension(actions.minimumSize.width + parent.insets.left + parent.insets.right, preferred.height)
    }

    override fun layoutContainer(parent: Container) {
        val insets = parent.insets
        val x = insets.left
        var y = insets.top
        val width = (parent.width - insets.left - insets.right).coerceAtLeast(0)
        val summary = summaryLine.preferredSize
        val buttons = actions.preferredSize
        if (oneRow(width)) {
            val height = maxOf(summary.height, buttons.height)
            actions.setBounds(x + width - buttons.width, y, buttons.width, height)
            summaryLine.setBounds(x, y, width - buttons.width, height)
            y += height
        } else {
            actions.setBounds(x + (width - buttons.width).coerceAtLeast(0), y, minOf(buttons.width, width), buttons.height)
            y += buttons.height
            summaryLine.setBounds(x, y, width, summary.height)
            y += summary.height
        }
        val conflict = if (conflictLine.isVisible) conflictLine.preferredSize.height else 0
        conflictLine.setBounds(x, y, width, conflict)
    }
}
