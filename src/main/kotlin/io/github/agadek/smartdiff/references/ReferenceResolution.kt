package io.github.agadek.smartdiff.references

import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.progress.ProcessCanceledException
import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiReference
import com.intellij.psi.util.PsiTreeUtil
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.TextRange

/**
 * One reference resolve for the language resolvers (relationships/04 R5, R6, R16). A resolve that fails, or that leaves
 * the light copy, is an ordinary change. A platform write-action cancel is not swallowed: it is rethrown so
 * `cancellableReadAction` restarts the read, because a swallowed cancel would finish the pass with a partial usage set.
 */
internal object ReferenceResolution {

    fun resolve(reference: PsiReference, file: PsiFile, cancellation: Cancellation, log: Logger): PsiElement? {
        cancellation.checkCanceled()
        return try {
            val resolved = reference.resolve()
            cancellation.checkCanceled()
            resolved?.takeIf { it.containingFile === file }
        } catch (e: ProcessCanceledException) {
            cancellation.checkCanceled()
            if (ProgressManager.getInstance().progressIndicator?.isCanceled == true) throw e
            log.debug("a usage was not resolved: $e")
            null
        } catch (e: Exception) {
            cancellation.checkCanceled()
            log.debug("a usage was not resolved: $e")
            null
        }
    }

    /** The elements of [file] whose range is exactly [range], in tree order: the candidates for an endpoint's target. */
    fun elementsAt(file: PsiFile, range: TextRange): Array<PsiElement> = PsiTreeUtil.collectElements(file) { element ->
        element.textRange?.let { it.startOffset == range.start && it.endOffset == range.end } == true
    }

    /** The leaf at [offset], kept inside [file], where the walk to a usage's context starts. */
    fun leafAt(file: PsiFile, offset: Int): PsiElement? = file.findElementAt(offset.coerceIn(0, maxOf(0, file.textLength - 1)))
}
