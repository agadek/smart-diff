package io.github.agadek.smartdiff.engine.declarations.psi.rust

import com.intellij.psi.PsiElement
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import io.github.agadek.smartdiff.engine.api.WhitespacePolicy
import io.github.agadek.smartdiff.references.SameFileReferenceResolver
import org.rust.lang.core.psi.RsConstant
import org.rust.lang.core.psi.RsEnumItem
import org.rust.lang.core.psi.RsEnumVariant
import org.rust.lang.core.psi.RsExpr
import org.rust.lang.core.psi.RsFunction
import org.rust.lang.core.psi.RsModItem
import org.rust.lang.core.psi.RsNamedFieldDecl
import org.rust.lang.core.psi.RsStmt
import org.rust.lang.core.psi.RsStructItem
import org.rust.lang.core.psi.RsTraitItem
import org.rust.lang.core.psi.RsTypeAlias
import org.rust.lang.core.psi.RsTypeReference
import org.rust.lang.core.psi.ext.RsReferenceElement

/**
 * Rust usages (relationships/04 R20; languages/05-rust R18): paths, method calls and field lookups that the Rust plugin
 * resolves in the light copy without a Cargo project. A target outside the compared file stays ordinary.
 */
class RustReferenceResolver : SameFileReferenceResolver(
    setOf("Rust"),
    WhitespacePolicy.INSIGNIFICANT,
    GuardedFeature.RUST_REFERENCES,
) {

    override fun isDeclaration(element: PsiElement): Boolean =
        element is RsFunction || element is RsStructItem || element is RsEnumItem || element is RsEnumVariant ||
            element is RsTraitItem || element is RsConstant || element is RsTypeAlias || element is RsNamedFieldDecl ||
            element is RsModItem

    override fun isReference(element: PsiElement): Boolean = element is RsReferenceElement

    override fun isContext(element: PsiElement): Boolean = element is RsExpr || element is RsStmt || element is RsTypeReference
}
