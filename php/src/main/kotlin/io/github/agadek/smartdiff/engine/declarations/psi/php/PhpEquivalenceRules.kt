package io.github.agadek.smartdiff.engine.declarations.psi.php

import io.github.agadek.smartdiff.engine.api.EquivalenceRule
import io.github.agadek.smartdiff.engine.declarations.model.EquivalenceRuleImpl
import io.github.agadek.smartdiff.engine.declarations.model.Token
import io.github.agadek.smartdiff.engine.declarations.model.TokenKind
import io.github.agadek.smartdiff.engine.declarations.psi.ParenthesesScan
import io.github.agadek.smartdiff.engine.declarations.psi.ParenthesesScan.Companion.STATEMENT_END
import io.github.agadek.smartdiff.engine.declarations.psi.canonicalDecimal
import io.github.agadek.smartdiff.engine.declarations.psi.isHexDigit
import io.github.agadek.smartdiff.engine.declarations.psi.isLayoutToken
import io.github.agadek.smartdiff.engine.declarations.psi.removeTrailingCommas
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.math.BigInteger

/**
 * PHP's equivalence rules (declarations/13 R4 to R18), on the PHP lexer's token types as [Token.type] records them
 * (`left single quote`, `integer`, `comma`, `(` and the like). They match token types by name only and use no PHP plugin
 * class. No rule changes a token inside an interpolated string, a heredoc, a nowdoc or a backtick string (R3): each rule
 * sees such a string as one opaque token. [ALL] is in the fixed order the classifier applies them: short array syntax,
 * parentheses, trailing commas, numeric literals, strings, keyword case, `use` order.
 */
object PhpEquivalenceRules {

    // Declared before [ALL], whose rules read them while they are initialized.
    internal const val ATTRIBUTE = "Attribute start"
    private val OPENS = setOf("(", "[", "{", "\${", ATTRIBUTE)
    private val CLOSES = setOf(")", "]", "}")

    val ALL: List<EquivalenceRuleImpl> =
        listOf(ArraySyntax, RedundantParentheses, TrailingCommas, NumericLiterals, Strings, KeywordCase, UseOrder)

    internal const val IDENTIFIER = "identifier"
    internal const val VARIABLE = "variable"
    internal const val COMMA = "comma"
    internal const val SEMICOLON = "semicolon"
    internal const val ASSIGN = "assign"
    internal const val COLON = "colon"
    internal const val NAMESPACE_SEPARATOR = "namespace resolution"
    internal const val SCOPE = "scope resolution"
    internal const val ARROW = "arrow"

    /** Not a lexer type: the string rule writes a quoted string as one token of it. */
    internal const val STRING = "PHP_STRING"
    private const val OPAQUE = "PHP_OPAQUE_STRING#"

    internal fun isLayout(token: Token): Boolean = isLayoutToken(token)

    // ---------------------------------------------------------------------------------------------------------------
    // R3: interpolated strings, heredocs, nowdocs and backtick strings are opaque.

    /**
     * Runs [rule] on [tokens] with every interpolated double-quoted string, heredoc, nowdoc and backtick string
     * collapsed into one opaque token, then expands them back unchanged (R3).
     */
    internal fun outsideOpaqueStrings(tokens: List<Token>, rule: (List<Token>) -> List<Token>): List<Token> {
        val groups = opaqueStrings(tokens)
        if (groups.isEmpty()) return rule(tokens)
        val strings = mutableListOf<List<Token>>()
        val collapsed = mutableListOf<Token>()
        var i = 0
        for ((start, end) in groups) {
            collapsed += tokens.subList(i, start)
            val string = tokens.subList(start, end + 1)
            collapsed += Token(OPAQUE + strings.size, string.joinToString("") { it.text }, TokenKind.OTHER)
            strings += string
            i = end + 1
        }
        collapsed += tokens.subList(i, tokens.size)
        return rule(collapsed).flatMap { token ->
            if (token.type.startsWith(OPAQUE)) strings[token.type.removePrefix(OPAQUE).toInt()] else listOf(token)
        }
    }

