package io.github.agadek.smartdiff.engine.declarations.psi

import com.intellij.lang.LanguageParserDefinitions
import com.intellij.lang.ParserDefinition
import com.intellij.lexer.Lexer
import com.intellij.psi.PsiComment
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiErrorElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiWhiteSpace
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.engine.api.WhitespacePolicy
import io.github.agadek.smartdiff.engine.declarations.model.Declaration
import io.github.agadek.smartdiff.engine.declarations.model.DeclarationTree
import io.github.agadek.smartdiff.engine.declarations.model.FileRegion
import io.github.agadek.smartdiff.engine.declarations.model.Statement
import io.github.agadek.smartdiff.engine.declarations.model.Token
import io.github.agadek.smartdiff.engine.declarations.model.TokenKind

/** What a provider says about a PSI element that is a declaration (technical specification §6.4, §6.5, §6.8). */
class DeclarationInfo(
    val kind: DeclarationKind,
    val name: String,
    /** Normalized parameter types (§6.6); null for declarations that take no parameters. */
    val signature: String?,
    /** Elements that may be nested declarations, in source order. */
    val members: List<PsiElement> = emptyList(),
    /** The parameter types for labels ([Signatures.label]); for a Kotlin extension, without the receiver. */
    val displaySignature: String? = signature,
    /** The receiver type of a Kotlin extension, for labels. */
    val receiver: String? = null,
    /**
     * For one of several declarations written together, such as `val a, b = 0`, the element they share; null when the
     * element is the declaration's own.
     */
    val group: PsiElement? = null,
    /** The declaration's part of [group]; null for the element's own range. */
    val range: TextRange? = null,
    /**
     * The body of a method, function or constructor (extraction detection specification §5.1): a block, whose inside
     * is the body, or an expression; null without a body.
     */
    val body: PsiElement? = null,
    /** The tokens that write the name when they differ from it, such as a quoted JSON key; null otherwise. */
    val nameRange: TextRange? = null,
    /** For a class, interface, trait or object: the supertypes it names ([Declaration.supertypes]); null when not recorded. */
    val supertypes: List<String>? = null,
)

/**
 * A provider that finds declarations in the PSI and takes their tokens from the language's lexer. Subclasses say which
 * elements are declarations; this class builds the tree: ranges from the PSI, own tokens sliced from one lexer pass
 * (§6.3), and parse errors given to the innermost declaration that contains them (§6.7).
 */
abstract class PsiDeclarationProvider(private val whitespacePolicy: WhitespacePolicy) : DeclarationProvider {

    /** Elements of [file] that may be top-level declarations, in source order. */
    protected abstract fun topLevel(file: PsiFile): List<PsiElement>

    /**
     * Describes [element], or returns null when it is not a declaration or its name was not parsed. The source of an
     * element without a description, members included, belongs to its container.
     */
    protected abstract fun describe(element: PsiElement): DeclarationInfo?

    /** Whether [error] is a parse error in code (§6.7); a language can leave out errors that are not, such as doc markup. */
    protected open fun isParseError(error: PsiErrorElement): Boolean = true

    /** How the whitespace of [file] counts (§8 step 4); the same for every file unless a dialect changes it. */
    protected open fun whitespacePolicy(file: PsiFile): WhitespacePolicy = whitespacePolicy

    /** The lexer for the tokens: the one of the file language's parser definition. */
    private fun createLexer(file: PsiFile): Lexer = parserDefinition(file).createLexer(file.project)

    /**
     * How one lexer token counts for the declaration tree. A language can mark a token that separates declarations,
     * such as a JSON comma, as [TokenKind.SEPARATOR], so it covers source without changing content by itself.
     */
    protected open fun tokenKind(type: String, text: String, kind: TokenKind): TokenKind = kind

    /**
     * Ranges whose whitespace tokens are compared exactly, so a change in their spacing is a change (technical
     * specification §6.10, Rust R14). A provider that needs this returns the ranges of the source whose spacing matters.
     */
    open fun significantWhitespace(file: PsiFile): List<TextRange> = emptyList()

    /**
     * Whether this provider lists statements for code move detection (relationships/08 R22); when false, which is the
     * default, no declaration has statements and the PSI is not walked for them.
     */
    protected open val findsStatements: Boolean get() = false

