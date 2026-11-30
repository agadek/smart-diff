# Rust equivalence rules: details

Status: implemented, 2026-11-30

**Feature:** [Rust equivalence rules](12-rust-equivalence-rules.md)

## Design

### Where it plugs in

Everything around the rules is already built by [declarations/08](08-equivalence-rules-details.md), [09](09-kotlin-scala-equivalence-rules-details.md) and [11](11-javascript-python-go-equivalence-rules-details.md): `ChangeNode.rewriteRules`, `ContentClassifier.rewriteRules`, the `rewrite-only` tag, the filter entry, the summary count and the settings. This feature adds rules and nothing else (R1).

- `EquivalenceRule` gets, after the Go entries and in this order: `RUST_NUMERIC_LITERALS("Rust", "Numeric literals in another base or format")`, `RUST_STRING_LITERALS("Rust", "Strings and characters with other escapes or quotes")`, `RUST_TRAILING_COMMAS("Rust", "Trailing commas")`, `RUST_REDUNDANT_PARENTHESES("Rust", "Redundant parentheses")`, `RUST_USE_ORDER("Rust", "Order of use declarations")`. `SmartDiffConfigurable` groups `EquivalenceRule.entries` by language in declaration order, so the group appears after Go with no UI change, and `disabledEquivalenceRules` stores rule names, so the new rules are on for every user (R2).
- `RustEquivalenceRules` in the `rust` module is an object with `ALL` in its fixed order. `RustDeclarationProvider` returns it from `equivalenceRules` (R15).
- The rules match `Token.type`, which records each lexer token type's `toString()`, and use no class from the Rust plugin, so they load without it and the Plugin Verifier sees no new API. Each rule test lexes its inputs with the real lexer, so a wrong name fails a test instead of silently matching nothing.
- No shared helper changes: the rules use `ParenthesesScan`, `removeTrailingCommas`, `canonicalDecimal`, `isHexDigit` and `printableInLiteral` from `EquivalenceRuleSupport.kt` with their existing parameters.

Whitespace is compared under the provider's policy, unchanged: `INSIGNIFICANT`, with the whitespace inside macro arguments significant (languages/05 R14). The provider turns that whitespace into `TokenKind.OTHER` tokens; the rules treat a token whose text is only whitespace as layout, and never remove or change one.

### The lexer's tokens

The token types the rules read, as the Rust lexer names them:

| Source | Token types |
| --- | --- |
| Numbers | `INTEGER_LITERAL` for every number, suffix and exponent included: `255`, `0xFF`, `1_000u32`, `1e3`, `1f32`, `1E-3_f64`. The lexer has no float token: `1000.0` is `INTEGER_LITERAL` `1000`, `.`, `INTEGER_LITERAL` `0`; `1.0f64` is `1`, `.`, `0f64`; `2.` is `2`, `.`. |
| Strings | `STRING_LITERAL`, `RAW_STRING_LITERAL`, `BYTE_STRING_LITERAL`, `RAW_BYTE_STRING_LITERAL`, `CSTRING_LITERAL`, `RAW_CSTRING_LITERAL`, `CHAR_LITERAL`, `BYTE_LITERAL`, each with its prefix, quotes and `#`s |
| Names | `identifier`; a lifetime or label is `QUOTE_IDENTIFIER`; keywords are their own text (`fn`, `use`, `pub`, `crate`, `as`, `if`, `return`, `break`, …) |
| Punctuation | its own text: `(`, `)`, `[`, `]`, `{`, `}`, `,`, `;`, `.`, `..`, `..=`, `::`, `->`, `=>`, `==`, `!=`, `!`, `#`, `=`, `+=`, `-=`, `*=`, `/=`, `%=`, `^=`, `&=`, `\|=`. `>>=` and `<<=` are three tokens (`>`, `>`, `=`), `>=` and `<=` two, and `&&` and `\|\|` two. |
| Layout | `WHITE_SPACE`; comments are `<EOL_COMMENT>`, `<BLOCK_COMMENT>`, `<OUTER_EOL_DOC_COMMENT>`, `<INNER_EOL_DOC_COMMENT>` and the like, all of kind `COMMENT` |

### Macros and attributes (R3)

