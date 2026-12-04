# PHP equivalence rules: details

Status: implemented, 2026-12-03; R10, R11, R13 and R15 amended 2026-12-03

**Feature:** [PHP equivalence rules](13-php-equivalence-rules.md)

## Design

### Where it plugs in

Everything around the rules is already built by [declarations/08](08-equivalence-rules-details.md), [09](09-kotlin-scala-equivalence-rules-details.md), [11](11-javascript-python-go-equivalence-rules-details.md) and [12](12-rust-equivalence-rules-details.md): `ChangeNode.rewriteRules`, `ContentClassifier.rewriteRules`, the `rewrite-only` tag, the filter entry, the summary count and the settings. This feature adds rules and nothing else (R1).

- `EquivalenceRule` gets, after the Rust entries and in this order: `PHP_STRING_QUOTES("PHP", "Strings with other quotes or escapes")`, `PHP_NUMERIC_LITERALS("PHP", "Numeric literals in another base or format")`, `PHP_ARRAY_SYNTAX("PHP", "Short array syntax")`, `PHP_TRAILING_COMMAS("PHP", "Trailing commas")`, `PHP_KEYWORD_CASE("PHP", "Keywords, true, false and null in another letter case")`, `PHP_REDUNDANT_PARENTHESES("PHP", "Redundant parentheses")`, `PHP_USE_ORDER("PHP", "Order of use imports")`. `SmartDiffConfigurable` groups `EquivalenceRule.entries` by language in declaration order, so the group appears after Rust with no UI change, each checkbox gets its help icon from `SettingHelp.equivalenceRule`, and `disabledEquivalenceRules` stores rule names, so the new rules are on for every user (R2).
- `PhpEquivalenceRules` in the `php` module is an object with `ALL` in its fixed order. `PhpDeclarationProvider` returns it from `equivalenceRules` (R19).
- The rules match `Token.type`, which records each lexer token type's `toString()`, and use no class from the PHP plugin, so they load without it and the Plugin Verifier sees no new API. Each rule test lexes its inputs with the real lexer, so a wrong name fails a test instead of silently matching nothing.
- No shared helper changes: the rules use `ParenthesesScan`, `removeTrailingCommas`, `canonicalDecimal` and `isHexDigit` from `EquivalenceRuleSupport.kt` with their existing parameters.

Whitespace is compared under the provider's policy, unchanged: `INSIGNIFICANT` ([languages/19](../languages/19-php.md) R10). A string's body is one token of kind `OTHER`, so its spaces are compared.

### The lexer's tokens

The token types the rules read, as the PHP lexer names them:

