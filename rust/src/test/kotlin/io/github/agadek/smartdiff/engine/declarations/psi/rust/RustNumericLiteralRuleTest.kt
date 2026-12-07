package io.github.agadek.smartdiff.engine.declarations.psi.rust

import com.intellij.testFramework.fixtures.BasePlatformTestCase

/** The Rust numeric literal rule on the Rust lexer's tokens (declarations/12 R3 to R5). */
class RustNumericLiteralRuleTest : BasePlatformTestCase() {

    private val rule = RustEquivalenceRules.NumericLiterals
    private fun wrap(expr: String) = "fn f() { let x = $expr; }"
    private fun same(a: String, b: String) = assertTrue("$a ~ $b", sameUnder(rule, wrap(a), wrap(b)))
    private fun differ(a: String, b: String) = assertFalse("$a !~ $b", sameUnder(rule, wrap(a), wrap(b)))

    // declarations/12-rust-equivalence-rules R4
    fun `test integers in every base with underscores`() {
        for (other in listOf("0xFF", "0xff", "0o377", "0b1111_1111", "2_5_5")) same("255", other)
        same("1_000u32", "1000u32")
        same("0xFFu8", "255u8")
        same("1_u32", "1u32")
    }

    // declarations/12-rust-equivalence-rules R4
    fun `test floats with exponents, underscores and a dot`() {
        same("1e3", "1000.0")
        same("1000.0", "1_000.0")
        same("1f32", "1.0f32")
        same("2.", "2.0")
        same("2.5e1", "25.0")
        same("1E-3_f64", "0.001f64")
    }

    // declarations/12-rust-equivalence-rules R5
    fun `test the type and suffix stay`() {
        differ("1", "1u8")
        differ("1", "1.0")
        differ("1u32", "1i32")
        differ("1.0", "1.0f64")
        differ("0x1f32", "1f32")
        same("0x1f32", "7986")
        differ("0.30000000000000004", "0.3")
    }

    // declarations/12-rust-equivalence-rules R5
    fun `test a tuple index and a method receiver keep their text`() {
        differ("t.0x0", "t.0")
        differ("x.0.1", "x.0.10")
        same("1.max(0x2)", "1.max(2)")
        differ("1.max(2)", "1.0.max(2)")
        same("1.0.max(2.0)", "1.0.max(2.00)")
        same("0x1.max(2)", "1.max(2)")
    }

    // declarations/12-rust-equivalence-rules R5
    fun `test an unknown suffix keeps its text`() {
        differ("1_0u7", "10u7")
    }

    // declarations/12-rust-equivalence-rules R3
    fun `test literals inside a macro or an attribute keep their text`() {
        differ("println!(\"{}\", 0xFF)", "println!(\"{}\", 255)")
        differ("m![1.0]", "m![1.00]")
        assertFalse(sameUnder(rule, "#[cfg(x = 0xFF)]\nfn f() {}", "#[cfg(x = 255)]\nfn f() {}"))
        same("m!(a) + 0xFF", "m!(a) + 255")
    }
}
