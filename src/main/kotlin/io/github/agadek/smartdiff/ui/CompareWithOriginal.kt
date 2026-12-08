package io.github.agadek.smartdiff.ui

import com.intellij.diff.DiffContentFactory
import com.intellij.diff.DiffManager
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.openapi.fileTypes.FileTypeManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.popup.JBPopup
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.Key
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.FlowLayout
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JPanel

/**
 * The "Compare with Original" popup of a cross-file move (relationships/09 R15 to R18) or extraction (relationships/10
 * R13, R14): a side-by-side diff of just the
 * moved declaration, the removed code on the left and the added code on the right, each titled with its file and lines,
 * with a button that opens the same comparison in a diff window.
 */
internal object CompareWithOriginal {

    /** Marks the popup's own request, which gets no outline: it shows one declaration. */
    val NO_OUTLINE: Key<Boolean> = Key.create("smartdiff.compare.with.original")

    /** What the popup compares: each side's code and title. */
    class Sides(val oldCode: String, val oldTitle: String, val newCode: String, val newTitle: String, val fileName: String)

    /** The two sides of [link], given the texts of the side of its own file and of the other file where each end is. */
    fun sides(link: CrossFileLink, ownText: CharSequence, otherText: CharSequence): Sides {
        val ownName = link.files[link.ownFile].name
        val otherName = link.files[link.otherFile].name
        // relationships/10 R13: an extraction's source side is the extracted lines, not the whole declaration.
        val own = CrossFileMoves.code(ownText, link.ownRange) to "$ownName, ${CrossFileMoves.lines(ownText, link.ownRange)}"
        val other = CrossFileMoves.code(otherText, link.otherRange) to "$otherName, ${CrossFileMoves.lines(otherText, link.otherRange)}"
        val (old, new) = if (link.removed) own to other else other to own
        return Sides(old.first, old.second, new.first, new.second, if (link.removed) otherName else ownName)
    }

    /** The popup's title, such as `findByCustomer: OrderService.java → OrderRepository.java`. */
    fun title(link: CrossFileLink): String {
        val from = link.files[if (link.removed) link.ownFile else link.otherFile].name
        val to = link.files[if (link.removed) link.otherFile else link.ownFile].name
        return "${link.addedName}: $from → $to"
    }

    private fun request(project: Project, link: CrossFileLink, sides: Sides): SimpleDiffRequest {
        val fileType = FileTypeManager.getInstance().getFileTypeByFileName(sides.fileName)
        val factory = DiffContentFactory.getInstance()
        return SimpleDiffRequest(
            title(link),
            factory.create(project, sides.oldCode, fileType),
            factory.create(project, sides.newCode, fileType),
            sides.oldTitle,
            sides.newTitle,
        )
    }

    /** Shows the popup over [anchor] (R15 to R18). */
    fun show(project: Project, link: CrossFileLink, ownText: CharSequence, otherText: CharSequence, anchor: JComponent): JBPopup {
        val sides = sides(link, ownText, otherText)
        val disposable = Disposer.newDisposable("SMART Diff Compare with Original")
        val diffPanel = DiffManager.getInstance().createRequestPanel(project, disposable, null)
        diffPanel.setRequest(request(project, link, sides).also { it.putUserData(NO_OUTLINE, true) })
        lateinit var popup: JBPopup
        val open = JButton(OPEN_IN_DIFF_WINDOW).apply {
            addActionListener {
                popup.cancel()
                DiffManager.getInstance().showDiff(project, request(project, link, sides))
            }
        }
        val content = JPanel(BorderLayout()).apply {
            add(diffPanel.component, BorderLayout.CENTER)
            add(JPanel(FlowLayout(FlowLayout.RIGHT)).apply { add(open) }, BorderLayout.SOUTH)
            preferredSize = JBUI.size(900, 420)
        }
        popup = JBPopupFactory.getInstance().createComponentPopupBuilder(content, diffPanel.preferredFocusedComponent)
            .setTitle(title(link))
            .setResizable(true)
            .setMovable(true)
            .setRequestFocus(true)
            .setCancelOnClickOutside(true)
            .setCancelOnWindowDeactivation(true)
            .createPopup()
        Disposer.register(popup, disposable)
        if (anchor.isShowing) popup.showInCenterOf(anchor) else popup.showInFocusCenter()
        return popup
    }

    const val OPEN_IN_DIFF_WINDOW = "Open in Diff Window"
}
