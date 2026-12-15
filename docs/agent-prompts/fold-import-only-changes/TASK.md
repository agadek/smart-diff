# Task: fold import-only changes in the diff editors

Written 2026-12-15. Feature task for a coding agent (written for Kiro, any coding agent works). Branch `feat/fold-import-only-changes`, branched from `main` at `1e9e687` (PR #291) and pushed with no commits of its own. To start, paste this whole file into a new agent session on a checkout of the repository. The agent's first commit adds this file to the branch as `docs/agent-prompts/fold-import-only-changes/TASK.md`, as earlier tasks did.

```text
Repository agadek/smart-diff (JetBrains plugin "SMART Diff", Kotlin, Gradle, IntelliJ Platform), checked out at semantic-diff/. Make "Fold Quiet Declarations in Code" (outline/25) also fold a file region change that only adds, removes or reorders imports, with the placeholder "… imports only, N lines", by amending outline/25. This is the roadmap item "Fold changes outside declarations" (docs/ROADMAP.md, added in PR #286).

Start: git fetch origin && git checkout feat/fold-import-only-changes && git merge --ff-only origin/main. Save the full text of this message (everything below the text block too) as docs/agent-prompts/fold-import-only-changes/TASK.md and commit it alone: "docs: add the task for folding import-only changes". Then check that no open PR or other branch already does this work (look for branches or PRs about imports, file region folding or outline/25); if one exists, stop and say so. Then follow the steps below.
```

## Why

[outline/25](../../specs/outline/25-fold-quiet-declarations.md) (implemented 2026-12-13) folds each [foldable declaration](../../GLOSSARY.md#foldable-declaration) below its header line, so a moved or reformatted method shows as one line and a placeholder. Nearly every move, rename or extraction also changes the file's imports, and those changes sit in the [file region](../../GLOSSARY.md#file-region), which outline/25 never folds. After a refactoring the reviewer still scrolls through a screen of red and green import lines at the top of each file, although nothing in them needs reading: the compiler checks imports, and the declarations that use them are shown elsewhere. RefactorInsight's "Hide non-functional changes" folds changed imports for the same reason.

## What to build

An amendment to `docs/specs/outline/25-fold-quiet-declarations.md` and its details file, written first, then the code. New requirements are appended after R16 (R17…); R1 to R16 keep their numbers and meaning. The menu entry, the setting and their names stay as they are; no new setting.

### Import-only file region changes

- The file region's change is **import-only** when, on both sides, every changed part of the file region lies inside the file's top-level import statements, ignoring whitespace and comments. Added imports, removed imports, reordered imports and changes to an import's path or alias all count. Any other changed file region code (a package or namespace line, a module docstring, a top-level statement, a licence header edit outside the import block, a `require()` call, a re-export such as `export … from`) makes the change not import-only.
- An import-only change folds with the same menu entry as quiet declarations, in both editors, in both views of the outline, under the same rules as R6, R7 and R11 to R16 (the change type filter and "Hide Reviewed" do not change it; a click opens the fold; an overlapping fold of the diff or of the reviewer wins; switching off removes only these folds; documents, line numbers and markers do not change).
- **The span.** In each editor, each contiguous import block that holds a changed part folds on its own: the block runs from its first import line to its last import line, with the blank lines and comments between imports inside it. The fold keeps the block's first line visible and hides the lines after it to the block's last line, as R8 does with a header line. A block with fewer than two lines after its first line does not fold (as R9). A side with no import lines (every import was added, or every import was removed) has nothing to fold on that side; the other side still folds.
- **The placeholder** is `… imports only, N lines`, N being the hidden lines (as R10).
- **Imports the new code uses still fold.** Whether an added import is used by the change's new code does not matter: the declarations that use it are shown with their own rows and labels, and an unused import is the IDE's inspection's job. Write this choice into the spec as an answer to the roadmap's open question.
- **The file region row** in the outline is unchanged: same title, same labels, no new label. Only the editors fold.

### Languages

Import-only detection needs a provider that can tell import statements apart from other file region code. Cover the PSI providers whose imports sit in the file region:

| Language | Import statements | Provider |
| --- | --- | --- |
| Java | `import` and `import static` (the import list) | `src/main/kotlin/.../psi/java/JavaDeclarationProvider.kt` |
| Kotlin | the import list (`import` directives) | `.../psi/kotlin/KotlinDeclarationProvider.kt` |
| Scala | top-level `import` statements | `.../psi/scala/ScalaDeclarationProvider.kt` |
| Python | top-level `import` and `from … import` statements, `from __future__` included | `.../psi/python/PythonDeclarationProvider.kt` |
| Go | the `import` declarations, single and parenthesized | `go/src/main/kotlin/.../psi/go/GoDeclarationProvider.kt` |
| Rust | top-level `use` items | `rust/src/main/kotlin/.../psi/rust/RustDeclarationProvider.kt` |
| PHP | top-level `use` imports (class, function and const) | `php/src/main/kotlin/.../psi/php/PhpDeclarationProvider.kt` |
| JavaScript and TypeScript | top-level `import` declarations, `import type` included | `javascript/src/main/kotlin/.../psi/javascript/JavaScriptDeclarationProvider.kt` |

Check each one before you write its requirement: if a language's imports are declaration rows rather than file region code (PHP `use` inside a `namespace { }` body, for instance), or its PSI cannot tell them apart without internal API, leave that case out and write it into the spec's out-of-scope list. Imports nested in a declaration or in a top-level statement (Python's `if TYPE_CHECKING:` block, an import inside a function) are not top-level imports.

Every other language (the Tree-sitter languages C#, Swift, C and C++, the structure-view fallback, Groovy, SQL, CSS, the data and markup formats) reports no import statements, so its file region changes never fold. Write this down.

### Out of scope (write these into the spec)

- C and C++ `#include`, C# `using` and Swift `import` through Tree-sitter (later, with a token-type change in the helper).
- Folding any other file region change (package lines, top-level statements, comments).
- A new outline label for import-only changes, or hiding the file region row.
- The Changes tree, the "Refactoring-only commits" roadmap item and commit messages. Keep the import-only check a pure function over the result so that the roadmap item "Refactoring-only commits" can reuse it later, but do not build that item.
- The unified diff viewer, the merge window and three-sided diffs (as outline/25).

## Where it plugs in

Read before writing: `AGENTS.md`, `docs/SPEC-GUIDE.md`, `docs/GLOSSARY.md` (file region, foldable declaration), `docs/ROADMAP.md` ("Fold changes outside declarations" and "Refactoring-only commits"), `docs/specs/outline/25-fold-quiet-declarations.md` and its details, `docs/specs/outline/01-*` (R15, R28 on the file region row), `docs/specs/settings/01-settings-page.md` R42, the language specs of the languages above, and `docs/PLATFORM-API.md`.

| What | Where |
| --- | --- |
| The file region model: add the import statement ranges, default empty for providers that report none | `engine/declarations/model/DeclarationTree.kt` (`FileRegion`) |
| Where the providers build the file region | `engine/declarations/psi/PsiDeclarationProvider.kt` (around `FileRegion(`), the language providers listed above |
| Carrying the ranges into the result | `engine/declarations/analysis/DeclarationAnalysis.kt` (`fileRegion(…)`), `engine/api/ComparisonResult.kt` |
| The file region row and its changed parts | `ui/OutlineModel.kt` (`fileRegionRow`), `ui/FileRegionParts.kt` |
| Folding: targets, span, placeholder, adding and removing regions | `ui/QuietFolds.kt`, `ui/OutlineController.kt` |
| Setting help text for "Fold quiet declarations in the code" (mention imports) | `ui/SettingHelp.kt`, and `docs/specs/settings/03-setting-help-examples*` if its example is affected |
| Tests | `QuietFoldsTest` (pure) and `QuietFoldsEditorTest`, provider tests per language, and the existing architecture tests, which must keep passing |

Paths without a prefix are under `src/main/kotlin/io/github/agadek/smartdiff/`. The design above (ranges from the providers, a pure check, folds through the existing `QuietFolds`) is the suggested one; if the code points to a better place, choose it and write the choice into the details file and the PR.

## Steps

1. **Spec first.** Amend outline/25 and its details: the new requirements, the languages table with what counts as an import in each, the cases left out, the design and the tests table. Update the glossary's "foldable declaration" entry or add an "import-only change" entry, the outline/25 status line (amended, with the date) and, if its wording changes, settings/01 R42. Commit alone: "docs: fold import-only file region changes (outline/25)".
2. **Engine.** Import statement ranges in `FileRegion` from each covered provider, carried into the result so that the UI can tell whether the file region change is import-only. Pure Kotlin where possible; public platform API only. Check whether `AGENTS.md` asks for an engine version bump when the result model changes, and follow it.
3. **Folding.** The import-only check (pure), the spans and the placeholder, added and removed through `QuietFolds` with the same rules as declaration folds.
4. **Tests.** For each covered language: added, removed, reordered and changed imports fold; an import change together with a package line or top-level statement change does not; an import inside a declaration or in a Python `if TYPE_CHECKING:` block does not count. Pure tests for the span (first line kept, blocks with comments and blank lines, short blocks, a side with no imports) and the placeholder. Editor tests for R6, R7 and R12 to R16 with an import fold beside a declaration fold. Each test names its requirement (`outline 25 R…`). Keep every existing test unchanged.
5. **Docs.** `docs/ROADMAP.md`: move "Fold changes outside declarations" to Delivered (or narrow it to what is left) and update the open-items table; keep "Refactoring-only commits" open. `CHANGELOG.md` `[Unreleased]` → `### Added` in user terms.
6. **Local CI, all of it, before any push:** `./gradlew buildPlugin check`, then `./gradlew verifyPlugin` for every IDE family (`-Psmartdiff.verifier.ides=` idea, pycharm, rustrover, webstorm, goland, phpstorm, datagrip; it downloads several IDEs, so free disk space first if needed). Both must pass, with no new internal, experimental or deprecated API use and no change to `docs/PLATFORM-API.md` other than listing new public APIs if its rules ask for that. Golden fixtures, the corpus validation and the relationship benchmark must not change: never run with `-Psmartdiff.updateGolden=true` to make them pass; if the new field would change the golden format, keep it out of that format, and if you cannot, stop and report. If a step cannot run on this machine, stop and report it; do not push and hope CI catches it.
7. **Manual check** in a running IDE (`./gradlew runIde`): a Java and a Kotlin file where a method was moved to another class, so imports were added and removed; with "Fold Quiet Declarations in Code" on, the import blocks fold with `… imports only, N lines` and the moved method folds too; a file where an import and the package line changed does not fold its imports; switching the entry off removes both kinds of fold. Report anything you could not check as not run, never as passed.
8. **Push** `feat/fold-import-only-changes` and open one PR to `main` titled "feat: fold import-only file region changes (outline/25)". The body lists the covered languages, the cases left out and why, the choices you made where this task left one open, what you verified locally (commands, results, date) and what you did not. End the body with this task prompt, the full text of `docs/agent-prompts/fold-import-only-changes/TASK.md`, inside a collapsed `<details><summary>Task prompt</summary>` block, so reviewers see what was asked. Then stop and report the PR link. Do not review, approve or merge the PR; a separate review follows, and the fixes it asks for come back to you as a list.

## Acceptance criteria

1. The spec amendment is committed before the code (after the commit that adds this file).
2. Every new requirement has a test named with it, for every covered language.
3. A file region change that touches anything other than top-level imports never folds; tested per language.
4. R1 to R16 of outline/25 and their tests are unchanged; the outline's file region row is unchanged.
5. Golden fixtures, the corpus validation and the relationship benchmark are unchanged.
6. No test is skipped, disabled, weakened or deleted.
7. Local CI (step 6) passes before every push, recorded in the PR body.
8. One PR from `feat/fold-import-only-changes` to `main`, opened and not merged by the agent, whose description ends with this task prompt.

## Rules

- The spec wins over the code until the spec is changed; change the spec first when the code must differ. When a case is unclear, the change is not import-only and does not fold; write the choice into the spec and say so in the PR.
- Work only on `feat/fold-import-only-changes`. Other branch names are typed and descriptive (`feat/…`, `fix/…`, `docs/…`); no generic or generated names.
- Never name a person in repository content, commit messages, PR titles or PR bodies; write "the maintainer" or leave the person out.
- Commit messages are descriptive, in the repository's style (`feat:`, `docs:`, `test:`, `fix:` prefixes).
- Run the full local CI (step 6) before every push, including pushes of later fixes.
- Do not skip, disable, weaken or delete any test to get green.
- Do not change the release workflow or any released version's notes; the change lands in `[Unreleased]`.
