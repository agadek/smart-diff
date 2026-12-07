package io.github.agadek.smartdiff.references

import com.intellij.openapi.diagnostic.Logger
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiNameIdentifierOwner
import com.intellij.psi.PsiNamedElement
import com.intellij.psi.PsiReference
import com.intellij.psi.util.PsiTreeUtil
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.engine.api.WhitespacePolicy

/**
 * The shared walk for the resolvers of the language modules (relationships/04 R5, R6, R13, R20 to R24). A language says
 * which elements are declarations, which elements are references and where a usage's expression or statement is; this
 * class finds the renamed declaration by its name inside the endpoint range, walks the side once, resolves only the
 * references whose text is a rename endpoint's name, and keeps a usage only when it resolves to that declaration inside
 * the light copy.
 */
abstract class SameFileReferenceResolver(
    private val languageIds: Set<String>,
    private val policy: WhitespacePolicy,
    final override val guardedFeature: GuardedFeature,
) : ReferenceResolver {

    /** A reference to follow, and the range of the usage's own name. */
    class Usage(val reference: PsiReference, val name: TextRange)

    /** Whether [element] is a declaration a rename endpoint can name. */
    protected abstract fun isDeclaration(element: PsiElement): Boolean

    /**
     * The reference at [element], or null when [element] is not a reference the language groups. The default takes the
     * element's own reference and the part of it the reference names; a language narrows it with [isReference].
     */
    protected open fun usage(element: PsiElement): Usage? {
        if (!isReference(element)) return null
        val reference = element.reference ?: return null
        val start = element.textRange?.startOffset ?: return null
        val name = reference.rangeInElement
        if (name.isEmpty) return null
        return Usage(reference, TextRange(start + name.startOffset, start + name.endOffset))
    }

    /** Whether the default [usage] follows [element]'s own reference. */
    protected open fun isReference(element: PsiElement): Boolean = true

    /** Whether [element] is the expression or statement a usage is compared in (details, Grouping rule). */
    protected abstract fun isContext(element: PsiElement): Boolean

    /** Whether a usage at [element] that resolved to [resolved] may be grouped; the default keeps every resolved usage. */
    protected open fun accepts(element: PsiElement, resolved: PsiElement): Boolean = true

    /** The declaration's own name as the language's PSI spells it, from the endpoint [subject]. */
    protected open fun declarationName(subject: Subject.Declaration): String = subject.name.substringAfterLast('.')

    /** The declaration [resolved] stands for, when the language resolves to a part of it such as its name. */
    protected open fun declarationOf(resolved: PsiElement): PsiElement = resolved

    /** The name a declaration and its usages are spelled with; the default is the element's PSI name. */
    protected open fun nameOf(element: PsiElement): String? = (element as? PsiNamedElement)?.name

    final override fun supports(languageId: String): Boolean = languageId in languageIds

    override fun target(file: PsiFile, range: TextRange, subject: Subject.Declaration): PsiElement? {
        val name = declarationName(subject)
        return PsiTreeUtil.collectElements(file) { element ->
            val own = element.textRange
            own != null && own.startOffset >= range.start && own.endOffset <= range.end && isDeclaration(element)
        }.firstOrNull { element ->
            val nameRange = nameRange(element) ?: return@firstOrNull false
            nameOf(element) == name && nameRange.start >= range.start && nameRange.end <= range.end
        }
    }

    final override fun usages(file: PsiFile, target: PsiElement, cancellation: Cancellation): List<TextRange> =
        usages(file, setOf(target), cancellation)[target].orEmpty()

    /** One walk per side; a reference is resolved only when its text is an endpoint's name (R17). */
    final override fun usages(
        file: PsiFile,
        targets: Set<PsiElement>,
        cancellation: Cancellation,
    ): Map<PsiElement, List<TextRange>> {
        if (targets.isEmpty()) return emptyMap()
        val names = targets.mapNotNullTo(HashSet(), ::nameOf)
        if (names.isEmpty()) return emptyMap()
        val text = file.viewProvider.contents
        val found = targets.associateWith { sortedSetOf<TextRange>(compareBy { it.start }) }
        val elements = PsiTreeUtil.collectElements(file) { it !== file }
        for (element in elements) {
            cancellation.checkCanceled()
            val usage = usage(element) ?: continue
            if (usage.name.start < 0 || usage.name.end > text.length) continue
            if (text.subSequence(usage.name.start, usage.name.end).toString() !in names) continue
            val resolved = ReferenceResolution.resolve(usage.reference, file, cancellation, LOG)?.let(::declarationOf) ?: continue
            if (!accepts(element, resolved)) continue
            // A declaration's own name can be a reference to itself, as a SQL table's name is; it is no usage.
            val own = nameRange(resolved)
            if (own != null && usage.name.start >= own.start && usage.name.end <= own.end) continue
            for (target in targets) {
                if (sameDeclaration(resolved, target)) found.getValue(target) += usage.name
            }
            cancellation.checkCanceled()
        }
        return found.mapValues { it.value.toList() }
    }

    override fun context(file: PsiFile, usage: TextRange): TextRange? {
        var element: PsiElement? = file.findElementAt(usage.start.coerceIn(0, maxOf(0, file.textLength - 1)))
        while (element != null && element !is PsiFile) {
            val range = element.textRange
            if (range != null && range.startOffset <= usage.start && range.endOffset >= usage.end && isContext(element)) {
                return TextRange(range.startOffset, range.endOffset)
            }
            element = element.parent
        }
        return null
    }

    final override fun whitespacePolicy(file: PsiFile): WhitespacePolicy = policy

    /** The range of [element]'s own name; the default reads its name identifier. */
    protected open fun nameRange(element: PsiElement): TextRange? {
        val id = (element as? PsiNameIdentifierOwner)?.nameIdentifier?.textRange ?: return null
        return TextRange(id.startOffset, id.endOffset)
    }

    private fun sameDeclaration(resolved: PsiElement, target: PsiElement): Boolean =
        resolved === target || (resolved.javaClass == target.javaClass && resolved.textRange == target.textRange)

    private companion object {
        val LOG: Logger = Logger.getInstance(SameFileReferenceResolver::class.java)
    }
}
