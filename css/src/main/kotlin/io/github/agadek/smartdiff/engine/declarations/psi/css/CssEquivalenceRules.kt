package io.github.agadek.smartdiff.engine.declarations.psi.css

import io.github.agadek.smartdiff.engine.api.EquivalenceRule
import io.github.agadek.smartdiff.engine.declarations.model.EquivalenceRuleImpl
import io.github.agadek.smartdiff.engine.declarations.model.Token
import io.github.agadek.smartdiff.engine.declarations.model.TokenKind
import io.github.agadek.smartdiff.engine.declarations.psi.isLayoutToken
import java.math.BigDecimal

/**
 * The equivalence rules of CSS, SCSS and Less (declarations/14 R4 to R15), on the stylesheet lexers' token types as
 * [Token.type] records them (`CSS_NUMBER`, `CSS_HASH`, `CSS_SEMICOLON` and the like). The three lexers share their CSS
 * token types. The rules match token types by name only and use no CSS, Sass or Less plugin class. Every rule changes
 * only the name and the value of a property declaration (R3), found by [declarations]. [ALL] is in the fixed order the
 * classifier applies them: last semicolon, strings, hex colours, numbers, zero lengths, case.
 */
object CssEquivalenceRules {

    val ALL: List<EquivalenceRuleImpl> = listOf(LastSemicolon, Strings, HexColors, Numbers, ZeroLengths, Case)

    private const val IDENT = "CSS_IDENT"
    private const val NUMBER = "CSS_NUMBER"
    private const val COLON = "CSS_COLON"
    private const val SEMICOLON = "CSS_SEMICOLON"
    private const val COMMA = "CSS_COMMA"
    private const val LBRACE = "CSS_LBRACE"
    private const val RBRACE = "CSS_RBRACE"
    private const val STRING = "CSS_STRING_TOKEN"
    private const val HASH = "CSS_HASH"
    private const val IMPORTANT = "CSS_IMPORTANT"
    private const val URI_START = "CSS_URI_START"
    private const val URL = "CSS_URL"
    private const val LPAREN = "CSS_LPAREN"
    private const val RPAREN = "CSS_RPAREN"
    private const val MINUS = "CSS_MINUS"
    private const val PERCENT = "CSS_PERCENT"
    private const val TILDA = "CSS_TILDA"
    private const val FUNCTION = "CSS_FUNCTION_TOKEN"
    private const val JS_CODE = "LESS_JS_CODE"

    /** The tokens that open and close a group inside a statement: parentheses, brackets and interpolations. */
    private val GROUP_OPENS = setOf(LPAREN, "CSS_LBRACKET", "SCSS_INTERPOLATION_PREFIX", "LESS_INTERPOLATION_PREFIX")
    private val GROUP_CLOSES = setOf(RPAREN, "CSS_RBRACKET", "SCSS_INTERPOLATION_SUFFIX", "LESS_INTERPOLATION_SUFFIX")
    private val INTERPOLATION_OPENS = setOf("SCSS_INTERPOLATION_PREFIX", "LESS_INTERPOLATION_PREFIX")
    private val INTERPOLATION_CLOSES = setOf("SCSS_INTERPOLATION_SUFFIX", "LESS_INTERPOLATION_SUFFIX")

    private val OPERATOR_TYPES = setOf("CSS_PLUS", "CSS_ASTERISK", "CSS_SLASH")
    private val OPERATOR_TEXTS = setOf("==", "!=", "<", ">", "<=", ">=")

    /** Length units (R8). */
    internal val LENGTH_UNITS: Set<String> = setOf("px", "em", "rem", "ex", "ch", "vw", "vh", "vmin", "vmax", "cm", "mm", "in", "pt", "pc", "q")

    /** Every unit whose letter case does not matter (R14). */
    internal val KNOWN_UNITS: Set<String> = LENGTH_UNITS + setOf(
        "cap", "ic", "lh", "rlh", "vi", "vb", "svw", "svh", "lvw", "lvh", "dvw", "dvh", "cqw", "cqh", "cqi", "cqb", "cqmin", "cqmax",
        "deg", "grad", "rad", "turn", "s", "ms", "hz", "khz", "dpi", "dpcm", "dppx", "x", "fr",
    )

