package io.github.agadek.smartdiff.engine.declarations.psi.css

import com.intellij.testFramework.fixtures.BasePlatformTestCase

/** The hex colour rule on the stylesheet lexers' tokens (declarations/14 R3 to R5). */
class CssHexColorRuleTest : BasePlatformTestCase() {

    private val rule = CssEquivalenceRules.HexColors
    private fun same(a: String, b: String) = DIALECTS.forEach { assertTrue("$it: $a ~ $b", sameUnder(rule, it, block(a), block(b))) }
    private fun differ(a: String, b: String) = DIALECTS.forEach { assertFalse("$it: $a !~ $b", sameUnder(rule, it, block(a), block(b))) }

    // declarations/14-css-equivalence-rules R4
    fun `test letter case and short form`() {
        same("color: #FFF", "color: #fff")
        same("color: #ffffff", "color: #fff")
        same("color: #FFFFFF", "color: #fff")
        same("color: #FFFFFF", "color: #ffffff")
        same("color: #ffff", "color: #ffffffff")
        same("color: #AABBCC", "color: #abc")
        same("color: #AABBCCDD", "color: #aabbccdd")
        same("border: 1px solid #FFF; color: #000000", "border: 1px solid #fff; color: #000")
        same("background: linear-gradient(#FFF, #000000)", "background: linear-gradient(#fff, #000)")
    }

    // declarations/14-css-equivalence-rules R5
    fun `test what stays different`() {
        differ("color: #fff", "color: white")
        differ("color: #fff", "color: rgb(255 255 255)")
        differ("color: #ffffff", "color: #fffffe")
        differ("color: #abcdef", "color: #abc")
        differ("color: #abcd", "color: #abc")
        differ("color: #12345", "color: #123450")
    }

    // declarations/14-css-equivalence-rules R3
    fun `test a selector, a custom property and the other exclusions keep their text`() {
        DIALECTS.forEach { assertFalse(it, sameUnder(rule, it, "#Fff { color: red }", "#fff { color: red }")) }
        DIALECTS.forEach { assertFalse(it, sameUnder(rule, it, "a#FFF { color: red }", "a#fff { color: red }")) }
        differ("--brand: #FFF", "--brand: #fff")
        DIALECTS.forEach { assertFalse(it, sameUnder(rule, it, "@media (min-width: 1px) { a { b: c } } #FFF { b: c }", "@media (min-width: 1px) { a { b: c } } #fff { b: c }")) }
        assertFalse(sameUnder(rule, "SCSS", "\$c: #FFF;", "\$c: #fff;"))
        assertFalse(sameUnder(rule, "LESS", "@c: #FFF;", "@c: #fff;"))
        assertFalse(sameUnder(rule, "SCSS", block("color: #{#FFF}"), block("color: #{#fff}")))
        assertFalse(sameUnder(rule, "LESS", block("color: ~\"#FFF\""), block("color: ~\"#fff\"")))
        assertFalse(sameUnder(rule, "SCSS", "@include m(#FFF);", "@include m(#fff);"))
        assertFalse(sameUnder(rule, "CSS", "a { color: red; /* #FFF */ }", "a { color: red; /* #fff */ }"))
        assertFalse(sameUnder(rule, "SCSS", block("margin: { top: 1px; color: #FFF }"), block("margin: { top: 1px; color: #fff }")))
    }
}
