package io.github.agadek.smartdiff.engine.declarations.psi.css

import com.intellij.testFramework.fixtures.BasePlatformTestCase

/** The string rule on the stylesheet lexers' tokens (declarations/14 R3, R10, R11). */
class CssStringRuleTest : BasePlatformTestCase() {

    private val rule = CssEquivalenceRules.Strings
    private fun same(a: String, b: String) = DIALECTS.forEach { assertTrue("$it: $a ~ $b", sameUnder(rule, it, block(a), block(b))) }
    private fun differ(a: String, b: String) = DIALECTS.forEach { assertFalse("$it: $a !~ $b", sameUnder(rule, it, block(a), block(b))) }

    // declarations/14-css-equivalence-rules R10
    fun `test single and double quotes`() {
        same("content: 'a'", "content: \"a\"")
        same("content: 'it\\'s'", "content: \"it's\"")
        same("content: \"a\\\"b\"", "content: 'a\"b'")
        same("content: 'a\\\\b'", "content: \"a\\\\b\"")
        same("content: ''", "content: \"\"")
        same("font-family: 'Arial', \"Helvetica\"", "font-family: \"Arial\", 'Helvetica'")
        same("background: url('x.png')", "background: url(\"x.png\")")
        same("src: url('x.woff2') format('woff2')", "src: url(\"x.woff2\") format(\"woff2\")")
    }

    // declarations/14-css-equivalence-rules R10
    fun `test an unquoted url is the quoted one`() {
        same("background: url(x.png)", "background: url(\"x.png\")")
        same("background: url(x.png)", "background: url('x.png')")
        same("background: url(data:image/png;base64,AAA==)", "background: url(\"data:image/png;base64,AAA==\")")
        same("background: url(/a/b.png?x=1#y)", "background: url('/a/b.png?x=1#y')")
    }

    // declarations/14-css-equivalence-rules R11
    fun `test what stays different`() {
        differ("font-family: \"Arial\"", "font-family: Arial")
        differ("font-family: 'Arial'", "font-family: Arial")
        differ("content: 'a'", "content: 'b'")
        differ("content: '\\41'", "content: 'A'")
        differ("content: '\\41 b'", "content: \"\\41 b\"")
        differ("content: \"a\\\nb\"", "content: 'a\\\nb'")
        differ("background: url(a b)", "background: url(\"a b\")")
        differ("background: url(x\\(y.png)", "background: url(\"x\\(y.png\")")
    }

    // declarations/14-css-equivalence-rules R11
    fun `test an interpolation, a variable and a Less escape keep their text`() {
        assertFalse(sameUnder(rule, "SCSS", block("content: \"a#{\$b}c\""), block("content: 'a#{\$b}c'")))
        assertFalse(sameUnder(rule, "SCSS", block("background: url(\$path)"), block("background: url(\"\$path\")")))
        assertFalse(sameUnder(rule, "SCSS", block("background: url(#{\$path}/x.png)"), block("background: url(\"#{\$path}/x.png\")")))
        assertFalse(sameUnder(rule, "LESS", block("background: url(@path)"), block("background: url(\"@path\")")))
        assertFalse(sameUnder(rule, "LESS", block("width: ~'calc(1px + 2px)'"), block("width: ~\"calc(1px + 2px)\"")))
        assertFalse(sameUnder(rule, "LESS", block("width: e('a')"), block("width: e(\"a\")")))
        assertFalse(sameUnder(rule, "LESS", block("width: %('%d', 1)"), block("width: %(\"%d\", 1)")))
    }

    // declarations/14-css-equivalence-rules R3
    fun `test the other exclusions keep their text`() {
        differ("--font: 'a'", "--font: \"a\"")
        DIALECTS.forEach { assertFalse(it, sameUnder(rule, it, "a[href='x'] { b: c }", "a[href=\"x\"] { b: c }")) }
        DIALECTS.forEach { assertFalse(it, sameUnder(rule, it, "@charset 'utf-8'; a { b: c }", "@charset \"utf-8\"; a { b: c }")) }
        DIALECTS.forEach { assertFalse(it, sameUnder(rule, it, "@import 'a.css'; a { b: c }", "@import \"a.css\"; a { b: c }")) }
        assertFalse(sameUnder(rule, "SCSS", "\$s: 'a';", "\$s: \"a\";"))
        assertFalse(sameUnder(rule, "SCSS", "@include m('a');", "@include m(\"a\");"))
        assertFalse(sameUnder(rule, "SCSS", block("margin: { top: 'a' }"), block("margin: { top: \"a\" }")))
        assertFalse(sameUnder(rule, "CSS", "a { b: c; /* 'x' */ }", "a { b: c; /* \"x\" */ }"))
    }
}
