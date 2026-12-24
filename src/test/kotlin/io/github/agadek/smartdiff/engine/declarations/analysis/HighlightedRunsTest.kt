package io.github.agadek.smartdiff.engine.declarations.analysis

import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.api.RangePair
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.engine.api.WhitespacePolicy
import io.github.agadek.smartdiff.engine.api.WhitespacePolicy.INDENTATION_SIGNIFICANT
import io.github.agadek.smartdiff.engine.api.WhitespacePolicy.INSIGNIFICANT
import io.github.agadek.smartdiff.engine.api.WhitespacePolicy.SIGNIFICANT
import io.github.agadek.smartdiff.engine.declarations.model.DeclarationTree
import io.github.agadek.smartdiff.engine.declarations.model.FileRegion
import io.github.agadek.smartdiff.engine.declarations.model.Token
import io.github.agadek.smartdiff.engine.declarations.model.TokenKind
import io.github.agadek.smartdiff.engine.declarations.model.WordComparison
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** The highlighted runs of [ContentClassifier.tokenRuns] (declarations/10 R26 to R31). */
class HighlightedRunsTest {

    // declarations/10-fine-grained-differencing R26, R30
    @Test
    fun `a one-word edit in a comment highlights only the added words`() {
        assertEquals(
            listOf(null to "and resets the total"),
            highlighted("a();\n// Empties the cart.\n", "a();\n// Empties the cart and resets the total.\n"),
        )
    }

    // declarations/10-fine-grained-differencing R26
    @Test
    fun `a one-word change in a string, a text block and a docstring gives that word`() {
        assertEquals(listOf("world" to "there"), highlighted("s = \"hello world\";", "s = \"hello there\";"))
        assertEquals(listOf("red" to "blue"), highlighted("s = \"\"\"\n  a red car\n  \"\"\";", "s = \"\"\"\n  a blue car\n  \"\"\";"))
        assertEquals(
            listOf("sum" to "total"),
            highlighted("def f():\n    \"\"\"Return the sum.\"\"\"\n", "def f():\n    \"\"\"Return the total.\"\"\"\n", INDENTATION_SIGNIFICANT, docstrings = true),
        )
    }

    // declarations/10-fine-grained-differencing R27
    @Test
    fun `identifiers and numbers stay whole tokens`() {
        assertEquals(listOf("fooBar_1" to "fooBaz_1"), highlighted("x = fooBar_1 + 2;", "x = fooBaz_1 + 2;"))
        assertEquals(listOf("1200" to "1300"), highlighted("x = 1200;", "x = 1300;"))
    }

    // declarations/10-fine-grained-differencing R27
    @Test
    fun `words are Unicode letters, digits and underscores, whitespace stretches and single code points`() {
        fun words(text: String) = HighlightedRuns.words(text, 0, leaders = false).map { it.first.text }
        assertEquals(listOf("fooBar_1"), words("fooBar_1"))
        assertEquals(listOf("a", ".", "b"), words("a.b"))
        assertEquals(listOf("naïve_1", " ", "日本語"), words("naïve_1 日本語"))
        assertEquals(listOf("a", "\uD83D\uDE00", "b"), words("a\uD83D\uDE00b"))
        assertEquals(listOf("cafe\u0301"), words("cafe\u0301"))
    }

    // declarations/10-fine-grained-differencing R28
    @Test
    fun `changed words separated by whitespace form one run, by an unchanged word two`() {
        assertEquals(listOf("fast red" to "slow blue"), highlighted("// fast red car\na();", "// slow blue car\na();"))
        assertEquals(listOf("fast" to "slow", "car" to "bus"), highlighted("// fast big car\na();", "// slow big bus\na();"))
    }

    // declarations/10-fine-grained-differencing R28
    @Test
    fun `a re-wrapped comment and a re-wrapped Javadoc give no highlighted run`() {
        assertEquals(emptyList<Pair<String?, String?>>(), highlighted("a(); /* one two three */", "a(); /* one two\n   three */"))
        assertEquals(
            emptyList<Pair<String?, String?>>(),
            highlighted("/**\n * one two\n * three\n */\nint a;", "/**\n * one\n * two three\n */\nint a;"),
        )
    }

