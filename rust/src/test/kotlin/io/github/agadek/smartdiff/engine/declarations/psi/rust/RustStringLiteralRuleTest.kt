package io.github.agadek.smartdiff.engine.declarations.psi.rust

import com.intellij.testFramework.fixtures.BasePlatformTestCase

/** The Rust string literal rule on the Rust lexer's tokens (declarations/12 R3, R6, R7). */
class RustStringLiteralRuleTest : BasePlatformTestCase() {

    private val rule = RustEquivalenceRules.StringLiterals
    private fun wrap(expr: String) = "fn f() { let s = $expr; }"
    private fun same(a: String, b: String) = assertTrue("$a ~ $b", sameUnder(rule, wrap(a), wrap(b)))
    private fun differ(a: String, b: String) = assertFalse("$a !~ $b", sameUnder(rule, wrap(a), wrap(b)))

    // declarations/12-rust-equivalence-rules R6
    fun `test strings and raw strings for the same characters`() {
        for (other in listOf("\"\\u{41}\"", "\"A\"", "r\"A\"", "r#\"A\"#", "r##\"A\"##", "\"\\u{0_041}\"")) same("\"\\x41\"", other)
        same("r#\"a\"b\"#", "\"a\\\"b\"")
        same("\"\\t\"", "\"\t\"")
        same("\"\\n\\r\\\\\\0\"", "\"\\u{a}\\u{d}\\x5c\\x00\"")
        same("\"\\'\"", "\"'\"")
        same("\"é\"", "\"\\u{e9}\"")
        same("\"😀\"", "\"\\u{1F600}\"")
    }

    // declarations/12-rust-equivalence-rules R6
    fun `test characters for the same character`() {
        same("'\\''", "'\\x27'")
        same("'a'", "'\\u{61}'")
        same("'\"'", "'\\\"'")
    }

    // declarations/12-rust-equivalence-rules R6
    fun `test byte strings, bytes and C strings within their kind`() {
        same("b\"a\"", "b\"\\x61\"")
        same("b\"\\xff\"", "b\"\\xFF\"")
        same("br\"a\"", "b\"a\"")
        same("br#\"a\"b\"#", "b\"a\\\"b\"")
        same("b'a'", "b'\\x61'")
        same("c\"a\"", "c\"\\x61\"")
        same("cr\"é\"", "c\"\\u{e9}\"")
        same("c\"é\"", "c\"\\xc3\\xa9\"")
    }

    // declarations/12-rust-equivalence-rules R7
    fun `test kinds stay apart`() {
        differ("\"a\"", "'a'")
        differ("\"a\"", "b\"a\"")
        differ("b\"a\"", "c\"a\"")
        differ("b'a'", "'a'")
        differ("r\"a\"", "br\"a\"")
    }

    // declarations/12-rust-equivalence-rules R7
    fun `test escapes that keep their text`() {
        differ("\"a\\\n    b\"", "\"ab\"")
        differ("\"\\q\"", "\"q\"")
        differ("\"\\x80\"", "\"\\u{80}\"")
        differ("b\"\\u{61}\"", "b\"a\"")
        differ("\"\\u{D800}\"", "\"\\u{d800}\"")
        differ("c\"\\0\"", "c\"\\x00\"")
    }

    // declarations/12-rust-equivalence-rules R3
    fun `test strings inside a macro or an attribute keep their text`() {
        differ("println!(\"\\x41\")", "println!(\"A\")")
        differ("format!(r\"a\")", "format!(\"a\")")
        assertFalse(sameUnder(rule, "#[doc = \"\\x41\"]\nfn f() {}", "#[doc = \"A\"]\nfn f() {}"))
        same("(m!(a), \"\\x41\")", "(m!(a), \"A\")")
    }
}
