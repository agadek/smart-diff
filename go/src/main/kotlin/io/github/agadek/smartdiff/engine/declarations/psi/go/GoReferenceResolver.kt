package io.github.agadek.smartdiff.engine.declarations.psi.go

import com.goide.psi.GoConstDefinition
import com.goide.psi.GoExpression
import com.goide.psi.GoFieldDefinition
import com.goide.psi.GoFunctionOrMethodDeclaration
import com.goide.psi.GoMethodSpec
import com.goide.psi.GoReferenceExpression
import com.goide.psi.GoReferenceExpressionBase
import com.goide.psi.GoStatement
import com.goide.psi.GoType
import com.goide.psi.GoTypeReferenceExpression
import com.goide.psi.GoTypeSpec
import com.goide.psi.GoVarDefinition
import com.intellij.psi.PsiElement
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.engine.api.WhitespacePolicy
import io.github.agadek.smartdiff.references.SameFileReferenceResolver

/**
 * Go usages (relationships/04 R20; languages/17-go R18). A function, method, type, field, constant or variable is
 * followed through its reference expressions and type references, qualified ones included, because Go resolves a
 * selector by its static type; a target outside the compared file, such as a package of the standard library, stays
 * ordinary.
 */
class GoReferenceResolver : SameFileReferenceResolver(
    setOf("go"),
    WhitespacePolicy.LINE_BREAKS_SIGNIFICANT,
    GuardedFeature.GO_REFERENCES,
) {

    override fun isDeclaration(element: PsiElement): Boolean =
        element is GoFunctionOrMethodDeclaration || element is GoTypeSpec || element is GoConstDefinition ||
            element is GoVarDefinition || element is GoFieldDefinition || element is GoMethodSpec

    override fun usage(element: PsiElement): Usage? {
        val id = when (element) {
            is GoReferenceExpression -> element.identifier
            is GoTypeReferenceExpression -> element.identifier
            else -> null
        } ?: return null
        val reference = (element as GoReferenceExpressionBase).reference ?: return null
        return Usage(reference, TextRange(id.textRange.startOffset, id.textRange.endOffset))
    }

    override fun isContext(element: PsiElement): Boolean = element is GoExpression || element is GoType || element is GoStatement
}
