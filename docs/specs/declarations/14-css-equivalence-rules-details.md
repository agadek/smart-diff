# CSS, SCSS and Less equivalence rules: details

Status: implemented, 2026-12-04

**Feature:** [CSS, SCSS and Less equivalence rules](14-css-equivalence-rules.md)

## Design

### Where it plugs in

Everything around the rules is already built by [declarations/08](08-equivalence-rules-details.md) and the later language specs: `ChangeNode.rewriteRules`, `ContentClassifier.rewriteRules`, the `rewrite-only` tag, the filter entry, the summary count and the settings. This feature adds rules and nothing else (R1).

- `EquivalenceRule` gets, after the PHP entries and in this order: `CSS_LAST_SEMICOLON("CSS, SCSS and Less", "Last semicolon in a block")`, `CSS_STRING_QUOTES("CSS, SCSS and Less", "Strings with other quotes")`, `CSS_HEX_COLORS("CSS, SCSS and Less", "Hex colours in another case or short form")`, `CSS_NUMBERS("CSS, SCSS and Less", "Numbers with other zeros")`, `CSS_ZERO_LENGTHS("CSS, SCSS and Less", "Zero lengths without a unit")`, `CSS_CASE("CSS, SCSS and Less", "Case of property names, units and !important")`. `SmartDiffConfigurable` groups `EquivalenceRule.entries` by language in declaration order, so the group appears after PHP with no UI change, each checkbox gets its help icon from `SettingHelp.equivalenceRule`, and `disabledEquivalenceRules` stores rule names, so the new rules are on for every user (R2).
- `CssEquivalenceRules` in the `css` module is an object with `ALL` in its fixed order. `CssDeclarationProvider` returns it from `equivalenceRules` for all three dialects (R16).
- The rules match `Token.type`, which records each lexer token type's `toString()`, and use no class from the CSS, Sass or Less plugins, so they load without them and the Plugin Verifier sees no new API. Each rule test lexes its inputs with the real lexer of each dialect, so a wrong name fails a test instead of silently matching nothing.
- No shared helper changes: the rules use `isLayoutToken` from `EquivalenceRuleSupport.kt`.

Whitespace is compared under the provider's policy, unchanged: `INSIGNIFICANT`, with the descendant combinator and `+` and `-` whitespace significant ([languages/18](../languages/18-css.md) R14, R15). The provider turns that whitespace into `TokenKind.OTHER` tokens; the rules treat a token whose text is only whitespace as layout, and never remove or change one.

### The lexers' tokens

The three lexers share their CSS token types, so every rule reads the same names. The token types the rules read:

| Source | Token types |
| --- | --- |
| Names and numbers | `CSS_IDENT` (a property name, a unit, a keyword, a function-less word), `CSS_NUMBER` (digits with an optional point, without sign, unit or exponent: `0.5`, `.5`, `1.50`, `100`), `CSS_PERCENT` (`%`), `CSS_HASH` (`#FFF`, a hex colour in a value and an ID in a selector), `CSS_UNICODE_RANGE` |
| Units | The unit is a `CSS_IDENT` right after the number with no whitespace (`px`, `PX`, `em`). An exponent is not part of the number: `1.0e-3em` is `CSS_NUMBER` `1.0` and `CSS_IDENT` `e-3em`, `1.0E3` is `1.0` and `E3`. |
| Strings and URLs | `CSS_STRING_TOKEN` with its quotes (`'x'`, `"y"`); an SCSS string with an interpolation is split into `CSS_STRING_TOKEN` `"a`, the interpolation and `CSS_STRING_TOKEN` `c"`. `url(` is `CSS_URI_START`, `CSS_LPAREN`, then one `CSS_STRING_TOKEN` or one or more `CSS_URL` tokens, then `CSS_RPAREN`. |
| Punctuation | `CSS_COLON`, `CSS_SEMICOLON`, `CSS_COMMA`, `CSS_LBRACE`, `CSS_RBRACE`, `CSS_LPAREN`, `CSS_RPAREN`, `CSS_LBRACKET`, `CSS_RBRACKET`, `CSS_PLUS`, `CSS_MINUS`, `CSS_ASTERISK`, `CSS_SLASH`, `CSS_EQ`, `CSS_TILDA`, `CSS_PERIOD`, `CSS_AMPERSAND` (`LESS_AMPERSAND` in Less), `CSS_FUNCTION_TOKEN` (a function name before `(`) |
| Flags | `CSS_IMPORTANT` (`!important` and its other cases, one token; text such as `!IMPORTANT` or `! important`), `SCSS_DEFAULT` (`!default`) |
| SCSS | `SCSS_VARIABLE` (`$x`), `SCSS_INTERPOLATION_PREFIX` (`#{`) and `SCSS_INTERPOLATION_SUFFIX` (`}`), `SCSS_INCLUDE`, `SCSS_MIXIN`, `SCSS_FUNCTION_KEYWORD`, `SCSS_RETURN`, `SCSS_IF`, `SCSS_EACH`, `SCSS_EXTEND`, `SCSS_EQQ` |
| Less | `LESS_VARIABLE` (`@c`, `@@name`), `LESS_INTERPOLATION_PREFIX` (`@{`) and `LESS_INTERPOLATION_SUFFIX` (`}`), `LESS_WHEN`, `LESS_JS_CODE_DELIM` and `LESS_JS_CODE` (a backtick escape) |
| At-rules | `CSS_MEDIA_SYM`, `CSS_SUPPORT_SYM` and the other at-keyword types |
| Layout | whitespace; `CSS_COMMENT` of kind `COMMENT` |

