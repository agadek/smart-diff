# Task: equivalence rules for PHP

Written 2026-12-03. Feature task for a coding agent (written for Kiro, any coding agent works). It lives on branch `feat/php-equivalence-rules` as `docs/agent-prompts/php-equivalence-rules/TASK.md`. To start, paste the text block below into a new agent session on a checkout of the repository; the agent reads the rest of this file from the branch.

```text
Repository agadek/smart-diff (JetBrains plugin "SMART Diff", Kotlin, Gradle, IntelliJ Platform), checked out at semantic-diff/. Add opt-in equivalence rules for PHP to the existing "Mark rewrite-only changes" option, following exactly how the Rust rules were built (declarations/12), as a new spec declarations/13.

Start: git fetch origin && git checkout feat/php-equivalence-rules. That branch already holds docs/agent-prompts/php-equivalence-rules/TASK.md. Read TASK.md in full: it is the task, with the behaviour, the files to change, the steps, the acceptance criteria and the rules. Then check that no open PR or branch already does this work (look for branches or PRs about PHP equivalence rules or declarations/13); if one exists, stop and say so. If a PR for CSS equivalence rules (declarations/14) is open, keep your changes to the shared files (EquivalenceRule.kt, settings tests) to appended entries so a rebase stays simple.
```

## Why

The opt-in "Mark rewrite-only changes" option ([declarations/08](../../specs/declarations/08-equivalence-rules.md), [ADR 0012](../../adr/0012-opt-in-equivalence-rules.md)) has rules for Java, Kotlin, Scala, JavaScript and TypeScript, Python, Go ([declarations/09](../../specs/declarations/09-kotlin-scala-equivalence-rules.md), [11](../../specs/declarations/11-javascript-python-go-equivalence-rules.md)) and Rust ([declarations/12](../../specs/declarations/12-rust-equivalence-rules.md)). PHP has a full provider ([languages/19](../../specs/languages/19-php.md)) but no rules, so a diff where PHP-CS-Fixer or PHP_CodeSniffer touched the code (`single_quote`, `array_syntax`, `trailing_comma_in_multiline`, `constant_case`, `lowercase_keywords`, `ordered_imports`) shows every touched declaration as `changed`. These fixers run on most PHP projects, so this is the most common rewrite-only diff the plugin still reports as a change.

## What to build

A new feature spec, `docs/specs/declarations/13-php-equivalence-rules.md` and its details file, written first, then the rules, following declarations/12 exactly: the same option, filter, labels, summary and settings, one new settings group "PHP" after "Rust", and nothing else changes. Each rule is a pure token function (`EquivalenceRuleImpl`) on the PHP lexer's tokens as `Token.type` records them (the token type's `toString()`), with no PSI, types or name resolution, and no class from the PHP plugin in the rule code, so the rules load without it and the Plugin Verifier sees no new API.

**Strings with interpolation, heredoc and nowdoc.** A double-quoted string with any interpolation (`$name`, `{$expr}`, `${name}`), a heredoc and a nowdoc are never rewritten by any rule: their tokens are compared as today. Check with the real lexer how it splits an interpolated string, and write the token types into the details file.

### Rules

"Same" means the rule makes the two forms equal and "not" means they must stay different. Every "not" is a fixture the rule's test must reject. Where a case is not listed, decide it in the spec, conservatively: when in doubt, the rewrite stays a change ([ADR 0003](../../adr/0003-conservative-classification.md)).