    /** The index ranges, inclusive, of the strings no rule may change; one that is not closed runs to the end. */
    private fun opaqueStrings(tokens: List<Token>): List<Pair<Int, Int>> {
        val groups = mutableListOf<Pair<Int, Int>>()
        var i = 0
        while (i < tokens.size) {
            val type = tokens[i].type
            val closing = when (type) {
                "left double quote" -> "right double quote"
                "heredoc start" -> "heredoc end"
                "left backtrick" -> "right backtrick"
                else -> null
            }
            if (closing == null) {
                i++
                continue
            }
            var depth = 0
            var end = tokens.lastIndex
            for (j in i until tokens.size) {
                when (tokens[j].type) {
                    type -> depth++
                    closing -> if (--depth == 0) {
                        end = j
                        break
                    }
                }
            }
            val body = tokens.subList(i + 1, minOf(end, tokens.size))
            val plain = type == "left double quote" && tokens[end].type == closing &&
                body.size <= 1 && body.all { it.type == "double quoted string" }
            if (!plain) groups += i to end
            i = end + 1
        }
        return groups
    }

    private fun meaningful(tokens: List<Token>): List<Int> = tokens.indices.filter { !isLayout(tokens[it]) }

    /** The position among [indices] of the bracket that closes the one at [open], or null when it is not closed. */
    private fun matchingClose(tokens: List<Token>, indices: List<Int>, open: Int): Int? {
        var depth = 0
        for (p in open until indices.size) {
            when (tokens[indices[p]].type) {
                in OPENS -> depth++
                in CLOSES -> if (--depth == 0) return p
            }
        }
        return null
    }

    /** The position among [indices] of the bracket that [close] closes, or null when the tokens are unbalanced. */
    private fun matchingOpen(tokens: List<Token>, indices: List<Int>, close: Int): Int? {
        var depth = 0
        for (p in close - 1 downTo 0) {
            when (tokens[indices[p]].type) {
                in CLOSES -> depth++
                in OPENS -> if (depth == 0) return p else depth--
            }
        }
        return null
    }

    /** The position of the nearest opening bracket around the token at [position], or null at the top level. */
    private fun enclosingOpen(tokens: List<Token>, indices: List<Int>, position: Int): Int? = matchingOpen(tokens, indices, position)

    private fun typeAt(tokens: List<Token>, indices: List<Int>, position: Int): String? =
        indices.getOrNull(position)?.let { tokens[it].type }

