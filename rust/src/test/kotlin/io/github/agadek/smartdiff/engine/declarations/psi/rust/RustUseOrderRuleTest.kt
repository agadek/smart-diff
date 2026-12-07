package io.github.agadek.smartdiff.engine.declarations.psi.rust

import com.intellij.testFramework.fixtures.BasePlatformTestCase

/** The Rust `use` order rule on the Rust lexer's tokens (declarations/12 R3, R12 to R14). */
class RustUseOrderRuleTest : BasePlatformTestCase() {

    private val rule = RustEquivalenceRules.UseOrder
    private fun same(a: String, b: String) = assertTrue("$a ~ $b", sameUnder(rule, a, b))
    private fun differ(a: String, b: String) = assertFalse("$a !~ $b", sameUnder(rule, a, b))

    // declarations/12-rust-equivalence-rules R12
    fun `test use declarations of one scope are a set`() {
        same("use std::io;\nuse std::fmt;\n", "use std::fmt;\nuse std::io;\n")
        same("use a::b;\n\nuse c::d;\nuse e;\n", "use e;\nuse c::d;\nuse a::b;\n")
        same("use a; use b; use c;", "use c; use a; use b;")
    }

    // declarations/12-rust-equivalence-rules R12
    fun `test brace groups are sets`() {
        same("use std::{fmt, io};", "use std::{io, fmt};")
        same("use std::{io::{Read, Write}, fmt};", "use std::{fmt, io::{Write, Read}};")
        same("use std::{self, fmt};", "use std::{fmt, self};")
        same("use a::{b, c,};\nuse d;", "use d;\nuse a::{c, b,};")
        differ("use a::{b, c,};", "use a::{b, c};")
    }

    // declarations/12-rust-equivalence-rules R12, R13
    fun `test an alias and a visibility stay with their path`() {
        same("use a::b as c;\nuse d;", "use d;\nuse a::b as c;")
        same("pub use a;\npub(crate) use b;\npub(in crate::x) use c;\nuse d;", "use d;\npub(in crate::x) use c;\npub(crate) use b;\npub use a;")
        differ("use a as x;\nuse b as y;", "use a as y;\nuse b as x;")
        differ("pub use a;\nuse b;", "use a;\npub use b;")
        differ("use a::b;\nuse c;", "use a::d;\nuse c;")
        differ("use std::{fmt as f, io};", "use std::{fmt, io as f};")
    }

    // declarations/12-rust-equivalence-rules R13
    fun `test what stays a change`() {
        differ("#[cfg(x)]\nuse a;\nuse b;", "#[cfg(x)]\nuse b;\nuse a;")
        differ("/// doc\nuse a;\nuse b;", "/// doc\nuse b;\nuse a;")
        differ("use a; // why\nuse b;", "use b;\nuse a; // why")
        differ("use b;\n// group\nuse a;", "use a;\n// group\nuse b;")
        differ("use a::{b /* x */, c};", "use a::{c, b /* x */};")
        differ("fn f() { use a; use b; }", "fn f() { use b; use a; }")
        differ("extern crate a;\nextern crate b;", "extern crate b;\nextern crate a;")
        differ("use a;\nextern crate x;\nuse b;", "use b;\nextern crate x;\nuse a;")
        differ("mod a;\nmod b;", "mod b;\nmod a;")
    }

    // declarations/12-rust-equivalence-rules R14
    fun `test an inline module is a scope of its own`() {
        same("mod m { use a; use b; }", "mod m { use b; use a; }")
        same("pub mod m { use x::{b, a}; }", "pub mod m { use x::{a, b}; }")
        differ("mod m { use a; }\nuse b;", "mod m { use b; }\nuse a;")
    }

    // declarations/12-rust-equivalence-rules R3
    fun `test a use inside a macro stays`() {
        differ("m! { use a; use b; }", "m! { use b; use a; }")
        differ("use a;\nm!();\nuse b;", "use b;\nm!();\nuse a;")
    }
}
