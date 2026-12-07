# Task: changed runs and moves inside declarations for Swift, C#, C, C++ and Rust

Written 2026-11-30. Feature task for a coding agent (written for Kiro, any coding agent works). It lives on branch `feat/tree-sitter-code-moves` as `docs/agent-prompts/tree-sitter-code-moves/TASK.md`. To start, paste the text block below into a new agent session on a checkout of the repository; the agent reads the rest of this file from the branch.

```text
Repository agadek/smart-diff (JetBrains plugin "SMART Diff", Kotlin, Gradle, IntelliJ Platform), checked out at semantic-diff/. Give the Tree-sitter languages (Swift, C#, C and C++) fine-grained differencing (declarations/10) and moves inside declarations (relationships/08), and give Rust, a PSI language that has no statements yet, moves inside declarations, so every language with a declaration provider and code bodies has both. 

Start: git fetch origin && git checkout feat/tree-sitter-code-moves. That branch already holds docs/agent-prompts/tree-sitter-code-moves/TASK.md. Read TASK.md in full: it is the task, with the behaviour, the files to change, the steps, the acceptance criteria and the rules. Then check that no open PR or branch already does this work (look for branches or PRs about Tree-sitter changed runs, code moves or moves inside declarations); if one exists, stop and say so. PR #236 (rename grouping for Go, Rust, PHP, SQL and JavaScript) and PR #237 (relationship recall) may be open; this task must not overlap their work, and if either has merged when you start, rebase this branch onto the main that includes it.
```

## Why

The roadmap's open item "Moves inside declarations in Tree-sitter languages" says that Swift, C#, C and C++ need changed runs from the Tree-sitter engine first: [engines/05](../../specs/engines/05-tree-sitter.md) lists "Fine-grained differencing with Tree-sitter, and with it moves inside declarations" as out of scope. So a C++ or Swift diff still shows the native word highlights instead of changed runs, and a reordered block is a plain removal and addition. Rust is in the same position for code moves: `RustDeclarationProvider` does not list statements, while Java, Kotlin, Scala, Python, JavaScript and TypeScript, Go, PHP and CSS do. SemanticDiff's headline feature is moves with edits inside them; this closes it for the remaining languages.

## What to find out first

Do not assume what the Tree-sitter engine does today; measure it. The Tree-sitter engine reuses `DeclarationAnalysis` ([engines/05 details](../../specs/engines/05-tree-sitter-details.md), "Reusing `DeclarationAnalysis` is what gives R21"), and `DeclarationAnalysis.changedRuns` works on any `DeclarationTree` whose `ownTokenStarts` are set, which the Tree-sitter builder sets. Find out, with a focused test or a debug run that is not committed:

1. Whether a changed Swift, C#, C or C++ declaration already gets changed runs in the result, and if so whether the SMART Diff viewer uses them or something (an engine check, the viewer, or a setting) turns them off for Tree-sitter results.
2. Whether a token comparison on Tree-sitter tokens is good enough: a string literal is one `OTHER` token and every other leaf is `OTHER` (engines/05 details, step 3), so a changed string highlights whole, which is acceptable; check that C and C++ directive line breaks (`OTHER` tokens, engines/05 R18) and the macro recovery's blanked ranges ([engines/06](../../specs/engines/06-c-cpp-macro-recovery.md)) give no changed run outside a real edit.
3. Which grammar node types are a code block's statements in each grammar.

Write the findings into the details file of step 1.

## What to build

### Changed runs for Tree-sitter languages (declarations/10)

Amend [declarations/10](../../specs/declarations/10-fine-grained-differencing.md) with a requirement that changed runs are reported for the Tree-sitter languages, and engines/05 by retiring the out-of-scope line and adding a requirement that points to it (new IDs, never renumber). Every declarations/10 rule holds as for the PSI languages: limits (R10), parse errors (R9; a declaration with an `ERROR` or `MISSING` node has no changed runs), comments by exact text (R5), and R23. A C or C++ declaration that was parsed only through macro recovery (engines/06) gets changed runs only if the recovered ranges map back exactly to the original text; otherwise none, and the spec says which.

### Statements and code moves (relationships/08)

Amend [relationships/08](../../specs/relationships/08-moves-inside-declarations.md) R22 so it lists every language that finds code moves (it names only the first five today, while languages/16, 17 and 19 already claim them: fix that list too) and add Swift, C#, C, C++ and Rust. The statement kind is the grammar node type for Tree-sitter and the PSI class for Rust, so an `if` never pairs with a `for` (relationships/08 details, step 4). Starting points, to be checked against the grammars and the Rust plugin's PSI, not trusted:

