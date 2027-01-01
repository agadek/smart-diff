package io.github.agadek.smartdiff.engine.declarations.psi.scala

import io.github.agadek.smartdiff.engine.api.GuardedFeature
import com.intellij.lang.Language
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiErrorElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiFileFactory
import com.intellij.psi.SyntaxTraverser
import com.intellij.psi.util.PsiTreeUtil
import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.engine.api.WhitespacePolicy
import io.github.agadek.smartdiff.engine.declarations.model.EquivalenceRuleImpl
import io.github.agadek.smartdiff.engine.declarations.psi.DeclarationInfo
import io.github.agadek.smartdiff.engine.declarations.psi.PsiDeclarationProvider
import io.github.agadek.smartdiff.engine.declarations.psi.Supertypes
import io.github.agadek.smartdiff.engine.declarations.psi.Signatures
import org.jetbrains.plugins.scala.Scala3Language
import org.jetbrains.plugins.scala.ScalaLanguage
import org.jetbrains.plugins.scala.lang.lexer.ScalaTokenType
import org.jetbrains.plugins.scala.lang.lexer.ScalaTokenTypes
import org.jetbrains.plugins.scala.lang.psi.api.ScalaFile
import org.jetbrains.plugins.scala.lang.psi.api.base.ScAnnotation
import org.jetbrains.plugins.scala.lang.psi.api.base.ScFieldId
import org.jetbrains.plugins.scala.lang.psi.api.base.patterns.ScPattern
import org.jetbrains.plugins.scala.lang.psi.api.expr.ScBlock
import org.jetbrains.plugins.scala.lang.psi.api.expr.ScBlockStatement
import org.jetbrains.plugins.scala.lang.psi.api.statements.ScEnumCase
import org.jetbrains.plugins.scala.lang.psi.api.statements.ScEnumCases
import org.jetbrains.plugins.scala.lang.psi.api.statements.ScExtension
import org.jetbrains.plugins.scala.lang.psi.api.statements.ScFunction
import org.jetbrains.plugins.scala.lang.psi.api.statements.ScFunctionDefinition
import org.jetbrains.plugins.scala.lang.psi.api.statements.ScTypeAlias
import org.jetbrains.plugins.scala.lang.psi.api.statements.ScValueOrVariable
import org.jetbrains.plugins.scala.lang.psi.api.statements.ScValueOrVariableDeclaration
import org.jetbrains.plugins.scala.lang.psi.api.statements.ScValueOrVariableDefinition
import org.jetbrains.plugins.scala.lang.psi.api.statements.params.ScParameter
import org.jetbrains.plugins.scala.lang.psi.api.statements.params.ScParameterClause
import org.jetbrains.plugins.scala.lang.psi.api.statements.params.ScParameterType
import org.jetbrains.plugins.scala.lang.psi.api.statements.params.ScParameters
import org.jetbrains.plugins.scala.lang.psi.api.toplevel.ScNamedElement
import org.jetbrains.plugins.scala.lang.psi.api.toplevel.ScPackaging
import org.jetbrains.plugins.scala.lang.psi.api.toplevel.imports.ScImportStmt
import org.jetbrains.plugins.scala.lang.psi.api.toplevel.templates.ScTemplateBody
import org.jetbrains.plugins.scala.lang.psi.api.toplevel.templates.ScTemplateParents
import org.jetbrains.plugins.scala.lang.psi.api.toplevel.typedef.ScClass
import org.jetbrains.plugins.scala.lang.psi.api.toplevel.typedef.ScEnum
import org.jetbrains.plugins.scala.lang.psi.api.toplevel.typedef.ScGiven
import org.jetbrains.plugins.scala.lang.psi.api.toplevel.typedef.ScGivenAlias
import org.jetbrains.plugins.scala.lang.psi.api.toplevel.typedef.ScGivenDefinition
import org.jetbrains.plugins.scala.lang.psi.api.toplevel.typedef.ScObject
import org.jetbrains.plugins.scala.lang.psi.api.toplevel.typedef.ScTemplateDefinition
import org.jetbrains.plugins.scala.lang.psi.api.toplevel.typedef.ScTrait
import org.jetbrains.plugins.scala.lang.psi.api.toplevel.typedef.ScTypeDefinition
import org.jetbrains.plugins.scala.lang.scaladoc.psi.api.ScDocComment

