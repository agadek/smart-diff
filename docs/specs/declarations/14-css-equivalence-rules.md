# CSS, SCSS and Less equivalence rules

Status: implemented, 2026-12-04

**Description:** Adds CSS, SCSS and Less [equivalence rules](../../GLOSSARY.md#equivalence-rule) to the opt-in "Mark rewrite-only changes" option of [declarations/08](08-equivalence-rules.md), so a [changed](../../GLOSSARY.md#changed) [rule set](../../GLOSSARY.md#rule-set) or file region whose only differences are hex colour, number, zero length, string quote, last semicolon or letter case rewrites in its property declarations can be [rewrite-only](../../GLOSSARY.md#rewrite-only), as Java, Kotlin, Scala, JavaScript, Python, Go, Rust and PHP ones can.

**Use case:** A reviewer opens a diff where Prettier and Stylelint's fixers ran over a stylesheet: `#FFFFFF` became `#fff`, `0.5em` became `.5em`, `margin: 0px` became `margin: 0`, `'a'` became `"a"`, the last semicolon of a block was added and `COLOR: RED` kept its value but changed its property name's case. One rule set also got a real fix. With the option on, the rewritten rule sets show as `rewrite-only`, the reviewer hides them with the filter, and the outline lists the fix alone.

## Requirements

- **R1** Every requirement of declarations/08 other than its Java rules (R10 to R12) holds for CSS, SCSS and Less rule sets, at-rules, mixins, functions and file regions, with the rules below.
- **R2** The settings page lists a "CSS, SCSS and Less" group after the "PHP" group, with one checkbox per rule, all on by default, also for a user who turned another rule off, and enabled only while the option is on. Turning a stylesheet rule off never changes another language's rules.
- **R3** A rule applies only to the value of a property declaration inside a block, and R14 also to its name. No rule changes a token inside a custom property (`--brand: …`, name and value), a selector (including attribute selectors and `:nth-child(…)`), an SCSS or Less interpolation (`#{…}`, `@{…}`), a Less escape (`~"…"`, `~\`…\``, `e(…)`, `%(…)`), an at-rule prelude (`@media`, `@supports`, `@container`, `@include` and the others), an SCSS or Less variable declaration, a mixin or function parameter list, a mixin call, a control directive, a declaration inside a nested property block (`margin: { top: 0px }`), or a comment.
- **R4** The **hex colour** rule: a hex colour in another letter case, or in its short form, is the same. `#FFF`, `#fff`, `#ffffff` and `#FFFFFF` are the same, and so are `#ffff` and `#ffffffff`.
- **R5** Under the hex colour rule, these stay different: a hex colour and a named or functional colour (`#fff` and `white`, `#fff` and `rgb(255 255 255)`), colours that differ in a digit (`#ffffff` and `#fffffe`), and a token that is not 3, 4, 6 or 8 hex digits. An ID selector (`#Fff`) is a selector, so R3 keeps it.
- **R6** The **number** rule: a number with or without its leading zero, or with trailing zeros after the point, is the same when its value and unit are the same. `0.5em` and `.5em`, `1.50` and `1.5`, `1.0` and `1`, and `-0.5px` and `-.5px` are the same.
- **R7** Under the number rule, these stay different: `1` and `1.01`, `0.5em` and `0.5rem`, a number written with an exponent (`1e3`, `1.0e-3em`), and every number in a value that has an arithmetic operator (`+`, `-` between operands, `*`, `/`, `%`, or a comparison).
- **R8** The **zero length** rule: `0` followed by a length unit is the same as a bare `0`, when it is a whole space-separated or comma-separated component of the value of a property in the details' list, outside every function. `margin: 0px` and `margin: 0`, `padding: 0 0em`, and `box-shadow: 0px 0px 1px red` and `box-shadow: 0 0 1px red` are the same.
- **R9** Under the zero length rule, these stay different: `0%`, `0s`, `0ms`, `0deg`, `0fr` and every other unit that is not a length, a zero inside a function (`calc(0px + 1em)`, `min()`, `max()`, `clamp()`, `translate(0px)`), `flex` and `flex-basis`, `line-height`, any property that is not in the list, a custom property, and a value that has an arithmetic operator (R7).
- **R10** The **string** rule: a string in single quotes and in double quotes stand for the same characters, and `url('x.png')`, `url("x.png")` and `url(x.png)` are the same when the URL has no whitespace, quote, parenthesis, backslash, `$`, `@`, `{` or `}`. `'a'` and `"a"`, `'it\'s'` and `"it's"`, and `"a\"b"` and `'a"b'` are the same.
- **R11** Under the string rule, these stay different: a quoted string and an unquoted word (`font-family: "Arial"` and `font-family: Arial`), a string with an escape other than `\\`, `\'` and `\"` (`'\41'`, a line continuation), a string with an interpolation (`"a#{$b}c"`), and a Less escaped string.
- **R12** The **last semicolon** rule: a semicolon right after the last property declaration of a block, before the closing `}` with only whitespace between, is the same as none. `a { color: red }` and `a { color: red; }` are the same.
- **R13** Under the last semicolon rule, these stay different: a semicolon between two declarations, a semicolon after an SCSS `@include`, a Less mixin call or any other at-rule or statement that is not a property declaration, and a semicolon with a comment between it and the `}`.
- **R14** The **case** rule: a property name in another letter case, a known unit in another letter case, and `!important` in another letter case are the same. `COLOR` and `color`, `10PX` and `10px`, and `!IMPORTANT` and `!important` are the same.
- **R15** Under the case rule, these stay different: custom property names (`--Brand` and `--brand`), SCSS and Less variable names, keyword values (`RED` and `red`), a property name with a vendor prefix in another case, a unit that is not in the details' list, a unit in a value that has an arithmetic operator (R7), and anything in a selector, a string or a URL.
- **R16** A stylesheet never uses another language's rules, and Java, Kotlin, Scala, JavaScript, TypeScript, Python, Go, Rust and PHP declarations are marked as before.
- **R17** Languages other than Java, Kotlin, Scala, JavaScript, TypeScript, Python, Go, Rust, PHP, CSS, SCSS and Less never produce rewrite-only declarations.

## Out of scope

- Named, `rgb()`, `hsl()` and hex colours compared with each other.
- Reordered declarations, reordered selectors in a list, merged or split shorthands (`margin: 0` against four longhands), and duplicate declarations removed.
- Selectors, at-rule preludes, custom properties, interpolations, Less escapes and nested property blocks (R3).
- Rewrites that need to know the dialect's evaluation, such as SCSS math, `@use` against `@import`, and Less operations.
- Keyword values in another letter case, and units that are not in the list.
- The Changes tree, the merge outline, [three-sided diffs](../../GLOSSARY.md#three-sided-diff), the relationship benchmark and the corpus validation, as in declarations/08.

## References

- [Details: design and tests](14-css-equivalence-rules-details.md)
- [Opt-in equivalence rules](08-equivalence-rules.md), whose option, filter, labels and summary this reuses
- [Rust equivalence rules](12-rust-equivalence-rules.md) and [PHP equivalence rules](13-php-equivalence-rules.md), whose pattern this follows
- [ADR 0012](../../adr/0012-opt-in-equivalence-rules.md): each further language gets its own rules and fixtures
- [ADR 0003](../../adr/0003-conservative-classification.md)
- [CSS, SCSS and Less](../languages/18-css.md), R11 and R14
- [Settings page](../settings/01-settings-page.md) R22
- [Roadmap: Opt-in equivalence rules](../../ROADMAP.md#opt-in-equivalence-rules)
