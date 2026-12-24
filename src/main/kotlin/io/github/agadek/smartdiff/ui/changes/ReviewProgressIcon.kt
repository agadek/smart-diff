package io.github.agadek.smartdiff.ui.changes

import com.intellij.icons.AllIcons
import com.intellij.ui.JBColor
import com.intellij.util.ui.JBUI
import java.awt.BasicStroke
import java.awt.Component
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.Arc2D
import java.awt.geom.Ellipse2D
import javax.swing.Icon

/**
 * A file row's own icon, [base], followed by its review progress (changes-tree/09 R1, R2, R21): a ring filled by the
 * share of [reviewed] in [total], or a check mark once they are equal. It stands before the file name, so a narrow tree
 * does not cut it off. Drawn here rather than with a platform row icon, so it is the same in every supported IDE build.
 */
internal data class ReviewProgressIcon(val base: Icon?, val reviewed: Int, val total: Int) : Icon {

    val isDone: Boolean get() = reviewed >= total

    private val baseWidth: Int get() = base?.let { it.iconWidth + JBUI.scale(GAP) } ?: 0

    override fun getIconWidth(): Int = baseWidth + JBUI.scale(SIZE)

    override fun getIconHeight(): Int = maxOf(base?.iconHeight ?: 0, JBUI.scale(SIZE))

    override fun paintIcon(c: Component?, g: Graphics, x: Int, y: Int) {
        base?.let { it.paintIcon(c, g, x, y + (iconHeight - it.iconHeight) / 2) }
        val size = JBUI.scale(SIZE)
        val left = x + baseWidth
        val top = y + (iconHeight - size) / 2
        if (isDone) {
            val check = AllIcons.Actions.Checked
            check.paintIcon(c, g, left + (size - check.iconWidth) / 2, top + (size - check.iconHeight) / 2)
            return
        }
        val g2 = g.create() as Graphics2D
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
            val inset = JBUI.scale(INSET).toDouble()
            val diameter = size - 2 * inset
            g2.stroke = BasicStroke(JBUI.scale(STROKE).toFloat(), BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND)
            g2.color = TRACK
            g2.draw(Ellipse2D.Double(left + inset, top + inset, diameter, diameter))
            g2.color = PROGRESS
            g2.draw(Arc2D.Double(left + inset, top + inset, diameter, diameter, 90.0, -angle(reviewed, total), Arc2D.OPEN))
        } finally {
            g2.dispose()
        }
    }

    companion object {
        private const val SIZE = 16
        private const val GAP = 2
        private const val INSET = 3
        private const val STROKE = 2

        /** The least of the ring that is filled, and the least left open, so 1 of 100 and 99 of 100 can be told from none and all. */
        private const val MIN_ANGLE = 30.0

        private val TRACK = JBColor.namedColor("ProgressBar.trackColor", JBColor(0xDFE1E5, 0x43454A))
        private val PROGRESS = JBColor.namedColor("ProgressBar.progressColor", JBColor(0x3574F0, 0x548AF7))

        /** How many degrees of the ring are filled for [reviewed] of [total], above none and below all. */
        internal fun angle(reviewed: Int, total: Int): Double = (360.0 * reviewed / total).coerceIn(MIN_ANGLE, 360.0 - MIN_ANGLE)
    }
}