/**
 * Scala declarations (technical specification §6.8), in the Scala 2 or Scala 3 dialect (§6.2). Uses PSI only, never
 * type inference or resolve. Local definitions, anonymous classes, statements in a body, and the primary constructor
 * and its parameters are part of the declaration that contains them.
 *
 * The file's language alone decides the dialect: the Scala plugin hard-wires its parser and lexer to `ScalaLanguage` or
 * `Scala3Language`, and a file built from text has no module whose settings could change that.
 */
class ScalaDeclarationProvider : PsiDeclarationProvider(WhitespacePolicy.SCALA2_LINE_BREAKS) {

    // declarations/10 R26: the string types compared word by word, checked on the real lexer by WordComparedTypesTest.
    override val wordComparedTypes: Set<String> get() = WORD_COMPARED_TYPES

    // declarations/09 R15: Kotlin and Scala declarations use only their own language's rules.
    override val equivalenceRules: List<EquivalenceRuleImpl> get() = ScalaEquivalenceRules.ALL

    override val guardedFeature: GuardedFeature get() = GuardedFeature.SCALA_PROVIDER

    // A .scala file's type gives `Scala` even in a Scala 3 module, so requests never carry the `Scala 3` id.
    override fun supports(languageId: String): Boolean = languageId == ScalaLanguage.INSTANCE.id

    /**
     * Scala 2 when it parses all [texts] with fewer errors, such as on `enum` as a name, or with as many when no text
     * uses Scala 3 syntax; otherwise Scala 3. The Scala 3 parser also accepts most Scala 2 code, so without the second
     * rule Scala 2 code would take Scala 3 and its stricter whitespace policy. All texts decide together, so both runs
     * of a merge read the base in one dialect (three-way merge plan §5.3).
     */
    override fun dialect(project: Project, texts: List<CharSequence>, fileName: String?): Language {
        val files3 = texts.map { parse(project, it, fileName, Scala3Language.INSTANCE) }
        val scala3 = files3.sumOf(::errors)
        val scala3Syntax = files3.any(::hasScala3Syntax)
        if (scala3 == 0 && scala3Syntax) return Scala3Language.INSTANCE
        val scala2 = texts.sumOf { errors(parse(project, it, fileName, ScalaLanguage.INSTANCE)) }
        return if (scala2 < scala3 || scala2 == scala3 && !scala3Syntax) ScalaLanguage.INSTANCE else Scala3Language.INSTANCE
    }

    override fun parse(project: Project, text: CharSequence, fileName: String?, dialect: Language?): PsiFile =
        PsiFileFactory.getInstance(project).createFileFromText("SmartDiff.scala", dialect ?: Scala3Language.INSTANCE, text, false, false)

    /**
     * Scala 3 optional braces make indentation significant, so a change in indentation is never formatting-only. Scala 2,
     * like Kotlin, infers semicolons from line breaks.
     */
    /** Scaladoc markup, such as a wiki link that closes before it opens, is not code; the comment's text still counts. */
    override fun isParseError(error: PsiErrorElement): Boolean =
        PsiTreeUtil.getParentOfType(error, ScDocComment::class.java) == null

    override fun whitespacePolicy(file: PsiFile): WhitespacePolicy =
        if (file.language == Scala3Language.INSTANCE) WhitespacePolicy.SCALA3_INDENTATION else WhitespacePolicy.SCALA2_LINE_BREAKS

    // relationships/08 R22: the statements of a block, braced or a Scala 3 indented one, local values included; a local
    // function or type is not one.
    override val findsStatements: Boolean get() = true

    override fun isStatementBlock(element: PsiElement): Boolean = element is ScBlock

    override fun isStatement(element: PsiElement): Boolean =
        element is ScBlockStatement && element !is ScFunction && element !is ScTypeDefinition

