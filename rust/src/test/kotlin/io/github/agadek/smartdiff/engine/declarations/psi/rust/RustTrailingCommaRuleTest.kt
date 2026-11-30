package io.github.agadek.smartdiff.engine.declarations.psi.rust

import com.intellij.testFramework.fixtures.BasePlatformTestCase

/** The Rust trailing comma rule on the Rust lexer's tokens (declarations/12 R3, R8, R9). */
class RustTrailingCommaRuleTest : BasePlatformTestCase() {

    private val rule = RustEquivalenceRules.TrailingCommas
    private fun same(a: String, b: String) = assertTrue("$a ~ $b", sameUnder(rule, a, b))
    private fun differ(a: String, b: String) = assertFalse("$a !~ $b", sameUnder(rule, a, b))
    private fun body(code: String) = "fn f() { $code }"

    // declarations/12-rust-equivalence-rules R8
    fun `test before a brace or a bracket`() {
        same(body("let s = S { a: 1, };"), body("let s = S { a: 1 };"))
        same("struct S { a: u8, b: u8, }", "struct S { a: u8, b: u8 }")
        same("enum E { A, B, }", "enum E { A, B }")
        same(body("match x { 1 => a, _ => b, }"), body("match x { 1 => a, _ => b }"))
        same(body("let a = [1, 2,];"), body("let a = [1, 2];"))
        same(body("let [a, b,] = x;"), body("let [a, b] = x;"))
        same(body("let a = [1,];"), body("let a = [1];"))
        same("use std::{fmt, io,};", "use std::{fmt, io};")
    }

    // declarations/12-rust-equivalence-rules R9
    fun `test a container's own tokens with its fields left out keep their commas`() {
        // `{ a, b, }` and `{ a, b }` leave `{ , , }` and `{ , }`, but so do `{ a, b, c }` and `{ a, }`.
        differ("struct S { , , }", "struct S { , }")
        differ("enum E { , }", "enum E { }")
        differ("struct T( , , );", "struct T( , );")
    }

    // declarations/12-rust-equivalence-rules R8
    fun `test before the parenthesis of a call, a fn or a tuple struct`() {
        same(body("f(a, b,);"), body("f(a, b);"))
        same(body("f(a,);"), body("f(a);"))
        same(body("x.m(a,);"), body("x.m(a);"))
        same(body("f()(a,);"), body("f()(a);"))
        same(body("a[0](x,);"), body("a[0](x);"))
        same(body("f::<u8>(a,);"), body("f::<u8>(a);"))
        same("fn f(a: u8, b: u8,) {}", "fn f(a: u8, b: u8) {}")
        same("fn f<T>(a: T,) {}", "fn f<T>(a: T) {}")
        same("struct T(u8, u16,);", "struct T(u8, u16);")
        same("struct T<A>(A,);", "struct T<A>(A);")
        same("enum E { A(u8,) }", "enum E { A(u8) }")
        same(body("let s = Some(1,);"), body("let s = Some(1);"))
    }

    // declarations/12-rust-equivalence-rules R9
    fun `test the comma of a one-element tuple stays`() {
        differ(body("let t = (x,);"), body("let t = (x);"))
        differ("fn f(t: (u8,)) {}", "fn f(t: (u8)) {}")
        differ("fn f() -> (u8,) {}", "fn f() -> (u8) {}")
        differ(body("let (a,) = t;"), body("let (a) = t;"))
        differ(body("match (x,) { _ => 1 }"), body("match (x) { _ => 1 }"))
        differ(body("return (x,);"), body("return (x);"))
        differ(body("let b = a > (1,);"), body("let b = a > (1);"))
        differ(body("let s = Self(a,);"), body("let s = Self(a);"))
    }

    // declarations/12-rust-equivalence-rules R9
    fun `test a tuple loses its comma when another stays`() {
        same(body("let t = (a, b,);"), body("let t = (a, b);"))
        same("fn f(t: (u8, u16,)) {}", "fn f(t: (u8, u16)) {}")
    }

    // declarations/12-rust-equivalence-rules R9
    fun `test a generic list keeps its comma`() {
        differ("fn f<T,>() {}", "fn f<T>() {}")
        differ("type A = Vec<u8,>;", "type A = Vec<u8>;")
    }

    // declarations/12-rust-equivalence-rules R3
    fun `test commas inside a macro or an attribute stay`() {
        differ(body("let v = vec![1, 2,];"), body("let v = vec![1, 2];"))
        differ(body("println!(\"{}\", a,);"), body("println!(\"{}\", a);"))
        differ("#[derive(Debug, Clone,)]\nstruct S;", "#[derive(Debug, Clone)]\nstruct S;")
        differ("macro_rules! m { (a,) => {}; }", "macro_rules! m { (a) => {}; }")
        same(body("f(m!(a, b,),);"), body("f(m!(a, b,));"))
    }
}
