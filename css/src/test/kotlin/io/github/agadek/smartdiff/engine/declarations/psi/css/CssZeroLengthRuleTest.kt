package io.github.agadek.smartdiff.engine.declarations.psi.css

import com.intellij.testFramework.fixtures.BasePlatformTestCase

/** The zero length rule on the stylesheet lexers' tokens (declarations/14 R3, R8, R9). */
class CssZeroLengthRuleTest : BasePlatformTestCase() {

    private val rule = CssEquivalenceRules.ZeroLengths
    private fun same(a: String, b: String) = DIALECTS.forEach { assertTrue("$it: $a ~ $b", sameUnder(rule, it, block(a), block(b))) }
    private fun differ(a: String, b: String) = DIALECTS.forEach { assertFalse("$it: $a !~ $b", sameUnder(rule, it, block(a), block(b))) }

    // declarations/14-css-equivalence-rules R8
    fun `test a whole zero length component loses its unit`() {
        same("margin: 0px", "margin: 0")
        same("padding: 0 0em 0.0rem 0PX", "padding: 0 0 0 0")
        same("margin: 0px auto", "margin: 0 auto")
        same("top: 0px !important", "top: 0 !important")
        same("box-shadow: 0px 0px 1px red, 0px 1px 0 blue", "box-shadow: 0 0 1px red, 0 1px 0 blue")
        same("text-shadow: 0px 0px 2px #000", "text-shadow: 0 0 2px #000")
        same("background-position: 0px 0px", "background-position: 0 0")
        same("MARGIN: 0px", "MARGIN: 0")
    }

    // declarations/14-css-equivalence-rules R8: every listed unit
    fun `test every listed length unit`() {
        for (unit in listOf("px", "em", "rem", "ex", "ch", "vw", "vh", "vmin", "vmax", "cm", "mm", "in", "pt", "pc", "q")) {
            same("margin: 0$unit", "margin: 0")
        }
    }

    // declarations/14-css-equivalence-rules R8: every listed property
    fun `test every listed property`() {
        for (property in CssEquivalenceRules.ZERO_LENGTH_PROPERTIES) same("$property: 0px", "$property: 0")
        assertTrue(CssEquivalenceRules.ZERO_LENGTH_PROPERTIES.containsAll(
            listOf("margin-top", "padding-left", "top", "inset", "width", "min-height", "max-width", "border-width", "border-left-width",
                "border-radius", "border-top-left-radius", "outline-width", "outline-offset", "gap", "row-gap", "column-gap",
                "letter-spacing", "word-spacing", "text-indent", "background-position", "background-size", "box-shadow", "text-shadow"),
        ))
    }

    // declarations/14-css-equivalence-rules R9
    fun `test what stays different`() {
        differ("margin: 0%", "margin: 0")
        for (unit in listOf("s", "ms", "deg", "fr", "%", "turn", "dppx")) differ("margin: 0$unit", "margin: 0")
        differ("width: calc(0px + 1em)", "width: calc(0 + 1em)")
        differ("width: min(0px, 1em)", "width: min(0, 1em)")
        differ("width: clamp(0px, 1em, 2em)", "width: clamp(0, 1em, 2em)")
        differ("transform: translate(0px)", "transform: translate(0)")
        differ("flex: 1 1 0px", "flex: 1 1 0")
        differ("flex-basis: 0px", "flex-basis: 0")
        differ("line-height: 0px", "line-height: 0")
        differ("transition-delay: 0px", "transition-delay: 0")
        differ("margin: -0px", "margin: -0")
        differ("margin: 0px/1px", "margin: 0/1px")
        differ("margin: 10px", "margin: 1")
        differ("--gap: 0px", "--gap: 0")
        differ("box-shadow: 0px 0px 1px rgba(0px, 0, 0, 0)", "box-shadow: 0 0 1px rgba(0, 0, 0, 0)")
    }

    // declarations/14-css-equivalence-rules R3, R9
    fun `test the other exclusions keep their text`() {
        DIALECTS.forEach { assertFalse(it, sameUnder(rule, it, "@media (min-width: 0px) { a { b: c } }", "@media (min-width: 0) { a { b: c } }")) }
        DIALECTS.forEach { assertFalse(it, sameUnder(rule, it, "a:nth-child(0px) { b: c }", "a:nth-child(0) { b: c }")) }
        assertFalse(sameUnder(rule, "SCSS", "\$m: 0px;", "\$m: 0;"))
        assertFalse(sameUnder(rule, "SCSS", "@include m(0px);", "@include m(0);"))
        assertFalse(sameUnder(rule, "SCSS", block("margin: \$a + 0px"), block("margin: \$a + 0")))
        assertFalse(sameUnder(rule, "SCSS", block("margin: 0px#{\$a}"), block("margin: 0#{\$a}")))
        assertFalse(sameUnder(rule, "SCSS", block("margin: { top: 0px }"), block("margin: { top: 0 }")))
        assertFalse(sameUnder(rule, "LESS", block("margin: ~\"0px\""), block("margin: ~\"0\"")))
        assertFalse(sameUnder(rule, "LESS", ".m(0px);", ".m(0);"))
        assertFalse(sameUnder(rule, "CSS", "a { margin: 1px; /* 0px */ }", "a { margin: 1px; /* 0 */ }"))
    }
}
