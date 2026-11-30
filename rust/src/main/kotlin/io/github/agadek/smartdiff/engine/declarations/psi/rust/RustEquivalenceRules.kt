package io.github.agadek.smartdiff.engine.declarations.psi.rust

import io.github.agadek.smartdiff.engine.api.EquivalenceRule
import io.github.agadek.smartdiff.engine.declarations.model.EquivalenceRuleImpl
import io.github.agadek.smartdiff.engine.declarations.model.Token
import io.github.agadek.smartdiff.engine.declarations.model.TokenKind
import io.github.agadek.smartdiff.engine.declarations.psi.ParenthesesScan
import io.github.agadek.smartdiff.engine.declarations.psi.ParenthesesScan.Companion.STATEMENT_END
import io.github.agadek.smartdiff.engine.declarations.psi.canonicalDecimal
import io.github.agadek.smartdiff.engine.declarations.psi.isHexDigit
import io.github.agadek.smartdiff.engine.declarations.psi.isLayoutToken
import io.github.agadek.smartdiff.engine.declarations.psi.printableInLiteral
import io.github.agadek.smartdiff.engine.declarations.psi.removeTrailingCommas
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.math.BigInteger

/**
 * Rust's equivalence rules (declarations/12 R4 to R14), on the Rust lexer's token types as [Token.type] records them
 * (`INTEGER_LITERAL`, `identifier`, `(` and the like). They match token types by name only and use no Rust plugin
 * class. No rule changes a token inside a macro invocation's delimiters or an attribute (R3): each rule sees such a
 * token tree as one opaque token. [ALL] is in the fixed order the classifier applies them: parentheses, trailing commas,
 * numeric literals, strings, `use` order.
 */
object RustEquivalenceRules {

    // Declared before [ALL], whose rules read them while they are initialized.
    private val OPENS = setOf("(", "[", "{")
    private val CLOSES = setOf(")", "]", "}")

    val ALL: List<EquivalenceRuleImpl> = listOf(RedundantParentheses, TrailingCommas, NumericLiterals, StringLiterals, UseOrder)

    internal const val INTEGER = "INTEGER_LITERAL"

    /** Not a lexer type: the Rust lexer gives `1.0` as `1`, `.`, `0`, and the numeric rule writes a float as one token. */
    internal const val FLOAT = "FLOAT_LITERAL"
    internal const val IDENTIFIER = "identifier"
    internal const val LIFETIME = "QUOTE_IDENTIFIER"
    private const val TOKEN_TREE = "RUST_TOKEN_TREE#"

    /** Whether [token] is layout: whitespace, a comment, or whitespace the provider kept significant (languages/05 R14). */
    internal fun isLayout(token: Token): Boolean = isLayoutToken(token) || (token.text.isNotEmpty() && token.text.isBlank())

    // ---------------------------------------------------------------------------------------------------------------
    // R3: macro invocations and attributes are opaque.

    /**
     * Runs [rule] on [tokens] with every macro invocation's delimited arguments and every attribute collapsed into one
     * opaque token, then expands them back unchanged (R3).
     */
    internal fun outsideTokenTrees(tokens: List<Token>, rule: (List<Token>) -> List<Token>): List<Token> {
        val groups = tokenTrees(tokens)
        if (groups.isEmpty()) return rule(tokens)
        val trees = mutableListOf<List<Token>>()
        val collapsed = mutableListOf<Token>()
        var i = 0
        for ((start, end) in groups) {
            collapsed += tokens.subList(i, start)
            val tree = tokens.subList(start, end + 1)
            collapsed += Token(TOKEN_TREE + trees.size, tree.joinToString("") { it.text }, TokenKind.OTHER)
            trees += tree
            i = end + 1
        }
        collapsed += tokens.subList(i, tokens.size)
        return rule(collapsed).flatMap { token ->
            if (token.type.startsWith(TOKEN_TREE)) trees[token.type.removePrefix(TOKEN_TREE).toInt()] else listOf(token)
        }
    }

