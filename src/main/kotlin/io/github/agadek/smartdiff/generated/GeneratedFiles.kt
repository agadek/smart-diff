package io.github.agadek.smartdiff.generated

import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.openapi.vfs.VirtualFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** Why a file is generated; [label] is the tooltip of the trees' `generated` text (changes-tree/08 R13). */
sealed interface GeneratedSource {
    val label: String

    data class Attribute(val name: String) : GeneratedSource {
        override val label: String get() = "generated: .gitattributes $name"
    }

    data object Header : GeneratedSource {
        override val label: String get() = "generated: header"
    }

    data object LockFile : GeneratedSource {
        override val label: String get() = "generated: lock file"
    }

    /** A generated name ending or a source map name (R21, R22). */
    data object FileName : GeneratedSource {
        override val label: String get() = "generated: file name"
    }
}

/**
 * Tells whether a file is a generated file (changes-tree/08): from the repository's attribute files, its name and its
 * header, in that order. The attribute files are read through the virtual file system and cached; no process is
 * started (R20). The repository root is the nearest directory above the file that holds a `.git` entry.
 */
@Service(Service.Level.PROJECT)
class GeneratedFiles {

    private val revisionCounter = AtomicLong()

    /** Moves on whenever an attribute file changes, so a summary cached under an older revision is computed again (R18). */
    val revision: Long get() = revisionCounter.get()

    private class Cached(val stamp: Long, val lines: List<GitAttributes.Line>)

    private val cache = ConcurrentHashMap<String, Cached>()

    /**
     * Whether the file at [path] (an absolute path with `/` separators, or null for a diff without a file) named [name]
     * is generated, and why. [text] gives the content for the header check and is read only when the path and the name
     * do not decide it; null skips that check.
     */
    fun source(path: String?, name: String, text: (() -> CharSequence?)?): GeneratedSource? = try {
        decide(path, name, text)
    } catch (e: Exception) {
        if (e is com.intellij.openapi.progress.ProcessCanceledException) throw e
        thisLogger().debug("Cannot decide whether $path is generated", e)
        null
    }

    private fun decide(path: String?, name: String, text: (() -> CharSequence?)?): GeneratedSource? {
        val states = path?.let(::attributeStates)
        if (states != null) {
            GitAttributes.setAttribute(states)?.let { return GeneratedSource.Attribute(it) }
            // R9: an explicit unset is the user's ruling that the file is not generated.
            if (GitAttributes.isExplicitlyNotGenerated(states)) return null
        }
        if (GeneratedMarkers.isLockFile(name)) return GeneratedSource.LockFile
        // R24: the name needs no content, so it is checked before the header is read.
        if (GeneratedMarkers.hasGeneratedName(name)) return GeneratedSource.FileName
        val content = text?.invoke() ?: return null
        return if (GeneratedMarkers.hasHeaderMarker(content)) GeneratedSource.Header else null
    }

    /** The attribute states for [path], or null when it is in no repository. */
    private fun attributeStates(path: String): Map<String, GitAttributes.State>? {
        val fs = LocalFileSystem.getInstance()
        val parentPath = path.substringBeforeLast('/', "")
        if (parentPath.isEmpty()) return null
        var dir: VirtualFile? = fs.findFileByPath(parentPath) ?: return null
        val chain = mutableListOf<VirtualFile>()
        var root: VirtualFile? = null
        while (dir != null) {
            chain += dir
            if (dir.findChild(".git") != null) {
                root = dir
                break
            }
            dir = dir.parent
        }
        val repository = root ?: return null
        val rootPath = repository.path
        val relative = path.removePrefix("$rootPath/")
        val files = mutableListOf<GitAttributes.File>()
        for (directory in chain.asReversed()) {
            val lines = lines(directory.findChild(".gitattributes")) ?: continue
            val dirRelative = if (directory == repository) "" else directory.path.removePrefix("$rootPath/")
            files += GitAttributes.File(dirRelative, lines)
        }
        // A `.git` file (a worktree or a submodule) is not followed (details, Attribute files).
        repository.findChild(".git")?.takeIf { it.isDirectory }?.findFileByRelativePath("info/attributes")?.let { info ->
            lines(info)?.let { files += GitAttributes.File("", it) }
        }
        return GitAttributes.states(relative, files)
    }

    private fun lines(file: VirtualFile?): List<GitAttributes.Line>? {
        if (file == null || file.isDirectory || !file.isValid) return null
        val cached = cache[file.path]
        if (cached != null && cached.stamp == file.modificationStamp) return cached.lines
        val lines = try {
            GitAttributes.parse(VfsUtilCore.loadText(file))
        } catch (e: java.io.IOException) {
            return null
        }
        cache[file.path] = Cached(file.modificationStamp, lines)
        return lines
    }

    /** Forgets every parsed attribute file and moves [revision] on (R18). */
    fun attributesChanged() {
        cache.clear()
        revisionCounter.incrementAndGet()
    }

    companion object {
        fun getInstance(project: Project): GeneratedFiles = project.service()

        /** Whether [path] is an attribute file the cache depends on. */
        fun isAttributeFile(path: String): Boolean =
            path.endsWith("/.gitattributes") || path == ".gitattributes" || path.endsWith("/.git/info/attributes")
    }
}
