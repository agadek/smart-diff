# Task: equivalence rules for CSS, SCSS and Less

Written 2026-12-03. Feature task for a coding agent (written for Kiro, any coding agent works). It lives on branch `feat/css-equivalence-rules` as `docs/agent-prompts/css-equivalence-rules/TASK.md`. To start, paste the text block below into a new agent session on a checkout of the repository; the agent reads the rest of this file from the branch.

```text
Repository agadek/smart-diff (JetBrains plugin "SMART Diff", Kotlin, Gradle, IntelliJ Platform), checked out at semantic-diff/. Add opt-in equivalence rules for CSS, SCSS and Less to the existing "Mark rewrite-only changes" option, following exactly how the Rust rules were built (declarations/12), as a new spec declarations/14.

Start: git fetch origin && git checkout feat/css-equivalence-rules. That branch already holds docs/agent-prompts/css-equivalence-rules/TASK.md. Read TASK.md in full: it is the task, with the behaviour, the files to change, the steps, the acceptance criteria and the rules. Then check that no open PR or branch already does this work (look for branches or PRs about CSS or stylesheet equivalence rules or declarations/14); if one exists, stop and say so. The PHP rules (declarations/13, branch feat/php-equivalence-rules) may be in flight: the spec number 14 is fixed either way; if that PR has merged, start from the main that includes it and put the stylesheet group after "PHP", otherwise after "Rust", and keep shared-file changes to appended entries so the later PR rebases simply.
```

## Why

The opt-in "Mark rewrite-only changes" option ([declarations/08](../../specs/declarations/08-equivalence-rules.md), [ADR 0012](../../adr/0012-opt-in-equivalence-rules.md)) has rules for seven languages ([declarations/09](../../specs/declarations/09-kotlin-scala-equivalence-rules.md), [11](../../specs/declarations/11-javascript-python-go-equivalence-rules.md), [12](../../specs/declarations/12-rust-equivalence-rules.md)). Stylesheets ([languages/18](../../specs/languages/18-css.md)) have none, and they are where formatters rewrite the most: Prettier and Stylelint's fixers lower-case hex colours, shorten `#ffffff` to `#fff`, drop units after zero, add or drop leading zeros, change quote style and add the last semicolon. A diff after such a pass marks every rule set `changed`, though no style changed.

## What to build

A new feature spec, `docs/specs/declarations/14-css-equivalence-rules.md` and its details file, written first, then the rules, following declarations/12 exactly: the same option, filter, labels, summary and settings, and one new settings group "CSS, SCSS and Less" (after "PHP" if declarations/13 is on `main`, otherwise after "Rust"); nothing else changes. Each rule is a pure token function (`EquivalenceRuleImpl`) on the stylesheet lexers' tokens as `Token.type` records them (the token type's `toString()`), with no PSI and no class from the CSS, Sass or Less plugins in the rule code, so the rules load without them and the Plugin Verifier sees no new API. CSS, SCSS and Less have different lexers: find each one's token types with the real lexer, write them into the details file, and test every rule in all three.

**Where no rule applies.** No rule changes a token inside a custom property's value (`--brand: …`; a custom property's value is kept as written and `var()` substitutes it as tokens), inside a selector (including attribute selectors and `:nth-child(…)`), inside an SCSS or Less interpolation (`#{…}`, `@{…}`), inside a Less escape (`~"…"`, `e(…)`), inside `@media`, `@supports` and `@container` preludes, or inside a comment. Rules apply to property values, and rule 6 also to property names. Write this as a requirement with fixtures in every dialect.

### Rules

"Same" means the rule makes the two forms equal and "not" means they must stay different. Every "not" is a fixture the rule's test must reject. Where a case is not listed, decide it in the spec, conservatively: when in doubt, the rewrite stays a change ([ADR 0003](../../adr/0003-conservative-classification.md)).

