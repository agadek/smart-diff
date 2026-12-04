package io.github.agadek.smartdiff.engine.declarations.psi.css

import com.intellij.testFramework.fixtures.BasePlatformTestCase

/** The last semicolon rule on the stylesheet lexers' tokens (declarations/14 R3, R12, R13). */
class CssLastSemicolonRuleTest : BasePlatformTestCase() {

    private val rule = CssEquivalenceRules.LastSemicolon
    private fun same(a: String, b: String) = DIALECTS.forEach { assertTrue("$it: $a ~ $b", sameUnder(rule, it, a, b)) }
    private fun differ(a: String, b: String) = DIALECTS.forEach { assertFalse("$it: $a !~ $b", sameUnder(rule, it, a, b)) }

    // declarations/14-css-equivalence-rules R12
    fun `test the semicolon after the last declaration`() {
        same("a { color: red }", "a { color: red; }")
        same("a { color: red; margin: 0 }", "a { color: red; margin: 0; }")
        same("a { color: red;\n}", "a { color: red }")
        same("a { color: red !important; }", "a { color: red !important }")
        same("a { color: red; } b { color: blue; }", "a { color: red } b { color: blue }")
        same("@media screen { a { color: red; } }", "@media screen { a { color: red } }")
        same("@font-face { src: url(x.woff); }", "@font-face { src: url(x.woff) }")
    }

    // declarations/14-css-equivalence-rules R12, in the dialects with nesting
    fun `test a nested rule set`() {
        assertTrue(sameUnder(rule, "SCSS", "a { color: red; b { color: blue; } }", "a { color: red; b { color: blue } }"))
        assertTrue(sameUnder(rule, "LESS", "a { color: red; b { color: blue; } }", "a { color: red; b { color: blue } }"))
    }

    // declarations/14-css-equivalence-rules R13
    fun `test what stays different`() {
        differ("a { color: red; margin: 0 }", "a { color: red margin: 0 }")
        differ("a { color: red; margin: 0; }", "a { color: red margin: 0; }")
        differ("a { color: red; /* c */ }", "a { color: red /* c */ }")
        differ("a { color: red; }", "a { color: blue }")
    }

    // declarations/14-css-equivalence-rules R13
    fun `test the semicolon of an include, a mixin call and a custom property stays`() {
        assertFalse(sameUnder(rule, "SCSS", "a { @include m; }", "a { @include m }"))
        assertFalse(sameUnder(rule, "SCSS", "a { @extend %p; }", "a { @extend %p }"))
        assertFalse(sameUnder(rule, "SCSS", "a { color: red; @include m; }", "a { color: red; @include m }"))
        assertFalse(sameUnder(rule, "LESS", "a { .m(); }", "a { .m() }"))
        assertFalse(sameUnder(rule, "LESS", "a { .m; }", "a { .m }"))
        assertFalse(sameUnder(rule, "SCSS", "\$a: 1; b { c: d }", "\$a: 1 b { c: d }"))
        differ("a { --x: 1; }", "a { --x: 1 }")
    }

    // declarations/14-css-equivalence-rules R3
    fun `test a declaration inside a nested property block keeps its semicolon`() {
        assertFalse(sameUnder(rule, "SCSS", "a { margin: { top: 1px; } }", "a { margin: { top: 1px } }"))
        assertFalse(sameUnder(rule, "SCSS", "a { font: bold { family: x; } }", "a { font: bold { family: x } }"))
    }
}