    // declarations/10-fine-grained-differencing R28
    @Test
    fun `a star inside a comment line is a word`() {
        assertEquals(listOf("b" to "c"), highlighted("// a * b\nx();", "// a * c\nx();"))
        assertEquals(listOf("*" to null), highlighted("// a * b\nx();", "// a b\nx();"))
    }

    // declarations/10-fine-grained-differencing R27, R28
    @Test
    fun `a no-break space is whitespace`() {
        assertEquals(emptyList<Pair<String?, String?>>(), highlighted("// a\u00A0b\nx();", "// a b\nx();"))
        assertEquals(emptyList<Pair<String?, String?>>(), highlighted("// a\u202Fb\u2007c\nx();", "// a b c\nx();"))
        assertEquals(listOf("\u00A0" to " "), highlighted("s = \"a\u00A0b\";", "s = \"a b\";"))
    }

    // declarations/10-fine-grained-differencing R28
    @Test
    fun `only the first star of a comment line is its leader`() {
        // KDoc emphasis that a re-wrap moves to the start of a line stays a word, so the re-wrap gives no run.
        val old = "/**\n * the height of\n * *N.left* and *N.right* is\n */\nint a;"
        val new = "/**\n * the height of *N.left* and\n * *N.right* is\n */\nint a;"
        assertEquals(emptyList<Pair<String?, String?>>(), highlighted(old, new))
        assertEquals(listOf(null to "*"), highlighted("/**\n * a\n * b\n */\nint a;", "/**\n * a\n * *b\n */\nint a;"))
    }

    // declarations/10-fine-grained-differencing R28
    @Test
    fun `the star of a closing comment moved to its own line is no leader`() {
        assertEquals(emptyList<Pair<String?, String?>>(), highlighted("/**\n * one two three */\nint a;", "/**\n * one two three\n */\nint a;"))
        assertEquals(emptyList<Pair<String?, String?>>(), highlighted("/** one two\n * three\n */\nint a;", "/**\n * one two three\n */\nint a;"))
    }

    // declarations/10-fine-grained-differencing R28
    @Test
    fun `whitespace next to punctuation in prose matches none`() {
        val none = emptyList<Pair<String?, String?>>()
        assertEquals(none, highlighted("// a,b\nx();", "// a, b\nx();"))
        assertEquals(none, highlighted("// a, b\nx();", "// a,b\nx();"))
        assertEquals(none, highlighted("//note\nx();", "// note\nx();"))
        assertEquals(none, highlighted("def f():\n    \"\"\"See (a).\"\"\"\n", "def f():\n    \"\"\"See ( a ).\"\"\"\n", INDENTATION_SIGNIFICANT, docstrings = true))
        assertTrue(highlighted("// ab\nx();", "// a b\nx();").isNotEmpty())
        assertEquals(listOf(null to " "), highlighted("s = \"a,b\";", "s = \"a, b\";"))
    }

    // declarations/10-fine-grained-differencing R28
    @Test
    fun `whitespace inside a string is part of its value, inside a docstring it is not`() {
        assertEquals(listOf(" " to "  "), highlighted("s = \"a b\";", "s = \"a  b\";"))
        val old = "def f():\n    \"\"\"One two\n    three.\"\"\"\n"
        val new = "def f():\n    \"\"\"One  two\n    three.\"\"\"\n"
        assertEquals(emptyList<Pair<String?, String?>>(), highlighted(old, new, INDENTATION_SIGNIFICANT, docstrings = true))
        val assigned = highlighted(old, new, INDENTATION_SIGNIFICANT, docstrings = false)
        assertTrue("$assigned", assigned.isNotEmpty() && assigned.all { (o, n) -> o.orEmpty().isBlank() && n.orEmpty().isBlank() })
    }

    // declarations/10-fine-grained-differencing R29
    @Test
    fun `a very long token and a word comparison over the limit stay whole`() {
        val long = "x".repeat(HighlightedRuns.MAX_WORD_TOKEN_LENGTH)
        val old = "a(); // $long old\n"
        val new = "a(); // $long new\n"
        assertEquals(listOf(old.substring(5, old.length - 1) to new.substring(5, new.length - 1)), highlighted(old, new))
        val many = (1..HighlightedRuns.MAX_WORD_EDITS).joinToString(" ") { "w$it" }
        val other = (1..HighlightedRuns.MAX_WORD_EDITS).joinToString(" ") { "v$it" }
        assertEquals(listOf("// $many" to "// $other"), highlighted("a(); // $many\n", "a(); // $other\n"))
    }