| Language | Statement blocks | Notes |
| --- | --- | --- |
| Swift | `statements` inside `function_body`, closures, `computed_property` bodies, `if`/`guard`/`for`/`while`/`switch` bodies | A local `func` or type is a child declaration where the table has one |
| C# | `block` | Local functions are child declarations where the table has them; `switch_section` statements |
| C and C++ | `compound_statement` | Directive lines (`preproc_*`) inside a body are not statements and separate the statements around them; a statement inside an `#if` branch is in the branch's block |
| Rust | `RsBlock` (through `RustInterop`, as the provider reads other PSI; no Rust plugin class in core) | Items inside a function body are not declarations (languages/05 R9) and are not statements either; a trailing expression without `;` is a statement; statements inside a macro invocation's token tree are not statements (languages/05 R14) |

The Tree-sitter builder gets a statement table per language (`TreeSitterLanguage`), fills `Declaration.statements` as the PSI providers do, and the helper protocol carries whatever it needs; if the helper must change, bump its protocol version and the engine `VERSION` leading number (engines/05 details), rebuild the helper for every platform the build makes, and say so in the PR. Bump `DeclarationEngine.VERSION` to the next number after main's for the Rust change (relationships/03 R18).

### Out of scope (write these into the spec amendments)

- Rename grouping for Tree-sitter languages (needs reference resolution).
- Moves between files, moved expressions, and Tree-sitter for languages the IDE parses.
- New equivalence rules.

## Where it plugs in

Read before writing: `AGENTS.md`, `docs/SPEC-GUIDE.md`, `docs/adr/0003`, `0014`, `0015` and `0016`, `docs/specs/declarations/10` and `docs/specs/relationships/08` with their details (closely), `docs/specs/engines/05` and `06` with their details, `docs/specs/languages/05-rust.md`, `16`, `17` and `19`, `docs/RELATIONSHIP-BENCHMARK.md`, and the Tree-sitter and T3 sections of `docs/VALIDATION.md`.

| What | Where |
| --- | --- |
| Token comparison, changed runs, code move input | `src/main/kotlin/io/github/agadek/smartdiff/engine/declarations/analysis/DeclarationAnalysis.kt` (`changedRuns`, `computeRuns`), `ContentClassifier.kt`, `CodeMoveDetector.kt` |
| Statement model | `engine/declarations/model/DeclarationTree.kt` (`Declaration.statements`, `Statement`) |
| PSI statement walk to copy | `engine/declarations/psi/PsiDeclarationProvider.kt` (`findsStatements`, `isStatementBlock`, `isStatement`, `statements`), and the Java, Go and JavaScript providers |
| Tree-sitter builder and tables | `engine/treesitter/TreeSitterEngine.kt`, `TreeSitterLanguage.kt`, `CSharpLanguage.kt`, `CFamilyLanguages.kt`, `CMacroRecovery.kt`, and `treesitter-helper/` |
| Rust provider | `rust/src/main/kotlin/io/github/agadek/smartdiff/engine/declarations/psi/rust/RustDeclarationProvider.kt`, `RustInterop.kt` |
| Viewer use of changed runs | `ui/ChangedRuns.kt`, `ui/FilteringDiffViewer.kt` |
| Tests to extend | `CodeMoveDetectorTest` (one block per new language, the cases its details list), golden fixtures under `src/test/testData/declarations/code-moves/<language>/` and the Tree-sitter fixtures under `src/test/testData/treesitter/<language>/`, the relationship benchmark's code-move cases per language (relationships/08 R23), `TreeSitterEngineContractTest`, the Rust module's tests |

## Steps

