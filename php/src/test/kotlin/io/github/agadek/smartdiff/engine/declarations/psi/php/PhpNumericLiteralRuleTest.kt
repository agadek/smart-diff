package io.github.agadek.smartdiff.engine.declarations.psi.php

import com.intellij.testFramework.fixtures.BasePlatformTestCase

/** The PHP numeric literal rule on the PHP lexer's tokens (declarations/13 R3, R6, R7). */
class PhpNumericLiteralRuleTest : BasePlatformTestCase() {

    private val rule = PhpEquivalenceRules.NumericLiterals
    private fun same(a: String, b: String) = assertTrue("$a ~ $b", sameUnder(rule, "\$x = $a;", "\$x = $b;"))
    private fun differ(a: String, b: String) = assertFalse("$a !~ $b", sameUnder(rule, "\$x = $a;", "\$x = $b;"))

    // declarations/13-php-equivalence-rules R6
    fun `test integers in every base with the same value`() {
        for (form in listOf("0xFF", "0Xff", "0377", "0o377", "0O377", "0b1111_1111", "0B11111111", "2_5_5")) same("255", form)
        same("0", "00")
        same("0x7FFF_FFFF_FFFF_FFFF", "9223372036854775807")
    }

    // declarations/13-php-equivalence-rules R6
    fun `test floats with the same exact value`() {
        same("1e3", "1000.0")
        same("1000.0", "1_000.0")
        same("1E3", "1e+3")
        same(".5", "0.5")
        same("1.", "1.0")
        same("1.5e-3", "0.0015")
    }

    // declarations/13-php-equivalence-rules R7
    fun `test what stays different`() {
        differ("1", "1.0")
        differ("010", "10")
        differ("255", "256")
        differ("0.1", "0.1000000000000000055511151231257827")
        differ("-1", "1")
        differ("9223372036854775808", "0x8000000000000000")
        differ("9223372036854775808", "9_223_372_036_854_775_808")
    }

    // declarations/13-php-equivalence-rules R3
    fun `test a literal in an interpolated string keeps its text`() {
        assertFalse(sameUnder(rule, "\$x = \"{\$a[0x1]}\";", "\$x = \"{\$a[1]}\";"))
        assertTrue(sameUnder(rule, "\$x = \"\$a\" . 0x1;", "\$x = \"\$a\" . 1;"))
    }
}
