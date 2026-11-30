package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.serviceIfCreated
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.vfs.newvfs.BulkFileListener
import com.intellij.openapi.vfs.newvfs.events.VFileEvent
import io.github.agadek.smartdiff.generated.GeneratedFiles

/**
 * When an attribute file is created, deleted, moved, renamed or changed, moves the generated-file revision on in every
 * open project that uses it and rebuilds its Changes tree and review trees, so their summaries are computed again
 * (changes-tree/08 R18).
 */
class GeneratedAttributesListener : BulkFileListener {
    override fun after(events: List<VFileEvent>) {
        if (events.none { GeneratedFiles.isAttributeFile(it.path) }) return
        for (project in ProjectManager.getInstance().openProjects) {
            if (project.isDisposed) continue
            val service = project.serviceIfCreated<GeneratedFiles>() ?: continue
            service.attributesChanged()
            refreshChangesView(project)
            ApplicationManager.getApplication().serviceIfCreated<ReviewTreeWatcher>()?.rebuildAll(project)
        }
    }
}
