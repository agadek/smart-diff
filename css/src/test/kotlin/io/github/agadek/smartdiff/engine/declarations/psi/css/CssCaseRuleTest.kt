package io.github.agadek.smartdiff.engine.declarations.psi.css

import com.intellij.testFramework.fixtures.BasePlatformTestCase

/** The case rule on the stylesheet lexers' tokens (declarations/14 R3, R14, R15). */
class CssCaseRuleTest : BasePlatformTestCase() {

    private val rule = CssEquivalenceRules.Case
    private fun same(a: String, b: String) = DIALECTS.forEach { assertTrue("$it: $a ~ $b", sameUnder(rule, it, block(a), block(b))) }
    private fun differ(a: String, b: String) = DIALECTS.forEach { assertFalse("$it: $a !~ $b", sameUnder(rule, it, block(a), block(b))) }

    // declarations/14-css-equivalence-rules R14
    fun `test property names, units and important`() {
        same("COLOR: red", "color: red")
        same("Background-Color: red", "background-color: red")
        same("padding: 10PX", "padding: 10px")
        same("margin: 1EM 2Rem 3VW", "margin: 1em 2rem 3vw")
        same("transition: opacity 1S", "transition: opacity 1s")
        same("transform: rotate(45DEG)", "transform: rotate(45deg)")
        same("width: 1FR", "width: 1fr")
        same("color: red !IMPORTANT", "color: red !important")
        same("color: red !Important", "color: red !important")
    }

    // declarations/14-css-equivalence-rules R14: every known unit
    fun `test every known unit`() {
        for (unit in CssEquivalenceRules.KNOWN_UNITS) same("margin: 1${unit.uppercase()}", "margin: 1$unit")
    }

    // declarations/14-css-equivalence-rules R15
    fun `test what stays different`() {
        differ("color: RED", "color: red")
        differ("font-family: Arial", "font-family: ARIAL")
        differ("animation-name: Spin", "animation-name: spin")
        differ("grid-area: Header", "grid-area: header")
        differ("width: 1FOO", "width: 1foo")
        differ("-WEBKIT-box-shadow: none", "-webkit-box-shadow: none")
        differ("-Webkit-transition: none", "-webkit-transition: none")
        differ("content: 'A'", "content: 'a'")
        differ("background: url(A.png)", "background: url(a.png)")
        differ("width: 1E3px", "width: 1e3px")
    }

    // declarations/14-css-equivalence-rules R15
    fun `test a custom property, a variable and an expression keep their case`() {
        differ("--Brand: red", "--brand: red")
        differ("--size: 10PX", "--size: 10px")
        differ("width: var(--Brand)", "width: var(--brand)")
        differ("width: calc(10PX + 1em)", "width: calc(10px + 1em)")
        assertFalse(sameUnder(rule, "SCSS", "\$Size: 1px;", "\$size: 1px;"))
        assertFalse(sameUnder(rule, "SCSS", block("width: \$Size"), block("width: \$size")))
        assertFalse(sameUnder(rule, "SCSS", block("width: 10PX + 1px"), block("width: 10px + 1px")))
        assertFalse(sameUnder(rule, "LESS", "@Size: 1px;", "@size: 1px;"))
        assertFalse(sameUnder(rule, "LESS", block("width: @a - 10PX"), block("width: @a - 10px")))
    }

    // declarations/14-css-equivalence-rules R3
    fun `test the other exclusions keep their text`() {
        DIALECTS.forEach { assertFalse(it, sameUnder(rule, it, "@media (min-width: 10PX) { a { b: c } }", "@media (min-width: 10px) { a { b: c } }")) }
        DIALECTS.forEach { assertFalse(it, sameUnder(rule, it, "A:HOVER { b: c }", "a:hover { b: c }")) }
        DIALECTS.forEach { assertFalse(it, sameUnder(rule, it, "A { b: c }", "a { b: c }")) }
        assertFalse(sameUnder(rule, "SCSS", block("margin: { TOP: 1px }"), block("margin: { top: 1px }")))
        assertFalse(sameUnder(rule, "SCSS", "@include m(10PX);", "@include m(10px);"))
        assertFalse(sameUnder(rule, "SCSS", block("width: #{10PX}"), block("width: #{10px}")))
        assertFalse(sameUnder(rule, "LESS", ".m(10PX) !IMPORTANT;", ".m(10px) !important;"))
        assertFalse(sameUnder(rule, "CSS", "a { b: c; /* 10PX */ }", "a { b: c; /* 10px */ }"))
    }
}