    /** Whether [token] is an opaque macro argument or attribute token tree made by [outsideTokenTrees]. */
    internal fun isTokenTree(token: Token): Boolean = token.type.startsWith(TOKEN_TREE)

    /**
     * The index ranges, inclusive, of the token trees that no rule may change: `#[ … ]` and `#![ … ]` from the `#`, a
     * macro invocation's delimited arguments after `name!` (and after `macro_rules! name`), and everything after
     * `macro name` (R3). A group that is not closed in [tokens] runs to their end.
     */
    private fun tokenTrees(tokens: List<Token>): List<Pair<Int, Int>> {
        val indices = tokens.indices.filter { !isLayout(tokens[it]) }
        val groups = mutableListOf<Pair<Int, Int>>()
        var p = 0
        while (p < indices.size) {
            val type = tokens[indices[p]].type
            fun at(offset: Int) = indices.getOrNull(p + offset)?.let { tokens[it] }
            val start: Int? = when {
                type == "#" && at(1)?.type == "[" -> p
                type == "#" && at(1)?.type == "!" && at(2)?.type == "[" -> p
                type == IDENTIFIER && at(1)?.type == "!" && at(2)?.type in OPENS -> p + 2
                type == IDENTIFIER && at(1)?.type == "!" && at(2)?.type == IDENTIFIER && at(3)?.type in OPENS -> p + 3
                tokens[indices[p]].text == "macro" && at(1)?.type == IDENTIFIER && at(2)?.type in OPENS -> {
                    groups += indices[p + 2] to tokens.lastIndex
                    return groups
                }
                else -> null
            }
            if (start == null) {
                p++
                continue
            }
            val open = (start until indices.size).first { tokens[indices[it]].type in OPENS }
            val close = matchingClose(tokens, indices, open)
            if (close == null) {
                groups += indices[start] to tokens.lastIndex
                return groups
            }
            groups += indices[start] to indices[close]
            p = close + 1
        }
        return groups
    }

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

    // ---------------------------------------------------------------------------------------------------------------

    /** R4, R5: every integer and float literal written as its exact value and its suffix, per kind. */
    object NumericLiterals : EquivalenceRuleImpl {
        override val rule = EquivalenceRule.RUST_NUMERIC_LITERALS

        private val INTEGER_SUFFIXES = setOf("u8", "u16", "u32", "u64", "u128", "usize", "i8", "i16", "i32", "i64", "i128", "isize")
        private val FLOAT_SUFFIXES = setOf("f32", "f64")

        override fun rewrite(tokens: List<Token>): List<Token> = outsideTokenTrees(tokens, ::literals)

        private fun literals(tokens: List<Token>): List<Token> {
            val out = mutableListOf<Token>()
            var i = 0
            var previousMeaningful: Token? = null
            while (i < tokens.size) {
                val token = tokens[i]
                // A literal after `.` is a tuple index, as in `x.0.1`, and keeps its text.
                if (token.type == INTEGER && previousMeaningful?.type != ".") {
                    val (canonical, length) = literal(tokens, i)
                    if (canonical != null) {
                        out += canonical
                        previousMeaningful = canonical
                        i += length
                        continue
                    }
                }
                out += token
                if (!isLayout(token)) previousMeaningful = token
                i++
            }
            return out
        }

        /**
         * The literal starting at the integer token at [i]: `1`, `1e3`, or the float the lexer splits into `1`, `.` and
         * `0f64`, or `2` and `.`. Returns its canonical token, or null to keep the text, and how many tokens it spans.
         */
        private fun literal(tokens: List<Token>, i: Int): Pair<Token?, Int> {
            val first = tokens[i].text
            if (tokens.getOrNull(i + 1)?.type != ".") return integerOrExponent(first) to 1
            val after = tokens.getOrNull(i + 2)
            return when {
                after?.type == INTEGER -> float(first, after.text)?.let { it to 3 } ?: (null to 1)
                // `2.` is a float unless a name, `_` or another `.` follows (`1.max(2)` is a method call).
                after == null || isLayout(after) || after.type !in AFTER_DOT_NOT_FLOAT -> float(first, "")?.let { it to 2 } ?: (null to 1)
                else -> integerOrExponent(first) to 1
            }
        }