### Which tokens a rule may change (R3)

All six rules share one scan that finds the property declarations of a token list, the tokens of a declaration's own tokens as the provider records them (a rule set's selector, braces and declarations, its nested rule sets left out).

- **Statements.** The scan walks the meaningful tokens. A statement starts after the start of the list, a `CSS_SEMICOLON`, a `CSS_LBRACE` or a `CSS_RBRACE`, and ends at the first `CSS_SEMICOLON`, `CSS_LBRACE` or `CSS_RBRACE` outside every `(`, `[` and interpolation. A `CSS_RBRACE` closes the innermost block.
- **A declaration** is a statement that ends at `;`, `}` or the end of the tokens, whose first meaningful token is a `CSS_IDENT` and whose second is `CSS_COLON`. Its name is the first token and its value is every token after the colon up to the end. A statement that ends at `{`, such as `a:hover {`, `a:not(.b) {` or an at-rule, is not a declaration, and neither is a statement that starts with another token: an SCSS or Less variable, an at-keyword, `.` (a Less mixin call), `&`, `#{` or `@{` (an interpolated name), or `%`.
- **Nested property blocks.** A statement that starts with `CSS_IDENT`, `CSS_COLON` and ends at `{`, where the colon is followed by a whitespace token or by the `{` itself (`margin: { top: 0px }`, `font: bold { family: x }`), opens a nested property block. A selector such as `a:hover` has no whitespace after its colon, so it opens an ordinary block. The declarations inside a nested property block are left alone, since their names are only the end of a longer property name.
- **Custom properties.** A declaration whose name starts with `--` is left alone, name, value and semicolon included.
- **Protected tokens in a value.** Inside a value, a rule skips a token between `SCSS_INTERPOLATION_PREFIX` or `LESS_INTERPOLATION_PREFIX` and its suffix, a `CSS_STRING_TOKEN` after `CSS_TILDA`, every token inside the arguments of a function named `e` or `%`, and every `LESS_JS_CODE` token.
- **Arithmetic.** A value has arithmetic when it holds a `CSS_PLUS`, `CSS_ASTERISK` or `CSS_SLASH`, a token whose text is `==`, `!=`, `<`, `>`, `<=` or `>=`, a `CSS_PERCENT` with whitespace before it (the modulo operator in `4 % 2`), or a `CSS_MINUS` that is an operator: followed by whitespace, or directly after a token that is not whitespace, `(`, `,` or the colon. `-0.5px` (a sign) is not an operator. The number, zero length and case-of-unit rules do not change a value with arithmetic (R7, R9, R15): SCSS and Less keep the written precision and unit case in an expression, and plain CSS gets the same conservative rule since a token cannot tell the dialects apart.

