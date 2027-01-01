package io.github.agadek.smartdiff.engine.declarations.psi.kotlin

import com.intellij.lang.Language
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiFileFactory
import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.WhitespacePolicy
import io.github.agadek.smartdiff.engine.declarations.model.EquivalenceRuleImpl
import io.github.agadek.smartdiff.engine.declarations.psi.DeclarationInfo
import io.github.agadek.smartdiff.engine.declarations.psi.PsiDeclarationProvider
import io.github.agadek.smartdiff.engine.declarations.psi.Supertypes
import io.github.agadek.smartdiff.engine.declarations.psi.Signatures
import org.jetbrains.kotlin.idea.KotlinLanguage
import org.jetbrains.kotlin.psi.KtAnnotation
import org.jetbrains.kotlin.psi.KtAnnotationEntry
import org.jetbrains.kotlin.psi.KtAnonymousInitializer
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallableDeclaration
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtEnumEntry
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtObjectDeclaration
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import org.jetbrains.kotlin.psi.KtScript
import org.jetbrains.kotlin.psi.KtScriptInitializer
import org.jetbrains.kotlin.psi.KtSecondaryConstructor
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.jetbrains.kotlin.psi.KtTypeAlias
import org.jetbrains.kotlin.psi.KtTypeReference

/**
 * Kotlin declarations (technical specification §6.5). Uses PSI only, no analysis API, so it works in K1 and K2 mode.
 * Local declarations, object literals and the bodies of enum entries are part of the declaration that contains them;
 * the primary constructor and its parameters are part of the class. In Gradle Kotlin build scripts, top-level calls
 * with a trailing lambda are section declarations.
 */
class KotlinDeclarationProvider : PsiDeclarationProvider(WhitespacePolicy.KOTLIN_LINE_BREAKS) {

    // declarations/10 R26: the string types compared word by word, checked on the real lexer by WordComparedTypesTest.
    override val wordComparedTypes: Set<String> get() = WORD_COMPARED_TYPES

    // declarations/09 R15: Kotlin and Scala declarations use only their own language's rules.
    override val equivalenceRules: List<EquivalenceRuleImpl> get() = KotlinEquivalenceRules.ALL

    override fun supports(languageId: String): Boolean = languageId == KotlinLanguage.INSTANCE.id

    // In Gradle Kotlin build scripts, separators between top-level sections are trailing layout of the previous
    // declaration (languages/02-kotlin R22; declarations/02-change-classification R14).
    override fun trailingSeparatorsAreLayout(file: PsiFile): Boolean = isGradleKtsBuildScript(file.name)

    override fun parse(project: Project, text: CharSequence, fileName: String?, dialect: Language?): PsiFile {
        val name = when {
            fileName != null && isGradleKtsBuildScript(fileName) -> "SmartDiff.gradle.kts"
            fileName?.endsWith(".kts") == true -> "SmartDiff.kts"
            else -> "SmartDiff.kt"
        }
        return PsiFileFactory.getInstance(project).createFileFromText(name, KotlinLanguage.INSTANCE, text, false, false)
    }

    // relationships/08 R22: the statements of a block, local variables included; a local function or class is not one.
    override val findsStatements: Boolean get() = true

    override fun isStatementBlock(element: PsiElement): Boolean = element is KtBlockExpression

    override fun isStatement(element: PsiElement): Boolean =
        element is KtExpression && element !is KtNamedFunction && element !is KtClassOrObject

    // A script's declarations are top-level declarations; its statements are part of the file region.
    override fun topLevel(file: PsiFile): List<PsiElement> =
        (file as KtFile).declarations.flatMap { if (it is KtScript) it.declarations else listOf(it) }

    // outline/25 R18: the import list holds every import directive.
    override fun importStatements(file: PsiFile): List<PsiElement> = listOfNotNull((file as? KtFile)?.importList)

    override fun describe(element: PsiElement): DeclarationInfo? = when (element) {
        is KtEnumEntry -> element.name?.let { DeclarationInfo(DeclarationKind.ENUM_CONSTANT, it, signature = null) }
        is KtClass -> element.name?.let { DeclarationInfo(kind(element), it, signature = null, element.declarations, supertypes = supertypes(element)) }
        is KtObjectDeclaration -> when {
            element.isObjectLiteral() -> null
            // The PSI already names an unnamed companion object "Companion".
            else -> element.name?.let {
                DeclarationInfo(DeclarationKind.OBJECT, it, signature = null, element.declarations, supertypes = supertypes(element))
            }
        }
        is KtNamedFunction -> element.name?.takeUnless { element.isLocal }?.let {
            DeclarationInfo(
                DeclarationKind.FUNCTION, it, functionSignature(element),
                displaySignature = parameterLabels(element), receiver = element.receiverTypeReference?.let(::typeLabel),
                body = element.bodyBlockExpression ?: element.bodyExpression,
            )
        }
        is KtSecondaryConstructor -> DeclarationInfo(
            DeclarationKind.CONSTRUCTOR, "", parameters(element), displaySignature = parameterLabels(element), body = element.bodyExpression,
        )
        is KtProperty -> element.name?.takeUnless { element.isLocal }?.let {
            DeclarationInfo(
                DeclarationKind.PROPERTY, it, element.receiverTypeReference?.let(::type),
                displaySignature = null, receiver = element.receiverTypeReference?.let(::typeLabel),
            )
        }
        is KtTypeAlias -> element.name?.let { DeclarationInfo(DeclarationKind.TYPE_ALIAS, it, signature = null) }
        // In a .gradle.kts build script, a top-level call with a trailing lambda is a section (languages/02-kotlin R13).
        is KtScriptInitializer -> describeSection(element)
        is KtAnonymousInitializer -> DeclarationInfo(DeclarationKind.INITIALIZER, "", signature = null)
        else -> null
    }

