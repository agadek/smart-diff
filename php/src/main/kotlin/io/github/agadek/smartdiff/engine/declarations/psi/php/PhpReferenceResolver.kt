package io.github.agadek.smartdiff.engine.declarations.psi.php

import com.intellij.psi.PsiElement
import com.jetbrains.php.lang.psi.elements.ClassReference
import com.jetbrains.php.lang.psi.elements.Constant
import com.jetbrains.php.lang.psi.elements.Field
import com.jetbrains.php.lang.psi.elements.Function
import com.jetbrains.php.lang.psi.elements.MemberReference
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.jetbrains.php.lang.psi.elements.PhpEnumCase
import com.jetbrains.php.lang.psi.elements.PhpExpression
import com.jetbrains.php.lang.psi.elements.PhpReference
import com.jetbrains.php.lang.psi.elements.Statement
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import io.github.agadek.smartdiff.engine.api.WhitespacePolicy
import io.github.agadek.smartdiff.references.SameFileReferenceResolver

/**
 * PHP usages (relationships/04 R20; languages/19-php R15): function, class and constant references, and member
 * references on `$this`, `self`, `static` or a class name. A member reference on another variable resolves through type
 * inference and is left out, as Python leaves out `obj.helper`.
 */
class PhpReferenceResolver : SameFileReferenceResolver(
    setOf("PHP"),
    WhitespacePolicy.INSIGNIFICANT,
    GuardedFeature.PHP_REFERENCES,
) {

    override fun isDeclaration(element: PsiElement): Boolean =
        element is Function || element is PhpClass || element is Constant || element is Field || element is PhpEnumCase

    override fun isReference(element: PsiElement): Boolean {
        if (element !is PhpReference) return false
        if (element !is MemberReference) return true
        val owner = element.classReference ?: return false
        return owner is ClassReference || owner.text in SELF
    }

    override fun isContext(element: PsiElement): Boolean = element is PhpExpression || element is Statement

    private companion object {
        val SELF = setOf("\$this", "self", "static")
    }
}