1. **Hex colours.** A hex colour in another letter case, or in its short form, is the same: `#FFF`, `#fff`, `#ffffff` and `#FFFFFF`; `#ffff` and `#ffffffff` (with alpha). Not: `#fff` and `white`, `#fff` and `rgb(255 255 255)` (named and functional colours are out of scope), `#ffffff` and `#fffffe`, and an ID selector such as `#Fff` (selectors are out of scope; the lexer may give hex colours and ID selectors the same token type, so check the context).
2. **Numbers.** A number with or without its leading zero, or with trailing zeros after the point, is the same when its value is exactly the same and its unit is the same: `0.5em` and `.5em`, `1.50` and `1.5`, `1.0` and `1`, `-0.5px` and `-.5px`. Not: `1` and `1.01`, `0.5em` and `0.5rem`, a number with an exponent written differently (keep `1e3` against `1000` a change unless the spec shows every dialect lexes both as numbers), and numbers in SCSS or Less arithmetic where the dialect keeps the written precision (decide in the spec; when in doubt, numbers inside an SCSS or Less expression with an operator stay a change).
3. **Zero lengths.** `0` followed by a length unit (`px`, `em`, `rem`, `ex`, `ch`, `vw`, `vh`, `vmin`, `vmax`, `cm`, `mm`, `in`, `pt`, `pc`, `q`) is the same as a bare `0`, only as a whole value or a whole space-separated component of these properties: `margin*`, `padding*`, `top`, `right`, `bottom`, `left`, `inset*`, `width`, `height`, `min-*` and `max-*` sizes, `border-width` and its sides, `border-radius*`, `outline-width`, `outline-offset`, `gap`, `row-gap`, `column-gap`, `letter-spacing`, `word-spacing`, `text-indent`, `background-position`, `background-size`, `box-shadow` and `text-shadow` offsets. Not: `0%` (a percentage is not a length and resolves differently in several properties), `0s`, `0ms`, `0deg`, `0fr` and any non-length unit, any zero inside a function (`calc(0px + 1em)`, `min()`, `max()`, `clamp()`, `translate(0px)`), `flex` and `flex-basis` (`flex: 1 1 0` and `flex: 1 1 0px` behave differently in some engines), `line-height`, any property not on the list, and custom properties. The property list is in the details file; adding a property later is a one-line change with a test.
4. **String quotes.** A string in single quotes and in double quotes stands for the same characters: `'a'` and `"a"`, `'it\'s'` and `"it's"`, `url('x.png')` and `url("x.png")`; also `url(x.png)` unquoted when the URL has no whitespace, quote, parenthesis or backslash. Not: a quoted string and an unquoted identifier anywhere else (`font-family: "Arial"` against `font-family: Arial`; in SCSS and Less, quoted and unquoted strings are different values), a string whose escapes cannot be decoded exactly, and a Less escaped string.
5. **Last semicolon.** A semicolon after the last declaration in a block, right before `}`, is the same as none: `a { color: red }` and `a { color: red; }`. Not: a missing semicolon between two declarations (that is a parse difference), and the semicolon after an SCSS `@include` or a Less mixin call when it is not the last item before `}`.
6. **Case of property names, units and `!important`.** Property names in another letter case (`COLOR` and `color`), units (`10PX` and `10px`) and `!IMPORTANT` and `!important` are the same. Not: custom property names (`--Brand` and `--brand` are different properties), SCSS and Less variable names, keyword values (`RED` and `red`: most are case-insensitive, but animation names, grid line names, counter names and font family names are not, and a token function cannot tell them apart), vendor prefixes in another case, and anything in selectors, strings or URLs.

### Out of scope (write these into the spec)

- Named, `rgb()`, `hsl()` and hex colours compared with each other.
- Reordered declarations, reordered selectors in a list, merged or split shorthands (`margin: 0` against four longhands), and duplicate declarations removed.
- Selectors, at-rule preludes, custom properties, interpolations and Less escapes (see above).
- Rewrites that need to know the dialect's evaluation, such as SCSS math, `@use` against `@import`, and Less operations.
- The Changes tree, the merge outline, three-sided diffs, the relationship benchmark and the corpus validation, as in declarations/08.

## Where it plugs in