    // Definitions in package clauses, braced or not, are top-level declarations, like Scala 3 top-level definitions.
    override fun topLevel(file: PsiFile): List<PsiElement> = members(file)

    // outline/25 R18: the import statements of the file and of its package clauses.
    override fun importStatements(file: PsiFile): List<PsiElement> = imports(file)

    private fun imports(container: PsiElement): List<PsiElement> = container.children.flatMap { child ->
        when (child) {
            is ScPackaging -> imports(child)
            is ScImportStmt -> listOf(child)
            else -> emptyList()
        }
    }

    override fun describe(element: PsiElement): DeclarationInfo? = when (element) {
        // Enum cases are classes or objects too; `case A, B` gives one declaration per case.
        is ScEnumCase -> name(element)?.let { name ->
            val cases = element.parent as? ScEnumCases ?: return null
            part(element, cases, ScalaInterop.list(cases.declaredElements()), DeclarationKind.ENUM_CONSTANT, name)
        }
        is ScEnum -> type(element, DeclarationKind.ENUM)
        is ScTrait -> type(element, DeclarationKind.TRAIT)
        // A package object's name is its package's name.
        is ScObject -> type(element, DeclarationKind.OBJECT)
        is ScClass -> type(element, DeclarationKind.CLASS)
        // Before functions: a given alias is a function too.
        is ScGiven -> given(element)
        is ScFunction -> function(element)
        is ScExtension -> extension(element)
        is ScValueOrVariable -> property(element)
        // One of several properties declared together, listed by members: `val a, b = 0` or `val a, b: Int`.
        is ScPattern -> PsiTreeUtil.getParentOfType(element, ScValueOrVariableDefinition::class.java)?.let { definition ->
            propertyName(ScalaInterop.list(element.bindings()).map { it.name() })?.let { name ->
                part(element, definition, ScalaInterop.list(definition.pList().patterns()), DeclarationKind.PROPERTY, name)
            }
        }
        is ScFieldId -> PsiTreeUtil.getParentOfType(element, ScValueOrVariableDeclaration::class.java)?.let { declaration ->
            name(element)?.let { name ->
                part(element, declaration, ScalaInterop.list(declaration.getIdList().fieldIds()), DeclarationKind.PROPERTY, name)
            }
        }
        is ScTypeAlias -> name(element)?.let { DeclarationInfo(DeclarationKind.TYPE_ALIAS, it, signature = null) }
        else -> null
    }

    /**
     * The elements of [container] that may be declarations, in source order. Package clauses are looked through; enum
     * cases and properties declared together are listed one by one, since each is a declaration.
     */
    private fun members(container: PsiElement?): List<PsiElement> = container?.children.orEmpty().flatMap { child ->
        when (child) {
            is ScPackaging -> members(child)
            is ScEnumCases -> ScalaInterop.list(child.declaredElements())
            is ScValueOrVariableDefinition -> ScalaInterop.list(child.pList().patterns()).takeIf { it.size > 1 } ?: listOf(child)
            is ScValueOrVariableDeclaration -> ScalaInterop.list(child.getIdList().fieldIds()).takeIf { it.size > 1 } ?: listOf(child)
            else -> listOf(child)
        }
    }

    private fun type(definition: ScTemplateDefinition, kind: DeclarationKind): DeclarationInfo? =
        name(definition)?.let { DeclarationInfo(kind, it, signature = null, members(body(definition)), supertypes = supertypes(definition)) }

    /** relationships/14 R1: the simple names of the template parents' types, the constructor's included, in source order. */
    private fun supertypes(definition: ScTemplateDefinition): List<String> {
        val parents = definition.extendsBlock()?.let { ScalaInterop.orNull(it.templateParents()) } ?: return emptyList()
        return Supertypes.of(ScalaInterop.list(parents.typeElements()).map { it.text })
    }

    private fun body(definition: ScTemplateDefinition): PsiElement? =
        definition.extendsBlock()?.let { ScalaInterop.orNull(it.templateBody()) }

