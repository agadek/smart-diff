package io.github.agadek.smartdiff.ui

import com.intellij.ide.ui.laf.darcula.DarculaLaf
import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.JBColor
import com.intellij.ui.TitledSeparator
import com.intellij.util.ui.UIUtil
import java.awt.Component
import java.awt.Container
import java.awt.event.MouseEvent
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import javax.swing.JComponent
import javax.swing.UIManager

/**
 * Paints the SMART Diff parent page and the "Outline" page with its "Advanced" group open, in a light and a dark
 * theme, for the settings/05 review. It runs only with `SMARTDIFF_SCREENSHOTS=1`, so the normal test run touches no
 * files; the images go to `docs/screenshots/settings-presets`.
 */
class SettingsScreenshotTest : BasePlatformTestCase() {

    private val settings get() = SmartDiffSettings.getInstance()
    private var saved: SmartDiffSettings.SettingsState? = null

    override fun setUp() {
        super.setUp()
        saved = settings.state
        if (ENABLED) OUTPUT.mkdirs()
    }

    override fun tearDown() {
        try {
            saved?.let(settings::loadState)
        } finally {
            super.tearDown()
        }
    }

    fun `test render the settings pages in light and dark`() {
        if (!ENABLED) return
        settings.loadState(SmartDiffSettings.SettingsState())
        render("parent-page-light") { SmartDiffConfigurable() }
        render("outline-page-advanced-light", openAdvanced = true) { OutlineSettingsPage() }
        dark {
            render("parent-page-darcula") { SmartDiffConfigurable() }
            render("outline-page-advanced-darcula", openAdvanced = true) { OutlineSettingsPage() }
        }
    }

    private fun render(name: String, openAdvanced: Boolean = false, page: () -> SmartDiffSettingsPage) {
        val configurable = page()
        try {
            val panel = configurable.createComponent() as JComponent
            configurable.reset()
            if (openAdvanced) openAdvanced(panel)
            panel.setSize(WIDTH, 10_000)
            layout(panel)
            val height = panel.preferredSize.height
            panel.setSize(WIDTH, height)
            layout(panel)
            val image = BufferedImage(WIDTH, height, BufferedImage.TYPE_INT_RGB)
            val graphics = image.createGraphics()
            try {
                graphics.color = UIUtil.getPanelBackground()
                graphics.fillRect(0, 0, WIDTH, height)
                panel.paint(graphics)
            } finally {
                graphics.dispose()
            }
            ImageIO.write(image, "png", File(OUTPUT, "$name.png"))
        } finally {
            configurable.disposeUIResources()
        }
    }

    /** Opens the "Advanced" group the way a click on its title does. */
    private fun openAdvanced(panel: JComponent) {
        val separator = UIUtil.findComponentsOfType(panel, TitledSeparator::class.java).single { it.text == OutlineSettingsPage.ADVANCED }
        val setter = separator.javaClass.methods.firstOrNull { it.name.startsWith("setExpanded") && it.parameterCount == 1 }
        if (setter != null) {
            setter.invoke(separator, true)
        } else {
            val press = MouseEvent(separator, MouseEvent.MOUSE_RELEASED, 0, 0, 1, 1, 1, false, MouseEvent.BUTTON1)
            separator.mouseListeners.forEach { it.mouseReleased(press) }
        }
        val hidden = UIUtil.findComponentsOfType(panel, com.intellij.ui.components.JBCheckBox::class.java)
            .single { it.text == "Find in the outline" }
        assertTrue("the Advanced group opened", generateSequence<Component>(hidden) { it.parent }.takeWhile { it !== panel }.all { it.isVisible })
    }

    private fun layout(component: Component) {
        if (component !is Container) return
        component.doLayout()
        component.components.forEach(::layout)
    }

    private fun dark(render: () -> Unit) {
        val manager = EditorColorsManager.getInstance()
        val previous = manager.globalScheme
        val previousLaf = UIManager.getLookAndFeel()
        manager.setGlobalScheme(manager.getScheme("Darcula") ?: previous)
        JBColor.setDark(true)
        UIManager.setLookAndFeel(DarculaLaf())
        try {
            render()
        } finally {
            manager.setGlobalScheme(previous)
            JBColor.setDark(false)
            if (previousLaf != null) UIManager.setLookAndFeel(previousLaf)
        }
    }

    private companion object {
        val ENABLED = System.getenv("SMARTDIFF_SCREENSHOTS") == "1"
        val OUTPUT = File("docs/screenshots/settings-presets")
        const val WIDTH = 820
    }
}