Read before writing: `AGENTS.md`, `docs/SPEC-GUIDE.md`, `docs/adr/0003` and `0012`, `docs/specs/declarations/08`, `11` and `12` with their details (12 closely: it is the model), `docs/specs/languages/18-css.md` and its details, and `docs/agent-prompts/rust-equivalence-rules/TASK.md` with the PR that implemented it (`git log --grep "declarations/12"`, PR #238), including its review fix commits.

| What | Where |
| --- | --- |
| Rule enum (append at the end, group "CSS, SCSS and Less") | `src/main/kotlin/io/github/agadek/smartdiff/engine/api/EquivalenceRule.kt` |
| Rule interface | `src/main/kotlin/io/github/agadek/smartdiff/engine/declarations/model/EquivalenceRuleImpl.kt` |
| Patterns to copy | `RustEquivalenceRules` in the `rust` module, `JavaScriptEquivalenceRules` in the `javascript` module (string quotes) |
| Shared helpers | `src/main/kotlin/io/github/agadek/smartdiff/engine/declarations/psi/EquivalenceRuleSupport.kt`; extend only if stylesheets need it, without changing any other language's behaviour |
| Provider: override `equivalenceRules` | `css/src/main/kotlin/io/github/agadek/smartdiff/engine/declarations/psi/css/CssDeclarationProvider.kt` (one provider or one per dialect, as the module already does) |
| New rule object | `CssEquivalenceRules` in the `css` module |
| Settings UI (groups by `EquivalenceRule.language`, should need no change) | `ui/SmartDiffConfigurable.kt`, `ui/SmartDiffSettings.kt` |
| Tests | one rule test class per rule in `css/src/test/…/css/`, lexing with the real CSS, SCSS and Less lexers; an engine-level rewrite-only test in the `css` module; `RewriteRulesClassifierTest`, `RewriteOnlyOutlineTest` and `SmartDiffSettingsTest` in core; if a core test uses CSS as "a language with no rules", move it to one that still has none |

## Steps

1. **Spec first.** `docs/specs/declarations/14-css-equivalence-rules.md` and `-details.md`, modelled on declarations/12: requirements with IDs (R1…), the "where no rule applies" requirement, every "same" and "not" example above, the property list for zero lengths, the out-of-scope list, the token types of all three lexers and the rule order, and a tests table. Amend the lines of declarations/08 and 12 (and 13 if it is on `main`) that say which languages have rules, list the spec in `docs/specs/README.md`, and link it from languages/18. Commit alone: "docs: specify CSS, SCSS and Less equivalence rules (declarations/14)".
2. **Rules.** `CssEquivalenceRules` with `ALL` in a fixed order, returned from the provider for all three dialects. Pure token functions on `Token.type` names.
3. **Tests.** One rule test class per rule with the real lexers, covering every example above in CSS, SCSS and Less, and the nearest rejected cases, each naming its requirement (`// declarations/14 R…`); the "where no rule applies" fixtures for every rule; engine-level tests showing a rule set rewrite-only under each rule, a rule turned off leaving it changed, a comment change staying changed, and stylesheets never using another language's rules. Extend the core classifier, outline and settings tests as declarations/12 did.
4. **Docs.** `docs/ROADMAP.md` "Opt-in equivalence rules" and `CHANGELOG.md` `[Unreleased]` → `### Added`, in user terms. Set the spec and details status to `implemented, <date>` in the last commit.
5. **Local CI, all of it, before any push:** `./gradlew buildPlugin check`, then `./gradlew verifyPlugin` for every IDE family (`-Psmartdiff.verifier.ides=` idea, pycharm, rustrover, webstorm, goland, phpstorm, datagrip; it downloads several IDEs, so free disk space first if needed). Both must pass, with no new internal, experimental or deprecated API use and no change to `docs/PLATFORM-API.md`. Golden fixtures, the corpus validation and the relationship benchmark must not change: never run with `-Psmartdiff.updateGolden=true` to make them pass. If a step cannot run on this machine, stop and report it; do not push and hope CI catches it.
6. **Manual check** in a running IDE (`./gradlew runIde` on IntelliJ IDEA Ultimate or WebStorm): with "Mark rewrite-only changes" on, a `.css`, a `.scss` and a `.less` file, each with one rewrite per rule, one rewrite inside a custom property and one real change, show the rewritten rule sets as `rewrite-only` and the other two as `changed`; turning one rule off turns its rule set back to `changed` without comparing again. Report anything you could not check as not run, never as passed.
7. **Push** `feat/css-equivalence-rules` and open one PR to `main` titled "feat: equivalence rules for CSS, SCSS and Less (declarations/14)". The body says what each rule accepts and rejects, which choices you made where this task left one open, what you verified locally (commands, results, date) and what you did not. Then stop and report the PR link. Do not review, approve or merge the PR; a separate review follows, and fixes it asks for come back to you as a list.

## Acceptance criteria

1. The spec and details files are committed before the code and set to `implemented, <date>` in the last commit.
2. Each listed "same" and "not" example is a test named with its requirement, using the real lexers, in all three dialects where the syntax exists.
3. No rule changes a token in a custom property value, a selector, an interpolation, a Less escape, an at-rule prelude or a comment; a test per rule covers it.
4. The settings page shows a "CSS, SCSS and Less" group, every new rule on by default, also for a user who turned another rule off; `SmartDiffSettingsTest` covers it.
5. Classification does not change: golden fixtures pass without `-Psmartdiff.updateGolden=true`, and the corpus validation and relationship benchmark outputs are unchanged.
6. No test is skipped, disabled, weakened or deleted.
7. Local CI (step 5) passes before every push, recorded in the PR body.
8. One PR from `feat/css-equivalence-rules` to `main`, opened and not merged by the agent.

## Rules

- The spec wins over the code until the spec is changed; change the spec first when the code must differ. When a case is unclear, choose the conservative answer (the rewrite stays a change), write it into the spec, and say so in the PR.
- Branch names are typed and descriptive; use `feat/css-equivalence-rules` for this task.
- Never name a person in repository content, commit messages, PR titles or PR bodies; write "the maintainer" or leave the person out.
- Commit messages are descriptive, in the repository's style (`feat:`, `docs:`, `test:`, `fix:` prefixes).
- Run the full local CI (step 5) before every push, including pushes of later fixes.
- Do not skip, disable, weaken or delete any test to get green.