        private val AFTER_DOT_NOT_FLOAT = setOf(IDENTIFIER, "_", ".", "..", "...", "..=")

        /** An integer literal, or a float written without a dot (`1e3`, `1f32`), as its canonical token. */
        internal fun integerOrExponent(text: String): Token? {
            val lower = text.take(2).lowercase()
            if (lower == "0x" || lower == "0o" || lower == "0b") {
                val radix = when (lower) { "0x" -> 16; "0o" -> 8; else -> 2 }
                val rest = text.substring(2)
                val digitsEnd = rest.indexOfFirst { !(isHexDigit(it) || it == '_') }.let { if (it < 0) rest.length else it }
                // In a binary or octal literal, the digits end at the first letter; in a hexadecimal one, `f` is a digit.
                val end = if (radix == 16) digitsEnd else rest.indexOfFirst { !(it.isDigit() || it == '_') }.let { if (it < 0) rest.length else it }
                val digits = rest.substring(0, end).replace("_", "")
                val suffix = rest.substring(end)
                if (digits.isEmpty() || !digits.all { it.digitToIntOrNull(radix) != null }) return null
                if (suffix.isNotEmpty() && suffix !in INTEGER_SUFFIXES) return null
                return Token(INTEGER, BigInteger(digits, radix).toString() + suffix, TokenKind.OTHER)
            }
            val match = DECIMAL.matchEntire(text) ?: return null
            val digits = match.groupValues[1].replace("_", "")
            val exponent = match.groupValues[2]
            val suffix = match.groupValues[3]
            if (digits.isEmpty()) return null
            return when {
                exponent.isNotEmpty() -> floatToken(digits, "", exponent, suffix)
                suffix in FLOAT_SUFFIXES -> floatToken(digits, "", "", suffix)
                suffix.isEmpty() || suffix in INTEGER_SUFFIXES -> Token(INTEGER, BigInteger(digits).toString() + suffix, TokenKind.OTHER)
                else -> null
            }
        }

        /** A float written with a dot: [whole] before it and [fraction] (digits, exponent, suffix) after, maybe empty. */
        internal fun float(whole: String, fraction: String): Token? {
            if (whole.isEmpty() || !whole.all { it.isDigit() || it == '_' } || !whole[0].isDigit()) return null
            if (fraction.isEmpty()) return floatToken(whole.replace("_", ""), "", "", "")
            val match = DECIMAL.matchEntire(fraction) ?: return null
            if (match.groupValues[3].isNotEmpty() && match.groupValues[3] !in FLOAT_SUFFIXES) return null
            return floatToken(whole.replace("_", ""), match.groupValues[1].replace("_", ""), match.groupValues[2], match.groupValues[3])
        }

        private fun floatToken(whole: String, fraction: String, exponent: String, suffix: String): Token? = runCatching {
            if (suffix.isNotEmpty() && suffix !in FLOAT_SUFFIXES) return@runCatching null
            val e = exponent.drop(1).replace("_", "")
            if (exponent.isNotEmpty() && (e.isEmpty() || e == "+" || e == "-")) return@runCatching null
            val value = BigDecimal(whole + (if (fraction.isEmpty()) "" else ".$fraction") + (if (e.isEmpty()) "" else "e$e"))
            Token(FLOAT, canonicalDecimal(value) + suffix, TokenKind.OTHER)
        }.getOrNull()

        /** Decimal digits with underscores, an optional exponent, and an optional suffix. */
        private val DECIMAL = Regex("([0-9][0-9_]*)([eE][+-]?[0-9_]*[0-9][0-9_]*)?([a-zA-Z][a-zA-Z0-9_]*)?")
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** R6, R7: every string, byte string, C string, character and byte literal written as what it stands for. */
    object StringLiterals : EquivalenceRuleImpl {
        override val rule = EquivalenceRule.RUST_STRING_LITERALS

