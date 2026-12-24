package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.project.Project
import com.intellij.openapi.vcs.FilePath
import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vfs.VirtualFile

/** The project's local changes, asked through reflection and the loaders [ChangesDiff] uses. */
internal object LocalChanges {

    private const val CHANGE_LIST_MANAGER = "com.intellij.openapi.vcs.changes.ChangeListManager"

    /** The change of [file] in Local Changes, or null when it has none or the manager cannot be reached. */
    fun changeOf(project: Project, file: FilePath): Change? = ask(project) { managerClass, manager ->
        managerClass.getMethod("getChange", FilePath::class.java).invoke(manager, file) as? Change
    }

    /** The change of the file on disk [file], or null as above. */
    fun changeOf(project: Project, file: VirtualFile): Change? = ask(project) { managerClass, manager ->
        managerClass.getMethod("getChange", VirtualFile::class.java).invoke(manager, file) as? Change
    }

    /** The changes of the local change list that holds [change], or null when none does. */
    fun listOf(project: Project, change: Change): List<Change>? = ask(project) { managerClass, manager ->
        val getChangeList = managerClass.getMethod("getChangeList", Change::class.java)
        getChangeList.invoke(manager, change)?.let { list ->
            // The declared type's method, as the list's own class may not be public.
            (getChangeList.returnType.getMethod("getChanges").invoke(list) as? Collection<*>)?.filterIsInstance<Change>()
        }
    }

    private fun <T : Any> ask(project: Project, question: (Class<*>, Any) -> T?): T? {
        for (loader in ChangesDiff.classLoaders()) {
            try {
                val managerClass = Class.forName(CHANGE_LIST_MANAGER, false, loader)
                val manager = managerClass.getMethod("getInstance", Project::class.java).invoke(null, project) ?: return null
                return question(managerClass, manager)
            } catch (e: ClassNotFoundException) {
                // The next loader may see the class.
            } catch (e: ReflectiveOperationException) {
                return null
            } catch (e: LinkageError) {
                // The next loader may see a compatible copy.
            }
        }
        return null
    }
}
