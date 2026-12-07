# Task: equivalence rules for Rust

Written 2026-11-30. Feature task for a coding agent (written for Kiro, any coding agent works). It lives on branch `feat/rust-equivalence-rules` as `docs/agent-prompts/rust-equivalence-rules/TASK.md`. To start, paste the text block below into a new agent session on a checkout of the repository; the agent reads the rest of this file from the branch.

```text
Repository agadek/smart-diff (JetBrains plugin "SMART Diff", Kotlin, Gradle, IntelliJ Platform), checked out at semantic-diff/. Add opt-in equivalence rules for Rust to the existing "Mark rewrite-only changes" option, following exactly how the JavaScript, Python and Go rules were built (declarations/11), as a new spec declarations/12. 

Start: git fetch origin && git checkout feat/rust-equivalence-rules. That branch already holds docs/agent-prompts/rust-equivalence-rules/TASK.md. Read TASK.md in full: it is the task, with the behaviour, the files to change, the steps, the acceptance criteria and the rules. Then check that no open PR or branch already does this work (look for branches or PRs about Rust equivalence rules); if one exists, stop and say so. PR #236 (rename grouping, including Rust) may be open and touches the Rust provider; if it has merged when you start, rebase this branch onto the main that includes it, and if it is still open, keep your Rust provider change to the equivalenceRules override so a rebase stays simple.
```

## Why

The opt-in "Mark rewrite-only changes" option ([declarations/08](../../specs/declarations/08-equivalence-rules.md), [ADR 0012](../../adr/0012-opt-in-equivalence-rules.md)) has rules for Java, Kotlin and Scala ([declarations/09](../../specs/declarations/09-kotlin-scala-equivalence-rules.md)) and for JavaScript and TypeScript, Python and Go ([declarations/11](../../specs/declarations/11-javascript-python-go-equivalence-rules.md)). The competitor comparison of 2026-11-26 lists Rust among the languages where SemanticDiff and Difftastic ignore trailing punctuation and literal rewrites, and Rust has none: a diff where `rustfmt` and a Clippy clean-up pass touched the code (`unused_parens`, `unreadable_literal`, import sorting) shows every touched declaration as `changed`.

## What to build

A new feature spec, `docs/specs/declarations/12-rust-equivalence-rules.md` and its details file, written first, then the rules, following declarations/11 exactly: the same option, filter, labels, summary and settings, one new settings group "Rust" after "Go", and nothing else changes. Each rule is a pure token function (`EquivalenceRuleImpl`) on the Rust lexer's tokens as `Token.type` records them (the token type's `toString()`), with no PSI, types or name resolution, and no class from the Rust plugin, so the rules load without it and the Plugin Verifier sees no new API.

**Macros and attributes.** Rust passes macro invocation arguments and attribute arguments to the macro as token trees, and a procedural macro can see a literal's exact text, so no rule applies to tokens inside a macro invocation's delimiters (`name!( … )`, `name![ … ]`, `name!{ … }`) or inside `#[ … ]` and `#![ … ]`. This is the conservative reading of [languages/05](../../specs/languages/05-rust.md) R14; write it as a requirement with fixtures (`println!("\x41")` against `println!("A")` stays changed; `let s = "\x41";` against `let s = "A";` is the same).

### Rules

"Same" means the rule makes the two forms equal and "not" means they must stay different. Every "not" is a fixture the rule's test must reject. Where a case is not listed, decide it in the spec, conservatively: when in doubt, the rewrite stays a change ([ADR 0003](../../adr/0003-conservative-classification.md)).