    private fun function(function: ScFunction): DeclarationInfo? {
        val clauses = clauses(function)
        val signature = signature(clauses, Signatures::text)
        val label = signature(clauses, Signatures::scalaLabel)
        // A braceless Scala 3 body is a block without braces, so all of it is the body.
        val body = (function as? ScFunctionDefinition)?.let { ScalaInterop.orNull(it.body()) }
        if (function.isConstructor) return DeclarationInfo(DeclarationKind.CONSTRUCTOR, "", signature, displaySignature = label, body = body)
        return name(function)?.let { DeclarationInfo(DeclarationKind.FUNCTION, it, signature, displaySignature = label, body = body) }
    }

    /**
     * An anonymous given is named by its type, normalized like a signature, not by the compiler's synthesized name
     * (`given_Ordering_Int`), which is harder to read and has changed between compiler versions.
     */
    private fun given(given: ScGiven): DeclarationInfo? {
        val name = if (ScalaInterop.orNull(given.nameElement()) != null) {
            name(given)
        } else {
            val type = when (given) {
                is ScGivenAlias -> ScalaInterop.orNull(given.typeElement())
                is ScGivenDefinition -> PsiTreeUtil.getChildOfType(given.extendsBlock(), ScTemplateParents::class.java)
                else -> null
            }
            type?.let { Signatures.text(it, ::isAnnotation) }?.takeIf { it.isNotEmpty() }
        } ?: return null
        val usings = clauses(given).filter { it.hasUsingKeyword() }
        val members = if (given is ScGivenDefinition) members(body(given)) else emptyList()
        return DeclarationInfo(
            DeclarationKind.GIVEN, name, signature(usings, Signatures::text), members,
            displaySignature = signature(usings, Signatures::scalaLabel),
        )
    }

    /** Named by its receiver's type; its methods are its children, so a change to the receiver shows on one node. */
    private fun extension(extension: ScExtension): DeclarationInfo? {
        val receiver = ScalaInterop.orNull(extension.targetTypeElement()) ?: return null
        val usings = clauses(extension).filter { it.hasUsingKeyword() }
        return DeclarationInfo(
            DeclarationKind.EXTENSION, Signatures.text(receiver, ::isAnnotation), signature(usings, Signatures::text),
            members(ScalaInterop.orNull(extension.extensionBody())), displaySignature = signature(usings, Signatures::scalaLabel),
        )
    }

    // A pattern definition `val (a, b) = …` binds through one pattern, so it is one property.
    private fun property(property: ScValueOrVariable): DeclarationInfo? {
        val names = when (property) {
            is ScValueOrVariableDefinition -> ScalaInterop.list(property.bindings()).map { it.name() }
            is ScValueOrVariableDeclaration -> ScalaInterop.list(property.getIdList().fieldIds()).map { it.name() }
            else -> emptyList()
        }
        return propertyName(names)?.let { DeclarationInfo(DeclarationKind.PROPERTY, it, signature = null) }
    }

    /** The bound name, or `(a, b)` for a pattern that binds several; null when nothing is bound, as in `val _ = f()`. */
    private fun propertyName(names: List<String>): String? = when (names.size) {
        0 -> null
        1 -> names.single()
        else -> names.joinToString(", ", "(", ")")
    }

    /**
     * One of several declarations written together in [group], such as `case A, B`. As for Java fields, the shared
     * tokens before the first belong to the first, and those after the last to the last.
     */
    private fun part(element: PsiElement, group: PsiElement, parts: List<PsiElement>, kind: DeclarationKind, name: String): DeclarationInfo {
        val index = parts.indexOf(element)
        val start = if (index == 0) group.textRange.startOffset else element.textRange.startOffset
        val end = if (index == parts.lastIndex) group.textRange.endOffset else element.textRange.endOffset
        return DeclarationInfo(kind, name, signature = null, group = group, range = TextRange(start, end))
    }