    /** The properties whose zero lengths lose their unit (R8); a property is added here with a test. */
    internal val ZERO_LENGTH_PROPERTIES: Set<String> = buildSet {
        for (family in listOf("margin", "padding")) {
            add(family)
            for (side in listOf("top", "right", "bottom", "left", "block", "block-start", "block-end", "inline", "inline-start", "inline-end")) {
                add("$family-$side")
            }
        }
        addAll(listOf("top", "right", "bottom", "left", "inset", "inset-block", "inset-block-start", "inset-block-end"))
        addAll(listOf("inset-inline", "inset-inline-start", "inset-inline-end"))
        addAll(listOf("width", "height", "min-width", "min-height", "max-width", "max-height"))
        addAll(listOf("border-width", "border-top-width", "border-right-width", "border-bottom-width", "border-left-width"))
        addAll(listOf("border-radius", "border-top-left-radius", "border-top-right-radius", "border-bottom-right-radius", "border-bottom-left-radius"))
        addAll(listOf("outline-width", "outline-offset", "gap", "row-gap", "column-gap", "letter-spacing", "word-spacing", "text-indent"))
        addAll(listOf("background-position", "background-size", "box-shadow", "text-shadow"))
    }

    /** Whether [token] is layout: whitespace, a comment, or whitespace the provider kept significant. */
    private fun isLayout(token: Token): Boolean = isLayoutToken(token) || (token.text.isNotEmpty() && token.text.isBlank())

    private fun isWhitespace(token: Token): Boolean =
        token.kind == TokenKind.WHITESPACE || (token.text.isNotEmpty() && token.text.isBlank())

    // ---------------------------------------------------------------------------------------------------------------
    // R3: which tokens a rule may change.

    /**
     * One property declaration of a token list: its name token, the colon, the value as the token indices
     * `[valueFrom, valueTo)`, the index of the token that ends it (`;` or `}`), or the list size when the tokens end.
     */
    internal class Declaration(val name: Int, val colon: Int, val valueFrom: Int, val valueTo: Int, val end: Int, val custom: Boolean)

    /** The property declarations of [tokens] that no R3 exclusion removes. */
    internal fun declarations(tokens: List<Token>): List<Declaration> {
        val result = mutableListOf<Declaration>()
        val blocks = ArrayDeque<Boolean>() // for each open block, whether it holds nested properties
        var i = 0
        while (i < tokens.size) {
            val token = tokens[i]
            if (isLayout(token)) {
                i++
                continue
            }
            when (token.type) {
                RBRACE -> {
                    blocks.removeLastOrNull()
                    i++
                    continue
                }
                SEMICOLON -> {
                    i++
                    continue
                }
                LBRACE -> {
                    blocks.addLast(false)
                    i++
                    continue
                }
            }
            val end = statementEnd(tokens, i)
            val colon = if (token.type == IDENT) nextMeaningful(tokens, i + 1) else -1
            val isProperty = colon in 0 until end && tokens[colon].type == COLON
            if (end < tokens.size && tokens[end].type == LBRACE) {
                // `margin: {` and `font: bold {` open a nested property block; `a:hover {` opens an ordinary one.
                val nested = isProperty && (colon + 1 == end || isWhitespace(tokens[colon + 1]))
                blocks.addLast(nested)
                i = end + 1
                continue
            }
            if (isProperty && blocks.none { it }) {
                result += Declaration(i, colon, colon + 1, end, end, token.text.startsWith("--"))
            }
            i = end
        }
        return result
    }

    private fun nextMeaningful(tokens: List<Token>, from: Int): Int {
        var j = from
        while (j < tokens.size && isLayout(tokens[j])) j++
        return j
    }

    /** The index of the `;`, `{` or `}` that ends the statement starting at [from], outside every group; the size if none. */
    private fun statementEnd(tokens: List<Token>, from: Int): Int {
        var depth = 0
        for (j in from until tokens.size) {
            val type = tokens[j].type
            when {
                type in GROUP_OPENS -> depth++
                type in GROUP_CLOSES -> if (depth > 0) depth--
                depth == 0 && (type == SEMICOLON || type == LBRACE || type == RBRACE) -> return j
            }
        }
        return tokens.size
    }