    /**
     * Whether the `(` at [open] opens a call's arguments, a parameter list, a closure's `use` list or an array
     * (declarations/13 details, trailing commas): after a name other than `match`, a variable, `)` or `]`; after
     * `function`, `fn` or `array`; after `use` that follows `)`; or after `static` or `class` that follows `new`.
     */
    internal fun isCallLike(tokens: List<Token>, indices: List<Int>, open: Int, withArray: Boolean = true): Boolean {
        val before = indices.getOrNull(open - 1)?.let { tokens[it] } ?: return false
        return when (before.type) {
            IDENTIFIER -> !before.text.equals("match", ignoreCase = true)
            VARIABLE, ")", "]", "function", "fn" -> true
            "array" -> withArray
            "use" -> typeAt(tokens, indices, open - 2) == ")"
            "static keyword", "class" -> typeAt(tokens, indices, open - 2) == "new"
            else -> false
        }
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** R8, R9: every `array(…)` literal written as `[…]`. */
    object ArraySyntax : EquivalenceRuleImpl {
        override val rule = EquivalenceRule.PHP_ARRAY_SYNTAX

        private val NOT_AFTER = setOf(SCOPE, ARROW, "function")

        override fun rewrite(tokens: List<Token>): List<Token> = outsideOpaqueStrings(tokens, ::arrays)

        private fun arrays(tokens: List<Token>): List<Token> {
            val indices = meaningful(tokens)
            val replaced = mutableMapOf<Int, Token?>()
            for (p in indices.indices) {
                if (tokens[indices[p]].type != "array" || typeAt(tokens, indices, p + 1) != "(") continue
                if (typeAt(tokens, indices, p - 1) in NOT_AFTER) continue
                val close = matchingClose(tokens, indices, p + 1) ?: continue
                replaced[indices[p]] = null
                replaced[indices[p + 1]] = Token("[", "[", TokenKind.OTHER)
                replaced[indices[close]] = Token("]", "]", TokenKind.OTHER)
            }
            if (replaced.isEmpty()) return tokens
            return tokens.mapIndexedNotNull { index, token -> if (index in replaced) replaced[index] else token }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** R6, R7: every integer and float literal written as its exact value, per kind. */
    object NumericLiterals : EquivalenceRuleImpl {
        override val rule = EquivalenceRule.PHP_NUMERIC_LITERALS

        private val INTEGERS = setOf("integer", "hex int", "oct int", "bin int")
        private val MAX = BigInteger.valueOf(Long.MAX_VALUE)

        override fun rewrite(tokens: List<Token>): List<Token> = outsideOpaqueStrings(tokens) { inner ->
            inner.map { token ->
                when (token.type) {
                    in INTEGERS -> integer(token.text)?.let { Token("integer", it, TokenKind.OTHER) } ?: token
                    "float" -> float(token.text)?.let { Token("float", it, TokenKind.OTHER) } ?: token
                    else -> token
                }
            }
        }

        /** The decimal value of an integer literal, or null when it does not parse or is above `PHP_INT_MAX`. */
        internal fun integer(text: String): String? {
            val plain = text.replace("_", "")
            val lower = plain.lowercase()
            val (radix, digits) = when {
                lower.startsWith("0x") -> 16 to plain.substring(2)
                lower.startsWith("0b") -> 2 to plain.substring(2)
                lower.startsWith("0o") -> 8 to plain.substring(2)
                plain.length > 1 && plain.startsWith("0") -> 8 to plain.substring(1)
                else -> 10 to plain
            }
            if (digits.isEmpty() || !digits.all { it.digitToIntOrNull(radix) != null }) return null
            val value = BigInteger(digits, radix)
            return if (value > MAX) null else value.toString()
        }

        /** The exact value of a float literal as canonical text, or null when it does not parse. */
        internal fun float(text: String): String? = runCatching { canonicalDecimal(BigDecimal(text.replace("_", ""))) }.getOrNull()
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** R4, R5: every single- and double-quoted string without interpolation written as the bytes it stands for. */
    object Strings : EquivalenceRuleImpl {
        override val rule = EquivalenceRule.PHP_STRING_QUOTES

        override fun rewrite(tokens: List<Token>): List<Token> = outsideOpaqueStrings(tokens, ::strings)

        private fun strings(tokens: List<Token>): List<Token> {
            val out = mutableListOf<Token>()
            var i = 0
            while (i < tokens.size) {
                val (canonical, length) = string(tokens, i)
                if (canonical != null) {
                    out += canonical
                    i += length
                } else {
                    out += tokens[i]
                    i++
                }
            }
            return out
        }

        /** The string starting at [i] as its canonical token and how many tokens it spans, or null to keep the text. */
        private fun string(tokens: List<Token>, i: Int): Pair<Token?, Int> {
            val left = tokens[i]
            val (single, bodyType, rightType) = when (left.type) {
                "left single quote" -> Triple(true, "single quoted string", "right single quote")
                "left double quote" -> Triple(false, "double quoted string", "right double quote")
                else -> return null to 1
            }
            val (body, length) = when {
                tokens.getOrNull(i + 1)?.type == rightType -> "" to 2
                tokens.getOrNull(i + 1)?.type == bodyType && tokens.getOrNull(i + 2)?.type == rightType -> tokens[i + 1].text to 3
                else -> return null to 1
            }
            val prefix = left.text.dropLast(1)
            if (prefix !in setOf("", "b", "B")) return null to 1
            if ('\r' in body) return null to 1
            val bytes = (if (single) single(body) else double(body)) ?: return null to 1
            val text = (if (prefix.isEmpty()) "" else "b") + "\"" + bytes.joinToString("") { encode(it.toInt() and 0xFF) } + "\""
            return Token(STRING, text, TokenKind.OTHER) to length
        }

        /** The bytes of a single-quoted string's [body]: only `\'` and `\\` are escapes. */
        internal fun single(body: String): ByteArray = buildString {
            var i = 0
            while (i < body.length) {
                val c = body[i]
                if (c == '\\' && i + 1 < body.length && (body[i + 1] == '\'' || body[i + 1] == '\\')) {
                    append(body[i + 1])
                    i += 2
                } else {
                    append(c)
                    i++
                }
            }
        }.toByteArray(Charsets.UTF_8)

        /** The bytes of a double-quoted string's [body], or null when an escape cannot be decoded exactly (R5). */
        internal fun double(body: String): ByteArray? {
            val out = ByteArrayOutputStream()
            fun text(s: String) = out.write(s.toByteArray(Charsets.UTF_8))
            var i = 0
            while (i < body.length) {
                val c = body[i]
                if (c != '\\' || i + 1 >= body.length) {
                    val cp = body.codePointAt(i)
                    text(String(Character.toChars(cp)))
                    i += Character.charCount(cp)
                    continue
                }
                val next = body[i + 1]
                val simple = when (next) {
                    'n' -> 10
                    't' -> 9
                    'r' -> 13
                    'v' -> 11
                    'e' -> 27
                    'f' -> 12
                    '\\' -> '\\'.code
                    '$' -> '$'.code
                    '"' -> '"'.code
                    else -> null
                }
                when {
                    simple != null -> {
                        out.write(simple)
                        i += 2
                    }
                    next in '0'..'7' -> {
                        val digits = body.substring(i + 1).take(3).takeWhile { it in '0'..'7' }
                        val value = digits.toInt(8)
                        if (value > 0xFF) return null
                        out.write(value)
                        i += 1 + digits.length
                    }
                    next == 'x' && i + 2 < body.length && isHexDigit(body[i + 2]) -> {
                        val digits = body.substring(i + 2).take(2).takeWhile(::isHexDigit)
                        out.write(digits.toInt(16))
                        i += 2 + digits.length
                    }
                    next == 'u' && i + 2 < body.length && body[i + 2] == '{' -> {
                        val close = body.indexOf('}', i + 3)
                        if (close < 0) return null
                        val digits = body.substring(i + 3, close)
                        if (digits.isEmpty() || digits.length > 8 || !digits.all(::isHexDigit)) return null
                        val code = digits.toLong(16)
                        if (code > 0x10FFFF || code in 0xD800..0xDFFF) return null
                        text(String(Character.toChars(code.toInt())))
                        i = close + 1
                    }
                    else -> {
                        // An unknown escape, `\x` without a digit and `\u` without `{` are a backslash and the character.
                        out.write('\\'.code)
                        i++
                    }
                }
            }
            return out.toByteArray()
        }

        private fun encode(byte: Int): String = when {
            byte == '"'.code -> "\\\""
            byte == '\\'.code -> "\\\\"
            byte in 0x20..0x7E -> byte.toChar().toString()
            else -> "\\x%02X".format(byte)
        }
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** R10, R11: a trailing comma removed where PHP allows it and it cannot be a destructuring's empty element. */
    object TrailingCommas : EquivalenceRuleImpl {
        override val rule = EquivalenceRule.PHP_TRAILING_COMMAS

        override fun rewrite(tokens: List<Token>): List<Token> = outsideOpaqueStrings(tokens) { inner ->
            removeTrailingCommas(
                inner,
                comma = COMMA,
                closes = CLOSES,
                // A comma after `,` or an opening bracket is an empty element of a destructuring, or appears in a
                // container's own tokens once its members are left out; it cannot be told from a separator (R11).
                notAfter = setOf(COMMA) + OPENS,
                layout = ::isLayout,
            ) { indices, _, close -> removable(inner, indices, close) }
        }

        private fun removable(tokens: List<Token>, indices: List<Int>, close: Int): Boolean {
            val open = matchingOpen(tokens, indices, close) ?: return false
            val openType = tokens[indices[open]].type
            return when (tokens[indices[close]].type) {
                // PHP 7.3 accepts a trailing comma in `isset(…)` and `unset(…)`, as in a call (R10).
                ")" -> openType == "(" &&
                    (isCallLike(tokens, indices, open) || typeAt(tokens, indices, open - 1) in setOf("isset keyword", "unset"))
                "]" -> openType == ATTRIBUTE || (openType == "[" && !isDestructuring(tokens, indices, open))
                "}" -> openType == "{" && (isMatchBody(tokens, indices, open) || typeAt(tokens, indices, open - 1) == NAMESPACE_SEPARATOR)
                else -> false
            }
        }

        /**
         * Whether the `[` at [open] is a destructuring: it, or the outermost of the `[` and `list(` pairs around it, is
         * followed by `=`, or lies in a `foreach (` header after its top-level `as`.
         */
        private fun isDestructuring(tokens: List<Token>, indices: List<Int>, open: Int): Boolean {
            var current = open
            var around = enclosingOpen(tokens, indices, current)
            while (around != null) {
                val type = tokens[indices[around]].type
                if (type == "(" && typeAt(tokens, indices, around - 1) == "list") return true
                if (type != "[") break
                current = around
                around = enclosingOpen(tokens, indices, current)
            }
            val close = matchingClose(tokens, indices, current) ?: return true
            if (typeAt(tokens, indices, close + 1) == ASSIGN) return true
            if (around != null && tokens[indices[around]].type == "(" && typeAt(tokens, indices, around - 1) == "foreach keyword") {
                var depth = 0
                for (p in around + 1 until current) {
                    when (tokens[indices[p]].type) {
                        in OPENS -> depth++
                        in CLOSES -> depth--
                        "as" -> if (depth == 0) return true
                    }
                }
            }
            return false
        }

        /** Whether the `{` at [open] opens a `match` body: `match (…) {`. */
        private fun isMatchBody(tokens: List<Token>, indices: List<Int>, open: Int): Boolean {
            if (typeAt(tokens, indices, open - 1) != ")") return false
            val paren = matchingOpen(tokens, indices, open - 1) ?: return false
            val before = indices.getOrNull(paren - 1)?.let { tokens[it] } ?: return false
            return before.type == IDENTIFIER && before.text.equals("match", ignoreCase = true)
        }
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** R12, R13: keywords and `true`, `false` and `null` written in lower case. */
    object KeywordCase : EquivalenceRuleImpl {
        override val rule = EquivalenceRule.PHP_KEYWORD_CASE

        private val WORD = Regex("[A-Za-z_][A-Za-z0-9_]*")
        private val CONSTANTS = setOf("true", "false", "null")
        private val KEEP_AFTER = setOf(
            NAMESPACE_SEPARATOR, SCOPE, ARROW, "function", "const", "case", "as", "insteadof",
            // A class-like name, even one the lexer gives a keyword type, such as `LIST` in `class LIST` (R13).
            "class", "interface keyword", "trait", "enum", "new", "extends", "implements", "instanceof",
        )

        /** Keywords that follow a class-like keyword without being a name, so they are still lowered (R12). */
        private val KEYWORDS_AFTER = mapOf(
            "new" to setOf("class", "static keyword"),
            "instanceof" to setOf("static keyword"),
            "class" to setOf("extends", "implements"),
        )
        private val KEEP_BEFORE = setOf(NAMESPACE_SEPARATOR, SCOPE, ASSIGN)

        override fun rewrite(tokens: List<Token>): List<Token> = outsideOpaqueStrings(tokens, ::lower)

        /** Names, whose type can match their text (a class named `Identifier`), are never keywords. */
        private val NOT_KEYWORDS = setOf(IDENTIFIER, VARIABLE)

        /** Whether [token] is a keyword: its type is its text in lower case, maybe followed by ` keyword`. */
        internal fun isKeyword(token: Token): Boolean {
            if (token.type in NOT_KEYWORDS || !WORD.matches(token.text)) return false
            val lower = token.text.lowercase()
            return token.type == lower || token.type == "$lower keyword"
        }

        private fun lower(tokens: List<Token>): List<Token> {
            val indices = meaningful(tokens)
            var out: MutableList<Token>? = null
            for (p in indices.indices) {
                val token = tokens[indices[p]]
                val constant = token.type == IDENTIFIER && token.text.lowercase() in CONSTANTS
                if (!constant && !isKeyword(token)) continue
                val lower = token.text.lowercase()
                if (token.text == lower) continue
                val previous = typeAt(tokens, indices, p - 1)
                val next = typeAt(tokens, indices, p + 1)
                val keywordAfter = KEYWORDS_AFTER[previous]?.contains(token.type) == true
                if ((previous in KEEP_AFTER && !keywordAfter) || next in KEEP_BEFORE) continue
                if (indices.getOrNull(p - 1)?.let { tokens[it].text } == "&" && typeAt(tokens, indices, p - 2) in setOf("function", "fn")) continue
                if ((previous == "(" || previous == COMMA) && next == COLON) continue // a named argument
                if (constant && next == "(") continue
                if (out == null) out = tokens.toMutableList()
                out[indices[p]] = token.copy(text = lower)
            }
            return out ?: tokens
        }
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** R14, R15: parentheses around a whole expression removed where they cannot change how it is grouped. */
    object RedundantParentheses : EquivalenceRuleImpl {
        override val rule = EquivalenceRule.PHP_REDUNDANT_PARENTHESES

        internal val COMPOUND_ASSIGNMENTS = setOf(
            "plus assign", "minus assign", "multiply assign", "division assign", "concatenation assign",
            "division remainder assign", "exponentiation assign", "coalesce assign", "bit and assign", "bit or assign",
            "bit xor assign", "shift left assign", "shift right assign",
        )

        /** Marks an `assign` whose text is not `=`, such as `= &`, so `$a = &(…)` matches no row. */
        private const val REFERENCE_ASSIGN = "PHP_REFERENCE_ASSIGN"

        /** Marks `return` and `yield` in tokens with a by-reference function, which return `($a)` as a value. */
        private const val BY_REFERENCE_RETURN = "PHP_BY_REFERENCE_RETURN"

        /** Marks the `(` of a whole argument that is only a variable, which a by-reference parameter tells apart. */
        private const val VARIABLE_ARGUMENT = "PHP_VARIABLE_ARGUMENT("

        private val VARIABLE_PARTS = setOf(VARIABLE, IDENTIFIER, SCOPE, ARROW, "$")

        private val scan = ParenthesesScan(
            lpar = "(",
            rpar = ")",
            lbracket = "[",
            opens = OPENS + VARIABLE_ARGUMENT,
            closes = CLOSES,
            excludedTopLevel = setOf(COMMA, "hash", "ternary", "coalesce", "and keyword", "or keyword", "xor keyword", "yield"),
            excludedAnywhere = emptySet(),
            statementEnds = setOf(SEMICOLON, "php closing tag"),
            startsStatement = { false },
            allowedAfter = { before ->
                when (before) {
                    ASSIGN, in COMPOUND_ASSIGNMENTS -> setOf(STATEMENT_END, COMMA, ")")
                    "return", "print", "yield", "throw" -> setOf(STATEMENT_END)
                    "echo" -> setOf(STATEMENT_END, COMMA)
                    // A pair directly inside a variable argument's pair can go: the outer pair stays (R15).
                    "(", "[", COMMA, VARIABLE_ARGUMENT -> setOf(COMMA, ")", "]")
                    else -> null
                }
            },
            needsArgumentList = { before -> before == COMMA },
            layout = ::isLayout,
        )

        override fun rewrite(tokens: List<Token>): List<Token> = outsideOpaqueStrings(tokens) { inner ->
            val marked = mark(inner)
            scan.rewrite(marked.first).map { token -> marked.second[token.type]?.let { token.copy(type = it) } ?: token }
        }

        /** [tokens] with the tokens of R15 that the table must not read marked, and the types to restore. */
        private fun mark(tokens: List<Token>): Pair<List<Token>, Map<String, String>> {
            val indices = meaningful(tokens)
            val out = tokens.toMutableList()
            val restore = mutableMapOf<String, String>()
            fun markAs(index: Int, type: String) {
                restore[type] = tokens[index].type
                out[index] = tokens[index].copy(type = type)
            }
            val byReference = indices.indices.any { p ->
                tokens[indices[p]].type in setOf("function", "fn") && indices.getOrNull(p + 1)?.let { tokens[it].text } == "&"
            }
            for ((p, index) in indices.withIndex()) {
                val token = tokens[index]
                when {
                    token.type == ASSIGN && token.text != "=" -> markAs(index, REFERENCE_ASSIGN)
                    byReference && token.type == "return" -> markAs(index, "$BY_REFERENCE_RETURN return")
                    byReference && token.type == "yield" -> markAs(index, "$BY_REFERENCE_RETURN yield")
                    token.type == "(" && isVariableArgument(tokens, indices, p) -> markAs(index, VARIABLE_ARGUMENT)
                }
            }
            return out to restore
        }

        /** Whether the `(` at [open] holds only a variable and is a whole argument of a call. */
        private fun isVariableArgument(tokens: List<Token>, indices: List<Int>, open: Int): Boolean {
            val before = typeAt(tokens, indices, open - 1)
            if (before != "(" && before != COMMA) return false
            val close = matchingClose(tokens, indices, open) ?: return false
            if (typeAt(tokens, indices, close + 1) !in setOf(COMMA, ")")) return false
            val around = enclosingOpen(tokens, indices, open) ?: return false
            if (tokens[indices[around]].type != "(" || !isCallLike(tokens, indices, around, withArray = false)) return false
            // `((($a)))` is a variable too: look inside pairs that wrap the whole content.
            var from = open + 1
            var until = close
            while (from < until && tokens[indices[from]].type == "(" && matchingClose(tokens, indices, from) == until - 1) {
                from++
                until--
            }
            if (from >= until) return false
            val first = tokens[indices[from]]
            val startsVariable = first.type == VARIABLE || first.type == "$" ||
                (first.type == IDENTIFIER && typeAt(tokens, indices, from + 1) == SCOPE)
            if (!startsVariable) return false
            var depth = 0
            for (p in from until until) {
                val type = tokens[indices[p]].type
                when {
                    type == "[" || type == "{" -> depth++
                    type == "]" || type == "}" -> depth--
                    depth == 0 && type !in VARIABLE_PARTS -> return false
                }
            }
            return true
        }
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** R16 to R18: the `use` imports of one file region or namespace body, and the items of each group, as a set. */
    object UseOrder : EquivalenceRuleImpl {
        override val rule = EquivalenceRule.PHP_USE_ORDER

        private val SPACE = Token("some whitespace", " ", TokenKind.WHITESPACE)
        private val LINE = Token("some whitespace", "\n", TokenKind.WHITESPACE)
        private val STARTS_AFTER = setOf(SEMICOLON, "}", "{", "php opening tag")

        override fun rewrite(tokens: List<Token>): List<Token> = outsideOpaqueStrings(tokens, ::sortScopes)

        private fun sortScopes(tokens: List<Token>): List<Token> {
            val replacements = mutableListOf<Triple<Int, Int, List<Token>>>()
            for ((from, until) in scopes(tokens)) replacements += sortedRuns(tokens, from, until)
            if (replacements.isEmpty()) return tokens
            val out = mutableListOf<Token>()
            var i = 0
            for ((start, end, rebuilt) in replacements.sortedBy { it.first }) {
                out += tokens.subList(i, start)
                out += rebuilt
                i = end + 1
            }
            out += tokens.subList(i, tokens.size)
            return out
        }

        /**
         * The scopes in [tokens], as index ranges `[from, until)`: the whole list (the file region, or a namespace's own
         * tokens) and the body of every `namespace Name {` and `namespace {` at its top level.
         */
        private fun scopes(tokens: List<Token>): List<Pair<Int, Int>> {
            val indices = meaningful(tokens)
            val scopes = mutableListOf(0 to tokens.size)
            var depth = 0
            for (p in indices.indices) {
                val type = tokens[indices[p]].type
                if (type == "{" && depth == 0 && isNamespaceBody(tokens, indices, p)) {
                    matchingClose(tokens, indices, p)?.let { scopes += indices[p] + 1 to indices[it] }
                }
                when (type) {
                    in OPENS -> depth++
                    in CLOSES -> depth--
                }
            }
            return scopes
        }

        /** Whether the `{` at [open] follows `namespace` and a name, or `namespace` alone. */
        private fun isNamespaceBody(tokens: List<Token>, indices: List<Int>, open: Int): Boolean {
            var p = open - 1
            while (p >= 0 && typeAt(tokens, indices, p) in setOf(IDENTIFIER, NAMESPACE_SEPARATOR)) p--
            return typeAt(tokens, indices, p) == "namespace"
        }

        /**
         * The runs of `use` imports at the top level of the scope `[from, until)` that only whitespace separates, each
         * sorted, as replacements of their index range. An import with a comment before or inside it, or anything else
         * between, ends a run and stays where it is.
         */
        private fun sortedRuns(tokens: List<Token>, from: Int, until: Int): List<Triple<Int, Int, List<Token>>> {
            val result = mutableListOf<Triple<Int, Int, List<Token>>>()
            val run = mutableListOf<Pair<Int, Int>>() // index ranges, inclusive, of the imports of the run
            fun flush() {
                if (run.size >= 2 || run.any { (s, e) -> hasGroup(tokens, s, e) }) {
                    val items = run.map { (s, e) -> canonical(tokens.subList(s, e + 1).filter { !isLayout(it) }) }
                    val sorted = items.sortedBy { key(it) }
                    val rebuilt = sorted.flatMapIndexed { n, item -> (if (n > 0) listOf(LINE) else emptyList()) + spaced(item) }
                    result += Triple(run.first().first, run.last().second, rebuilt)
                }
                run.clear()
            }
            var i = from
            var depth = 0
            var previous: Token? = null // the previous non-whitespace token at this scope's top level, comments included
            while (i < until) {
                val token = tokens[i]
                if (depth == 0 && token.kind != TokenKind.WHITESPACE) {
                    val end = useImport(tokens, i, until)
                    val startsItem = previous == null || previous.type in STARTS_AFTER
                    if (end != null && startsItem) {
                        run += i to end
                        previous = tokens[end]
                        i = end + 1
                        continue
                    }
                    flush()
                }
                when (token.type) {
                    in OPENS -> depth++
                    in CLOSES -> depth--
                }
                if (token.kind != TokenKind.WHITESPACE) previous = token
                i++
            }
            flush()
            return result
        }

        /** The index of the `;` of a `use` import starting at [i], or null when none starts there or it has a comment inside. */
        private fun useImport(tokens: List<Token>, i: Int, until: Int): Int? {
            if (tokens[i].type != "use") return null
            var depth = 0
            for (q in i + 1 until until) {
                val token = tokens[q]
                when {
                    token.kind == TokenKind.COMMENT || token.type.startsWith(OPAQUE) -> return null
                    token.type == "{" -> depth++
                    token.type == "}" -> if (--depth < 0) return null
                    token.type == SEMICOLON && depth == 0 -> return q
                    token.type in setOf("(", ")", "[", "]", "php closing tag") -> return null
                }
            }
            return null
        }

        private fun hasGroup(tokens: List<Token>, start: Int, end: Int) = (start..end).any { tokens[it].type == "{" }

        /** An import's meaningful tokens with its group's items sorted. */
        private fun canonical(item: List<Token>): List<Token> {
            val open = item.indexOfFirst { it.type == "{" }
            if (open < 0) return item
            val close = closeOf(item, open)
            return item.subList(0, open) + sortedGroup(item.subList(open, close + 1)) + item.subList(close + 1, item.size)
        }

        /** A group `{ B, function c, const D as E, }` with its items sorted; a trailing comma stays last. */
        private fun sortedGroup(group: List<Token>): List<Token> {
            val inner = group.subList(1, group.size - 1)
            val elements = mutableListOf<List<Token>>()
            var current = mutableListOf<Token>()
            for (token in inner) {
                if (token.type == COMMA) {
                    elements += current
                    current = mutableListOf()
                } else {
                    current += token
                }
            }
            val trailingComma = current.isEmpty() && elements.isNotEmpty()
            if (!trailingComma) elements += current
            val sorted = elements.sortedBy { key(it) }
            val comma = inner.firstOrNull { it.type == COMMA }
            return buildList {
                add(group.first())
                sorted.forEachIndexed { n, element ->
                    if (n > 0) add(comma!!)
                    addAll(element)
                }
                if (trailingComma) add(comma!!)
                add(group.last())
            }
        }

        private fun closeOf(tokens: List<Token>, open: Int): Int {
            var depth = 0
            for (i in open until tokens.size) {
                when (tokens[i].type) {
                    "{" -> depth++
                    "}" -> if (--depth == 0) return i
                }
            }
            return tokens.lastIndex
        }

        private fun key(tokens: List<Token>) = tokens.joinToString(" ") { it.text }

        private fun spaced(tokens: List<Token>): List<Token> = tokens.flatMapIndexed { n, token -> if (n > 0) listOf(SPACE, token) else listOf(token) }
    }
}
