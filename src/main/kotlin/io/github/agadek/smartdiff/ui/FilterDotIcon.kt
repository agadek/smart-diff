package io.github.agadek.smartdiff.ui

import com.intellij.icons.AllIcons
import com.intellij.ui.JBColor
import com.intellij.util.ui.JBUI
import java.awt.Component
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import javax.swing.Icon

/**
 * The outline's filter icon with a dot at its top right corner, shown while the filter hides rows (outline/32 R4). Drawn
 * here rather than with a platform badge API, so it is the same in every supported IDE build.
 */
internal object FilterDotIcon : Icon {

    /** The dot's colour: the platform's information badge colour where the theme names one. */
    private val color = JBColor.namedColor("IconBadge.infoBackground", JBColor(0xE08855, 0xE08855))

    private val base: Icon get() = AllIcons.General.Filter

    override fun getIconWidth(): Int = base.iconWidth

    override fun getIconHeight(): Int = base.iconHeight

    override fun paintIcon(c: Component?, g: Graphics, x: Int, y: Int) {
        base.paintIcon(c, g, x, y)
        val size = JBUI.scale(DOT)
        val g2 = g.create() as Graphics2D
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g2.color = color
            g2.fillOval(x + iconWidth - size, y, size, size)
        } finally {
            g2.dispose()
        }
    }

    private const val DOT = 6
}