    /** The indices in the value of [declaration] that a rule must not change (R3). */
    private fun protectedIndices(tokens: List<Token>, declaration: Declaration): Set<Int> {
        val result = mutableSetOf<Int>()
        var interpolation = 0
        var index = declaration.valueFrom
        while (index < declaration.valueTo) {
            val token = tokens[index]
            when {
                token.type in INTERPOLATION_OPENS -> {
                    interpolation++
                    result += index
                }
                token.type in INTERPOLATION_CLOSES -> {
                    result += index
                    if (interpolation > 0) interpolation--
                }
                interpolation > 0 || token.type == JS_CODE -> result += index
                token.type == TILDA -> {
                    result += index
                    val next = nextMeaningful(tokens, index + 1)
                    if (next < declaration.valueTo && tokens[next].type == STRING) result += next
                }
                token.type == FUNCTION && (token.text == "e" || token.text == "%") -> {
                    // The arguments of a Less escape function, up to the matching `)`.
                    var depth = 0
                    var j = index
                    while (j < declaration.valueTo) {
                        result += j
                        when (tokens[j].type) {
                            LPAREN -> depth++
                            RPAREN -> if (--depth <= 0) break
                        }
                        j++
                    }
                    index = j
                }
            }
            index++
        }
        return result
    }

    /** Whether the value of [declaration] has an arithmetic operator or a comparison (R7). */
    private fun hasArithmetic(tokens: List<Token>, declaration: Declaration): Boolean {
        for (index in declaration.valueFrom until declaration.valueTo) {
            val token = tokens[index]
            when {
                token.type in OPERATOR_TYPES || token.text in OPERATOR_TEXTS -> return true
                token.type == PERCENT && index > declaration.valueFrom && isWhitespace(tokens[index - 1]) -> return true
                token.type == MINUS && isOperatorMinus(tokens, index, declaration) -> return true
            }
        }
        return false
    }

    /** A `-` is an operator when whitespace follows it, or it directly follows a token that is no whitespace, `(`, `,` or the colon. */
    private fun isOperatorMinus(tokens: List<Token>, index: Int, declaration: Declaration): Boolean {
        val next = tokens.getOrNull(index + 1)
        if (next == null || index + 1 >= declaration.valueTo || isLayout(next)) return true
        val previous = tokens[index - 1]
        return !isLayout(previous) && previous.type != LPAREN && previous.type != COMMA && previous.type != COLON
    }

    private fun unit(tokens: List<Token>, number: Int, declaration: Declaration): Int? {
        val index = number + 1
        return index.takeIf { it < declaration.valueTo && tokens[it].type == IDENT }
    }

    /** Whether the number at [number] is followed by an identifier that is the start of an exponent the lexer split. */
    private fun startsExponent(tokens: List<Token>, number: Int, declaration: Declaration): Boolean {
        val unit = unit(tokens, number, declaration)?.let { tokens[it].text } ?: return false
        return EXPONENT.matches(unit)
    }

    private val EXPONENT = Regex("[eE][+-]?[0-9].*")

    private fun replace(tokens: List<Token>, changes: Map<Int, Token?>): List<Token> =
        if (changes.isEmpty()) tokens else tokens.mapIndexedNotNull { index, token -> if (index in changes) changes[index] else token }

    // ---------------------------------------------------------------------------------------------------------------

    /** R12, R13: the semicolon after the last declaration of a block removed. */
    object LastSemicolon : EquivalenceRuleImpl {
        override val rule = EquivalenceRule.CSS_LAST_SEMICOLON

        override fun rewrite(tokens: List<Token>): List<Token> {
            val drop = mutableMapOf<Int, Token?>()
            for (declaration in declarations(tokens)) {
                if (declaration.custom || declaration.end >= tokens.size || tokens[declaration.end].type != SEMICOLON) continue
                var next = declaration.end + 1
                while (next < tokens.size && isWhitespace(tokens[next])) next++
                if (next < tokens.size && tokens[next].type == RBRACE) drop[declaration.end] = null
            }
            return replace(tokens, drop)
        }
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** R10, R11: every string written in double quotes, and a plain `url(x)` written with a quoted string. */
    object Strings : EquivalenceRuleImpl {
        override val rule = EquivalenceRule.CSS_STRING_QUOTES