    /** relationships/14 R1: the simple names of the supertype list's types, without constructor calls or delegates. */
    private fun supertypes(declaration: KtClassOrObject): List<String> =
        Supertypes.of(declaration.superTypeListEntries.mapNotNull { it.typeReference?.text })

    private fun kind(ktClass: KtClass): DeclarationKind = when {
        ktClass.isAnnotation() -> DeclarationKind.ANNOTATION_TYPE
        ktClass.isInterface() -> DeclarationKind.INTERFACE
        ktClass.isEnum() -> DeclarationKind.ENUM
        else -> DeclarationKind.CLASS
    }

    private fun describeSection(initializer: KtScriptInitializer): DeclarationInfo? {
        if (!isGradleKtsBuildScript(initializer.containingFile.name)) return null
        val body = initializer.body ?: return null
        val call = callWithTrailingLambda(body) ?: return null
        return DeclarationInfo(DeclarationKind.SECTION, sectionName(call), signature = null)
    }

    private fun callWithTrailingLambda(expression: KtExpression): KtCallExpression? {
        return when (expression) {
            is KtCallExpression -> if (expression.lambdaArguments.isNotEmpty()) expression else null
            is KtQualifiedExpression -> callWithTrailingLambda(expression.selectorExpression ?: return null)
            else -> null
        }
    }

    private fun sectionName(call: KtCallExpression): String {
        val callee = calleeName(call)
        val argument = nameArgument(call) ?: return callee
        return "$callee $argument"
    }

    /** Receiver chain names joined with `.`, without argument lists or type arguments, then the called name. */
    private fun calleeName(call: KtCallExpression): String {
        val qualified = call.parent as? KtQualifiedExpression
        val callee = if (qualified != null && qualified.selectorExpression == call) {
            calleeExpressionName(qualified)
        } else {
            call.calleeExpression?.text ?: call.text.substringBefore('(').substringBefore('{').trim()
        }
        return stripTypeArguments(callee)
    }

    private fun stripTypeArguments(text: String): String {
        var result = text
        while (true) {
            val stripped = result.replace(TYPE_ARGUMENTS, "")
            if (stripped == result) return result
            result = stripped
        }
    }

    private fun calleeExpressionName(expression: KtExpression): String = when (expression) {
        is KtCallExpression -> {
            val receiver = (expression.parent as? KtQualifiedExpression)
                ?.takeIf { it.selectorExpression == expression }
                ?.receiverExpression
            val name = expression.calleeExpression?.text ?: expression.text.substringBefore('(').trim()
            if (receiver != null) "${calleeExpressionName(receiver)}.$name" else name
        }
        is KtQualifiedExpression -> calleeExpressionName(expression.selectorExpression ?: expression)
        else -> expression.text
    }

    private fun nameArgument(call: KtCallExpression): String? {
        val first = call.valueArguments.firstOrNull()?.getArgumentExpression() ?: return null
        return stringLiteralValue(first)
    }

    private fun stringLiteralValue(expression: KtExpression): String? {
        val template = expression as? KtStringTemplateExpression ?: return null
        if (template.hasInterpolation()) return null
        return template.entries.joinToString("") { it.text }
    }

    private fun isGradleKtsBuildScript(name: String): Boolean = name.lowercase().endsWith(".gradle.kts")

    /** The receiver type followed by `.`, if there is one, then the parameter types: `List<T>.Int,String...`. */
    private fun functionSignature(function: KtNamedFunction): String =
        (function.receiverTypeReference?.let { type(it) + "." } ?: "") + parameters(function)

    /** A `vararg` parameter's type ends in `...`, as in Java, so `f(x: T)` and `f(vararg x: T)` stay apart. */
    private fun parameters(declaration: KtCallableDeclaration): String =
        Signatures.of(declaration.valueParameters.map { parameter ->
            (parameter.typeReference?.let(::type) ?: "") + if (parameter.isVarArg) "..." else ""
        })

    /** The parameter types for labels, as Kotlin writes them: `vararg Class<out Annotation>`. */
    private fun parameterLabels(declaration: KtCallableDeclaration): String =
        Signatures.of(declaration.valueParameters.map { parameter ->
            (if (parameter.isVarArg) "vararg " else "") + (parameter.typeReference?.let(::typeLabel) ?: "")
        })

    /** The type as written, without annotations; modifiers that are part of the type, such as `suspend`, stay. */
    private fun type(reference: KtTypeReference): String =
        Signatures.text(reference) { it is KtAnnotationEntry || it is KtAnnotation }

    private fun typeLabel(reference: KtTypeReference): String =
        Signatures.label(reference) { it is KtAnnotationEntry || it is KtAnnotation }

    private companion object {
        val TYPE_ARGUMENTS = Regex("<[^<>]*>")
    }
}

private val WORD_COMPARED_TYPES = setOf("REGULAR_STRING_PART")
