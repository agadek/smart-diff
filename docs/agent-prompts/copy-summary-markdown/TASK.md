# Task: copy the structural summary as Markdown

Written 2026-11-30. Feature task for a coding agent (written for Kiro, any coding agent works). It lives on branch `feat/copy-summary-markdown` as `docs/agent-prompts/copy-summary-markdown/TASK.md`. To start, paste the text block below into a new agent session on a checkout of the repository; the agent reads the rest of this file from the branch.

```text
Repository agadek/smart-diff (JetBrains plugin "SMART Diff", Kotlin, Gradle, IntelliJ Platform), checked out at semantic-diff/. Add a "Copy Structural Summary" action that puts the structural summary of the selected files, or of one file's outline, on the clipboard as Markdown, ready to paste into a pull request description, a review comment or a commit message. 

Start: git fetch origin && git checkout feat/copy-summary-markdown. That branch already holds docs/agent-prompts/copy-summary-markdown/TASK.md. Read TASK.md in full: it is the task, with the behaviour, the files to change, the steps, the acceptance criteria and the rules. Then check that no open PR or branch already does this work (look for branches or PRs about copying or exporting the summary, or Markdown); if one exists, stop and say so.
```

## Why

The competitor comparison of 2026-11-26 found that Araxis Merge and Beyond Compare export comparison reports and CodeRabbit posts a walkthrough comment, while SMART Diff's summary can only be read inside the IDE. A reviewer or author who wants to say "what changed" in a PR description retypes it. The summary already exists for every file in the Changes tree ([changes-tree/01](../../specs/changes-tree/01-changes-tree-summary.md), [02](../../specs/changes-tree/02-changes-tree-declarations.md)), so copying it is small work with visible value.

## What to build

A new feature spec, `docs/specs/changes-tree/10-copy-summary.md` and its `-details.md`, written first, then the code. If `changes-tree/08` or `09` are not on `main` yet (they are planned for generated files and review progress), still use 10 and say so in the PR.

### Behaviour