Each rule runs on the tokens with every token tree collapsed into one opaque token, and expands them back unchanged afterwards. A token tree is:

- an attribute, from `#` followed by `[`, or `#` `!` `[`, to the matching `]`;
- a macro invocation's arguments, from the bracket after `identifier !` (or after `identifier ! identifier`, as in `macro_rules! name { … }`) to the matching bracket;
- everything after `macro name` followed by a bracket (declarative macros 2.0).

A tree whose closing bracket is not among the tokens runs to their end. The macro's name and `!` stay outside, so `return (m!(a));` still loses its parentheses and `f(m!(a),)` its comma; `m!((a))` and `vec![1, 2,]` keep theirs.

### Order and the smallest set

`ALL` is: parentheses, trailing commas, numeric literals, strings, `use` order.

- Parentheses run before trailing commas, so `f((a),)` loses the pair while its comma is still there to show it is an argument, then loses the comma.
- Literals rewrite single literals and touch no bracket, so their place after the bracket rules changes nothing.
- `use` order runs last, so it sorts items whose trailing commas are already gone.

`ContentClassifier.rewriteRules` keeps its leave-one-out computation of the smallest set unchanged.

### Numeric literals (R4, R5)

A literal is an `INTEGER_LITERAL` whose previous meaningful token is not `.`, together with, when the next token (with no whitespace between) is `.`:

- the `INTEGER_LITERAL` right after the `.`: a float such as `1.0`, `1.0f64` or `2.0e5`;
- nothing, when the token after the `.` is whitespace, the end of the tokens, or anything but `identifier`, `_`, `.`, `..`, `...` and `..=`: a float such as `2.`;
- otherwise the `.` is a field access or method call (`1.max(2)`), and the literal is the integer alone.

An `INTEGER_LITERAL` after `.` is a tuple index (`x.0`, the `1` of `x.0.1`) and keeps its text. The literal's tokens are replaced by one token:

- `0x`, `0o` and `0b` literals are integers: the digits run to the first character that is not a digit of the base, `_` counting as a digit, and in hexadecimal `a` to `f` are digits, so `0x1f32` is the integer `0x1f32` with no suffix. The rest is the suffix, which must be an integer suffix (`u8` … `u128`, `usize`, `i8` … `i128`, `isize`) or none.
- A decimal literal without a dot is a float when it has an exponent (`1e3`) or an `f32` or `f64` suffix (`1f32`), and an integer otherwise; its suffix must be one of those or none.
- A literal with a dot is a float; its whole part must be decimal digits and its fraction digits, an optional exponent and an optional `f32` or `f64` suffix.
- An integer is written as an `INTEGER_LITERAL` token with its value in decimal followed by its suffix. A float is written as a `FLOAT_LITERAL` token (a type the lexer never produces) with `canonicalDecimal` of its exact `BigDecimal` value followed by its suffix. The different token types keep `1` and `1.0` apart, and the suffix keeps `1` and `1u8`, and `1.0` and `1.0f64`, apart.
- A literal that does not parse, or has another suffix, keeps its text.

### String literals (R6, R7)

Each literal is decoded and written back in one canonical form per kind:

| Kind | Read from | Decoded escapes | Written as |
| --- | --- | --- | --- |
| String | `STRING_LITERAL`, `RAW_STRING_LITERAL` | `\n \r \t \\ \0 \' \"`, `\x00` to `\x7F`, `\u{…}` (1 to 6 hex digits, `_` allowed after the first, up to `10FFFF`, no surrogate) | `STRING_LITERAL` `"…"` |
| Character | `CHAR_LITERAL` | as for strings; exactly one code point | `CHAR_LITERAL` `'…'` |
| Byte string | `BYTE_STRING_LITERAL`, `RAW_BYTE_STRING_LITERAL` | as for strings, but `\x00` to `\xFF` and no `\u`; only ASCII characters | `BYTE_STRING_LITERAL` `b"…"` |
| Byte | `BYTE_LITERAL` | as for byte strings; exactly one byte | `BYTE_LITERAL` `b'…'` |
| C string | `CSTRING_LITERAL`, `RAW_CSTRING_LITERAL` | as for byte strings, plus `\u{…}` as UTF-8; no NUL byte | `CSTRING_LITERAL` `c"…"` |