1. **String quotes and escapes.** A single-quoted string and a double-quoted string without interpolation compared by the characters they stand for: `'abc'` and `"abc"`; `'it\'s'` and `"it's"`; `"\x41"`, `"\101"`, `"\u{41}"` and `'A'`; `"\$a"` and `'$a'`; `'a\\b'` and `"a\\b"`. In single quotes only `\'` and `\\` are escapes; in double quotes an unknown escape stays a backslash and the character (`"\q"` is the two characters `\q`, the same as `'\q'`). Not: `'\n'` and `"\n"` (two characters against a line feed), any interpolated string, a string with a `b` prefix against one without, a heredoc or nowdoc against a quoted string, and an escape the spec cannot decode exactly (an octal escape above `\377`, an invalid `\u{…}`).
2. **Numeric literals.** Integers in decimal, `0x`, octal (`0377` and `0o377`) and `0b`, with or without underscores, and floats with or without an exponent and underscores, compared by exact value within the same kind: `255`, `0xFF`, `0377`, `0o377`, `0b1111_1111` and `2_5_5` are the same; `1e3`, `1000.0` and `1_000.0`; `.5` and `0.5`. Not: `1` and `1.0` (int against float), `010` and `10` (octal 8 against decimal 10), an integer literal above `PHP_INT_MAX` (PHP turns it into a float; any integer literal of more than 63 bits stays a change), two floats that round to the same double but differ exactly, and a literal preceded by `-` compared with one without.
3. **Short array syntax.** `array(…)` and `[…]` with the same elements are the same, in either direction, nested too: `array(1, 2)` and `[1, 2]`; `array('a' => 1)` and `['a' => 1]`. The `array` keyword is case-insensitive (`Array(…)`, `ARRAY(…)`). Not: `list(…)` against `[…]` on the left of `=` or in `foreach … as` (destructuring is out of scope), `array` as a type in a signature, and anything where the `(` after `array` is not the array literal's own (check the lexer's token type for the `array` keyword against an identifier named `array`).
4. **Trailing commas.** A comma right before the closing bracket removed, where PHP allows it: array literals (`[…]`, `array(…)`), call arguments (PHP 7.3), parameter lists (PHP 8.0), closure `use (…)` lists (8.0), `match` arms and grouped `use` imports (`use A\{B, C,};`). Not: a comma in a destructuring `[…] =` or `list(…)`, where an empty element is meaningful (`[$a, , $b]`), and a comma before `)` of anything else (a `for` header, `isset(…)`, `unset(…)` and `declare(…)` are not call arguments for this rule unless the spec shows PHP accepts the trailing comma there; when unsure, the comma stays a change). Tell a call's parentheses from others by the token before `(` and write the exact rule in the spec.
5. **Keyword and constant case.** Keywords, and the constants `true`, `false` and `null`, in another letter case are the same: `TRUE` and `true`, `NULL` and `null`, `ELSE` and `else`, `Function` and `function`, `NEW` and `new`. Use the lexer's keyword token types, not a word list, and say in the details which types count. Not: function, method, class and constant names in another case (PHP treats some as case-insensitive, but autoloading on a case-sensitive file system does not), `\TRUE` with a leading namespace separator (a fully qualified name, which the lexer may not mark as a keyword), variable names, and anything inside a string.
6. **Redundant parentheses.** The shared `ParenthesesScan` with a PHP table, as declarations/12 did for Rust: after `=` and every compound assignment, `return`, `echo`, `print`, `yield`, `throw`, around an `if`, `elseif`, `while` or `switch` condition only when doubled (`if ((a))`), around a whole argument and directly inside another pair, when `;`, `,`, `)`, `]` or the end of the declaration's tokens follows. Not: a cast (`(int) $x`, a single lexer token in PHP; check), `new (expr)`, `(clone $x)->m()`, `(new Foo)->m()`, an immediately called closure `(function () {})()`, `(fn () => 1)()`, `print`'s or `include`'s operand where precedence differs, `&(…)` and `@(…)`, and content with a top-level `,`, `=>`, `?:` or `??` (conservative).
7. **`use` import order.** The `use` import statements of one file region or namespace body that follow each other with only whitespace between are the same in another order, each with its name, alias (`as`) and kind (`use function`, `use const`) kept together; the items of one group (`use A\{B, C};` and `use A\{C, B};`) too. PHP imports are compile-time aliases with no evaluation order, unlike JavaScript's and Python's. Not: a changed name, alias or kind, a `use` with a comment between, trait `use` inside a class body (it changes conflict resolution), and closure `use (…)` lists. `use` imports are not PHP declarations (languages/19 R7), so this applies to the [file region](../../GLOSSARY.md#file-region) and to a namespace's own tokens (declarations/08 R9); the rule claims only that the same names are imported (declarations/08 R19). If the tokens make this impractical as a token function, keep the other rules, move import order to the spec's open questions, and say so in the PR, as declarations/11 did for Go imports.

### Out of scope (write these into the spec)

- Interpolated strings, heredoc and nowdoc bodies, and `sprintf` formats.
- `list()` against `[]` destructuring, and trailing commas in destructuring.
- `elseif` against `else if` (they differ in the alternative syntax), alternative syntax against braces, `<?=` against `<?php echo`, and `?>` at the end of a file.
- Case of function, class and constant names, `self` against the class name, `static` against `self`, and every rewrite that needs types or name resolution.
- Reordered class members, `match` arms or array elements.
- The Changes tree, the merge outline, three-sided diffs, the relationship benchmark and the corpus validation, as in declarations/08.

## Where it plugs in

Read before writing: `AGENTS.md`, `docs/SPEC-GUIDE.md`, `docs/adr/0003` and `0012`, `docs/specs/declarations/08`, `11` and `12` with their details (12 closely: it is the model), `docs/specs/languages/19-php.md` and its details, and `docs/agent-prompts/rust-equivalence-rules/TASK.md` with the PR that implemented it (`git log --grep "declarations/12"`, PR #238), including its review fix commits.

| What | Where |
| --- | --- |
| Rule enum (append after the Rust entries, group "PHP") | `src/main/kotlin/io/github/agadek/smartdiff/engine/api/EquivalenceRule.kt` |
| Rule interface | `src/main/kotlin/io/github/agadek/smartdiff/engine/declarations/model/EquivalenceRuleImpl.kt` |
| Patterns to copy | `RustEquivalenceRules` in the `rust` module, `GoEquivalenceRules` in the `go` module |
| Shared helpers (`ParenthesesScan`, literal helpers) | `src/main/kotlin/io/github/agadek/smartdiff/engine/declarations/psi/EquivalenceRuleSupport.kt`; extend only if PHP needs it, without changing any other language's behaviour |
| Provider: override `equivalenceRules` | `php/src/main/kotlin/io/github/agadek/smartdiff/engine/declarations/psi/php/PhpDeclarationProvider.kt` |
| New rule object | `PhpEquivalenceRules` in the `php` module |
| Settings UI (groups by `EquivalenceRule.language`, should need no change) | `ui/SmartDiffConfigurable.kt`, `ui/SmartDiffSettings.kt` |
| Tests | one rule test class per rule in `php/src/test/…/php/`, lexing with the real PHP lexer, on the pattern of the Rust module's rule tests; an engine-level rewrite-only test in the `php` module; `RewriteRulesClassifierTest`, `RewriteOnlyOutlineTest` and `SmartDiffSettingsTest` in core; if a core test uses PHP as "a language with no rules", move it to a language that still has none |

## Steps

1. **Spec first.** `docs/specs/declarations/13-php-equivalence-rules.md` and `-details.md`, modelled on declarations/12: requirements with IDs (R1…), the interpolation, heredoc and nowdoc requirement, every "same" and "not" example above, the out-of-scope list, the token types and rule order, and a tests table. Amend the lines of declarations/08, 11 and 12 that say which languages have rules (12 R16), list the spec in `docs/specs/README.md`, and link it from languages/19. Commit alone: "docs: specify PHP equivalence rules (declarations/13)".
2. **Rules.** `PhpEquivalenceRules` with `ALL` in a fixed order, returned from the provider. Pure token functions on `Token.type` names.
3. **Tests.** One rule test class per rule with the real lexer, covering every example above and the nearest rejected cases, each naming its requirement (`// declarations/13 R…`); the interpolation fixtures for every rule; engine-level tests showing a declaration rewrite-only under each rule, a rule turned off leaving it changed, a comment change staying changed, and PHP never using another language's rules. Extend the core classifier, outline and settings tests as declarations/12 did.
4. **Docs.** `docs/ROADMAP.md` "Opt-in equivalence rules" and `CHANGELOG.md` `[Unreleased]` → `### Added`, in user terms. Set the spec and details status to `implemented, <date>` in the last commit.
5. **Local CI, all of it, before any push:** `./gradlew buildPlugin check`, then `./gradlew verifyPlugin` for every IDE family (`-Psmartdiff.verifier.ides=` idea, pycharm, rustrover, webstorm, goland, phpstorm, datagrip; it downloads several IDEs, so free disk space first if needed). Both must pass, with no new internal, experimental or deprecated API use and no change to `docs/PLATFORM-API.md`. Golden fixtures, the corpus validation and the relationship benchmark must not change: never run with `-Psmartdiff.updateGolden=true` to make them pass. If a step cannot run on this machine, stop and report it; do not push and hope CI catches it.
6. **Manual check** in a running IDE (`./gradlew runIde` on IntelliJ IDEA Ultimate with the PHP plugin, or PhpStorm): with "Mark rewrite-only changes" on, a PHP file with one rewrite per rule, one rewrite inside an interpolated string and one real change shows the rewritten declarations as `rewrite-only` and the other two as `changed`; turning one rule off turns its declaration back to `changed` without comparing again. Report anything you could not check as not run, never as passed.
7. **Push** `feat/php-equivalence-rules` and open one PR to `main` titled "feat: equivalence rules for PHP (declarations/13)". The body says what each rule accepts and rejects, which choices you made where this task left one open, what you verified locally (commands, results, date) and what you did not. Then stop and report the PR link. Do not review, approve or merge the PR; a separate review follows, and fixes it asks for come back to you as a list.

## Acceptance criteria

1. The spec and details files are committed before the code and set to `implemented, <date>` in the last commit.
2. Each listed "same" and "not" example is a test named with its requirement, using the real lexer.
3. No rule changes a token of an interpolated string, a heredoc or a nowdoc; a test per rule covers it.
4. The settings page shows a "PHP" group after "Rust", every new rule on by default, also for a user who turned another rule off; `SmartDiffSettingsTest` covers it.
5. Classification does not change: golden fixtures pass without `-Psmartdiff.updateGolden=true`, and the corpus validation and relationship benchmark outputs are unchanged.
6. No test is skipped, disabled, weakened or deleted.
7. Local CI (step 5) passes before every push, recorded in the PR body.
8. One PR from `feat/php-equivalence-rules` to `main`, opened and not merged by the agent.

## Rules

- The spec wins over the code until the spec is changed; change the spec first when the code must differ. When a case is unclear, choose the conservative answer (the rewrite stays a change), write it into the spec, and say so in the PR.
- Branch names are typed and descriptive; use `feat/php-equivalence-rules` for this task.
- Never name a person in repository content, commit messages, PR titles or PR bodies; write "the maintainer" or leave the person out.
- Commit messages are descriptive, in the repository's style (`feat:`, `docs:`, `test:`, `fix:` prefixes).
- Run the full local CI (step 5) before every push, including pushes of later fixes.
- Do not skip, disable, weaken or delete any test to get green.
