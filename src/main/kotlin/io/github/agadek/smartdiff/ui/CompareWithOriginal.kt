package io.github.agadek.smartdiff.ui

import com.intellij.diff.DiffContentFactory
import com.intellij.diff.DiffDialogHints
import com.intellij.diff.DiffManager
import com.intellij.diff.chains.DiffRequestProducer
import com.intellij.diff.chains.DiffRequestProducerException
import com.intellij.diff.chains.SimpleDiffRequestChain
import com.intellij.diff.requests.DiffRequest
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.openapi.fileTypes.FileType
import com.intellij.openapi.fileTypes.FileTypeManager
import com.intellij.openapi.progress.ProcessCanceledException
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.popup.JBPopup
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.Key
import com.intellij.openapi.util.UserDataHolder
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
        return Sides(old.first, old.second, new.first, new.second, link.files[link.addedFile].name)
    }

    /**
     * The two sides of a group's [link] (relationships/15 R11 to R14): on the left the old code of the members it took,
     * from the start of their first lines and joined by one blank line, only those of the link's source when it is a
     * source's; on the right the new declaration. [oldText] and [newText] give a file's old and new text.
     */
    fun groupSides(link: CrossFileLink, oldText: (Int) -> CharSequence, newText: (Int) -> CharSequence): Sides {
        val members = link.group?.members.orEmpty().filter { !link.removed || it.file == link.ownFile }
        val left = members.joinToString("\n\n") { CrossFileMoves.code(oldText(it.file), it.range) }
        val target = link.addedEnd.range
        val targetText = newText(link.addedFile)
        val targetName = link.files[link.addedFile].name
        return Sides(
            left, groupSourceFiles(link).joinToString(", ") { link.files[it].name },
            CrossFileMoves.code(targetText, target), "$targetName, ${CrossFileMoves.lines(targetText, target)}", targetName,
        )
    }

    /** The files a group's popup reads the old code from: the link's own file for a source, else each source's, in file order. */
    fun groupSourceFiles(link: CrossFileLink): List<Int> =
        if (link.removed) listOf(link.ownFile) else link.group?.sources.orEmpty().map { it.file }.distinct()

    /** The popup's title, such as `findByCustomer: OrderService.java → OrderRepository.java`. */
    fun title(link: CrossFileLink): String {
        val from = groupSourceFiles(link).takeIf { link.kind.isGroup }?.joinToString(", ") { link.files[it].name } ?: link.files[link.removedFile].name
        val to = link.files[link.addedFile].name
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

    /**
     * Shows the popup over [anchor] (R15 to R18). [openInWindow], when given, is what "Open in Diff Window" does instead of
     * showing the popup's own comparison: the outline opens its "Compare Moved Code" chain there (relationships/12 R8).
     */
    fun show(
        project: Project,
        link: CrossFileLink,
        ownText: CharSequence,
        otherText: CharSequence,
        anchor: JComponent,
        openInWindow: (() -> Unit)? = null,
    ): JBPopup = show(project, link, sides(link, ownText, otherText), anchor, openInWindow)

    /** Shows the popup of [link] with the given [sides], such as a group's stacked members (relationships/15 R11). */
    fun show(project: Project, link: CrossFileLink, sides: Sides, anchor: JComponent, openInWindow: (() -> Unit)? = null): JBPopup {
        val disposable = Disposer.newDisposable("SMART Diff Compare with Original")
        val diffPanel = DiffManager.getInstance().createRequestPanel(project, disposable, null)
        diffPanel.setRequest(request(project, link, sides).also { it.putUserData(NO_OUTLINE, true) })
        lateinit var popup: JBPopup
        val open = JButton(OPEN_IN_DIFF_WINDOW).apply {
            addActionListener {
                popup.cancel()
                if (openInWindow != null) openInWindow() else DiffManager.getInstance().showDiff(project, request(project, link, sides))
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

    /**
     * Reads the text of one end of a link, on a background thread: of its own declaration when `own` is true, else of
     * the other one; null when it cannot be read (relationships/12 R14).
     */
    fun interface Texts {
        fun of(link: CrossFileLink, own: Boolean): CharSequence?
    }

    /**
     * Opens one diff window with a comparison for each of [entries], at [index], as the platform's diff chain, whose
     * "Compare Next File" and "Compare Previous File" step through them (relationships/12 R11 to R14).
     */
    fun showChain(project: Project, entries: List<CrossFileLink>, index: Int, texts: Texts) {
        if (entries.isEmpty()) return
        try {
            val producers = entries.map { ChainProducer(project, it, texts) }
            val chain = SimpleDiffRequestChain.fromProducers(producers, index.coerceIn(0, entries.lastIndex))
            DiffManager.getInstance().showDiff(project, chain, DiffDialogHints.DEFAULT)
        } catch (e: ProcessCanceledException) {
            throw e
        } catch (e: Exception) {
            thisLogger().warn("Cannot open the moved code", e)
        }
    }

    /** One comparison of the chain; its code is read when the diff window shows it, off the event dispatch thread (R13). */
    private class ChainProducer(private val project: Project, private val link: CrossFileLink, private val texts: Texts) : DiffRequestProducer {

        override fun getName(): String = title(link)

        override fun getContentType(): FileType? =
            FileTypeManager.getInstance().getFileTypeByFileName(link.files[link.addedFile].name)

        override fun process(context: UserDataHolder, indicator: ProgressIndicator): DiffRequest {
            indicator.checkCanceled()
            val own = texts.of(link, true) ?: throw DiffRequestProducerException("Cannot read ${link.files[link.ownFile].name}")
            indicator.checkCanceled()
            val other = texts.of(link, false) ?: throw DiffRequestProducerException("Cannot read ${link.otherName}")
            return request(project, link, sides(link, own, other))
        }
    }

    const val OPEN_IN_DIFF_WINDOW = "Open in Diff Window"
    const val COMPARE_MOVED_CODE = "Compare Moved Code"
}