### Order and the smallest set

`ALL` is: last semicolon, strings, hex colours, numbers, zero lengths, case.

- Each rule is independent of the others and no rule makes another one's input unreadable, so the order changes no result; it only fixes the order the classifier tries them.
- The zero length rule reads a zero number by its value (`0`, `0.0`, `.0`), so it does not need the number rule to have run, and it reads the unit case-insensitively (`0PX`), so it does not need the case rule.

`ContentClassifier.rewriteRules` keeps its leave-one-out computation of the smallest set unchanged.

### Hex colours (R4, R5)

A `CSS_HASH` token in a declaration's value that is `#` and 3, 4, 6 or 8 hex digits is written in lower case, and a 6 or 8 digit one whose digits are pairs of equal digits (`#aabbcc`, `#aabbccdd`) is written in its 3 or 4 digit form. The token type stays `CSS_HASH`. Any other `CSS_HASH` keeps its text. In a value no `CSS_HASH` is an ID selector, since R3 keeps selectors out.

### Numbers (R6, R7)

A `CSS_NUMBER` token in a value without arithmetic is written as its exact decimal value in plain notation: no trailing zeros after the point, a leading zero before the point, and `0` for every zero. The token keeps its type, and the unit token after it keeps its text. A number whose next token, with no whitespace between, is a `CSS_IDENT` that starts with `e` or `E` followed by a digit, `+` or `-` and a digit (`e3px`, `e-3em`) is the start of an exponent the lexer split, and keeps its text.

### Zero lengths (R8, R9)

In a declaration whose lower-case name is in the list below and whose value has no arithmetic, a `CSS_NUMBER` with value zero, directly followed by a `CSS_IDENT` whose lower-case text is a length unit, is written as `0` and its unit token is removed. It must stand at parenthesis depth zero, directly after the colon, whitespace or a comma, and the token after the unit must be missing, whitespace, a comma or `CSS_IMPORTANT`.

- **Length units:** `px`, `em`, `rem`, `ex`, `ch`, `vw`, `vh`, `vmin`, `vmax`, `cm`, `mm`, `in`, `pt`, `pc`, `q`.
- **Properties:** `margin`, `margin-top`, `margin-right`, `margin-bottom`, `margin-left`, `margin-block`, `margin-block-start`, `margin-block-end`, `margin-inline`, `margin-inline-start`, `margin-inline-end`; the same for `padding`; `top`, `right`, `bottom`, `left`; `inset`, `inset-block`, `inset-block-start`, `inset-block-end`, `inset-inline`, `inset-inline-start`, `inset-inline-end`; `width`, `height`, `min-width`, `min-height`, `max-width`, `max-height`; `border-width`, `border-top-width`, `border-right-width`, `border-bottom-width`, `border-left-width`; `border-radius`, `border-top-left-radius`, `border-top-right-radius`, `border-bottom-right-radius`, `border-bottom-left-radius`; `outline-width`, `outline-offset`; `gap`, `row-gap`, `column-gap`; `letter-spacing`, `word-spacing`, `text-indent`; `background-position`, `background-size`; `box-shadow`, `text-shadow`.
- A property is added to `CssEquivalenceRules.ZERO_LENGTH_PROPERTIES` with a test.

| Declaration | Result |
| --- | --- |
| `margin: 0px` | `margin: 0` |
| `padding: 0 0em` | `padding: 0 0` |
| `box-shadow: 0px 0px 1px red, 0px 1px 0 blue` | `box-shadow: 0 0 1px red, 0 1px 0 blue` |
| `margin: 0%`, `transition-delay: 0s`, `width: calc(0px + 1em)`, `flex: 1 1 0px`, `line-height: 0px`, `margin: 0px/1px`, `margin: -0px` | unchanged |

### Strings (R10, R11)