    // declarations/10-fine-grained-differencing R30
    @Test
    fun `a run that starts or ends with a line break is trimmed`() {
        val old = "a(); b();"
        val new = "a();\nc(); b();"
        assertEquals(listOf(null to "\nc();"), changed(old, new, SIGNIFICANT))
        assertEquals(listOf(null to "c();"), highlighted(old, new, SIGNIFICANT))
    }

    // declarations/10-fine-grained-differencing R30
    @Test
    fun `a word added to a Python docstring has no leading space`() {
        assertEquals(
            listOf(null to "total"),
            highlighted("def f():\n    \"\"\"Return the sum.\"\"\"\n", "def f():\n    \"\"\"Return the total sum.\"\"\"\n", INDENTATION_SIGNIFICANT, docstrings = true),
        )
    }

    // declarations/10-fine-grained-differencing R30
    @Test
    fun `a reordered Python statement has no line break at a run's edge, and a re-indented line keeps its indentation`() {
        val reordered = highlighted("def f():\n    a()\n    b()\n", "def f():\n    b()\n    a()\n", INDENTATION_SIGNIFICANT)
        assertTrue("$reordered", reordered.isNotEmpty())
        reordered.flatMap { listOfNotNull(it.first, it.second) }.forEach { text ->
            assertTrue("line break at the edge of `$text`", !text.startsWith("\n") && !text.endsWith("\n"))
        }
        assertEquals(
            listOf("\n    " to "\n        "),
            highlighted("def f():\n    a()\n    b()", "def f():\n    a()\n        b()", INDENTATION_SIGNIFICANT),
        )
    }

    // declarations/10-fine-grained-differencing R26
    @Test
    fun `a run with two tokens on a side, or tokens of two types, stays whole`() {
        assertEquals(listOf("x // a b" to "y // a c"), highlighted("f(x // a b\n);", "f(y // a c\n);"))
        assertEquals(listOf("// a b" to "\"a c\""), highlighted("f(// a b\n);", "f(\"a c\"\n);"))
    }

    // declarations/10-fine-grained-differencing R31
    @Test
    fun `every word edit lies in a highlighted run and the changed runs are unchanged`() {
        val random = Random(26)
        val vocabulary = listOf("alpha", "beta", "gamma", "x", "y", "*", "+", "(", ")", "1", "naïve")
        repeat(300) {
            fun comment() = "// " + (1..random.nextInt(1, 8)).joinToString(" ") { vocabulary.random(random) }
            fun string() = "\"" + (1..random.nextInt(1, 6)).joinToString(" ") { vocabulary.random(random) } + "\""
            fun code() = (1..random.nextInt(1, 5)).joinToString(" ") { listOf("a", "b", "c", "+", "1").random(random) }
            val lines = (1..random.nextInt(1, 6)).map { listOf(::comment, ::string, ::code).random(random)() }
            val edited = lines.map { line ->
                if (random.nextInt(3) > 0) line else when {
                    line.startsWith("//") -> comment()
                    line.startsWith("\"") -> string()
                    else -> code()
                }
            }
            val old = lines.joinToString("\n") + "\n"
            val new = edited.joinToString("\n") + "\n"
            val oldTokens = tokens(old)
            val newTokens = tokens(new)
            val runs = ContentClassifier.tokenRuns(
                oldTokens, starts(oldTokens), newTokens, starts(newTokens), INSIGNIFICANT, parseError = false,
                oldComparison = COMPARISON, newComparison = COMPARISON,
            )!!
            assertEquals(ContentClassifier.changedRuns(oldTokens, starts(oldTokens), newTokens, starts(newTokens), INSIGNIFICANT, parseError = false), runs.changed)
            assertEquals("$old|$new", outside(old, runs.highlighted.mapNotNull { it.old }), outside(new, runs.highlighted.mapNotNull { it.new }))
        }
    }

