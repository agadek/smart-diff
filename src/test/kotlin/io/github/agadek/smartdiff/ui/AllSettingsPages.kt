package io.github.agadek.smartdiff.ui

import com.intellij.openapi.options.BoundConfigurable
import javax.swing.BoxLayout
import javax.swing.JComponent
import javax.swing.JPanel

/**
 * The SMART Diff parent page and its child pages as one, in the order of the Settings tree (settings/04 R1, R2), so a
 * test can find any setting's checkbox and apply every page at once, as the Settings dialog's OK does.
 */
class AllSettingsPages {
    val pages: List<BoundConfigurable> = listOf(
        SmartDiffConfigurable(),
        OutlineSettingsPage(),
        CodeSettingsPage(),
        ReviewSettingsPage(),
        ChangesTreeSettingsPage(),
        MergeSettingsPage(),
        AnalysisSettingsPage(),
    )

    fun createComponent(): JComponent = JPanel().apply {
        layout = BoxLayout(this, BoxLayout.Y_AXIS)
        pages.forEach { add(it.createComponent()!!) }
    }

    fun reset() = pages.forEach { it.reset() }

    val isModified: Boolean get() = pages.any { it.isModified }

    fun apply() = pages.filter { it.isModified }.forEach { it.apply() }

    fun disposeUIResources() = pages.forEach { it.disposeUIResources() }
}