    /** Whether [element] is a code block whose direct children are statements (relationships/08 details, Statements). */
    protected open fun isStatementBlock(element: PsiElement): Boolean = false

    /**
     * Whether [element], a direct child of a statement block that is neither whitespace, a comment nor a single token,
     * is a statement. A child that is not, such as a Kotlin local function, still separates the statements around it.
     */
    protected open fun isStatement(element: PsiElement): Boolean = true

    /**
     * The kind of the statement [element], so that only statements of one kind pair (relationships/08 details, step 4):
     * its PSI class by default.
     */
    protected open fun statementKind(element: PsiElement): String = element.javaClass.simpleName

    /**
     * The top-level import statements of [file] in source order, such as Java's import list or Python's `import` and
     * `from … import` statements; empty for a language without them (outline/25 R18, R28). Imports nested in a
     * declaration or in another statement are not listed.
     */
    protected open fun importStatements(file: PsiFile): List<PsiElement> = emptyList()

    /** Whether separators between top-level declarations are layout owned by the preceding declaration. */
    protected open fun trailingSeparatorsAreLayout(file: PsiFile): Boolean = false

    /** Tokens treated as separator layout when [trailingSeparatorsAreLayout] is enabled for [file]. */
    protected open fun isSeparatorLayoutToken(token: Token): Boolean =
        token.kind == TokenKind.WHITESPACE || token.text.all { it.isWhitespace() }

    /**
     * The lexer's token types for strings, the text part of one, text blocks and docstrings, which the changed runs
     * compare word by word besides comments (declarations/10 R26); empty for a language without them.
     */
    open val wordComparedTypes: Set<String> get() = emptySet()

    /** The start offsets of [file]'s docstring tokens, whose whitespace compares as in a comment (declarations/10 R28). */
    protected open fun docstringStarts(file: PsiFile): Set<Int> = emptySet()

    override fun build(file: PsiFile, cancellation: Cancellation): DeclarationTree {
        val text = file.viewProvider.contents

        fun node(element: PsiElement): Node? {
            cancellation.checkCanceled()
            val info = describe(element) ?: return null
            val range = info.range ?: element.textRange.let { TextRange(it.startOffset, it.endOffset) }
            if (range.length == 0) return null
            val children = info.members.mapNotNull(::node)
            // A declaration written together with others shares their element, so it lists no statements of its own.
            val statements = if (findsStatements && info.group == null) statements(element, range, children, cancellation) else emptyList()
            return Node(info, range, children, statements)
        }
        val topLevel = topLevel(file).mapNotNull(::node)

        val fileRegionError = PsiTreeParts.markParseErrors(file, topLevel, cancellation, ::isParseError)

        val significant = significantWhitespace(file)
        val tokens = LexedTokens.lex(createLexer(file), parserDefinition(file), text, cancellation, ::tokenKind)
        val trailingLayout = trailingSeparatorsAreLayout(file)
        if (trailingLayout) {
            PsiTreeParts.assignLeading(topLevel, tokens, isLayout = ::isSeparatorLayoutToken)
            assignTrailingSeparators(topLevel, tokens, text.length)
        } else {
            PsiTreeParts.assignLeading(topLevel, tokens)
        }

        fun declaration(node: Node): Declaration {
            cancellation.checkCanceled()
            val lead = node.leading
            val (leading, leadingStarts) = if (lead != null) {
                tokens.ownLeading(lead, significant)
            } else {
                emptyList<Token>() to emptyList<Int>()
            }
            val excluded = node.children.map { it.extent }
            return Declaration(
                kind = node.info.kind,
                name = node.info.name,
                signature = node.info.signature,
                range = node.range,
                children = node.children.map(::declaration),
                ownTokens = leading + tokens.own(node.range, excluded, significant),
                hasParseError = node.parseError,
                leadingWhitespace = node.leading,
                displaySignature = node.info.displaySignature,
                receiver = node.info.receiver,
                ownTokenStarts = leadingStarts + tokens.ownStarts(node.range, excluded),
                body = node.info.body?.let(::body),
                nameRange = node.info.nameRange,
                layout = node.trailing,
                statements = node.statements,
                supertypes = node.info.supertypes,
            )
        }
        val whole = TextRange(0, text.length)
        val covered = topLevel.map { node ->
            val start = node.leading?.start ?: node.range.start
            val end = node.trailing?.end ?: node.range.end
            TextRange(start, end)
        }
        val fileRegion = FileRegion(
            ranges = PsiTreeParts.gaps(whole, covered),
            tokens = tokens.own(whole, covered, significant),
            hasParseError = fileRegionError,
            tokenStarts = tokens.ownStarts(whole, covered),
            importBlocks = PsiTreeParts.importBlocks(importStatements(file), text, cancellation),
        )
        return DeclarationTree(topLevel.map(::declaration), fileRegion, whitespacePolicy(file), wordComparedTypes, docstringStarts(file))
    }

