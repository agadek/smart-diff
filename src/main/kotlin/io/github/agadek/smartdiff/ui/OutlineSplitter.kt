package io.github.agadek.smartdiff.ui

import com.intellij.diff.tools.util.base.DiffPanelBase
import com.intellij.ide.util.PropertiesComponent
import com.intellij.ui.OnePixelSplitter
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.Dimension
import javax.swing.JComponent
import javax.swing.JPanel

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

    init {
        // Load the remembered size now, not only in addNotify, so a new diff starts at the last size in every host.
        proportion = PropertiesComponent.getInstance().getFloat(proportionKey + position.keySuffix, position.defaultProportion)
    }

    /**
     * The splitter's own holder, which takes the viewer's centre. The minimized strip goes at its edge, so the platform
     * panel's own edges, such as the bottom panel of [DiffPanelBase], stay as they are (outline/65 R8).
     */
    val host: JPanel = JPanel(BorderLayout()).apply {
        isOpaque = false
        add(this@OutlineSplitter, BorderLayout.CENTER)
    }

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
    splitter.editors = editors
    panel.remove(editors)
    panel.add(splitter.host, BorderLayout.CENTER)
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

/** In unscaled pixels: the most an outline below the code asks for as its minimum height (outline/65 R12). */
private const val MAXIMUM_MINIMUM_HEIGHT = 100

/**
 * The minimum size an outline panel reports: at least [outlineMinimumWidth] wide (outline/09 R1, R4) and, below the
 * code, at most 100 px high, scaled, so the splitter lets the reviewer shrink it however tall its header is
 * (outline/65 R12).
 */
internal fun outlineMinimumSize(panel: JComponent, computed: Dimension): Dimension {
    val below = (panel.parent as? OutlineSplitter)?.position?.vertical == true
    val height = if (below) minOf(computed.height, JBUI.scale(MAXIMUM_MINIMUM_HEIGHT)) else computed.height
    return Dimension(maxOf(computed.width, outlineMinimumWidth()), height)
}

/** Puts the editors back when the outline cannot attach after [insertOutlineSplitter] changed the viewer. */
internal fun removeOutlineSplitter(splitter: OutlineSplitter) {
    val panel = splitter.host.parent as? DiffPanelBase ?: return
    val editors = splitter.editors ?: return
    splitter.outline = null
    splitter.editors = null
    panel.remove(splitter.host)
    panel.add(editors, BorderLayout.CENTER)
    panel.revalidate()
    panel.repaint()
}
