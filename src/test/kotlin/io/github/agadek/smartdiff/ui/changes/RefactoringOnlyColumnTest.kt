package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.Disposable
import com.intellij.openapi.vcs.FilePath
import com.intellij.openapi.vcs.VcsKey
import com.intellij.testFramework.LoggedErrorProcessor
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.ExperimentalUI
import com.intellij.ui.SimpleTextAttributes
import com.intellij.ui.dualView.TableCellRendererWrapper
import com.intellij.vcs.log.VcsLogHighlighter
import com.intellij.vcs.log.VcsLogProvider
import com.intellij.vcs.log.data.VcsLogData
import com.intellij.vcs.log.impl.CommonUiProperties
import com.intellij.vcs.log.impl.VcsLogErrorHandler
import com.intellij.vcs.log.impl.VcsLogUiProperties
import com.intellij.vcs.log.ui.VcsLogColorManager
import com.intellij.vcs.log.ui.table.GraphTableModel
import com.intellij.vcs.log.ui.table.VcsLogGraphTable
import com.intellij.vcs.log.ui.table.column.TableColumnVisibilityProperty
import com.intellij.vcs.log.ui.table.column.TableColumnWidthProperty
import com.intellij.vcs.log.ui.table.column.VcsLogCustomColumn
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import java.awt.Color
import java.awt.Component
import java.awt.event.MouseEvent
import java.lang.reflect.Proxy

/** The tag column of the Git log's commit list, in a real log table (changes-tree/14). */
class RefactoringOnlyColumnTest : BasePlatformTestCase() {

    private val settings get() = SmartDiffSettings.getInstance()
    private var saved: SmartDiffSettings.SettingsState? = null

    override fun setUp() {
        super.setUp()
        saved = settings.state
        settings.loadState(SmartDiffSettings.SettingsState().apply { markRefactoringOnlyCommits = true })
    }

    override fun tearDown() {
        try {
            saved?.let(settings::loadState)
        } catch (e: Throwable) {
            addSuppressedException(e)
        } finally {
            super.tearDown()
        }
    }

    /** The log's own properties of one table: the commit and SMART Diff columns, shown, at their own widths. */
    private class Properties(columns: List<String>) : VcsLogUiProperties {
        private val values = HashMap<VcsLogUiProperties.VcsLogUiProperty<*>, Any>(mapOf(CommonUiProperties.COLUMN_ID_ORDER to columns))

        @Suppress("UNCHECKED_CAST")
        override fun <T> get(property: VcsLogUiProperties.VcsLogUiProperty<T>): T = (values[property] ?: when (property) {
            is TableColumnWidthProperty -> -1
            is TableColumnVisibilityProperty -> true
            else -> false
        }) as T

        override fun <T> set(property: VcsLogUiProperties.VcsLogUiProperty<T>, value: T) {
            values[property] = value as Any
        }

        override fun <T> exists(property: VcsLogUiProperties.VcsLogUiProperty<T>): Boolean =
            property == CommonUiProperties.COLUMN_ID_ORDER || property is TableColumnWidthProperty || property is TableColumnVisibilityProperty

        override fun addChangeListener(listener: VcsLogUiProperties.PropertiesChangeListener) = Unit
        override fun addChangeListener(listener: VcsLogUiProperties.PropertiesChangeListener, parent: Disposable) = Unit
        override fun removeChangeListener(listener: VcsLogUiProperties.PropertiesChangeListener) = Unit
    }