1. **Numeric literals.** Integer literals in decimal, `0x`, `0o` and `0b` with underscores, and float literals with exponents and underscores, compared by exact value **and the same suffix or both unsuffixed**: `255`, `0xFF`, `0xff`, `0o377`, `0b1111_1111` and `2_5_5` are the same; `1_000u32` and `1000u32`; `1e3` and `1000.0` and `1_000.0`; `1f32` and `1.0f32`; `2.` and `2.0`. Not: `1` and `1u8` (an unsuffixed literal's type comes from inference), `1` and `1.0`, `1u32` and `1i32`, `1.0` and `1.0f64`, two floats that round to the same value but differ exactly, and `0x1f32` against `1f32` (`0x1f32` is the integer 7986: `f` is a hex digit, not a suffix). A literal followed by `.` and an identifier (`1.max(2)`, `1.0.max(2.0)`) keeps its text if the lexer splits it unusually; check with the real lexer.
2. **String and character literals.** Strings (`"…"`), raw strings (`r"…"`, `r#"…"#` with any number of `#`) and characters (`'…'`) compared by the characters they stand for: `"\x41"`, `"\u{41}"`, `"A"` and `r"A"` are the same; `r#"a"b"#` and `"a\"b"`; `'\''` and `'\x27'`; `"\t"` and a literal tab. Byte strings and raw byte strings (`b"…"`, `br"…"`) compare only with each other, by byte value; byte characters (`b'…'`) only with byte characters; C strings (`c"…"`, `cr"…"`) only with C strings. Not: a string against a character (`"a"` against `'a'`), a string against a byte string, a line continuation (a `\` before a line break, which skips the next line's leading whitespace) that keeps the literal's text, and an invalid or unknown escape.
3. **Trailing commas.** A comma right before `}` or `]` removed in struct literals, struct and enum definitions, `match` arms, array expressions and `use` brace groups; and before `)` of a call's arguments, a `fn` parameter list and a tuple struct definition. Not: the comma that makes a one-element tuple, so `(x,)` and `(x)` stay different, as do the type `(T,)` and the pattern `(a,)`; a comma before `)` of a parenthesized tuple expression, type or pattern may go only when another top-level comma stays (`(a, b,)` and `(a, b)` are the same). Generic argument and parameter lists (`<T,>`) are out of scope, since `>` is also an operator. Tell a call's or a `fn`'s parentheses from a tuple's by the token before `(` (an identifier, `>` of a turbofish, `)` or `]` before a call; `fn name` and generics before parameters) and say the exact rule in the spec; when unsure, the comma stays a change.
4. **Redundant parentheses.** The shared `ParenthesesScan` with a Rust table, modelled on rustc's `unused_parens` lint: after `=` in `let` and assignments, every compound assignment (`+=` … `>>=`), `return`, `break` and `break 'label`, and around an `if`, `while` or `match` condition, around a whole argument and directly inside another pair, when `;`, `,`, `)`, `}`, `{` (for a condition) or the end of the declaration's tokens follows. Not: a top-level `,` (a tuple), the unit `()`, content with a `{` anywhere (a struct literal in a condition needs parentheses: `if (S { a: 1 } == s) {}`), an operand such as a method receiver `(a + b).abs()` or `(-1i32).pow(2)`, a closure call `(|x| x)(1)`, a range `(a..b)` used as a receiver, `&(x)` and `*(x)`, and a pair whose content starts with `..`.
5. **`use` order.** `use` declarations of one module scope compared as a set, and the items of one brace group (`use std::{fmt, io};` and `use std::{io, fmt};`) too, with each item's path, alias (`as`) and visibility (`pub`, `pub(crate)`) kept together: `use std::io;` then `use std::fmt;` and the reverse are the same. Not: a changed path, alias or visibility, a `use` with an attribute (`#[cfg(…)] use …;`), a `use` inside a function body, `extern crate`, `mod` declarations, and any `use` with a comment between. Rust's `use` order has no meaning, unlike JavaScript's and Python's imports. `use` declarations are not Rust declarations (languages/05 R9), so this applies to the [file region](../../GLOSSARY.md#file-region) and to a container's own tokens (declarations/08 R9); the rule claims only that the same names are imported (declarations/08 R19). If the tokens make this impractical as a token function, keep the other rules, move `use` order to the spec's open questions, and say so in the PR, as declarations/11 did for Go imports.

### Out of scope (write these into the spec)

- Anything inside macro invocations and attributes (see above), including `format!` strings.
- Lifetime elision, `impl Trait` against generics, `?` against `match`, `Self` against the type name, turbofish against annotations, and every other rewrite that needs types or name resolution.
- Reordered struct fields, `match` arms or trait items, and `mod` order.
- The Changes tree, merge outline, three-sided diffs, relationship benchmark and corpus validation, as in declarations/08.

## Where it plugs in

Read before writing: `AGENTS.md`, `docs/SPEC-GUIDE.md`, `docs/adr/0003` and `0012`, `docs/specs/declarations/08`, `09` and `11` with their details (11 closely: it is the model), `docs/specs/languages/05-rust.md` and its details, and `docs/agent-prompts/js-python-go-equivalence-rules/TASK.md` with the PR that implemented it (git log for "declarations/11"), including its review fix commit.

| What | Where |
| --- | --- |
| Rule enum (append after the Go entries, group "Rust") | `src/main/kotlin/io/github/agadek/smartdiff/engine/api/EquivalenceRule.kt` |
| Rule interface | `src/main/kotlin/io/github/agadek/smartdiff/engine/declarations/model/EquivalenceRuleImpl.kt` |
| Patterns to copy | `GoEquivalenceRules` in the `go` module, `JavaScriptEquivalenceRules` in the `javascript` module, `src/main/kotlin/…/psi/python/PythonEquivalenceRules.kt` |
| Shared helpers (`ParenthesesScan`, literal helpers) | `src/main/kotlin/io/github/agadek/smartdiff/engine/declarations/psi/EquivalenceRuleSupport.kt`; extend only if Rust needs it, without changing any other language's behaviour |
| Provider: override `equivalenceRules` | `rust/src/main/kotlin/io/github/agadek/smartdiff/engine/declarations/psi/rust/RustDeclarationProvider.kt` |
| New rule object | `RustEquivalenceRules` in the `rust` module |
| Settings UI (groups by `EquivalenceRule.language`, should need no change) | `ui/SmartDiffConfigurable.kt`, `ui/SmartDiffSettings.kt` |
| Tests | rule tests per rule in the `rust` module's test folder, lexing with the real Rust lexer, on the pattern of the Go module's rule tests; an engine-level rewrite-only test in the `rust` module; `RewriteRulesClassifierTest`, `RewriteOnlyOutlineTest` and `SmartDiffSettingsTest` in core; if a core test uses Rust as "a language with no rules", move it to a language that still has none |

## Steps

1. **Spec first.** `docs/specs/declarations/12-rust-equivalence-rules.md` and `-details.md`, modelled on declarations/11: requirements with IDs (R1…), the macro and attribute requirement, every "same" and "not" example above, the out-of-scope list, the token types and rule order, and a tests table. Amend declarations/11's and declarations/08's lines that say which languages have rules, list the spec in `docs/specs/README.md`, and link it from languages/05. Commit alone: "docs: specify Rust equivalence rules (declarations/12)".
2. **Rules.** `RustEquivalenceRules` with `ALL` in a fixed order, returned from the provider. Pure token functions on `Token.type` names.
3. **Tests.** One rule test class per rule with the real lexer, covering every example above and the nearest rejected cases, each naming its requirement (`// declarations/12 R…`); the macro and attribute fixtures for every rule; engine-level tests showing a declaration rewrite-only under each rule, a rule turned off leaving it changed, a comment change staying changed, and Rust never using another language's rules. Extend the core classifier, outline and settings tests as declarations/11 did.
4. **Docs.** `docs/ROADMAP.md` "Opt-in equivalence rules" and `CHANGELOG.md` `[Unreleased]` → `### Added`, in user terms. Set the spec and details status to `implemented, <date>` in the last commit.
5. **Local CI, all of it, before any push:** `./gradlew buildPlugin check`, then `./gradlew verifyPlugin` for every IDE family (`-Psmartdiff.verifier.ides=` idea, pycharm, rustrover, webstorm, goland, phpstorm, datagrip; it downloads several IDEs, so free disk space first if needed). Both must pass, with no new internal, experimental or deprecated API use and no change to `docs/PLATFORM-API.md`. Golden fixtures, the corpus validation and the relationship benchmark must not change: never run with `-Psmartdiff.updateGolden=true` to make them pass. If a step cannot run on this machine, stop and report it; do not push and hope CI catches it.
6. **Manual check** in a running IDE (`./gradlew runIde` on IntelliJ IDEA Ultimate with the Rust plugin, or RustRover): with "Mark rewrite-only changes" on, a Rust file with one rewrite per rule, one rewrite inside `println!` and one real change shows the rewritten declarations as `rewrite-only` and the other two as `changed`; turning one rule off turns its declaration back to `changed` without comparing again. Report anything you could not check as not run, never as passed.
7. **Push** `feat/rust-equivalence-rules` and open one PR to `main` titled "feat: equivalence rules for Rust (declarations/12)". The body says what each rule accepts and rejects, which choices you made where this task left one open, what you verified locally (commands, results, date) and what you did not. Then stop and report the PR link. Do not review, approve or merge the PR; a separate review follows, and fixes it asks for come back to you as a list.

## Acceptance criteria

1. The spec and details files are committed before the code and set to `implemented, <date>` in the last commit.
2. Each listed "same" and "not" example is a test named with its requirement, using the real lexer.
3. No rule changes a token inside a macro invocation or an attribute; a test per rule covers it.
4. The settings page shows a "Rust" group after "Go", every new rule on by default, also for a user who turned another rule off; `SmartDiffSettingsTest` covers it.
5. Classification does not change: golden fixtures pass without `-Psmartdiff.updateGolden=true`, and the corpus validation and relationship benchmark outputs are unchanged.
6. No test is skipped, disabled, weakened or deleted.
7. Local CI (step 5) passes before every push, recorded in the PR body.
8. One PR from `feat/rust-equivalence-rules` to `main`, opened and not merged by the agent.

## Rules

- The spec wins over the code until the spec is changed; change the spec first when the code must differ. When a case is unclear, choose the conservative answer (the rewrite stays a change), write it into the spec, and say so in the PR.
- Branch names are typed and descriptive; use `feat/rust-equivalence-rules` for this task.
- Never name a person in repository content, commit messages, PR titles or PR bodies; write "the maintainer" or leave the person out.
- Commit messages are descriptive, in the repository's style (`feat:`, `docs:`, `test:`, `fix:` prefixes).
- Run the full local CI (step 5) before every push, including pushes of later fixes.
- Do not skip, disable, weaken or delete any test to get green.