        override fun rewrite(tokens: List<Token>): List<Token> = outsideTokenTrees(tokens) { inner ->
            inner.map { token -> canonical(token) ?: token }
        }

        internal fun canonical(token: Token): Token? = when (token.type) {
            "STRING_LITERAL" -> quoted(token.text, "", '"')?.let { decode(it, Mode.STRING) }?.let { stringToken(it) }
            "RAW_STRING_LITERAL" -> raw(token.text, "r")?.let { stringToken(it) }
            "CHAR_LITERAL" -> quoted(token.text, "", '\'')?.let { decode(it, Mode.CHAR) }
                ?.takeIf { it.codePointCount(0, it.length) == 1 }?.let { Token("CHAR_LITERAL", "'${encode(it, '\'')}'", TokenKind.OTHER) }
            "BYTE_STRING_LITERAL" -> quoted(token.text, "b", '"')?.let { decodeBytes(it, Mode.BYTES) }?.let { bytesToken("BYTE_STRING_LITERAL", "b", it) }
            "RAW_BYTE_STRING_LITERAL" -> raw(token.text, "br")?.takeIf { s -> s.all { it.code < 0x80 } }
                ?.let { bytesToken("BYTE_STRING_LITERAL", "b", it.toByteArray(Charsets.US_ASCII)) }
            "BYTE_LITERAL" -> quoted(token.text, "b", '\'')?.let { decodeBytes(it, Mode.BYTE) }?.takeIf { it.size == 1 }
                ?.let { Token("BYTE_LITERAL", "b'${encodeByte(it[0].toInt() and 0xFF, '\'')}'", TokenKind.OTHER) }
            "CSTRING_LITERAL" -> quoted(token.text, "c", '"')?.let { decodeBytes(it, Mode.C_STRING) }?.let { bytesToken("CSTRING_LITERAL", "c", it) }
            "RAW_CSTRING_LITERAL" -> raw(token.text, "cr")?.takeIf { '\u0000' !in it }
                ?.let { bytesToken("CSTRING_LITERAL", "c", it.toByteArray(Charsets.UTF_8)) }
            else -> null
        }

        private enum class Mode { STRING, CHAR, BYTES, BYTE, C_STRING }

        /** The body of `prefix` + quote … quote, or null when the token has another shape or a suffix. */
        private fun quoted(text: String, prefix: String, quote: Char): String? {
            if (!text.startsWith(prefix + quote) || text.length < prefix.length + 2 || text.last() != quote) return null
            val body = text.substring(prefix.length + 1, text.length - 1)
            return if ('\r' in body) null else body
        }

        /** The body of a raw literal `prefix` + `#`… + `"` … `"` + `#`…, or null. */
        private fun raw(text: String, prefix: String): String? {
            if (!text.startsWith(prefix)) return null
            val hashes = text.substring(prefix.length).takeWhile { it == '#' }.length
            val open = prefix.length + hashes
            val closing = "\"" + "#".repeat(hashes)
            if (text.length < open + 1 + closing.length || text[open] != '"' || !text.endsWith(closing)) return null
            val body = text.substring(open + 1, text.length - closing.length)
            return if ('\r' in body) null else body
        }

        /** The characters a string or character literal's [body] stands for, or null when it keeps its text. */
        private fun decode(body: String, mode: Mode): String? {
            val out = StringBuilder()
            var i = 0
            while (i < body.length) {
                val c = body[i]
                if (c != '\\') {
                    out.append(c)
                    i++
                    continue
                }
                val (value, length) = escape(body, i, mode) ?: return null
                out.appendCodePoint(value)
                i += length
            }
            return out.toString()
        }

