package io.github.agadek.smartdiff.engine.declarations.psi.rust

import io.github.agadek.smartdiff.engine.api.GuardedFeature
import com.intellij.lang.Language
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.engine.api.WhitespacePolicy
import io.github.agadek.smartdiff.engine.declarations.psi.DeclarationInfo
import io.github.agadek.smartdiff.engine.declarations.psi.PsiDeclarationProvider
import io.github.agadek.smartdiff.engine.declarations.model.EquivalenceRuleImpl

/**
 * Rust declarations (languages/05-rust R3–R14) and their statements (R19). All Rust plugin PSI calls go through [RustInterop].
 */
class RustDeclarationProvider : PsiDeclarationProvider(WhitespacePolicy.INSIGNIFICANT) {

    // declarations/10 R26: the string types compared word by word, checked on the real lexer by WordComparedTypesTest.
    override val wordComparedTypes: Set<String> get() = WORD_COMPARED_TYPES

    override val guardedFeature: GuardedFeature get() = GuardedFeature.RUST_PROVIDER

    override fun supports(languageId: String): Boolean = languageId == "Rust"

    // declarations/12 R1 to R15
    override val equivalenceRules: List<EquivalenceRuleImpl> get() = RustEquivalenceRules.ALL

    override fun parse(project: Project, text: CharSequence, fileName: String?, dialect: Language?): PsiFile =
        RustInterop.parse(project, text)

    override fun topLevel(file: PsiFile): List<PsiElement> = RustInterop.topLevel(file)

    override fun importStatements(file: PsiFile): List<PsiElement> = RustInterop.importStatements(file)

    override fun describe(element: PsiElement): DeclarationInfo? {
        val d = RustInterop.decl(element) ?: return null
        val kind = kind(d.kind) ?: return null
        return DeclarationInfo(
            kind = kind,
            name = d.name,
            signature = d.signatureKey,
            members = d.members,
            displaySignature = d.signatureDisplay ?: d.signatureKey,
            body = d.body,
            range = d.range,
        )
    }

    override fun significantWhitespace(file: PsiFile): List<TextRange> = RustInterop.significantWhitespace(file)

    // languages/05-rust R19, relationships/08 R29: statements for code move detection.
    override val findsStatements: Boolean get() = true

    override fun isStatementBlock(element: PsiElement): Boolean = RustInterop.isStatementBlock(element)

    override fun isStatement(element: PsiElement): Boolean = RustInterop.isStatement(element)

    override fun statementKind(element: PsiElement): String = RustInterop.statementKind(element)

    private fun kind(name: String): DeclarationKind? = when (name) {
        "FUNCTION" -> DeclarationKind.FUNCTION
        "STRUCT" -> DeclarationKind.STRUCT
        "UNION" -> DeclarationKind.UNION
        "ENUM" -> DeclarationKind.ENUM
        "VARIANT" -> DeclarationKind.VARIANT
        "FIELD" -> DeclarationKind.FIELD
        "TRAIT" -> DeclarationKind.TRAIT
        "IMPL" -> DeclarationKind.IMPL
        "MODULE" -> DeclarationKind.MODULE
        "TYPE_ALIAS" -> DeclarationKind.TYPE_ALIAS
        "CONSTANT" -> DeclarationKind.CONSTANT
        "STATIC" -> DeclarationKind.STATIC
        "MACRO" -> DeclarationKind.MACRO
        else -> null
    }
}

private val WORD_COMPARED_TYPES = setOf("STRING_LITERAL", "RAW_STRING_LITERAL")
