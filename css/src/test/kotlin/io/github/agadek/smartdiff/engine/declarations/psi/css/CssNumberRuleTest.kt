package io.github.agadek.smartdiff.engine.declarations.psi.css

import com.intellij.testFramework.fixtures.BasePlatformTestCase

/** The number rule on the stylesheet lexers' tokens (declarations/14 R3, R6, R7). */
class CssNumberRuleTest : BasePlatformTestCase() {

    private val rule = CssEquivalenceRules.Numbers
    private fun same(a: String, b: String) = DIALECTS.forEach { assertTrue("$it: $a ~ $b", sameUnder(rule, it, block(a), block(b))) }
    private fun differ(a: String, b: String) = DIALECTS.forEach { assertFalse("$it: $a !~ $b", sameUnder(rule, it, block(a), block(b))) }

    // declarations/14-css-equivalence-rules R6
    fun `test leading and trailing zeros`() {
        same("margin: 0.5em", "margin: .5em")
        same("opacity: 1.50", "opacity: 1.5")
        same("opacity: 1.0", "opacity: 1")
        same("margin: -0.5px", "margin: -.5px")
        same("width: 100.00%", "width: 100%")
        same("line-height: 01.5", "line-height: 1.5")
        same("margin: 0.0em 00.50px", "margin: 0em .5px")
        same("transition: opacity 0.50s ease", "transition: opacity .5s ease")
        same("margin: 0.0", "margin: 0")
        same("transform: scale(1.0, 2.50)", "transform: scale(1, 2.5)")
    }

    // declarations/14-css-equivalence-rules R7
    fun `test what stays different`() {
        differ("opacity: 1", "opacity: 1.01")
        differ("margin: 0.5em", "margin: 0.5rem")
        differ("margin: 0.5em", "margin: 0.5")
        differ("width: 100%", "width: 100")
    }

    // declarations/14-css-equivalence-rules R7
    fun `test exponents the lexer splits keep their text`() {
        differ("width: 1.0e3px", "width: 1e3px")
        differ("width: 1.0E3px", "width: 1E3px")
        differ("width: 1.0e-3em", "width: 1e-3em")
    }

    // declarations/14-css-equivalence-rules R7
    fun `test a value with an arithmetic operator keeps its numbers`() {
        differ("width: calc(100% - 0.50em)", "width: calc(100% - .5em)")
        differ("width: calc(1.0px + 2px)", "width: calc(1px + 2px)")
        differ("font: 12px/1.50 a", "font: 12px/1.5 a")
        differ("width: calc(1.0px * 2)", "width: calc(1px * 2)")
        assertFalse(sameUnder(rule, "SCSS", block("width: 1.0 + 2"), block("width: 1 + 2")))
        assertFalse(sameUnder(rule, "SCSS", block("width: \$a - 1.0"), block("width: \$a - 1")))
        assertFalse(sameUnder(rule, "SCSS", block("width: 4 % 2.0"), block("width: 4 % 2")))
        assertFalse(sameUnder(rule, "LESS", block("width: @a - 1.0"), block("width: @a - 1")))
        assertFalse(sameUnder(rule, "LESS", block("width: (1.0 + 2)"), block("width: (1 + 2)")))
        assertFalse(sameUnder(rule, "LESS", block("width: 2 * 3.0"), block("width: 2 * 3")))
        assertTrue("a sign is not an operator", sameUnder(rule, "SCSS", block("margin: -0.5px -.5px"), block("margin: -.5px -0.5px")))
    }

    // declarations/14-css-equivalence-rules R3
    fun `test the other exclusions keep their text`() {
        differ("--n: 1.0", "--n: 1")
        DIALECTS.forEach { assertFalse(it, sameUnder(rule, it, "@media (min-width: 0.50em) { a { b: c } }", "@media (min-width: .5em) { a { b: c } }")) }
        DIALECTS.forEach { assertFalse(it, sameUnder(rule, it, "50.0% { b: c }", "50% { b: c }")) }
        DIALECTS.forEach { assertFalse(it, sameUnder(rule, it, "a:nth-child(2.0n) { b: c }", "a:nth-child(2n) { b: c }")) }
        assertFalse(sameUnder(rule, "SCSS", "\$n: 1.0;", "\$n: 1;"))
        assertFalse(sameUnder(rule, "SCSS", "@mixin m(\$a: 1.0) { b: c }", "@mixin m(\$a: 1) { b: c }"))
        assertFalse(sameUnder(rule, "SCSS", "@include m(1.0);", "@include m(1);"))
        assertFalse(sameUnder(rule, "SCSS", block("width: #{1.0}px"), block("width: #{1}px")))
        assertFalse(sameUnder(rule, "LESS", block("width: ~\"1.0px\""), block("width: ~\"1px\"")))
        assertFalse(sameUnder(rule, "LESS", block("width: e(\"1.0\")"), block("width: e(\"1\")")))
        assertFalse(sameUnder(rule, "SCSS", block("margin: { top: 1.0px }"), block("margin: { top: 1px }")))
        assertFalse(sameUnder(rule, "CSS", "a { b: c; /* 1.0 */ }", "a { b: c; /* 1 */ }"))
    }
}
