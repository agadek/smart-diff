package io.github.agadek.smartdiff.engine.declarations.psi.rust

import com.intellij.testFramework.fixtures.BasePlatformTestCase

/** The Rust redundant parentheses rule on the Rust lexer's tokens (declarations/12 R3, R10, R11). */
class RustRedundantParenthesesRuleTest : BasePlatformTestCase() {

    private val rule = RustEquivalenceRules.RedundantParentheses
    private fun body(code: String) = "fn f() { $code }"
    private fun same(a: String, b: String) = assertTrue("$a ~ $b", sameUnder(rule, body(a), body(b)))
    private fun differ(a: String, b: String) = assertFalse("$a !~ $b", sameUnder(rule, body(a), body(b)))

    // declarations/12-rust-equivalence-rules R10
    fun `test after an assignment`() {
        same("let x = (a + b);", "let x = a + b;")
        same("x = (a);", "x = a;")
        for (op in listOf("+=", "-=", "*=", "/=", "%=", "^=", "&=", "|=", ">>=", "<<=")) same("x $op (a + b);", "x $op a + b;")
        same("let x = (a)", "let x = a")
        assertTrue(sameUnder(rule, "const X: u8 = (1 + 2);", "const X: u8 = 1 + 2;"))
        assertTrue(sameUnder(rule, "static X: u8 = (1);", "static X: u8 = 1;"))
        assertTrue(sameUnder(rule, "enum E { A = (1), B }", "enum E { A = 1, B }"))
    }

    // declarations/12-rust-equivalence-rules R10
    fun `test after return and break`() {
        same("return (a + b);", "return a + b;")
        same("loop { break (a); }", "loop { break a; }")
        same("'l: loop { break 'l (a); }", "'l: loop { break 'l a; }")
        same("match x { _ => return (a), }", "match x { _ => return a, }")
        same("return (a)", "return a")
    }

    // declarations/12-rust-equivalence-rules R10
    fun `test around a condition`() {
        same("if (a == b) {}", "if a == b {}")
        same("if a {} else if (b) {}", "if a {} else if b {}")
        same("while (i < n) {}", "while i < n {}")
        same("match (x) { _ => 1 }", "match x { _ => 1 }")
    }

    // declarations/12-rust-equivalence-rules R10
    fun `test around an argument and inside another pair`() {
        same("f((a + b));", "f(a + b);")
        same("f(a, (b + c));", "f(a, b + c);")
        same("f((a), b);", "f(a, b);")
        same("let x = ((a));", "let x = a;")
        same("let a = [(1 + 2), 3];", "let a = [1 + 2, 3];")
        same("return (m!(a));", "return m!(a);")
    }

    // declarations/12-rust-equivalence-rules R11
    fun `test parentheses that stay`() {
        differ("let t = (a, b);", "let t = a, b;")
        differ("let u = ();", "let u = ;")
        differ("if (S { a: 1 } == s) {}", "if S { a: 1 } == s {}")
        differ("let x = (a + b).abs();", "let x = a + b.abs();")
        differ("let x = (-1i32).pow(2);", "let x = -1i32.pow(2);")
        differ("let y = (|x| x)(1);", "let y = |x| x(1);")
        differ("let n = (a..b).len();", "let n = a..b.len();")
        differ("let r = &(x);", "let r = &x;")
        differ("let r = *(x);", "let r = *x;")
        differ("let r = (..b);", "let r = ..b;")
        differ("let r = (..=b);", "let r = ..=b;")
        differ("let c = (a as u8 < b);", "let c = a as u8 < b;")
        differ("let c = a >= (b);", "let c = a >= b;")
        differ("let c = a <= (b);", "let c = a <= b;")
        differ("let x = (a)?;", "let x = a?;")
        differ("let x = (a) as u8;", "let x = a as u8;")
        differ("let x = (a) * b;", "let x = a * b;")
        differ("for x in (v) {}", "for x in v {}")
        differ("match x { _ => (a), }", "match x { _ => a, }")
        assertFalse(sameUnder(rule, "fn f<'a>(x: &'a (dyn T + Send)) {}", "fn f<'a>(x: &'a dyn T + Send) {}"))
    }

    // declarations/12-rust-equivalence-rules R3
    fun `test parentheses inside a macro or an attribute stay`() {
        differ("m!((a));", "m!(a);")
        differ("let x = vec![(1 + 2)];", "let x = vec![1 + 2];")
        assertFalse(sameUnder(rule, "#[cfg((a))]\nfn f() {}", "#[cfg(a)]\nfn f() {}"))
    }
}