    private val colors = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(VcsLogColorManager::class.java)) { _, method, _ ->
        when (method.name) {
            "getPathColor", "getRootColor" -> Color.GRAY
            "getPaths" -> emptyList<FilePath>()
            "hasMultiplePaths" -> false
            else -> null
        }
    } as VcsLogColorManager

    /** A log table of one repository without commits, whose rows have the values in [tags] in the SMART Diff column. */
    private fun table(vararg tags: String): VcsLogGraphTable {
        val errors = object : VcsLogErrorHandler {
            override fun handleError(source: VcsLogErrorHandler.Source, throwable: Throwable) = Unit
            override fun displayMessage(message: String) = Unit
        }
        // One repository root, whose provider is never asked: the root column's placeholder names it.
        val key = VcsKey::class.java.getDeclaredConstructor(String::class.java).apply { isAccessible = true }.newInstance("SmartDiffTest")
        val provider = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(VcsLogProvider::class.java)) { _, method, _ ->
            if (method.name == "getSupportedVcs") key else null
        } as VcsLogProvider
        val data = VcsLogData(project, mapOf(myFixture.tempDirFixture.findOrCreateDir("repo") to provider), errors, false, testRootDisposable)
        val properties = Properties(listOf(ROOT, COMMIT, RefactoringOnlyColumn.ID))
        val model = GraphTableModel(data, {}, properties)
        val ours = VcsLogCustomColumn.KEY.extensionList.single { it is RefactoringOnlyColumn }
        val table = object : VcsLogGraphTable("test", model, properties, colors, {}, testRootDisposable) {
            override fun getRowCount() = tags.size
            // The log's own columns show what they show for a row that is still loading.
            override fun getValueAt(row: Int, column: Int): Any? =
                getVcsLogColumn(column).let { if (it === ours) tags[row] else it?.getStubValue(model) }
            // No commits, so no highlighters: the rows are drawn as plain ones.
            override fun getBaseStyle(row: Int, column: Int, hasFocus: Boolean, selected: Boolean) = VcsLogHighlighter.VcsCommitStyle.DEFAULT
            override fun applyHighlighters(rendererComponent: Component, row: Int, column: Int, hasFocus: Boolean, selected: Boolean) =
                SimpleTextAttributes.REGULAR_ATTRIBUTES
            // Measured from the rows, which this table has none of; only the tag's cell is ever drawn here.
            override fun getRowHeight() = ROW_HEIGHT
        }
        table.setSize(600, ROW_HEIGHT * tags.size)
        table.doLayout()
        return table
    }

    /** What the table says when the mouse is over the middle of [row]'s SMART Diff cell. */
    private fun tooltipAt(table: VcsLogGraphTable, row: Int): String? {
        val ours = VcsLogCustomColumn.KEY.extensionList.single { it is RefactoringOnlyColumn }
        val cell = table.getCellRect(row, table.getColumnViewIndex(ours), true)
        val event = MouseEvent(table, MouseEvent.MOUSE_MOVED, 0, 0, cell.centerX.toInt(), cell.centerY.toInt(), 0, false)
        var tooltip: String? = null
        // The log's wrapper takes the row's colour from the commit it shows, and says so in the log when there is none.
        LoggedErrorProcessor.executeWith<RuntimeException>(object : LoggedErrorProcessor() {
            override fun processError(category: String, message: String, details: Array<String>, t: Throwable?): Set<Action> =
                if (message.startsWith("Visible graph has 0 commits")) emptySet() else super.processError(category, message, details, t)
        }) { tooltip = table.getToolTipText(event) }
        return tooltip
    }

    fun `test changes-tree 14 R13 hovering a tag shows the row's tooltip`() {
        // changes-tree/14-refactoring-only-commit-tags R13
        val table = table(RefactoringOnlyColumn.TAG, "")
        val ours = VcsLogCustomColumn.KEY.extensionList.single { it is RefactoringOnlyColumn }
        assertTrue("the column is shown", table.isColumnVisible(ours))
        // The new UI puts the column's renderer into panels of its own, which a table asks for the tooltip.
        if (ExperimentalUI.isNewUI()) assertTrue(table.getTableColumn(ours)!!.cellRenderer is TableCellRendererWrapper)
        assertEquals(RefactoringOnly.TOOLTIP, tooltipAt(table, 0))
        assertNull("no tag, no tooltip", tooltipAt(table, 1))
        assertEquals("asked again, as on every hover", RefactoringOnly.TOOLTIP, tooltipAt(table, 0))
    }

    private companion object {
        /** The ids of the log's own root and commit columns, which every column order has. */
        const val ROOT = "Default.Root"
        const val COMMIT = "Default.Subject"
        const val ROW_HEIGHT = 22
    }
}