        private val URL_UNSAFE = Regex("[\\s\"'()\\\\$@{}]")

        override fun rewrite(tokens: List<Token>): List<Token> {
            val changes = mutableMapOf<Int, Token?>()
            for (declaration in declarations(tokens)) {
                if (declaration.custom) continue
                val skip = protectedIndices(tokens, declaration)
                for (index in declaration.valueFrom until declaration.valueTo) {
                    if (index in skip) continue
                    val token = tokens[index]
                    when {
                        token.type == STRING -> canonical(token.text)?.let { changes[index] = token.copy(text = it) }
                        token.type == URI_START -> unquotedUrl(tokens, index, declaration)?.let { (at, text) ->
                            changes[at] = Token(STRING, text, TokenKind.OTHER)
                        }
                    }
                }
            }
            return replace(tokens, changes)
        }

        /** `url(` directly followed by one `CSS_URL` and `)`: the index of the URL token and its quoted text, or null. */
        private fun unquotedUrl(tokens: List<Token>, start: Int, declaration: Declaration): Pair<Int, String>? {
            val paren = start + 1
            val url = start + 2
            val close = start + 3
            if (close >= declaration.valueTo) return null
            if (tokens[paren].type != LPAREN || tokens[url].type != URL || tokens[close].type != RPAREN) return null
            val text = tokens[url].text
            if (text.isEmpty() || URL_UNSAFE.containsMatchIn(text)) return null
            return url to "\"$text\""
        }

        /** [text] written in double quotes, or null when it keeps its text (R11). */
        internal fun canonical(text: String): String? {
            if (text.length < 2) return null
            val quote = text[0]
            if ((quote != '"' && quote != '\'') || text.last() != quote) return null
            val body = text.substring(1, text.length - 1)
            if ('\n' in body || '\r' in body || "#{" in body || "@{" in body) return null
            val out = StringBuilder("\"")
            var i = 0
            while (i < body.length) {
                val c = body[i]
                if (c == '\\') {
                    val next = body.getOrNull(i + 1) ?: return null
                    if (next != '\\' && next != '\'' && next != '"') return null
                    if (next == '\'') out.append('\'') else out.append('\\').append(next)
                    i += 2
                    continue
                }
                if (c == quote) return null // an unescaped quote: not one string
                if (c == '"') out.append("\\\"") else out.append(c)
                i++
            }
            return out.append('"').toString()
        }
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** R4, R5: every hex colour in lower case and its short form. */
    object HexColors : EquivalenceRuleImpl {
        override val rule = EquivalenceRule.CSS_HEX_COLORS

        private val HEX = Regex("#([0-9a-fA-F]{3,4}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})")

        override fun rewrite(tokens: List<Token>): List<Token> {
            val changes = mutableMapOf<Int, Token?>()
            for (declaration in declarations(tokens)) {
                if (declaration.custom) continue
                val skip = protectedIndices(tokens, declaration)
                for (index in declaration.valueFrom until declaration.valueTo) {
                    val token = tokens[index]
                    if (token.type != HASH || index in skip || !HEX.matches(token.text)) continue
                    val canonical = canonical(token.text)
                    if (canonical != token.text) changes[index] = token.copy(text = canonical)
                }
            }
            return replace(tokens, changes)
        }

        internal fun canonical(text: String): String {
            val digits = text.substring(1).lowercase()
            val short = (digits.length == 6 || digits.length == 8) && digits.chunked(2).all { it[0] == it[1] }
            return "#" + if (short) digits.chunked(2).joinToString("") { it.substring(0, 1) } else digits
        }
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** R6, R7: every number written as its exact decimal value. */
    object Numbers : EquivalenceRuleImpl {
        override val rule = EquivalenceRule.CSS_NUMBERS