    // declarations/10-fine-grained-differencing R26, R31
    @Test
    fun `the declaration analysis sets the highlighted runs beside the changed runs`() {
        val old = "a();\n// Empties the cart.\n"
        val new = "a();\n// Empties the cart and resets the total.\n"
        fun tree(text: String): DeclarationTree {
            val tokens = tokens(text)
            return DeclarationTree(emptyList(), FileRegion(listOf(TextRange(0, text.length)), tokens, tokenStarts = starts(tokens)), INSIGNIFICANT)
        }
        val region = DeclarationAnalysis(EngineId("test"), "1").compare(tree(old), tree(new), 1_000, Cancellation.NONE).fileRegion!!
        assertEquals(listOf(RangePair(TextRange(5, old.length - 1), TextRange(5, new.length - 1))), region.changedRuns)
        val start = new.indexOf("and")
        assertEquals(listOf(RangePair(null, TextRange(start, start + "and resets the total".length))), region.highlightedRuns)
    }

    private fun changed(old: String, new: String, policy: WhitespacePolicy): List<Pair<String?, String?>> {
        val oldTokens = tokens(old)
        val newTokens = tokens(new)
        val runs = ContentClassifier.changedRuns(oldTokens, starts(oldTokens), newTokens, starts(newTokens), policy, parseError = false)!!
        return runs.map { text(old, it.old) to text(new, it.new) }
    }

    private fun highlighted(
        old: String,
        new: String,
        policy: WhitespacePolicy = INSIGNIFICANT,
        docstrings: Boolean = false,
    ): List<Pair<String?, String?>> {
        val oldTokens = tokens(old)
        val newTokens = tokens(new)
        val comparison = if (docstrings) DOCSTRINGS else COMPARISON
        val runs = ContentClassifier.tokenRuns(
            oldTokens, starts(oldTokens), newTokens, starts(newTokens), policy, parseError = false,
            oldComparison = comparison, newComparison = comparison,
        )!!
        return runs.highlighted.map { text(old, it.old) to text(new, it.new) }
    }

    private fun text(source: String, range: TextRange?) = range?.let { source.substring(it.start, it.end) }

    /** The text outside [runs], without whitespace and comment-line leaders, as the validation's own-text check reads it. */
    private fun outside(text: String, runs: List<TextRange>): String = text.indices
        .filter { i -> runs.none { i >= it.start && i < it.end } && !text[i].isWhitespace() }
        .filterNot { i -> text[i] == '*' && text.substring(0, i).substringAfterLast('\n').isBlank() && text.substring(0, i).contains('\n') && insideBlockComment(text, i) }
        .map { text[it] }.joinToString("")

    private fun insideBlockComment(text: String, index: Int): Boolean = text.lastIndexOf("/*", index) > text.lastIndexOf("*/", index - 1)

    private fun starts(tokens: List<Token>): List<Int> = tokens.runningFold(0) { offset, token -> offset + token.text.length }.dropLast(1)

    private companion object {
        val TOKEN = Regex("\"\"\".*?\"\"\"|\\s+|//[^\\n]*|#[^\\n]*|/\\*.*?\\*/|\"[^\"\\n]*\"|[\\p{L}\\p{N}_]+|.", RegexOption.DOT_MATCHES_ALL)

        /** Whitespace, comment, triple-quoted string, string, word and single-character tokens. */
        fun tokens(text: String): List<Token> = TOKEN.findAll(text).map { match ->
            val value = match.value
            when {
                value.isBlank() -> Token("WHITE_SPACE", value, TokenKind.WHITESPACE)
                value.startsWith("//") || value.startsWith("/*") || value.startsWith("#") -> Token("COMMENT", value, TokenKind.COMMENT)
                value.startsWith("\"\"\"") -> Token("TRIPLE", value, TokenKind.OTHER)
                value.startsWith("\"") -> Token("STRING", value, TokenKind.OTHER)
                value[0].isLetterOrDigit() || value[0] == '_' -> Token("WORD", value, TokenKind.OTHER)
                else -> Token("SYMBOL", value, TokenKind.OTHER)
            }
        }.toList()

        val COMPARISON: (Token, Int) -> WordComparison = { token, _ ->
            when {
                token.kind == TokenKind.COMMENT -> WordComparison.PROSE
                token.type == "STRING" || token.type == "TRIPLE" -> WordComparison.EXACT
                else -> WordComparison.NONE
            }
        }

        val DOCSTRINGS: (Token, Int) -> WordComparison = { token, start ->
            if (token.type == "TRIPLE") WordComparison.PROSE else COMPARISON(token, start)
        }
    }
}
