package io.github.agadek.smartdiff.engine.declarations.psi.sql

import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.sql.psi.SqlColumnDefinition
import com.intellij.sql.psi.SqlCreateStatement
import com.intellij.sql.psi.SqlDefinition
import com.intellij.sql.psi.SqlExpression
import com.intellij.sql.psi.SqlIdentifier
import com.intellij.sql.psi.SqlReferenceExpression
import com.intellij.sql.psi.SqlStatement
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.engine.api.WhitespacePolicy
import io.github.agadek.smartdiff.references.SameFileReferenceResolver

/**
 * SQL usages (relationships/04 R20; languages/20-sql R15): table, view, routine and column references that the SQL
 * plugin resolves in the light copy, without a data source. A declaration's name is its last identifier, unquoted, so a
 * usage spelled with quotes or another letter case stays ordinary.
 */
class SqlReferenceResolver : SameFileReferenceResolver(
    setOf("SQL"),
    WhitespacePolicy.INSIGNIFICANT,
    GuardedFeature.SQL_REFERENCES,
) {

    override fun isDeclaration(element: PsiElement): Boolean =
        (element is SqlCreateStatement || element is SqlColumnDefinition) && element is SqlDefinition

    override fun isReference(element: PsiElement): Boolean = element is SqlReferenceExpression

    override fun isContext(element: PsiElement): Boolean = element is SqlExpression || element is SqlStatement

    override fun nameOf(element: PsiElement): String? =
        if (element is SqlDefinition) lastIdentifier(element)?.name else null

    override fun nameRange(element: PsiElement): TextRange? {
        val id = (element as? SqlDefinition)?.let(::lastIdentifier)?.textRange ?: return null
        return TextRange(id.startOffset, id.endOffset)
    }

    private fun lastIdentifier(definition: SqlDefinition): SqlIdentifier? {
        val name = definition.nameElement ?: return null
        if (name is SqlIdentifier) return name
        return PsiTreeUtil.findChildrenOfType(name, SqlIdentifier::class.java).maxByOrNull { it.textRange.startOffset }
    }
}