        /** The bytes a byte string, byte or C string literal's [body] stands for, or null when it keeps its text. */
        private fun decodeBytes(body: String, mode: Mode): ByteArray? {
            val out = ByteArrayOutputStream()
            var i = 0
            while (i < body.length) {
                val c = body[i]
                if (c != '\\') {
                    if (mode != Mode.C_STRING && c.code >= 0x80) return null // a byte literal is ASCII
                    if (c == '\u0000') return null
                    val cp = body.codePointAt(i)
                    out.write(String(Character.toChars(cp)).toByteArray(Charsets.UTF_8))
                    i += Character.charCount(cp)
                    continue
                }
                val (value, length) = escape(body, i, mode) ?: return null
                if (body[i + 1] == 'u') out.write(String(Character.toChars(value)).toByteArray(Charsets.UTF_8)) else out.write(value)
                i += length
            }
            val bytes = out.toByteArray()
            return if (mode == Mode.C_STRING && bytes.any { it.toInt() == 0 }) null else bytes
        }

        /**
         * The escape at [i] in [body]: its value (a code point, or a byte for `\x` outside strings and characters) and
         * its length, or null for an escape that keeps the text: a line continuation, an unknown escape, `\x` above
         * `7F` in a string or character, `\u` in a byte literal, a surrogate or a code point above `10FFFF`.
         */
        private fun escape(body: String, i: Int, mode: Mode): Pair<Int, Int>? {
            if (i + 1 >= body.length) return null
            val simple = when (body[i + 1]) {
                'n' -> 10
                'r' -> 13
                't' -> 9
                '\\' -> '\\'.code
                '0' -> 0
                '\'' -> '\''.code
                '"' -> '"'.code
                else -> null
            }
            if (simple != null) return simple to 2
            return when (body[i + 1]) {
                'x' -> {
                    if (i + 4 > body.length) return null
                    val hex = body.substring(i + 2, i + 4)
                    if (!hex.all(::isHexDigit)) return null
                    val value = hex.toInt(16)
                    if ((mode == Mode.STRING || mode == Mode.CHAR) && value > 0x7F) null else value to 4
                }
                'u' -> {
                    if (mode == Mode.BYTES || mode == Mode.BYTE) return null
                    if (i + 2 >= body.length || body[i + 2] != '{') return null
                    val close = body.indexOf('}', i + 3)
                    if (close < 0) return null
                    val digits = body.substring(i + 3, close)
                    if (digits.isEmpty() || digits[0] == '_' || !digits.all { isHexDigit(it) || it == '_' }) return null
                    val hex = digits.replace("_", "")
                    if (hex.length > 6) return null
                    val code = hex.toInt(16)
                    if (code > 0x10FFFF || code in 0xD800..0xDFFF) null else code to close + 1 - i
                }
                else -> null // a line continuation (`\` before a line break) or an unknown escape
            }
        }