1. **Findings and spec first.** Write the findings of "What to find out first" into the details files, then amend declarations/10, relationships/08 (R22 and the statements table), engines/05 (out of scope, new requirement) and languages/05 (a Rust requirement for code moves) with new requirement IDs and update their status lines and `docs/specs/README.md`. Commit alone: "docs: specify changed runs and code moves for Tree-sitter languages and Rust".
2. **Changed runs.** Make the Tree-sitter results carry changed runs that the viewer uses, with tests per language: a renamed variable inside a changed function is one changed run; a reformatted function is formatting-only with none; a declaration with a parse error has none; a C++ function with a recovered macro follows the spec's rule.
3. **Statements and code moves.** Statement tables and the Rust provider's statements, then `CodeMoveDetectorTest` cases per language (reordered block in one function, block moved between two functions, the 12-token floor, a nested statement, a directive between statements in C), golden code-move fixtures per language, and at least three labelled code-move benchmark cases per language, one of them a near-miss that must stay unpaired.
4. **Score.** Run the relationship benchmark on the full list (`RelationshipBenchmarkTest` with `-Psmartdiff.relationships.corpus=src/test/testData/relationships-corpus-full.txt -Psmartdiff.relationships.gate=no-new-wrong-pairs` and main's report as the baseline, kept outside the repository) and `TreeSitterCorpusValidationTest` on the T3 corpus lists recorded in VALIDATION.md, with the corpus clones in `../smartdiff-corpus`. Precision stays 1.000, no new wrong pair, no new `hidden` or `empty` flag; review every new code move on the corpus by hand. Record the run as a new dated section at the top of `docs/VALIDATION.md`. If a clone is missing, stop and report it.
5. **Golden fixtures.** Run `./gradlew check` without `-Psmartdiff.updateGolden=true` first and read every failure. Update a golden file only after reading its diff and agreeing with it, and list each changed fixture with one line of why in the PR. A golden change that hides a change or changes a classification is a bug to fix.
6. **Docs.** `docs/ROADMAP.md` (move the open item to delivered), `CHANGELOG.md` `[Unreleased]` → `### Added`, in user terms. Set the amended specs' status in the last commit.
7. **Local CI, all of it, before any push:** `./gradlew buildPlugin check` (with the Tree-sitter helper built, as CI places it), then `./gradlew verifyPlugin` for every IDE family (`-Psmartdiff.verifier.ides=` idea, pycharm, rustrover, webstorm, goland, phpstorm, datagrip; it downloads several IDEs, so free disk space first if needed). Both must pass, with no new internal, experimental or deprecated API use and no change to `docs/PLATFORM-API.md`. `LimitsBenchmarkTest` on the large files of the 0.5.0 run must not slow down by more than 20%. If a step cannot run on this machine, stop and report it; do not push and hope CI catches it.
8. **Manual check** in a running IDE (`./gradlew runIde`; IntelliJ IDEA Ultimate or RustRover for Rust): a Swift, a C++ and a Rust file each with a block moved between two functions and one renamed variable inside it show `moved code lines …` with the variable highlighted, and the changed runs replace the native word highlights. Report anything you could not check as not run, never as passed.
9. **Push** `feat/tree-sitter-code-moves` and open one PR to `main` titled "feat: changed runs and code moves for Swift, C#, C, C++ and Rust". The body gives the findings, the requirements, the benchmark before/after table, the corpus review, the changed golden fixtures with reasons, what you verified locally (commands, results, date) and what you did not. Then stop and report the PR link. Do not review, approve or merge the PR; a separate review follows, and fixes it asks for come back to you as a list.

## Acceptance criteria

1. Findings and spec amendments are committed before the code and set to implemented in the last commit.
2. Each new requirement has a test named with it.
3. Benchmark on the full list: precision 1.000, 0 wrong pairs, 0 forced pairs, and labelled code-move cases for each new language (relationships/08 R23).
4. Corpus validation on the T3 lists: no new wrong link, `hidden` or `empty` flag; every new code move reviewed by hand.
5. Golden fixture changes are each read and listed with their reason.
6. No test is skipped, disabled, weakened or deleted.
7. Local CI (step 7) passes before every push, recorded in the PR body; limits within 20% of the 0.5.0 run.
8. One PR, opened and not merged by the agent.

## Rules

- The spec wins over the code until the spec is changed; change the spec first when the code must differ. When a case is unclear, choose the conservative answer (no code move, no changed run, the native diff shows it), write it into the spec, and say so in the PR.
- Branch names are typed and descriptive; use `feat/tree-sitter-code-moves` for this task.
- Never name a person in repository content, commit messages, PR titles or PR bodies; write "the maintainer" or leave the person out.
- Commit messages are descriptive, in the repository's style (`feat:`, `docs:`, `test:`, `fix:` prefixes).
- Run the full local CI (step 7) before every push, including pushes of later fixes.
- Do not skip, disable, weaken or delete any test to get green.