- **Where.** "Copy Structural Summary" in the context menu of the Local Changes view, the Commit tool window, the Git log's changes tree and the GitHub and GitLab PR changes trees ([changes-tree/07](../../specs/changes-tree/07-review-tree-summaries.md)), and in the structural outline's context menu and toolbar overflow, which copy that one file. It is enabled when the selection holds at least one file row; a changelist or directory row stands for the files under it.
- **What.** For each selected file, in tree order: a bullet with the path relative to the project in backticks and the summary text the tree shows (`` - `src/Cart.java`: 2 changed, 1 added ``), then nested bullets for its changed declarations with the same nesting, titles and [labels](../../GLOSSARY.md#label) as the declaration rows (`` - `class Cart` › `total()`: changed, signature changed ``), relationships as the rows show them (`rename total → sum`, `extracted from …`, `moved code lines 40–46 → 12–18`). A file with a reason shows it (`not analyzed: too large`), and a file without a summary shows its change type only (`added`, `deleted`, `modified`).
- **Every change, unfiltered.** The text lists every reported change, hidden or not, as the summary counts them (changes-tree/01 R11), so nothing a reviewer filtered away disappears from a description someone else reads (P3). Say in the spec whether a hidden change type is marked as such.
- **Markdown safety.** Titles and paths are in code spans with backticks escaped as Markdown requires; no raw HTML; the text renders the same on GitHub and GitLab. Code itself is never copied, only paths, titles, labels and line numbers.
- **Limits.** At most 500 files (as changes-tree/01 R7) and at most 2 000 declaration lines; past either limit the text ends with one line saying how many were left out. Files whose summary is still being computed are computed in the background with a cancellable progress indicator before copying, never on the UI thread (P7); a file that fails or times out shows its reason.
- **Plain text too.** The clipboard gets the Markdown as plain text; nothing else is needed. A notification-free action: the status bar shows "Structural summary copied (N files)".
- **No footer and no plugin name** in the copied text by default. Whether an opt-in "Summarized by SMART Diff" line is wanted is a maintainer decision; write it into the spec's open questions and do not build it.
- **Nothing leaves the IDE** except through the user's own paste (P1).

### Out of scope (write these into the spec)

- Inserting the summary into the commit message field or a PR description automatically.
- HTML, JSON or file export, and a command line.
- The merge outline and three-sided diffs.
- AI-written prose about the change (out of product scope).

## Where it plugs in

Read before writing: `AGENTS.md`, `docs/SPEC-GUIDE.md`, `docs/GLOSSARY.md`, `docs/specs/README.md` (product scope and change labels), `docs/specs/changes-tree/01`, `02`, `03`, `06` and `07` with their details, `docs/specs/outline/01-structural-outline.md`, and `docs/PLATFORM-API.md`.

| What | Where |
| --- | --- |
| Summaries and declaration rows | `src/main/kotlin/io/github/agadek/smartdiff/ui/changes/ChangesSummary.kt` (`ChangesSummaryService.summaries`, `FileSummary`, `DeclarationNode`) |
| Row titles and labels | `ui/OutlineModel.kt` (`OutlineItem`, `title`, `appendItem`, `label`) |
| Review trees | `ui/changes/ReviewTrees.kt`, `GitLogTreeAdapter.kt`, `CodeReviewTreeAdapters.kt` |
| Actions | `ui/changes/ChangesTreeActions.kt`, `ui/OutlinePanel.kt` or `OutlineView.kt` for the outline, `src/main/resources/META-INF/plugin.xml` |
| New code | a pure `SummaryMarkdown` formatter (no IntelliJ API, unit-testable) and the actions |

Build the text from the same `OutlineItem` rows the tree draws, so the copy and the tree cannot disagree; do not re-derive labels.

## Steps

1. **Spec first.** `docs/specs/changes-tree/10-copy-summary.md` and `-details.md` in the SPEC-GUIDE format: requirements R1… (one checkable sentence each), a full example of the copied text for a three-file change (one Java file with a rename and an extraction, one added file, one file `not analyzed: too large`), the out-of-scope list, the open question about a footer, and a tests table. List the spec in `docs/specs/README.md`. Commit alone: "docs: specify copying the structural summary (changes-tree/10)".
2. **Formatter.** `SummaryMarkdown` with unit tests: the spec's example exactly, escaping of backticks and Markdown characters in titles and paths, nesting, every label of the change labels table, hidden changes, the 500-file and 2 000-line limits, an empty selection.
3. **Actions.** In every tree the task lists and in the outline. Tests: enabled and disabled states, changelist and directory rows, the background computation for pending files (no UI-thread comparison), the clipboard content.
4. **Docs.** `docs/ROADMAP.md` (a delivered entry marked *(gap review)*), `CHANGELOG.md` `[Unreleased]` → `### Added`, in user terms. Set the spec's status to `implemented, <date>` in the last commit.
5. **Local CI, all of it, before any push:** `./gradlew buildPlugin check`, then `./gradlew verifyPlugin` for every IDE family (`-Psmartdiff.verifier.ides=` idea, pycharm, rustrover, webstorm, goland, phpstorm, datagrip; it downloads several IDEs, so free disk space first if needed). Both must pass, with no new internal, experimental or deprecated API use; any new platform API goes through an adapter and `docs/PLATFORM-API.md`. Golden fixtures, the corpus validation and the relationship benchmark must not change: never run with `-Psmartdiff.updateGolden=true`. If a step cannot run on this machine, stop and report it; do not push and hope CI catches it.
6. **Manual check** in a running IDE (`./gradlew runIde`): copy from Local Changes with three files selected and from one outline, paste into a GitHub or GitLab Markdown preview (or any Markdown renderer), and record the result in the PR with the pasted text. Report anything you could not check as not run, never as passed.
7. **Push** `feat/copy-summary-markdown` and open one PR to `main` titled "feat: copy the structural summary as Markdown (changes-tree/10)". The body names the requirements, shows a sample of the copied text, lists the choices you made where this task left one open, what you verified locally (commands, results, date) and what you did not. Then stop and report the PR link. Do not review, approve or merge the PR; a separate review follows, and fixes it asks for come back to you as a list.

## Acceptance criteria

1. The spec is committed before the code and set to implemented in the last commit.
2. Each requirement has a test named with it (`// changes-tree/10 R…`); the spec's full example is a test.
3. The copied text uses the same titles and labels as the tree, from the same rows.
4. Every reported change is in the text, whatever the filter hides.
5. No comparison runs on the UI thread; nothing is sent outside the IDE.
6. No test is skipped, disabled, weakened or deleted; golden fixtures, the corpus validation and the relationship benchmark are unchanged.
7. Local CI (step 5) passes before every push, recorded in the PR body.
8. One PR, opened and not merged by the agent.

## Rules

- The spec wins over the code until the spec is changed; change the spec first when the code must differ. When a case is unclear, choose the conservative answer (copy more, never claim less changed), write it into the spec, and say so in the PR.
- Branch names are typed and descriptive; use `feat/copy-summary-markdown` for this task.
- Never name a person in repository content, commit messages, PR titles or PR bodies; write "the maintainer" or leave the person out.
- Commit messages are descriptive, in the repository's style (`feat:`, `docs:`, `test:`, `fix:` prefixes).
- Run the full local CI (step 5) before every push, including pushes of later fixes.
- Do not skip, disable, weaken or delete any test to get green.