- A `CSS_STRING_TOKEN` whose first and last character is the same quote, whose body has no line break and no `#{` or `@{`, and whose backslashes are only `\\`, `\'` and `\"`, is written with double quotes: its body decoded and encoded again with `\\` and `\"` escaped. Any other string keeps its text, including an unterminated half of an SCSS string with an interpolation.
- A `CSS_URI_START`, `CSS_LPAREN`, one `CSS_URL`, `CSS_RPAREN` with no whitespace between whose URL text has no whitespace, quote, parenthesis, backslash, `$`, `@`, `{` or `}` is written with the `CSS_URL` token replaced by a `CSS_STRING_TOKEN` of the URL in double quotes. `url(a b)` is two `CSS_URL` tokens and keeps its text.
- A quoted string is never compared with a keyword (R11): the token types differ.

### Last semicolon (R12, R13)

A `CSS_SEMICOLON` that ends a declaration (not a custom property) is removed when the next token that is not whitespace is a `CSS_RBRACE`. A comment between them is not whitespace, so that semicolon stays. The semicolon of any other statement is never looked at.

### Case (R14, R15)

- The name of a declaration is written in lower case when its text has an upper-case letter and does not start with `-` (a vendor prefix or a custom property).
- In a value without arithmetic, a `CSS_IDENT` that follows a `CSS_NUMBER` with no whitespace between and whose lower-case text is one of the known units is written in lower case: the lengths above, and `cap`, `ic`, `lh`, `rlh`, `vi`, `vb`, `svw`, `svh`, `lvw`, `lvh`, `dvw`, `dvh`, `cqw`, `cqh`, `cqi`, `cqb`, `cqmin`, `cqmax`, `deg`, `grad`, `rad`, `turn`, `s`, `ms`, `hz`, `khz`, `dpi`, `dpcm`, `dppx`, `x`, `fr`.
- A `CSS_IMPORTANT` token in a value is written in lower case with its inner whitespace as it is.

### Failure

As in declarations/08: the rules are pure token functions run after classification, and a rule that throws leaves the node with an empty set, shown as changed ([ADR 0003](../../adr/0003-conservative-classification.md)).

## Tests

| Test | Checks |
| --- | --- |
| `CssHexColorRuleTest`: every example of R4 and R5 in CSS, SCSS and Less, an ID selector, a custom property, an interpolation, a selector with a hex colour name | R3 to R5 |
| `CssNumberRuleTest`: every example of R6 and R7 in the three dialects, exponents split by the lexer, arithmetic in each dialect, a custom property, a media query prelude | R3, R6, R7 |
| `CssZeroLengthRuleTest`: every example and table row of R8 and R9, each listed unit and every property of the list, in the three dialects | R3, R8, R9 |
| `CssStringRuleTest`: every example of R10 and R11, `url()` forms, escapes, an SCSS interpolation in a string, a Less escape, `e()` and `%()` | R3, R10, R11 |
| `CssLastSemicolonRuleTest`: every example of R12 and R13 in the three dialects, `@include`, a Less mixin call, a nested rule set, a comment, a custom property | R3, R12, R13 |
| `CssCaseRuleTest`: every example of R14 and R15, a vendor prefix, a custom property, a variable, a keyword, a unit in an expression, a selector | R3, R14, R15 |
| `CssRewriteOnlyEngineTest` (css module): in each dialect a rule set with each rule, a rule turned off leaving its rule set changed, a rewrite inside a custom property staying changed, a comment change, the file region, another language's rules staying changed, and the smallest set with a number and a zero length together (`ContentClassifier.rewriteRules` on stylesheet tokens, here because the core tests cannot see the `css` module) | R1 to R16 |
| `RewriteOnlyOutlineTest`: a disabled stylesheet rule keeps a stylesheet row changed and leaves Java, Rust and PHP rows rewrite-only | R2 |
| `SmartDiffSettingsTest`: the "CSS, SCSS and Less" group after "PHP" on the settings page, all stylesheet rules on with other rules turned off before, a stylesheet rule turned off leaving the others on | R2 |

The golden fixtures, the relationship benchmark and the corpus validation must give the same output as before, since classification does not change.

## Open questions

- **Keyword values.** `RED` and `red` stay a change, since a token cannot tell a colour keyword from an animation, grid line or font family name.
- **Arithmetic in plain CSS.** `calc(100% - 0.50em)` keeps its number because a value with `-` between operands counts as arithmetic in every dialect.
- **Quotes in `@import` and `@charset`.** They are at-rule preludes and stay out.
