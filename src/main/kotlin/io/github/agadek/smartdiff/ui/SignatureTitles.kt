package io.github.agadek.smartdiff.ui

import com.intellij.openapi.application.ApplicationManager
import io.github.agadek.smartdiff.engine.api.Presence
import io.github.agadek.smartdiff.engine.api.Subject

/**
 * The title of a declaration whose signature changed, with the old parameters next to the new ones, such as
 * `method applyDiscount(Order, double → BigDecimal)` (outline/22). The row's [OutlineItem.title] stays as it is, so the
 * rows' paths, reviewed marks and selection keep working; only the drawn and copied text changes.
 */
internal object SignatureTitles {

    /** The text a row shows and copies: [signatureTitle] while the setting is on, else its title (R1, R8). */
    fun shown(item: OutlineItem): String = if (enabled()) signatureTitle(item) ?: item.title else item.title

    /** Whether "Show old and new signature" is on; without an application, as in plain unit tests, it is. */
    fun enabled(): Boolean =
        if (ApplicationManager.getApplication() == null) true else SmartDiffSettings.getInstance().showOldSignature

    /**
     * The title with the signature's changes, for a changed declaration's own row whose signature changed and whose old
     * signature is known (R2); null for any other row, a rename candidate and a kind change (R7).
     */
    fun signatureTitle(item: OutlineItem): String? {
        if (item.kind != ItemKind.CHANGE) return null
        val node = item.node ?: return null
        if (node.presence != Presence.MATCHED || !node.signatureChanged) return null
        @Suppress("DEPRECATION")
        if (node.renamedFrom != null || node.kindChangedFrom != null) return null
        val subject = node.subject as? Subject.Declaration ?: return null
        val old = node.oldSignature ?: return null
        val new = subject.signature ?: return null
        if (item.title != OutlineModel.title(node)) return null
        val title = OutlineModel.title(subject.copy(signature = null))
        return "$title(${diff(old, new)})"
    }

    /**
     * The parameters of [new] with what changed from [old] (R3 to R5): parameters the same on both sides as they are,
     * a changed one as `old → new`, a removed one as `−old` and an added one as `+new`. Parameters are aligned by their
     * longest common subsequence; a removed run next to an added run is read as changed parameters, pairwise.
     */
    fun diff(old: String, new: String): String {
        val a = parameters(old)
        val b = parameters(new)
        // Longest common subsequence over whole parameters.
        val lcs = Array(a.size + 1) { IntArray(b.size + 1) }
        for (i in a.indices.reversed()) for (j in b.indices.reversed()) {
            lcs[i][j] = if (a[i] == b[j]) lcs[i + 1][j + 1] + 1 else maxOf(lcs[i + 1][j], lcs[i][j + 1])
        }
        val parts = mutableListOf<String>()
        val removed = mutableListOf<String>()
        val added = mutableListOf<String>()
        fun flush() {
            val paired = minOf(removed.size, added.size)
            for (k in 0 until paired) parts += "${removed[k]} → ${added[k]}"
            for (k in paired until removed.size) parts += "$MINUS${removed[k]}"
            for (k in paired until added.size) parts += "+${added[k]}"
            removed.clear()
            added.clear()
        }
        var i = 0
        var j = 0
        while (i < a.size || j < b.size) {
            when {
                i < a.size && j < b.size && a[i] == b[j] -> { flush(); parts += b[j]; i++; j++ }
                j < b.size && (i == a.size || lcs[i][j + 1] >= lcs[i + 1][j]) -> added += b[j++]
                else -> removed += a[i++]
            }
        }
        flush()
        return parts.joinToString(", ")
    }

    /** The parameters of a signature, split at commas outside brackets and trimmed; an empty signature has none. */
    fun parameters(signature: String): List<String> {
        val found = mutableListOf<String>()
        var depth = 0
        val current = StringBuilder()
        for (c in signature) {
            when (c) {
                '(', '[', '{', '<' -> depth++
                ')', ']', '}' -> if (depth > 0) depth--
                // A Kotlin function type's arrow closes nothing.
                '>' -> if (depth > 0 && !current.endsWith("-")) depth--
            }
            if (c == ',' && depth == 0) {
                found += current.toString().trim()
                current.clear()
            } else {
                current.append(c)
            }
        }
        val last = current.toString().trim()
        if (last.isNotEmpty() || found.isNotEmpty()) found += last
        return found
    }

    /** The minus sign before a removed parameter. */
    const val MINUS = "−"
}
