package io.github.agadek.smartdiff.engine.declarations.psi.javascript

import com.intellij.psi.PsiElement
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import io.github.agadek.smartdiff.engine.api.WhitespacePolicy
import io.github.agadek.smartdiff.references.SameFileReferenceResolver

/**
 * JavaScript and TypeScript usages (relationships/04 R20; languages/16-javascript-typescript R20): unqualified
 * references and `this.` members. A member reference on another value resolves through type guessing and is left out,
 * as Python leaves out `obj.helper`. Every JavaScript plugin call is in [JavaScriptInterop].
 */
class JavaScriptReferenceResolver : SameFileReferenceResolver(
    JavaScriptInterop.LANGUAGE_IDS,
    WhitespacePolicy.INSIGNIFICANT,
    GuardedFeature.JAVASCRIPT_REFERENCES,
) {

    override fun isDeclaration(element: PsiElement): Boolean = JavaScriptInterop.isRenameTarget(element)

    override fun isReference(element: PsiElement): Boolean = JavaScriptInterop.isGroupedReference(element)

    override fun isContext(element: PsiElement): Boolean = JavaScriptInterop.isUsageContext(element)
}