    private fun assignTrailingSeparators(nodes: List<Node>, tokens: LexedTokens, containerEnd: Int) {
        for ((index, node) in nodes.withIndex()) {
            val limit = nodes.getOrNull(index + 1)?.range?.start ?: containerEnd
            val end = tokens.layoutEnd(node.range.end, limit, ::isSeparatorLayoutToken)
            if (end > node.range.end) node.trailing = TextRange(node.range.end, end)
            val next = nodes.getOrNull(index + 1) ?: continue
            val leading = next.leading ?: continue
            if (leading.start < end) {
                next.leading = if (end < leading.end) TextRange(end, leading.end) else null
            }
        }
    }

    /**
     * The statements of [element]'s own code inside [range], in source order (relationships/08 details, Statements): the
     * direct children of every statement block, at any depth, outside the [children]'s ranges. A statement block's other
     * children, such as a local function or a child declaration, break the adjacency of the statements around them.
     */
    private fun statements(element: PsiElement, range: TextRange, children: List<Node>, cancellation: Cancellation): List<Statement> {
        val excluded = children.map { it.range }
        val statements = mutableListOf<Statement>()
        var blocks = 0
        fun rangeOf(e: PsiElement) = e.textRange.let { TextRange(it.startOffset, it.endOffset) }
        fun inChild(r: TextRange) = excluded.any { r.start >= it.start && r.end <= it.end }
        fun trivial(e: PsiElement) = e is PsiWhiteSpace || e is PsiComment || e.firstChild == null
        fun walk(e: PsiElement, parent: Int?) {
            cancellation.checkCanceled()
            if (isStatementBlock(e)) {
                val block = blocks++
                var index = 0
                var child = e.firstChild
                while (child != null) {
                    val r = rangeOf(child)
                    when {
                        trivial(child) -> Unit
                        inChild(r) -> index++
                        r.length == 0 || r.start < range.start || r.end > range.end -> walk(child, parent)
                        isStatement(child) -> {
                            statements += Statement(r, statementKind(child), parent, block, index++)
                            walk(child, statements.lastIndex)
                        }
                        else -> {
                            index++
                            walk(child, parent)
                        }
                    }
                    child = child.nextSibling
                }
                return
            }
            var child = e.firstChild
            while (child != null) {
                if (!inChild(rangeOf(child))) walk(child, parent)
                child = child.nextSibling
            }
        }
        walk(element, null)
        return statements
    }

    private class Node(
        val info: DeclarationInfo,
        override val range: TextRange,
        override val children: List<Node>,
        val statements: List<Statement> = emptyList(),
    ) : PsiDeclarationNode {
        override var parseError = false
        override var leading: TextRange? = null
        var trailing: TextRange? = null
    }

    /** The inside of a block's braces, or the whole of any other body. */
    private fun body(element: PsiElement): TextRange {
        val range = element.textRange
        val first = element.firstChild
        val last = element.lastChild
        return if (first != null && last != null && first !== last && first.text == "{" && last.text == "}") {
            TextRange(first.textRange.endOffset, last.textRange.startOffset)
        } else {
            TextRange(range.startOffset, range.endOffset)
        }
    }

    protected fun parserDefinition(file: PsiFile): ParserDefinition =
        LanguageParserDefinitions.INSTANCE.forLanguage(file.language)
            ?: error("no parser definition for ${file.language.id}")
}
