package io.github.agadek.smartdiff.ui

import com.intellij.notification.NotificationAction
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.MessageDialogBuilder
import java.awt.Component

/**
 * Clears reviewed marks only after a question, and offers them back in a notification (outline/54 R15, R16). The
 * outline and the trees share it, so both ask and undo in the same words.
 */
internal object ClearMarks {

    /** The notification group of plugin.xml. */
    const val GROUP = "SMART Diff"
    const val TITLE = "Clear Reviewed Marks"
    /** Says what it undoes, unlike the Undo of the Viewed ticks (changes-tree/15 R12). */
    const val UNDO = "Undo Clear"

    /**
     * Asks about the marks of [files], the names of the files, over [parent]. On yes runs [clear], which returns what puts
     * the marks back, and says so with an "Undo" that runs it.
     */
    fun ask(project: Project, parent: Component?, files: List<String>, clear: () -> () -> Unit) {
        if (files.isEmpty()) return
        val yes = MessageDialogBuilder.yesNo(TITLE, question(files)).yesText("Clear").noText("Cancel").ask(parent)
        if (!yes) return
        val restore = clear()
        NotificationGroupManager.getInstance().getNotificationGroup(GROUP)
            .createNotification(done(files), NotificationType.INFORMATION)
            .addAction(NotificationAction.createSimpleExpiring(UNDO) { if (!project.isDisposed) restore() })
            .notify(project)
    }

    /**
     * Asks whether to start the review [name] over, such as `Local Changes`, which has marks in [files] files; on yes runs
     * [clear], and says so with an "Undo" (outline/57 R2, R3).
     */
    fun askStartOver(project: Project, parent: Component?, name: String, files: Int, clear: () -> () -> Unit) {
        if (files == 0) return
        val yes = MessageDialogBuilder.yesNo(START_OVER_TITLE, startOverQuestion(name, files)).yesText("Start Over").noText("Cancel").ask(parent)
        if (!yes) return
        notify(project, startOverDone(name, files), clear())
    }

    /** Says that [text] happened, with an "Undo" that runs [restore]. */
    fun notify(project: Project, text: String, restore: () -> Unit) {
        NotificationGroupManager.getInstance().getNotificationGroup(GROUP)
            .createNotification(text, NotificationType.INFORMATION)
            .addAction(NotificationAction.createSimpleExpiring(UNDO) { if (!project.isDisposed) restore() })
            .notify(project)
    }

    const val START_OVER_TITLE = "Start This Review Over"

    fun startOverQuestion(name: String, files: Int): String =
        "Remove every reviewed mark and review-later flag of $name, in ${if (files == 1) "1 file" else "$files files"}?"

    fun startOverDone(name: String, files: Int): String =
        "Started $name over: marks of ${if (files == 1) "1 file" else "$files files"} cleared"

    /** After a commit: the marks of the committed files that left Local Changes (outline/57 R6). */
    fun committedDone(files: Int): String =
        "Reviewed marks of ${if (files == 1) "1 committed file" else "$files committed files"} removed"

    fun question(files: List<String>): String = "Remove every reviewed mark and review-later flag of ${named(files)}?"

    fun done(files: List<String>): String = "Reviewed marks of ${named(files)} cleared"

    private fun named(files: List<String>): String = files.singleOrNull() ?: "${files.size} files"
}