| Source | Token types |
| --- | --- |
| Quoted strings | `left single quote`, `single quoted string`, `right single quote`; `left double quote`, `double quoted string`, `right double quote`. The left quote holds a `b` or `B` prefix (`b'`). An empty string has no body token. A double-quoted string with interpolation has several body tokens: `double quoted string` parts with `variable`, `{`, `${`, `arrow`, `identifier`, `[`, `}` and the like between them. |
| Other strings | `heredoc start` (`<<<EOT` or `<<<'EOT'` with its line break, for heredoc and nowdoc), `heredoc`, `heredoc end`; `left backtrick`, `exec command`, `right backtrick` |
| Numbers | `integer` (decimal, underscores included), `hex int`, `oct int` (`0377` and `0o377`), `bin int`, `float` (`1e3`, `1000.0`, `.5`). A sign is its own token (`minus`). |
| Keywords | a type whose name is the keyword in lower case (`function`, `new`, `else`, `elseif`, `echo`, `print`, `return`, `array`, `list`, `use`, `as`, `const`, `namespace`, `class`, `instanceof`, `fn`, `exit`, `die`, `declare`, `unset`, …) or that name followed by ` keyword` (`isset keyword`, `clone keyword`, `default keyword`, `static keyword`, `and keyword`, `or keyword`, `xor keyword`). Its text is the source text, in any letter case. |
| Names | `identifier`, including `true`, `false`, `null`, `self`, `parent`, `match` and magic constants such as `__DIR__`; `variable` (`$a`); `namespace resolution` (`\`); `scope resolution` (`::`); `arrow` (`->`; `?->` is `ternary` then `arrow`) |
| Punctuation | `(`, `)`, `[`, `]`, `{`, `}`, `Attribute start` (`#[`), `comma`, `semicolon`, `colon`, `hash` (`=>`), `ternary` (`?`), `coalesce` (`??`), `assign` (`=`, and `= &` or `=&` as one token), `plus assign`, `minus assign`, `multiply assign`, `division assign`, `concatenation assign`, `division remainder assign`, `exponentiation assign`, `coalesce assign`, `bit and assign`, `bit or assign`, `bit xor assign`, `shift left assign`, `shift right assign`, `error silence` (`@`), `php opening tag`, `php closing tag`. A cast is one token: `integer cast` `(int)` and the like. |
| Layout | `some whitespace`; comments are `line comment`, `C style comment` and `DOC_COMMENT`, all of kind `COMMENT` |

### Strings that no rule changes (R3)

Each rule runs on the tokens with every opaque string collapsed into one token, and expands them back unchanged afterwards. An opaque string is:

- a double-quoted string, from `left double quote` to `right double quote`, with more than one body token or a body token that is not `double quoted string` (interpolation);
- a heredoc or nowdoc, from `heredoc start` to `heredoc end`;
- a backtick string, from `left backtrick` to `right backtrick`.

A string whose closing token is not among the tokens runs to their end. A single- or double-quoted string without interpolation is not opaque: its tokens hold no bracket, comma or keyword type, so the other rules leave it alone, and the string rule reads it.

### Order and the smallest set

`ALL` is: short array syntax, parentheses, trailing commas, numeric literals, strings, keyword case, `use` order.

- Short array syntax runs first, so `array(1, 2,)` becomes `[1, 2,]` and the trailing comma rule sees one form of array.
- Parentheses run before trailing commas, so `f((a),)` loses the pair while its comma is still there to show it is an argument, then loses the comma.
- Literals rewrite single literals and touch no bracket.
- Keyword case runs before `use` order, so `USE` and `use` sort the same.

`ContentClassifier.rewriteRules` keeps its leave-one-out computation of the smallest set unchanged.

### Strings (R4, R5)

A string is its left quote, its body token if any and its right quote. The three tokens are replaced by one token of the type `PHP_STRING`, which the lexer never produces, whose text is `b` for a `b` or `B` prefix, then `"`, then the bytes the string stands for, then `"`. Each byte is written as itself when it is printable ASCII (`0x20` to `0x7E`) other than `"` and `\`, as `\"` and `\\` for those two, and as `\xHH` otherwise. The source text is read as UTF-8.

- **Single quotes.** `\'` is `'`, `\\` is `\`, and any other backslash is itself.
- **Double quotes.** `\n` (10), `\t` (9), `\r` (13), `\v` (11), `\e` (27), `\f` (12), `\\`, `\$` and `\"` are decoded; `\` followed by one to three octal digits is that byte (`\0` is 0); `\x` followed by one or two hexadecimal digits is that byte; `\u{` followed by hexadecimal digits and `}` is that code point in UTF-8. Any other backslash, `\x` without a digit and `\u` without `{` included, is itself.
- The string keeps its text (R5) when an octal escape is above `\377`, a `\u{` has no digit, no `}`, a non-hexadecimal digit, a code point above `10FFFF` or one from `D800` to `DFFF`, or the body has a carriage return.

The `b` prefix keeps a binary string apart from a plain one. A heredoc, a nowdoc and an interpolated string are opaque (R3) and keep their tokens, so they never equal a quoted string.

### Numeric literals (R6, R7)

- `integer`, `hex int`, `oct int` and `bin int` are read without underscores: `0x` or `0X` in base 16, `0b` or `0B` in base 2, `0o`, `0O` or a leading `0` with more digits in base 8, and the rest in base 10. One that reads as a value up to `9223372036854775807` is written as an `integer` token with that value in decimal. One above it, and one that does not parse, keeps its text.
- `float` is read without underscores as an exact `BigDecimal` (`.5` as `0.5`, `1.` as `1`) and written as a `float` token with `canonicalDecimal` of the value. One that does not parse keeps its text.
- The types keep `1` and `1.0` apart. A sign is a token of its own, so `-1` and `1` differ.

### Short array syntax (R8, R9)

An `array` keyword token followed by `(` is an array literal, unless the previous meaningful token is `scope resolution`, `arrow` or `function`. The `array` token is removed, its `(` becomes a `[` token and the matching `)` a `]` token, counting `(`, `[`, `{`, `${`, `Attribute start` and their closing brackets. All literals are rewritten in one pass, so nested ones become nested `[…]`. An `array` that is a type is not followed by `(` and keeps its text. `list` has its own token type and is never touched. An `array(` whose `)` is not among the tokens keeps its text.

### Trailing commas (R10, R11)

`removeTrailingCommas` on `comma` before `)`, `]` or `}`, never after `comma`, `(`, `[`, `{` or `Attribute start` (an empty element of a destructuring, or a container's own tokens), and only when the bracket pair is one of these:

| Closing bracket | Its opening bracket | Removed when |
| --- | --- | --- |
| `)` | `(` after an `identifier` other than `match`, a `variable`, `)` or `]` | always: a call, a `new Foo(…)`, a function's or method's parameters, an attribute's arguments |
| `)` | `(` after `function`, `fn`, or `array` | always: a closure's or arrow function's parameters, an array |
| `)` | `(` after `use` that follows `)` | always: a closure's `use` list |
| `)` | `(` after `static keyword` or `class` that follows `new` | always: `new static(…)` and an anonymous class's arguments |
| `)` | `(` after `isset keyword` or `unset` | always: PHP 7.3 accepts a trailing comma in both, as in a call |
| `]` | `Attribute start` | always: an attribute group |
| `]` | `[` | unless it is a destructuring |
| `}` | `{` after `)` whose `(` follows `match` | always: a `match` body |
| `}` | `{` after `namespace resolution` | always: a grouped `use` import |

Any other pair, such as `(` after `empty`, `eval`, `list`, `exit`, `die`, `declare`, `if`, `for` or `&`, keeps its comma (R11); `empty($a,)` and `eval('…',)` are parse errors. A `[` pair is a destructuring when it, or the outermost of the `[` and `list(` pairs around it, is followed by an `assign` token or lies in a `foreach (` pair after its top-level `as`. A comma before `;`, as in a `for` header, is never looked at.

### Keyword case (R12, R13)

A token is a keyword when its type is its text in lower case, or its text in lower case followed by ` keyword`, and its text is a word of letters, digits and `_`. Every other type, `identifier`, `variable` and the string types included, is not a keyword, so a name is never changed by this test.

- A keyword with an upper-case letter is written in lower case, keeping its type.
- An `identifier` whose text is `true`, `false` or `null` in any letter case is written in lower case.
- Neither is changed when the previous meaningful token is `namespace resolution`, `scope resolution`, `arrow`, `function`, `const`, `case`, `as`, `insteadof`, `class`, `interface keyword`, `trait`, `enum`, `new`, `extends`, `implements` or `instanceof`, or `&` right after `function`, when the next is `namespace resolution`, `scope resolution` or `assign`, or when it is a named argument: the previous meaningful token is `(` or `comma` and the next is `colon`. `true`, `false` and `null` are also not changed when the next token is `(`. So `\TRUE`, `Foo::TRUE`, `$x->NULL`, `function List()`, `class LIST`, `new LIST`, `instanceof LIST`, `const NULL = 1`, an enum's `case Null;`, `null\x`, `NULL()` and `f(null: 1)` keep their text, while `IF (` becomes `if (`.
- A keyword after a class-like keyword is still lowered where it is no name: `class` and `static keyword` after `new` (`new CLASS(…) {}`, `new STATIC()`), `static keyword` after `instanceof`, and `extends` and `implements` after `class` (`new class EXTENDS Foo {}`).
- The lexer gives the names after these keywords as `identifier` (`class Enum`, `interface From`) unless the name is a reserved word such as `list`; the tests pin each entry with such a word, which is not valid PHP there but shows the token rule.
- `match` and `readonly` are `identifier`s and keep their case. Casts such as `(INT)` are one token that is not a word and keep their case.

### Redundant parentheses (R14, R15)

`ParenthesesScan` on `(` … `)`, with `(`, `[`, `{`, `${` and `Attribute start` as opening brackets, a top-level `comma`, `hash`, `ternary`, `coalesce`, `and keyword`, `or keyword`, `xor keyword` or `yield` excluded, and this table:

| Before the `(` | After the `)` |
| --- | --- |
| `assign` with the text `=`, and every compound assignment type | statement end, `comma`, `)` |
| `return`, `print`, `yield`, `throw` | statement end |
| `echo` | statement end, `comma` |
| `(`, `[`, `comma`, a marked variable argument's `(` | `comma`, `)`, `]` |

A statement end is `semicolon`, `php closing tag` or the end of the tokens; PHP has no line-break rules. The `comma` row needs the pair directly inside `(` or `[`, as in declarations/09, 11 and 12.

Before the scan, two kinds of token get a marker type, and get their own type back afterwards:

- The `(` of a pair whose whole content is a variable (`variable`, `$`, `identifier`, `scope resolution`, `arrow` and `[…]` and `{…}` indexes, starting with a `variable` or an `identifier` followed by `scope resolution`), looking inside pairs that wrap the whole content, and that is a whole argument of a call (its enclosing `(` is one of the call rows of the trailing comma table other than `array`) is marked, so `f(($a))` and `f((($a)))` keep one pair. PHP 8 still passes `($a)` by reference to a by-reference parameter, so this is only caution: whether the argument is by reference is not in the tokens. A pair directly inside the marked pair can still go, so `f((($a)))` and `f(($a))` are the same.
- In tokens that hold `function` or `fn` followed by a token whose text is `&` (`function &f()`), every `return` and `yield` is marked and matches no row: a by-reference function returns `($a)` as a value.

What the table never matches (R15): a cast (one token), `new (`, `clone (`, `@(`, `&(`, an operand (followed by `arrow`, `(`, `[`, an operator or `scope resolution`), `print (…) . …` and `include (…)`, `=&` (an `assign` whose text is not `=`), and a single `if`, `elseif`, `while`, `switch` or `foreach` condition, whose parentheses are syntax. A doubled condition such as `if (($a))` loses the inner pair through the `(` row.

### `use` order (R16 to R18)

`use` imports belong to the [file region](../../GLOSSARY.md#file-region) and to a namespace's own tokens ([languages/19 details](../languages/19-php-details.md)). The rule sorts within scopes: the top level of the whole token list, and the body of each `namespace Name {` or `namespace {` found at that level. A class body, a function body and any other block is not a scope, so a trait `use` is never moved.

1. In a scope, at its top level, a `use` import is `use … ;` with no comment and no `(` inside. It starts an item only when the previous non-whitespace token at that level, comments included, is none, `semicolon`, `}`, the `{` of the namespace body or `php opening tag`, and the next is not `(`, so a closure's `use (…)` is never one.
2. Imports that follow each other with only whitespace between form a run. Anything else, a comment included, ends the run, so no import moves across it.
3. In each import, the items of a group (`\{ … }`) are sorted by their text, and a trailing comma stays last. A run of two or more imports is sorted by their text. The run is written back with its tokens separated by single spaces and its imports by line breaks, the same way on both sides.

The rule claims only that the same names are imported (declarations/08 R19). PHP `use` imports are compile-time aliases that run no code, so their order has no meaning.

### Failure

As in declarations/08: the rules are pure token functions run after classification, and a rule that throws leaves the node with an empty set, shown as changed ([ADR 0003](../../adr/0003-conservative-classification.md)).

## Tests

| Test | Checks |
| --- | --- |
| `PhpStringRuleTest`: every example of R4 and R5, each escape of both quote kinds, the `b` prefix, empty strings, a heredoc, a nowdoc, a backtick string and an interpolated string | R3 to R5 |
| `PhpNumericLiteralRuleTest`: every example of R6 and R7, each base, `PHP_INT_MAX` and one above, a literal inside an interpolated string | R3, R6, R7 |
| `PhpArraySyntaxRuleTest`: every example of R8 and R9, nested literals, `array` as a parameter and return type, `Foo::array()`, `$x->array()`, `list(…)`, `array(…)` inside an interpolated string | R3, R8, R9 |
| `PhpTrailingCommaRuleTest`: each row of the table, `isset` and `unset`, every kept case of R11 with `empty` and `eval`, destructuring after `=`, nested and in `foreach`, a comma inside an interpolated string | R3, R10, R11 |
| `PhpKeywordCaseRuleTest`: every example of R12 and R13, each kept position, `class Enum` and the other names after a class-like keyword, a keyword inside a string and a heredoc | R3, R12, R13 |
| `PhpRedundantParenthesesRuleTest`: each row of the table, each kept case of R15, nested pairs, a pair inside an interpolated string | R3, R14, R15 |
| `PhpUseOrderRuleTest`: a run of imports, groups, aliases and kinds kept together, a changed name, alias or kind, a comment, a trait `use` in a class body, a closure's `use`, a braced namespace body, the statement-form namespace's tokens | R16 to R18 |
| `PhpRewriteOnlyEngineTest` (php module): a function with each rule, the file region and a statement-form namespace with `use` order, a rule turned off leaving its declaration changed, a comment change, a rewrite inside an interpolated string, JavaScript's and Rust's escapes staying changed, and the smallest set with parentheses, array syntax and a trailing comma (`ContentClassifier.rewriteRules` on PHP tokens, here because the core tests cannot see the `php` module) | R1 to R19 |
| `RewriteOnlyOutlineTest`: a disabled PHP rule keeps a PHP row changed and leaves Java, Go and Rust rows rewrite-only | R2 |
| `SmartDiffSettingsTest`: the "PHP" group after "Rust" on the settings page, all PHP rules on with other rules turned off before, a PHP rule turned off leaving the others on | R2 |

The golden fixtures, the relationship benchmark and the corpus validation must give the same output as before, since classification does not change.

## Open questions

- **`match` and type names.** `MATCH`, `INT` and `(INT)` are the same in PHP, but the lexer gives them as names or casts, not keywords. Left out.
- **Single conditions.** `if ($a)` against `if $a` is not PHP; only a doubled pair is removed.