- A raw literal's body is taken as it is, between `r` (or `br`, `cr`), its `#`s and its quotes.
- A string or character is written with its quote and `\` escaped, every other character printable by `printableInLiteral` as itself, and the rest as `\u{…}`; a literal tab and `\t` are both written `\u{9}`. A byte string, byte or C string is written byte by byte: printable ASCII as itself, its quote and `\` escaped, every other byte as `\xHH`.
- A line continuation (`\` before a line break, which also skips the next line's leading whitespace), any other escape, a carriage return in the body, and a suffix after the closing quote keep the literal's text.
- The token types keep the kinds apart: a string and a character, a string and a byte string, and a byte string and a C string never become the same.

### Trailing commas (R8, R9)

`removeTrailingCommas` on `,` before `)`, `]` or `}`, never after `,`, `(`, `[` or `{`. Rust has no array holes, so a comma after one of those only appears in a container's own tokens, once its fields or variants, which are declarations of their own, are left out: a struct with fields `a` and `b` and a trailing comma leaves `{ , , }`, without it `{ , }`, and the same tokens come from three fields and from one field with a trailing comma. Such a comma cannot be told from a separator and is never removed (R9). A comma before `>` is never looked at.

- Before `}` or `]`, the comma is always removed.
- Before `)`, the comma is removed when its `(` opens a call's arguments, a `fn`'s parameters or a tuple struct's or variant's fields: the token before the `(` is an `identifier`, `)` or `]`, or a `>` whose matching `<` (counting `<` and `>` back to the nearest `;`, `{` or `}`) follows `::` (a turbofish) or follows a name after `fn` or `struct`.
- Before any other `)`, such as one after a keyword, `(`, `,`, `=`, `:`, `->`, `|`, `&` or a label, the pair is a tuple or parentheses, and the comma is removed only when another top-level comma stays in the pair. So `(x,)`, `-> (T,)`, `let (a,) = t;` and `match (x,) {` keep their commas, and `Self(a,)` stays a change, which is conservative.

### Redundant parentheses (R10, R11)

`ParenthesesScan` on `(` … `)`, with `(`, `[` and `{` as brackets, a top-level `,` excluded, `{` excluded anywhere, `..`, `..=` and `...` excluded as the first content token, and this table:

| Before the `(` | After the `)` |
| --- | --- |
| `=`, `+=`, `-=`, `*=`, `/=`, `%=`, `^=`, `&=`, `\|=`, and the `=` of `>>=` and `<<=` | statement end, `,`, `)` |
| `return`, `break`, a label right after `break` | statement end, `,` |
| `if`, `while`, `match` | `{` |
| `(`, `[`, `,` | `,`, `)`, `]` |

A statement end is `;`, `}` or the end of the tokens; Rust has no line-break rules. The `,` row needs the pair directly inside `(` or `[`, as in declarations/09 and 11; `[` and `]` are in the row so an array element such as `[(1 + 2), 3]` and an index such as `a[(i)]` lose their pair too.

Before the scan, three kinds of token get a marker type, and get their own type back afterwards:

- The `=` right after a single `<` or `>` with no whitespace between is the end of `<=` or `>=`, a comparison, and matches no row. After `>>` or `<<` it is a compound assignment and keeps its row.
- A `QUOTE_IDENTIFIER` right after `break` is a label with the `break` row. Any other lifetime matches no row, so `&'a (dyn T + Send)` keeps its pair.
- A `<` after `as` and a type path (names, `::`, `self`, `Self`, `super`, `crate`) is excluded anywhere in the content, because without the parentheses `a as u8 < b` reads `<` as the start of generic arguments.

What the table never matches (R11): an operand or receiver (followed by `.`, `?`, `as`, an operator or `(`), a closure call, `&(x)`, `*(x)` and `-(x)` (preceded by the operator), the unit `()` (empty), and a `for` header, `=>`, `if let` and `while let` (out of scope).

### `use` order (R12 to R14)

`use` declarations belong to the [file region](../../GLOSSARY.md#file-region) and to an inline module's own tokens (languages/05 R9). The rule sorts within module scopes: the whole token list (the file region, or a module declaration's own tokens), and the body of each `mod name { … }` found in the tokens. A function body or any other block is not a module scope, so `use` declarations inside one are never moved.

1. In a scope, at its top level, a `use` declaration is `use … ;`, optionally after `pub` or `pub( … )`, with no comment, macro or attribute inside and no `(`, `)`, `[` or `]` after `use`. It starts an item only when the previous non-whitespace token at that level, comments included, is none, `;` or `}`, so a `use` after an attribute or a doc comment is not one.
2. Declarations that follow each other with only whitespace between form a run. Anything else, an `extern crate`, a comment or an attribute included, ends the run, so no declaration moves across it.
3. In each declaration, the items of every brace group are sorted by their text, from the inside out, and a trailing comma stays last. A run of two or more declarations is sorted by their text. The run is written back with its tokens separated by single spaces and its declarations by line breaks, the same way on both sides.

A declaration that is a child of the file region, such as a function between two `use` declarations, is not among the file region's own tokens, so the rule sees the two as adjacent; their relative order means nothing in Rust either way.

The rule claims only that the same names are imported (declarations/08 R19). Unlike JavaScript and Python imports, Rust `use` declarations run no code, and their order has no meaning.

### Failure

As in declarations/08: the rules are pure token functions run after classification, and a rule that throws leaves the node with an empty set, shown as changed ([ADR 0003](../../adr/0003-conservative-classification.md)).

## Tests

| Test | Checks |
| --- | --- |
| `RustNumericLiteralRuleTest`: every example of R4 and R5, the split float tokens, a tuple index, `1.max(2)` and `1.0.max(2.0)`, an unknown suffix, a literal in `println!` and in an attribute | R3 to R5 |
| `RustStringLiteralRuleTest`: every example of R6 and R7, each escape, raw strings with `#`s, byte, byte string and C string kinds kept apart, a line continuation, an unknown escape, `"\x41"` in `println!` | R3, R6, R7 |
| `RustTrailingCommaRuleTest`: struct literals, struct and enum definitions as whole text, a container's own tokens keeping their commas, `match` arms, arrays, `use` groups, calls, `fn` parameters, turbofish calls, generic `fn`s and tuple structs, one-element tuples as expressions, types and patterns, `(a, b,)`, `<T,>`, `vec![1, 2,]` and `#[derive(A, B,)]` | R3, R8, R9 |
| `RustRedundantParenthesesRuleTest`: each row of the table, `>>=` against `>=`, `break 'a`, each kept case of R11, nested pairs, `m!((a))` and `return (m!(a));` | R3, R10, R11 |
| `RustUseOrderRuleTest`: a run of declarations, brace groups and nested groups, aliases and visibility kept together, a changed path, alias or visibility, an attribute, a doc comment and a comment, a `use` in a function body and in an inline module, `extern crate`, a `use` inside a macro | R3, R12 to R14 |
| `RustRewriteOnlyEngineTest` (rust module): a function with each rule, a struct and an enum definition with a trailing comma staying changed, the file region with `use` order, a rule turned off leaving its declaration changed, a comment change, a rewrite inside `println!`, JavaScript's, Go's and Kotlin's escapes staying changed, and the smallest set with parentheses and a trailing comma together (`ContentClassifier.rewriteRules` on Rust tokens, here because the core tests cannot see the `rust` module) | R1, R2, R3 to R15 |
| `RewriteOnlyOutlineTest`: a disabled Rust rule keeps a Rust row changed and leaves Java, Python and Go rows rewrite-only | R2 |
| `SmartDiffSettingsTest`: the "Rust" group after "Go" on the settings page, all Rust rules on with other rules turned off before, a Rust rule turned off leaving the others on | R2 |

The golden fixtures, the relationship benchmark and the corpus validation must give the same output as before, since classification does not change.

## Open questions

- **`for` headers, `=>` and `if let`.** `unused_parens` also lints `for x in (v) {}`, `if let P = (e) {}` and some `match` arm bodies. They are left out until a reviewer asks.
- **Generic lists.** `<T,>` against `<T>` is the same, but `>` is also an operator. Left out.
