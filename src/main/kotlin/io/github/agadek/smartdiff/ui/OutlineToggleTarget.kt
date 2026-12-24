package io.github.agadek.smartdiff.ui

import com.intellij.openapi.util.Key

/** The part of an outline controller that the toolbar toggle uses, for two- and three-sided diffs. */
internal interface OutlineToggleTarget {
    val isOutlineVisible: Boolean

    fun setOutlineVisible(visible: Boolean)
}

/** The toolbar toggle's state for one diff window, shared by the viewers it shows one after another. */
internal object OutlineVisibility {
    val VISIBLE: Key<Boolean> = Key.create("smartdiff.outline.visible")

    /** Set once the reviewer restores an outline minimised for a narrow window, so this window keeps it open (outline/38 R4). */
    val KEPT_OPEN: Key<Boolean> = Key.create("smartdiff.outline.keptOpen")
}
