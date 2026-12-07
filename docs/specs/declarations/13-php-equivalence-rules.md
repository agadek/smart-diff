# PHP equivalence rules

Status: implemented, 2026-12-03; R10, R11, R13 and R15 amended 2026-12-03

**Description:** Adds PHP [equivalence rules](../../GLOSSARY.md#equivalence-rule) to the opt-in "Mark rewrite-only changes" option of [declarations/08](08-equivalence-rules.md), so a [changed](../../GLOSSARY.md#changed) PHP [declaration](../../GLOSSARY.md#declaration) or file region whose only differences are string quote, literal, array syntax, trailing comma, letter case, parenthesis or `use` order rewrites can be [rewrite-only](../../GLOSSARY.md#rewrite-only), as Java, Kotlin, Scala, JavaScript, Python, Go and Rust ones can.

**Use case:** A reviewer opens a diff where PHP-CS-Fixer ran on a project: `single_quote` turned `"abc"` into `'abc'`, `array_syntax` turned `array(1, 2)` into `[1, 2]`, `constant_case` and `lowercase_keywords` turned `TRUE` and `ELSE` into `true` and `else`, `trailing_comma_in_multiline` added commas, `ordered_imports` sorted the `use` imports, and one method also got a real fix. With the option on, the rewritten declarations and the file region show as `rewrite-only`, the reviewer hides them with the filter, and the outline lists the fix alone.

## Requirements

- **R1** Every requirement of declarations/08 other than its Java rules (R10 to R12) holds for PHP declarations and file regions, with the rules below.
- **R2** The settings page lists a "PHP" group after the "Rust" group, with one checkbox per rule, all on by default, also for a user who turned another rule off, and enabled only while the option is on. Turning a PHP rule off never changes another language's rules.
- **R3** No rule changes a token inside a double-quoted string with interpolation (`$name`, `{$expr}`, `${name}`), a heredoc, a nowdoc or a backtick string: their tokens are compared as before. `"{$a->f((1),)}"` against `"{$a->f(1)}"` stays a change.
- **R4** The **string** rule: a single-quoted string and a double-quoted string without interpolation are the same when they stand for the same bytes. `'abc'` and `"abc"`, `'it\'s'` and `"it's"`, `"\x41"`, `"\101"`, `"\u{41}"` and `'A'`, `"\$a"` and `'$a'`, `'a\\b'` and `"a\\b"`, and `"\q"` and `'\q'` are the same. In single quotes only `\'` and `\\` are escapes; in double quotes an unknown escape is a backslash and the character.
- **R5** Under the string rule, these stay different: `'\n'` and `"\n"`, an interpolated string and any other, a string with a `b` prefix and one without, a heredoc or nowdoc and a quoted string, and a string with an octal escape above `\377`, an invalid or empty `\u{…}`, a `\u{…}` above `10FFFF` or in the surrogate range, or a carriage return in its body.
- **R6** The **numeric literal** rule: integers in decimal, `0x`, octal (`0377` and `0o377`) and `0b`, with or without underscores, are the same when they have the same value, and floats with or without an exponent and underscores are the same when they have the same exact value. `255`, `0xFF`, `0377`, `0o377`, `0b1111_1111` and `2_5_5` are the same, as are `1e3`, `1000.0` and `1_000.0`, and `.5` and `0.5`.
- **R7** Under the numeric literal rule, these stay different: `1` and `1.0`, `010` and `10`, two floats that round to the same value but differ exactly, and `-1` and `1`. An integer literal above `9223372036854775807` keeps its text, since PHP reads it as a float.
- **R8** The **short array syntax** rule: `array(…)` and `[…]` with the same elements are the same, in either direction and nested, with `array` in any letter case. `array(1, 2)` and `[1, 2]`, `Array('a' => 1)` and `['a' => 1]`, and `ARRAY()` and `[]` are the same.
- **R9** Under the short array syntax rule, these stay different: `list(…)` and `[…]`, `array` as a type, and a method named `array` (`Foo::array()`, `$x->array()`).
- **R10** The **trailing comma** rule: a comma right before the closing bracket is the same as no comma in an array literal (`[…]`, `array(…)`), a call's arguments, a parameter list, a closure's `use (…)` list, `isset(…)` and `unset(…)`, an attribute's arguments and an attribute group, a `match` body and a grouped `use` import (`use A\{B, C,};`).
- **R11** Under the trailing comma rule, these stay different: a comma in a destructuring `[…]` (left of `=`, or after `as` in a `foreach` header) or in `list(…)`, a comma after another comma or an opening bracket (`[$a, , $b]`), and a comma before the `)` of anything that is not a call, a parameter list, `isset(…)` or `unset(…)`, such as `empty(…)`, `eval(…)`, `exit(…)`, `declare(…)` and a `for` header.
- **R12** The **keyword case** rule: a keyword, and the constants `true`, `false` and `null`, in another letter case are the same. `TRUE` and `true`, `NULL` and `null`, `ELSE` and `else`, `Function` and `function`, and `NEW` and `new` are the same.
- **R13** Under the keyword case rule, these stay different: function, method, class and constant names in another case, `match` in another case, `\TRUE` and `true`, `Foo::TRUE` and `Foo::true`, a name after `->`, `::`, `function`, `const`, `case`, `as`, `class`, `interface`, `trait`, `enum`, `new`, `extends`, `implements` or `instanceof`, even a name the lexer reads as a keyword (`class LIST`), a named argument, `readonly`, a variable name, and anything inside a string.
- **R14** The **redundant parentheses** rule: parentheses around a whole expression are the same as no parentheses after `=` and every compound assignment when `;`, `,`, `)`, `?>` or the end of the tokens follows; after `return`, `print`, `yield` and `throw` when `;`, `?>` or the end follows; after `echo` when `;`, `,`, `?>` or the end follows; and around a whole argument, array element or doubled condition, directly inside another pair, when `,`, `)` or `]` follows. `$a = (1 + 2);`, `return ($a);`, `if (($a)) {}` and `f(($a + 1))` lose their pair.
- **R15** Under the redundant parentheses rule, these keep their parentheses: a cast (`(int) $x`), `new (expr)`, `(clone $x)->m()`, `(new Foo)->m()`, `(function () {})()`, `(fn () => 1)()`, `&(…)` and `@(…)`, an operand of an operator, `print` or `include` followed by more of an expression, content with a top-level `,`, `=>`, `?`, `??`, `and`, `or`, `xor` or `yield`, a whole argument that is only a variable (`f(($a))`, kept to be safe with by-reference parameters), the operand of `=&`, and `return` and `yield` in tokens that hold a by-reference function (`function &f()`).
- **R16** The **`use` order** rule: the `use` import statements of one file region or namespace body that follow each other with only whitespace between are the same in another order, each with its name, alias (`as`) and kind (`use function`, `use const`) kept together, and so are the items of one group. `use B;` then `use A;` and the reverse are the same, as are `use A\{B, C};` and `use A\{C, B};`.
- **R17** Under the `use` order rule, these stay a change: a changed name, alias or kind, a `use` with a comment before it, inside it or between it and the next, a trait `use` inside a class body, and a closure's `use (…)` list. A `use` import never moves across anything but whitespace.
- **R18** The `use` order rule claims only that the same names are imported (declarations/08 R19). `use` imports are not PHP declarations ([languages/19](../languages/19-php.md) R7), so the rule applies to the [file region](../../GLOSSARY.md#file-region) and to a namespace's own tokens (declarations/08 R9).
- **R19** A PHP declaration never uses another language's rules, and Java, Kotlin, Scala, JavaScript, TypeScript, Python, Go and Rust declarations are marked as before.
- **R20** Languages other than Java, Kotlin, Scala, JavaScript, TypeScript, Python, Go, Rust and PHP never produce rewrite-only declarations; CSS, SCSS and Less get their rules in [declarations/14](14-css-equivalence-rules.md) (its R17).

## Out of scope

- Interpolated strings, heredoc and nowdoc bodies, and `sprintf` formats (R3).
- `list()` against `[]` destructuring, and trailing commas in destructuring.
- `elseif` against `else if` (they differ in the alternative syntax), alternative syntax against braces, `<?=` against `<?php echo`, and `?>` at the end of a file.
- Case of function, class and constant names, of type names such as `INT`, and of casts such as `(INT)`; `self` against the class name, `static` against `self`, and every rewrite that needs types or name resolution.
- Reordered class members, `match` arms or array elements.
- The Changes tree, the merge outline, [three-sided diffs](../../GLOSSARY.md#three-sided-diff), the relationship benchmark and the corpus validation, as in declarations/08.

## References

- [Details: design and tests](13-php-equivalence-rules-details.md)
- [Opt-in equivalence rules](08-equivalence-rules.md), whose option, filter, labels and summary this reuses
- [Rust equivalence rules](12-rust-equivalence-rules.md), whose pattern this follows
- [ADR 0012](../../adr/0012-opt-in-equivalence-rules.md): each further language gets its own rules and fixtures
- [ADR 0003](../../adr/0003-conservative-classification.md)
- [PHP](../languages/19-php.md), R7 and R10
- [Settings page](../settings/01-settings-page.md) R22
- [Roadmap: Opt-in equivalence rules](../../ROADMAP.md#opt-in-equivalence-rules)