    // name() is the name as written; getName() of an object is its JVM name, `Shapes$`. Without a name identifier the
    // name was not parsed.
    private fun name(element: ScNamedElement): String? = element.nameId()?.let { element.name() }?.takeIf { it.isNotEmpty() }

    /** The parameter clauses written after the name, in order; none for `def f`, one empty clause for `def f()`. */
    private fun clauses(owner: PsiElement): List<ScParameterClause> =
        PsiTreeUtil.getChildOfType(owner, ScParameters::class.java)?.let { ScalaInterop.list(it.clauses()) }.orEmpty()

    /**
     * Each clause's parameter types joined with `,`, after `using ` or `implicit ` for such a clause, and the clauses
     * joined with `;` (§6.8); null without clauses. Repeated (`T*`) and by-name (`=> T`) types stay as written.
     */
    private fun signature(clauses: List<ScParameterClause>, text: (PsiElement, (PsiElement) -> Boolean) -> String): String? =
        clauses.takeIf { it.isNotEmpty() }?.joinToString(";") { clause ->
            val keyword = when {
                clause.hasUsingKeyword() -> "using "
                clause.hasImplicitKeyword() -> "implicit "
                else -> ""
            }
            keyword + Signatures.of(ScalaInterop.list(clause.parameters()).map { parameterType(it, text) })
        }

    /** The type after the colon, without annotations; the name, modifiers and a default value are not part of it. */
    private fun parameterType(parameter: ScParameter, text: (PsiElement, (PsiElement) -> Boolean) -> String): String =
        PsiTreeUtil.getChildOfType(parameter, ScParameterType::class.java)?.let { text(it, ::isAnnotation) } ?: ""

    private fun isAnnotation(element: PsiElement): Boolean = element is ScAnnotation

    private fun errors(file: PsiFile): Int = PsiTreeUtil.collectElementsOfType(file, PsiErrorElement::class.java).count(::isParseError)

    /**
     * Whether [file], parsed as Scala 3, uses syntax Scala 2 does not have (§6.2): a Scala 3 keyword or arrow, `using`
     * in a parameter clause, a body or package clause opened with a colon, or a definition outside any object. Syntax
     * that Scala 2.12 and 2.13 also accept under `-Xsource:3`, such as `f(using x)` or the `?` wildcard, does not count.
     */
    private fun hasScala3Syntax(file: PsiFile): Boolean = SyntaxTraverser.psiTraverser(file).any { element ->
        when (element) {
            is ScTemplateBody, is ScPackaging ->
                element.node.getChildren(null).firstOrNull { it.elementType == ScalaTokenTypes.tCOLON || it.elementType == ScalaTokenTypes.tLBRACE }
                    ?.elementType == ScalaTokenTypes.tCOLON
            is ScFunction, is ScValueOrVariable, is ScTypeAlias -> element.parent is ScalaFile || element.parent is ScPackaging
            else -> element.firstChild == null && when (element.node?.elementType) {
                ScalaTokenType.UsingKeyword() -> element.parent is ScParameterClause
                in SCALA_3_TOKENS -> true
                else -> false
            }
        }
    }

    private companion object {
        /** Keywords, soft keywords and arrows that only Scala 3 has. */
        val SCALA_3_TOKENS = setOf(
            ScalaTokenType.ThenKeyword(), ScalaTokenType.GivenKeyword(),
            ScalaTokenType.ExtensionKeyword(), ScalaTokenType.EnumKeyword(), ScalaTokenType.ExportKeyword(),
            ScalaTokenType.EndKeyword(), ScalaTokenType.DerivesKeyword(), ScalaTokenType.OpaqueKeyword(),
            ScalaTokenType.TransparentKeyword(), ScalaTokenType.InlineKeyword(), ScalaTokenType.InfixKeyword(),
            ScalaTokenType.OpenKeyword(), ScalaTokenType.ImplicitFunctionArrow(), ScalaTokenType.TypeLambdaArrow(),
            ScalaTokenType.QuoteStart(), ScalaTokenType.SpliceStart(),
        )
    }
}

private val WORD_COMPARED_TYPES = setOf("string content", "multiline string", "interpolated string")
