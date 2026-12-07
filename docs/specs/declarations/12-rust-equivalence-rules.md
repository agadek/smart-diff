# Rust equivalence rules

Status: implemented, 2026-11-30

**Description:** Adds Rust [equivalence rules](../../GLOSSARY.md#equivalence-rule) to the opt-in "Mark rewrite-only changes" option of [declarations/08](08-equivalence-rules.md), so a [changed](../../GLOSSARY.md#changed) Rust [declaration](../../GLOSSARY.md#declaration) or file region whose only differences are literal, trailing comma, parenthesis or `use` order rewrites can be [rewrite-only](../../GLOSSARY.md#rewrite-only), as Java, Kotlin, Scala, JavaScript, Python and Go ones can.

**Use case:** A reviewer opens a diff where `rustfmt` and a Clippy clean-up pass touched a crate: `unused_parens` dropped parentheses around a returned value and an `if` condition, `unreadable_literal` added underscores to `0xFFFFFFFF`, `rustfmt` sorted the `use` declarations and added trailing commas, and one function also got a real fix. With the option on, the rewritten declarations and the file region show as `rewrite-only`, the reviewer hides them with the filter, and the outline lists the fix alone.

## Requirements

- **R1** Every requirement of declarations/08 other than its Java rules (R10 to R12) holds for Rust declarations and file regions, with the rules below.
- **R2** The settings page lists a "Rust" group after the "Go" group, with one checkbox per rule, all on by default, also for a user who turned another rule off, and enabled only while the option is on. Turning a Rust rule off never changes another language's rules.
- **R3** No rule changes a token inside a macro invocation's delimiters (`name!( … )`, `name![ … ]`, `name!{ … }`, the body of `macro_rules! name { … }`) or inside an attribute (`#[ … ]`, `#![ … ]`): a macro and an attribute see their arguments as token trees, and a procedural macro can see a literal's exact text. `println!("\x41")` against `println!("A")` stays a change; `let s = "\x41";` against `let s = "A";` is the same.
- **R4** The **numeric literal** rule: an integer literal in decimal, `0x`, `0o` or `0b`, with or without underscores, and a float literal with or without an exponent and underscores, are the same when they have the same exact value and the same suffix, or both none. `255`, `0xFF`, `0xff`, `0o377`, `0b1111_1111` and `2_5_5` are the same, as are `1_000u32` and `1000u32`, `1e3`, `1000.0` and `1_000.0`, `1f32` and `1.0f32`, and `2.` and `2.0`.
- **R5** Under the numeric literal rule, these stay different: `1` and `1u8` (an unsuffixed literal's type comes from inference), `1` and `1.0`, `1u32` and `1i32`, `1.0` and `1.0f64`, two floats that round to the same value but differ exactly, and `0x1f32` and `1f32` (`0x1f32` is the integer 7986). A tuple index (`x.0`, `x.0.1`) and the receiver of a method call (`1.max(2)`) keep their text and their meaning.
- **R6** The **string literal** rule: a string (`"…"`) and a raw string (`r"…"`, `r#"…"#` with any number of `#`) are the same when they stand for the same characters, and so are two character literals. `"\x41"`, `"\u{41}"`, `"A"` and `r"A"` are the same, as are `r#"a"b"#` and `"a\"b"`, `'\''` and `'\x27'`, and `"\t"` and a string with a literal tab. Byte strings and raw byte strings (`b"…"`, `br"…"`) are the same as each other when they stand for the same bytes, byte literals (`b'…'`) likewise, and C strings (`c"…"`, `cr"…"`) likewise.
- **R7** Under the string literal rule, these stay different: a string and a character (`"a"` and `'a'`), a string and a byte string, a byte string and a C string, and a byte literal and a character. A literal with a line continuation (a `\` before a line break), an invalid or unknown escape, or a suffix keeps its text.
- **R8** The **trailing comma** rule: a comma right before `}` or `]` is the same as no comma (struct literals, `match` arms, array expressions, slice patterns and `use` brace groups), and so is a comma right before the `)` of a call's arguments or a `fn` parameter list. `S { a: 1, }` and `S { a: 1 }`, `[1, 2,]` and `[1, 2]`, `f(a, b,)` and `f(a, b)`, and `fn f(a: u8,)` and `fn f(a: u8)` are the same.
- **R9** Under the trailing comma rule, the comma that makes a one-element tuple stays: `(x,)` and `(x)`, the type `(T,)` and `(T)`, and the pattern `(a,)` and `(a)` stay different. A comma before the `)` of any other pair is the same as none only when another top-level comma stays in it: `(a, b,)` and `(a, b)` are the same. A comma in a generic argument or parameter list (`<T,>`) stays a change. A trailing comma in a struct, enum, tuple struct or variant definition stays a change too: its fields and variants are declarations of their own, compared on their own, so its own tokens keep only the commas between them, and `{ a, b, }` and `{ a, b }` leave the same `{ , , }` and `{ , }` as `{ a, b, c }` and `{ a, }`.
- **R10** The **redundant parentheses** rule, modelled on rustc's `unused_parens` lint: parentheses around a whole expression are the same as no parentheses after `=` (in `let`, `const`, `static` and assignments) and every compound assignment (`+=` to `>>=`) when `;`, `,`, `)`, `}` or the end of the tokens follows; after `return`, `break` and `break 'label` when `;`, `,`, `}` or the end of the tokens follows; around a whole `if`, `while` or `match` condition, when `{` follows; and around a whole argument or array element, or directly inside another pair, when `,`, `)` or `]` follows.
- **R11** Under the redundant parentheses rule, these keep their parentheses: content with a top-level `,` (a tuple), the unit `()`, content with a `{` anywhere (`if (S { a: 1 } == s) {}` needs them), an operand such as a method receiver (`(a + b).abs()`, `(-1i32).pow(2)`, `(a..b).len()`), a closure call (`(|x| x)(1)`), `&(x)` and `*(x)`, content that starts with `..`, content with `as Type <` (`(a as u8 < b)`), parentheses after `<=` and `>=`, and parentheses after a lifetime that is not a `break` label (`&'a (dyn T + Send)`).
- **R12** The **`use` order** rule: the `use` declarations of one module scope that follow each other with only whitespace between are the same in another order, each with its path, alias (`as`) and visibility (`pub`, `pub(crate)`, `pub(in path)`) kept together, and so are the items of one `use` brace group. `use std::io;` then `use std::fmt;` and the reverse are the same, as are `use std::{fmt, io};` and `use std::{io, fmt};`.
- **R13** Under the `use` order rule, these stay a change: a changed path, alias or visibility, a `use` with an attribute (`#[cfg(…)] use …;`) or a doc comment before it, a `use` with a comment inside it or between it and the next, a `use` inside a function body or any other block that is not an inline module, `extern crate`, and `mod` declarations. A `use` declaration never moves across anything but whitespace.
- **R14** The `use` order rule claims only that the same names are imported (declarations/08 R19). `use` declarations are not Rust declarations ([languages/05](../languages/05-rust.md) R9), so the rule applies to the [file region](../../GLOSSARY.md#file-region) and to an inline module's own tokens (declarations/08 R9).
- **R15** A Rust declaration never uses another language's rules, and Java, Kotlin, Scala, JavaScript, TypeScript, Python and Go declarations are marked as before.
- **R16** Languages other than Java, Kotlin, Scala, JavaScript, TypeScript, Python, Go and Rust never produce rewrite-only declarations; PHP gets its rules in [declarations/13](13-php-equivalence-rules.md) (its R20), and CSS, SCSS and Less in [declarations/14](14-css-equivalence-rules.md) (its R17).

## Out of scope

- Anything inside a macro invocation or an attribute (R3), including `format!` strings.
- Lifetime elision, `impl Trait` against generics, `?` against `match`, `Self` against the type name, a turbofish against an annotation, and every other rewrite that needs types or name resolution.
- Reordered struct fields, `match` arms or trait items, and `mod` order.
- Parentheses after `=>`, after `in` of a `for` loop, after `let … =` of `if let` and `while let`, and in a generic argument, though `unused_parens` lints some of them: each stays a change until a reviewer asks.
- The Changes tree, the merge outline, [three-sided diffs](../../GLOSSARY.md#three-sided-diff), the relationship benchmark and the corpus validation, as in declarations/08.

## References

- [Details: design and tests](12-rust-equivalence-rules-details.md)
- [Opt-in equivalence rules](08-equivalence-rules.md), whose option, filter, labels and summary this reuses
- [JavaScript, Python and Go equivalence rules](11-javascript-python-go-equivalence-rules.md), whose pattern this follows
- [ADR 0012](../../adr/0012-opt-in-equivalence-rules.md): each further language gets its own rules and fixtures
- [ADR 0003](../../adr/0003-conservative-classification.md)
- [Rust](../languages/05-rust.md), R9 and R14
- [Settings page](../settings/01-settings-page.md) R22
- [Roadmap: Opt-in equivalence rules](../../ROADMAP.md#opt-in-equivalence-rules)