        private fun stringToken(value: String) = Token("STRING_LITERAL", "\"${encode(value, '"')}\"", TokenKind.OTHER)

        private fun bytesToken(type: String, prefix: String, bytes: ByteArray) =
            Token(type, prefix + "\"" + bytes.joinToString("") { encodeByte(it.toInt() and 0xFF, '"') } + "\"", TokenKind.OTHER)

        /** [value] as canonical literal text, [quote] and `\` escaped, every non-printable character as `\u{…}`. */
        private fun encode(value: String, quote: Char): String = buildString {
            var i = 0
            while (i < value.length) {
                val cp = value.codePointAt(i)
                when {
                    cp == quote.code -> append('\\').append(quote)
                    cp == '\\'.code -> append("\\\\")
                    Character.charCount(cp) == 1 && printableInLiteral(cp.toChar()) -> append(cp.toChar())
                    else -> append("\\u{%X}".format(cp))
                }
                i += Character.charCount(cp)
            }
        }

        private fun encodeByte(v: Int, quote: Char): String = when {
            v == quote.code -> "\\$quote"
            v == '\\'.code -> "\\\\"
            v in 0x20..0x7E -> v.toChar().toString()
            else -> "\\x%02X".format(v)
        }
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** R8, R9: a trailing comma removed where it cannot make a one-element tuple. */
    object TrailingCommas : EquivalenceRuleImpl {
        override val rule = EquivalenceRule.RUST_TRAILING_COMMAS

        override fun rewrite(tokens: List<Token>): List<Token> = outsideTokenTrees(tokens) { inner ->
            removeTrailingCommas(
                inner,
                comma = ",",
                closes = CLOSES,
                // A comma after `,` or an open bracket only appears in a container's own tokens, between fields or
                // variants that are declarations of their own; there it cannot be told from a separator (R9).
                notAfter = setOf(",", "(", "[", "{"),
                layout = ::isLayout,
            ) { indices, comma, close -> removable(inner, indices, comma, close) }
        }

        /** Whether the comma at [comma] before the bracket at [close] among [indices] cannot make a tuple. */
        private fun removable(tokens: List<Token>, indices: List<Int>, comma: Int, close: Int): Boolean {
            if (tokens[indices[close]].type != ")") return true
            val open = matchingOpen(tokens, indices, close) ?: return false
            return isCallLike(tokens, indices, open) || topLevelCommas(tokens, indices, open, close) >= 2
        }

        /**
         * Whether the `(` at [open] opens a call's arguments, a `fn`'s parameters, or a tuple struct's or variant's
         * fields: after a name, after `)` or `]` (a call of a call or an index), or after `>` that closes a turbofish
         * (`::<…>`) or the generics of `fn name<…>` or `struct Name<…>`. Anything else is a tuple or parentheses.
         */
        internal fun isCallLike(tokens: List<Token>, indices: List<Int>, open: Int): Boolean {
            val before = indices.getOrNull(open - 1)?.let { tokens[it] } ?: return false
            return when (before.type) {
                IDENTIFIER, ")", "]" -> true
                ">" -> {
                    val lt = matchingAngle(tokens, indices, open - 1) ?: return false
                    val beforeLt = indices.getOrNull(lt - 1)?.let { tokens[it] } ?: return false
                    if (beforeLt.type == "::") return true
                    val keyword = indices.getOrNull(lt - 2)?.let { tokens[it].type }
                    beforeLt.type == IDENTIFIER && (keyword == "fn" || keyword == "struct")
                }
                else -> false
            }
        }

        /** The position of the `<` that the `>` at [gt] closes, counting angles only, or null before `;`, `{` or `}`. */
        private fun matchingAngle(tokens: List<Token>, indices: List<Int>, gt: Int): Int? {
            var depth = 0
            for (p in gt downTo 0) {
                when (tokens[indices[p]].type) {
                    ">" -> depth++
                    "<" -> if (--depth == 0) return p
                    ";", "{", "}" -> return null
                }
            }
            return null
        }

        private fun topLevelCommas(tokens: List<Token>, indices: List<Int>, open: Int, close: Int): Int {
            var depth = 0
            var commas = 0
            for (p in open + 1 until close) {
                when (tokens[indices[p]].type) {
                    in OPENS -> depth++
                    in CLOSES -> depth--
                    "," -> if (depth == 0) commas++
                }
            }
            return commas
        }
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** R10, R11: parentheses around a whole expression removed where they cannot change how it is grouped. */
    object RedundantParentheses : EquivalenceRuleImpl {
        override val rule = EquivalenceRule.RUST_REDUNDANT_PARENTHESES

        /** The lexer gives `>>=` and `<<=` as `>`, `>`, `=`; the other compound assignments are one token each. */
        internal val ASSIGNMENTS = setOf("=", "+=", "-=", "*=", "/=", "%=", "^=", "&=", "|=")

        /** Marks the `=` of `<=` and `>=`, which the lexer splits, so the table does not read it as an assignment. */
        private const val COMPARISON_EQ = "RUST_COMPARISON_EQ"

        /** Marks a label after `break`, so `break 'a (x)` has its own row and `&'a (dyn T + Send)` none. */
        private const val BREAK_LABEL = "RUST_BREAK_LABEL"

        /** Marks a `<` after `as Type`, which needs the parentheses: `(a as u8 < b)` reads `<` as generics without them. */
        private const val CAST_LT = "RUST_CAST_LT"

        private val scan = ParenthesesScan(
            lpar = "(",
            rpar = ")",
            lbracket = "[",
            opens = OPENS,
            closes = CLOSES,
            excludedTopLevel = setOf(","),
            excludedAnywhere = setOf("{", CAST_LT),
            statementEnds = setOf(";", "}"),
            startsStatement = { false },
            allowedAfter = { before ->
                when (before) {
                    in ASSIGNMENTS -> setOf(STATEMENT_END, ",", ")")
                    "return", "break", BREAK_LABEL -> setOf(STATEMENT_END, ",")
                    "if", "while", "match" -> setOf("{")
                    "(", "[", "," -> setOf(",", ")", "]")
                    else -> null
                }
            },
            needsArgumentList = { before -> before == "," },
            excludedFirst = setOf("..", "..=", "..."),
            layout = ::isLayout,
        )

        override fun rewrite(tokens: List<Token>): List<Token> = outsideTokenTrees(tokens) { inner ->
            scan.rewrite(mark(inner)).map { token ->
                when (token.type) {
                    COMPARISON_EQ -> token.copy(type = "=")
                    BREAK_LABEL -> token.copy(type = LIFETIME)
                    CAST_LT -> token.copy(type = "<")
                    else -> token
                }
            }
        }

        /** [tokens] with the comparison `=`, `break` labels and `<` after a cast marked for the table. */
        private fun mark(tokens: List<Token>): List<Token> {
            val indices = tokens.indices.filter { !isLayout(tokens[it]) }
            val out = tokens.toMutableList()
            for ((position, index) in indices.withIndex()) {
                val token = tokens[index]
                when {
                    token.type == "=" && index > 0 && tokens[index - 1].type in setOf("<", ">") -> {
                        val angle = tokens[index - 1].type
                        val doubled = index > 1 && tokens[index - 2].type == angle
                        if (!doubled) out[index] = token.copy(type = COMPARISON_EQ) // `<=`, `>=`; `<<=`, `>>=` assign
                    }
                    token.type == LIFETIME && position > 0 && tokens[indices[position - 1]].type == "break" ->
                        out[index] = token.copy(type = BREAK_LABEL)
                    token.type == "as" -> {
                        var p = position + 1
                        while (p < indices.size && tokens[indices[p]].type in setOf(IDENTIFIER, "::", "Self", "self", "super", "crate")) p++
                        if (p < indices.size && tokens[indices[p]].type == "<") out[indices[p]] = tokens[indices[p]].copy(type = CAST_LT)
                    }
                }
            }
            return out
        }
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** R12 to R14: the `use` declarations of one module scope, and the items of each `use` brace group, as a set. */
    object UseOrder : EquivalenceRuleImpl {
        override val rule = EquivalenceRule.RUST_USE_ORDER

        private val SPACE = Token("WHITE_SPACE", " ", TokenKind.WHITESPACE)
        private val LINE = Token("WHITE_SPACE", "\n", TokenKind.WHITESPACE)

        override fun rewrite(tokens: List<Token>): List<Token> = outsideTokenTrees(tokens, ::sortScopes)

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
         * The module scopes in [tokens], as index ranges `[from, until)`: the whole list (the file region, or a module's
         * own tokens) and the body of every inline `mod name { … }`. A function body or any other block is not one.
         */
        private fun scopes(tokens: List<Token>): List<Pair<Int, Int>> {
            val indices = tokens.indices.filter { !isLayout(tokens[it]) }
            val scopes = mutableListOf(0 to tokens.size)
            for (p in indices.indices) {
                if (tokens[indices[p]].type != "{") continue
                if (p < 2 || tokens[indices[p - 1]].type != IDENTIFIER || tokens[indices[p - 2]].type != "mod") continue
                val close = matchingClose(tokens, indices, p) ?: continue
                scopes += indices[p] + 1 to indices[close]
            }
            return scopes
        }

        /**
         * The runs of `use` declarations at the top level of the scope `[from, until)` that only whitespace separates,
         * each sorted, as replacements of their index range. A declaration with an attribute or a doc comment before
         * it, a comment or a macro inside it, or anything else between, ends a run and stays where it is.
         */
        private fun sortedRuns(tokens: List<Token>, from: Int, until: Int): List<Triple<Int, Int, List<Token>>> {
            val result = mutableListOf<Triple<Int, Int, List<Token>>>()
            val run = mutableListOf<Pair<Int, Int>>() // index ranges, inclusive, of the use declarations of the run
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
                if (depth == 0 && token.kind != TokenKind.WHITESPACE && !(token.text.isNotEmpty() && token.text.isBlank())) {
                    val end = useDeclaration(tokens, i, until)
                    val startsItem = previous == null || previous.type == ";" || previous.type == "}"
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
                if (token.kind != TokenKind.WHITESPACE && !(token.text.isNotEmpty() && token.text.isBlank())) previous = token
                i++
            }
            flush()
            return result
        }

        /**
         * The index of the `;` of a `use` declaration starting at [i] (`use …;`, `pub use …;`, `pub(crate) use …;`, or
         * `pub(in path) use …;`), or null when none starts there or it has a comment or macro inside.
         */
        private fun useDeclaration(tokens: List<Token>, i: Int, until: Int): Int? {
            var p = i
            fun nextMeaningful(from: Int): Int? = (from until until).firstOrNull { tokens[it].kind != TokenKind.WHITESPACE && !tokens[it].text.isBlank() }
            if (tokens[p].type == "pub") {
                p = nextMeaningful(p + 1) ?: return null
                if (tokens[p].type == "(") {
                    while (p < until && tokens[p].type != ")") p++
                    p = nextMeaningful(p + 1) ?: return null
                }
            }
            if (tokens[p].type != "use") return null
            var depth = 0
            for (q in p + 1 until until) {
                val token = tokens[q]
                when {
                    token.kind == TokenKind.COMMENT || isTokenTree(token) -> return null
                    token.type == "{" -> depth++
                    token.type == "}" -> if (--depth < 0) return null
                    token.type == ";" && depth == 0 -> return q
                    token.type in setOf("(", ")", "[", "]") -> return null
                }
            }
            return null
        }

        private fun hasGroup(tokens: List<Token>, start: Int, end: Int) = (start..end).any { tokens[it].type == "{" }

        /** A `use` declaration's meaningful tokens with every brace group's items sorted, from the inside out. */
        private fun canonical(item: List<Token>): List<Token> {
            val open = item.indexOfFirst { it.type == "{" }
            if (open < 0) return item
            val close = closeOf(item, open)
            return item.subList(0, open) + sortedGroup(item.subList(open, close + 1)) + canonical(item.subList(close + 1, item.size))
        }

        /** A brace group `{ a, b::{c, d}, }` with its items sorted; a trailing comma stays last. */
        private fun sortedGroup(group: List<Token>): List<Token> {
            val inner = group.subList(1, group.size - 1)
            val elements = mutableListOf<List<Token>>()
            var current = mutableListOf<Token>()
            var depth = 0
            for (token in inner) {
                when {
                    token.type == "{" -> { depth++; current += token }
                    token.type == "}" -> { depth--; current += token }
                    token.type == "," && depth == 0 -> { elements += current; current = mutableListOf() }
                    else -> current += token
                }
            }
            val trailingComma = current.isEmpty() && elements.isNotEmpty()
            if (!trailingComma) elements += current
            val sorted = elements.map(::canonical).sortedBy { key(it) }
            val comma = inner.firstOrNull { it.type == "," }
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
