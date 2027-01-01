package io.github.agadek.smartdiff.engine.declarations.model

import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.engine.api.WhitespacePolicy

/**
 * One side of a file as the declaration engine sees it (technical specification §6.1), built by a language provider.
 *
 * Declarations compare by identity: two equal-looking declarations on one side are still two declarations.
 */
class DeclarationTree(
    val topLevel: List<Declaration>,
    /** Everything not covered by a top-level declaration. */
    val fileRegion: FileRegion,
    val whitespacePolicy: WhitespacePolicy,
    /**
     * The token types the language's word comparison reads as strings, besides comments (declarations/10 R26): a
     * string literal or the text part of one, a text block, a docstring. Empty for a language without them.
     */
    val wordComparedTypes: Set<String> = emptySet(),
    /**
     * The start offsets of the tokens that are docstrings, whose whitespace the word comparison reads as in a comment
     * (declarations/10 R28). Classification and the equivalence rules do not read it.
     */
    val docstringStarts: Set<Int> = emptySet(),
) {
    /** How a token at a start offset takes part in the word comparison (declarations/10 R26, R28). */
    fun wordComparison(token: Token, start: Int): WordComparison = when {
        token.kind == TokenKind.COMMENT -> WordComparison.PROSE
        token.type !in wordComparedTypes -> WordComparison.NONE
        start in docstringStarts -> WordComparison.PROSE
        else -> WordComparison.EXACT
    }

    /** Every declaration, containers before their children, in source order. */
    val all: List<Declaration> by lazy {
        buildList {
            fun visit(declaration: Declaration) {
                add(declaration)
                declaration.children.forEach(::visit)
            }
            topLevel.forEach(::visit)
        }
    }
}

class Declaration(
    val kind: DeclarationKind,
    /** As written; `""` for an initializer (`"static"` for a static Java initializer). */
    val name: String,
    /** Normalized parameter types (§6.6); null for declarations that take no parameters. */
    val signature: String?,
    /** The whole declaration, including its doc comment and annotations. */
    val range: TextRange,
    /** Nested declarations, in source order. */
    val children: List<Declaration> = emptyList(),
    /**
     * Tokens in [range] minus the children's, preceded by the tokens of [leadingWhitespace]. The children's leading
     * whitespace is theirs, not this declaration's.
     */
    val ownTokens: List<Token> = emptyList(),
    /** A parse error lies in [range] but outside the children. */
    val hasParseError: Boolean = false,
    /**
     * The whitespace right before [range] that belongs to this declaration, such as the blank line before a method;
     * null when there is none. Adding, removing or moving a declaration takes its leading whitespace with it, so its
     * container does not change.
     */
    val leadingWhitespace: TextRange? = null,
    /** The parameter types for labels, with a space kept where the source separates words (§6.6). */
    val displaySignature: String? = signature,
    /** For labels: the receiver type of a Kotlin extension, which [signature] starts with; null when there is none. */
    val receiver: String? = null,
    /**
     * The start offset of each of [ownTokens], so a run of tokens maps back to the source; empty when the provider has
     * no offsets, and then the declaration takes no part in extraction detection.
     */
    val ownTokenStarts: List<Int> = emptyList(),
    /**
     * For a method, function or constructor, the code of its body: inside the braces of a block body, or the whole
     * expression of an expression body. Null without a body, such as an abstract method.
     */
    val body: TextRange? = null,
    /**
     * For a declaration whose name is written as one or more tokens, such as a quoted JSON key, the range of those
     * tokens, so matching can mask the name even when the token text differs from [name]. Null when the name is not a
     * token of the declaration, or the provider does not say.
     */
    val nameRange: TextRange? = null,
    /**
     * Source after [range] that belongs to the declaration for coverage but is not compared: the separator and line
     * break after a structure-view item (languages/06). Null for a dedicated provider, whose source ends at [range].
     */
    val layout: TextRange? = null,
    /**
     * The statements of the declaration's own code, outermost first in source order, for code move detection
     * (relationships/08 details, Statements). Empty for a language whose provider has none, and statements inside a
     * child declaration are the child's.
     */
    val statements: List<Statement> = emptyList(),
    /**
     * The words of the declaration's own source that the parser read as blank space, such as the macros that C and C++
     * macro recovery masked (engines/06), in source order and joined by spaces; empty when there are none. A match whose
     * two sides differ in it has no changed runs (declarations/10 R25).
     */
    val maskedText: String = "",
    /**
     * For a class, interface, trait or object: the supertypes its declaration names, in source order, each without its
     * package, type arguments and constructor arguments (`com.acme.Base<T>()` is `Base`); null when the provider does
     * not record supertypes (relationships/14 R1, R10).
     */
    val supertypes: List<String>? = null,
) {
    override fun toString(): String = "$kind $name" + (signature?.let { "($it)" } ?: "") + " $range"
}

/**
 * One statement of a declaration's body (relationships/08 details, Statements): a direct child of a code block, at any
 * depth of nesting. [kind] is the statement's syntax kind, such as the PSI class, so only statements of one kind pair.
 * [parent] is the index, in the declaration's [Declaration.statements], of the statement that contains this one, null
 * for a statement of the body's own block. [block] numbers the code block the statement is in, and [index] is its place
 * among that block's statements, so two statements are adjacent when they share a block and their indices differ by one.
 */
class Statement(
    val range: TextRange,
    val kind: String,
    val parent: Int?,
    val block: Int,
    val index: Int,
) {
    override fun toString(): String = "$kind $range"
}

/** Source outside all top-level declarations: package line, imports, top-level statements. */
class FileRegion(
    val ranges: List<TextRange>,
    val tokens: List<Token>,
    val hasParseError: Boolean = false,
    /** The start offset of each of [tokens]; empty when the provider has no offsets, and then the region has no changed runs. */
    val tokenStarts: List<Int> = emptyList(),
    /** As [Declaration.maskedText], for the region's tokens. */
    val maskedText: String = "",
    /**
     * The runs of top-level import statements, each from the first line of its first import to the line end of its last
     * import, in source order (outline/25 R18); empty when the provider reports no import statements.
     */
    val importBlocks: List<TextRange> = emptyList(),
)

/** A lexer token; [type] is the lexer's token type name, compared together with [text]. */
data class Token(val type: String, val text: String, val kind: TokenKind)

enum class TokenKind {
    WHITESPACE,
    COMMENT,
    OTHER,

    /**
     * A separator between declarations, such as a comma between JSON keys or array items. It is source, so it covers
     * text for the nothing-hidden check, but it never makes a declaration or its container changed by itself.
     */
    SEPARATOR,
}

/**
 * How one token takes part in the word comparison of declarations/10 R26 to R28: [NONE] stays whole, [EXACT] compares
 * its words with whitespace exactly, as a string's value, and [PROSE] lets any whitespace match any other, as in a
 * comment or a docstring.
 */
enum class WordComparison { NONE, EXACT, PROSE }
