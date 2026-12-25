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
    /** Says what it undoes, unlike the Undo of the Viewed ticks (changes-tree/15 R11). */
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

    fun question(files: List<String>): String = "Remove every reviewed mark and review-later flag of ${named(files)}?"

    fun done(files: List<String>): String = "Reviewed marks of ${named(files)} cleared"

    private fun named(files: List<String>): String = files.singleOrNull() ?: "${files.size} files"
}