        override fun rewrite(tokens: List<Token>): List<Token> {
            val changes = mutableMapOf<Int, Token?>()
            for (declaration in declarations(tokens)) {
                if (declaration.custom || hasArithmetic(tokens, declaration)) continue
                val skip = protectedIndices(tokens, declaration)
                for (index in declaration.valueFrom until declaration.valueTo) {
                    val token = tokens[index]
                    if (token.type != NUMBER || index in skip || startsExponent(tokens, index, declaration)) continue
                    val canonical = canonical(token.text) ?: continue
                    if (canonical != token.text) changes[index] = token.copy(text = canonical)
                }
            }
            return replace(tokens, changes)
        }

        internal fun canonical(text: String): String? {
            val value = runCatching { BigDecimal(text) }.getOrNull() ?: return null
            return if (value.signum() == 0) "0" else value.stripTrailingZeros().toPlainString()
        }
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** R8, R9: a zero length written without its unit. */
    object ZeroLengths : EquivalenceRuleImpl {
        override val rule = EquivalenceRule.CSS_ZERO_LENGTHS

        override fun rewrite(tokens: List<Token>): List<Token> {
            val changes = mutableMapOf<Int, Token?>()
            for (declaration in declarations(tokens)) {
                if (declaration.custom || tokens[declaration.name].text.lowercase() !in ZERO_LENGTH_PROPERTIES) continue
                if (hasArithmetic(tokens, declaration)) continue
                val skip = protectedIndices(tokens, declaration)
                var depth = 0
                for (index in declaration.valueFrom until declaration.valueTo) {
                    val token = tokens[index]
                    when {
                        token.type in GROUP_OPENS -> depth++
                        token.type in GROUP_CLOSES -> if (depth > 0) depth--
                    }
                    if (depth != 0 || token.type != NUMBER || index in skip) continue
                    val unitIndex = unit(tokens, index, declaration) ?: continue
                    if (tokens[unitIndex].text.lowercase() !in LENGTH_UNITS) continue
                    val zero = runCatching { BigDecimal(token.text).signum() == 0 }.getOrDefault(false)
                    if (!zero || !wholeComponent(tokens, index, unitIndex, declaration)) continue
                    changes[index] = token.copy(text = "0")
                    changes[unitIndex] = null
                }
            }
            return replace(tokens, changes)
        }

        /** Whether the number and unit are a whole component: after the colon, whitespace or a comma, before whitespace, a comma, `!important` or the end. */
        private fun wholeComponent(tokens: List<Token>, number: Int, unit: Int, declaration: Declaration): Boolean {
            val before = tokens[number - 1]
            if (number - 1 != declaration.colon && !isWhitespace(before) && before.type != COMMA) return false
            val after = tokens.getOrNull(unit + 1)
            return unit + 1 >= declaration.valueTo || after == null || isWhitespace(after) || after.type == COMMA || after.type == IMPORTANT
        }
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** R14, R15: property names, known units and `!important` written in lower case. */
    object Case : EquivalenceRuleImpl {
        override val rule = EquivalenceRule.CSS_CASE

        override fun rewrite(tokens: List<Token>): List<Token> {
            val changes = mutableMapOf<Int, Token?>()
            for (declaration in declarations(tokens)) {
                if (declaration.custom) continue
                val name = tokens[declaration.name]
                if (!name.text.startsWith("-") && name.text != name.text.lowercase()) {
                    changes[declaration.name] = name.copy(text = name.text.lowercase())
                }
                val arithmetic = hasArithmetic(tokens, declaration)
                val skip = protectedIndices(tokens, declaration)
                for (index in declaration.valueFrom until declaration.valueTo) {
                    val token = tokens[index]
                    if (index in skip) continue
                    when {
                        token.type == IMPORTANT && token.text != token.text.lowercase() -> changes[index] = token.copy(text = token.text.lowercase())
                        !arithmetic && token.type == NUMBER -> {
                            val unitIndex = unit(tokens, index, declaration) ?: continue
                            val unit = tokens[unitIndex]
                            val lower = unit.text.lowercase()
                            if (lower in KNOWN_UNITS && unit.text != lower) changes[unitIndex] = unit.copy(text = lower)
                        }
                    }
                }
            }
            return replace(tokens, changes)
        }
    }
}
