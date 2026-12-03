package io.github.agadek.smartdiff.engine.declarations.psi.php

import com.intellij.testFramework.fixtures.BasePlatformTestCase

/** The PHP string rule on the PHP lexer's tokens (declarations/13 R3 to R5). */
class PhpStringRuleTest : BasePlatformTestCase() {

    private val rule = PhpEquivalenceRules.Strings
    private fun same(a: String, b: String) = assertTrue("$a ~ $b", sameUnder(rule, "\$x = $a;", "\$x = $b;"))
    private fun differ(a: String, b: String) = assertFalse("$a !~ $b", sameUnder(rule, "\$x = $a;", "\$x = $b;"))

    // declarations/13-php-equivalence-rules R4
    fun `test quotes and escapes for the same bytes`() {
        same("'abc'", "\"abc\"")
        same("'it\\'s'", "\"it's\"")
        same("\"\\x41\"", "'A'")
        same("\"\\101\"", "'A'")
        same("\"\\u{41}\"", "'A'")
        same("\"\\x41\"", "\"\\u{41}\"")
        same("\"\\\$a\"", "'\$a'")
        same("'a\\\\b'", "\"a\\\\b\"")
        same("'a\\b'", "'a\\\\b'")
        same("\"\\q\"", "'\\q'")
        same("''", "\"\"")
        same("\"\\\"\"", "'\"'")
        same("\"\\'\"", "'\\\\\\''")
        same("\"\\t\\n\"", "\"\\x09\\012\"")
        same("\"\\e\\v\\f\\r\"", "\"\\x1b\\x0B\\x0c\\x0D\"")
        same("\"\\0\"", "\"\\x00\"")
        same("\"\\x\"", "'\\x'")
        same("\"\\u0041\"", "'\\u0041'")
        same("\"\\{\"", "'\\{'")
        same("\"\$\"", "'\$'")
        same("'é'", "\"\\u{E9}\"")
        same("'é'", "\"\\xC3\\xA9\"")
        same("b'x'", "B\"x\"")
    }

    // declarations/13-php-equivalence-rules R5
    fun `test what stays different`() {
        differ("'\\n'", "\"\\n\"")
        differ("'a'", "'b'")
        differ("b'x'", "'x'")
        differ("\"\\400\"", "\"\\000\"")
        differ("\"\\u{}\"", "''")
        differ("\"\\u{110000}\"", "''")
        differ("\"\\u{D800}\"", "\"\\xED\\xA0\\x80\"")
        differ("\"\\u{zz}\"", "'\\u{zz}'")
        differ("\"\\u{41\"", "'\\u{41'")
    }

    // declarations/13-php-equivalence-rules R3, R5
    fun `test interpolated strings, heredocs, nowdocs and backtick strings keep their tokens`() {
        differ("\"a \$b\"", "'a \$b'")
        differ("\"{\$b}\"", "'{\$b}'")
        differ("\"\${b}\"", "'\${b}'")
        differ("\"\\x41 \$b\"", "\"A \$b\"")
        differ("<<<EOT\nabc\nEOT\n", "'abc'")
        differ("<<<'EOT'\nabc\nEOT\n", "'abc'")
        differ("<<<EOT\n\\x41\nEOT\n", "<<<EOT\nA\nEOT\n")
        differ("`ls`", "'ls'")
        assertTrue(sameUnder(rule, "\$x = \"{\$a['k']}\" . 'A';", "\$x = \"{\$a['k']}\" . \"\\x41\";"))
        assertFalse(sameUnder(rule, "\$x = \"{\$a['\\x41']}\";", "\$x = \"{\$a['A']}\";"))
    }
}
