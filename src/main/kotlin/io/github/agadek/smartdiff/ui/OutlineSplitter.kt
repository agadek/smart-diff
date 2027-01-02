package io.github.agadek.smartdiff.ui

import com.intellij.diff.tools.util.base.DiffPanelBase
import com.intellij.ide.util.PropertiesComponent
import com.intellij.ui.OnePixelSplitter
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import javax.swing.JComponent

/** Where the outline sits next to the code (outline/65 R1). */
enum class OutlinePosition(
    internal val vertical: Boolean,
    internal val outlineFirst: Boolean,
    internal val keySuffix: String,
    /** The first component's share when no size was remembered (outline/65 R7). */
    internal val defaultProportion: Float,
    internal val stripEdge: String,
) {
    RIGHT(vertical = false, outlineFirst = false, keySuffix = "", defaultProportion = DEFAULT_PROPORTION, stripEdge = BorderLayout.EAST),
    LEFT(vertical = false, outlineFirst = true, keySuffix = ".left", defaultProportion = 1 - DEFAULT_PROPORTION, stripEdge = BorderLayout.WEST),
    BELOW(vertical = true, outlineFirst = false, keySuffix = ".below", defaultProportion = 0.7f, stripEdge = BorderLayout.SOUTH),
}

/**
 * The splitter that holds the editors and the outline, in the order and orientation of [position] (outline/65 R2 to R4).
 * Each position remembers its own size under its own key (outline/65 R6).
 */
internal class OutlineSplitter(val position: OutlinePosition, proportionKey: String) :
    OnePixelSplitter(position.vertical, proportionKey + position.keySuffix, position.defaultProportion) {

    /** The component the viewer's editors sit in. */
    var editors: JComponent?
        get() = if (position.outlineFirst) secondComponent else firstComponent
        set(value) = if (position.outlineFirst) secondComponent = value else firstComponent = value

    /** The outline panel, or null while the outline is hidden or minimized. */
    var outline: JComponent?
        get() = if (position.outlineFirst) firstComponent else secondComponent
        set(value) = if (position.outlineFirst) firstComponent = value else secondComponent = value
}

/**
 * Moves the editors of a native diff or merge viewer into a splitter, leaving the other component for an outline
 * (ADR 0005, ADR 0007), at the position the settings give when the viewer is built (outline/65 R5).
 *
 * The viewer's component is a [DiffPanelBase] whose `BorderLayout` centre holds the editors; that centre becomes the
 * splitter's editors. Returns null and changes nothing when the component has another layout, so the native viewer
 * shows as usual.
 */
internal fun insertOutlineSplitter(
    component: JComponent,
    proportionKey: String,
    position: OutlinePosition = SmartDiffSettings.getInstance().outlinePosition,
): OutlineSplitter? {
    val panel = component as? DiffPanelBase ?: return null
    val layout = panel.layout as? BorderLayout ?: return null
    val editors = layout.getLayoutComponent(BorderLayout.CENTER) as? JComponent ?: return null

    val splitter = OutlineSplitter(position, proportionKey)
    // Load the remembered size now, not only in addNotify, so a new diff starts at the last size in every host.
    splitter.proportion = PropertiesComponent.getInstance().getFloat(proportionKey + position.keySuffix, position.defaultProportion)
    splitter.editors = editors
    panel.remove(editors)
    panel.add(splitter, BorderLayout.CENTER)
    return splitter
}

/** The share of the diff width the editors get when no width was remembered; the outline gets the rest. */
internal const val DEFAULT_PROPORTION = 0.75f

/** In unscaled pixels; [outlineMinimumWidth] applies the IDE's scale and font size. */
private const val MINIMUM_WIDTH = 200

/**
 * The narrowest an outline panel may get, in scaled pixels: wide enough for the header actions and the first words of a
 * row, narrow enough to leave the editors usable. The panel reports it as its minimum, so the splitter stops dragging
 * there (outline/09 R1, R4).
 */
internal fun outlineMinimumWidth(): Int = JBUI.scale(MINIMUM_WIDTH)

/** Puts the editors back when the outline cannot attach after [insertOutlineSplitter] changed the viewer. */
internal fun removeOutlineSplitter(splitter: OutlineSplitter) {
    val panel = splitter.parent as? DiffPanelBase ?: return
    val editors = splitter.editors ?: return
    splitter.outline = null
    splitter.editors = null
    panel.remove(splitter)
    panel.add(editors, BorderLayout.CENTER)
    panel.revalidate()
    panel.repaint()
}
