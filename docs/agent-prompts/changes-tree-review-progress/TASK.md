# Task: review progress in the Changes tree and the review trees

Written 2026-11-30. Feature task for a coding agent (written for Kiro, any coding agent works). It lives on branch `feat/changes-tree-review-progress` as `docs/agent-prompts/changes-tree-review-progress/TASK.md`. To start, paste the text block below into a new agent session on a checkout of the repository; the agent reads the rest of this file from the branch.

```text
Repository agadek/smart-diff (JetBrains plugin "SMART Diff", Kotlin, Gradle, IntelliJ Platform), checked out at semantic-diff/. Bring the outline's reviewed marks (outline/12) to the Changes tree, the Commit tool window, the Git log and the GitHub and GitLab pull request trees: each file row shows "N of M reviewed", declaration rows show the reviewed label, and a whole file or a declaration can be marked reviewed from the tree. 

Start: git fetch origin && git checkout feat/changes-tree-review-progress. That branch already holds docs/agent-prompts/changes-tree-review-progress/TASK.md. Read TASK.md in full: it is the task, with the behaviour, the files to change, the steps, the acceptance criteria and the rules. Then check that no open PR or branch already does this work (look for branches or PRs about reviewed marks, review progress or the Changes tree); if one exists, stop and say so.
```

## Why

The competitor comparison of 2026-11-26 ranked this third, and high in value: GitHub and GitLab have a per-file "Viewed" box, SemanticDiff and Reviewable track review per file and per revision. SMART Diff's [reviewed marks](../../specs/outline/12-reviewed-marks.md) already work per declaration and already survive a new push for every declaration whose text did not change (outline/12 R8), which none of those tools do at declaration level, but they live only inside one file's outline. outline/12 lists the Changes tree and "Marking a whole file as reviewed from the Changes tree" as out of scope. With this task the tree becomes the review checklist for a whole change or PR.

## What to build

A new feature spec, `docs/specs/changes-tree/09-review-progress.md` and its `-details.md`, written first, then the code. If `changes-tree/08` is not on `main` yet (it is planned for generated files), still use 09 and say so in the PR.

### Behaviour

- **File rows.** While at least one change of a summarized file is reviewed, its grey summary ends with `N of M reviewed`, with N and M counted exactly as the outline's summary line counts them (outline/12 R6: M is every markable change of the file, hidden or not). With no mark, the summary is exactly as on main (outline/12 R7). When N equals M the text is `all reviewed` instead; say in the spec whether that replaces or follows the counts, and keep it in grey text (labels never rely on colour alone, P8).
- **Declaration rows** ([changes-tree/02](../../specs/changes-tree/02-changes-tree-declarations.md)): a reviewed row shows `reviewed` after its labels and a greyed title, as the outline does (outline/12 R4, R5). Amend changes-tree/02 R3 and outline/12's out-of-scope list with new requirement IDs; never renumber.
- **Actions** in the tree's context menu: "Mark as Reviewed" and "Unmark Reviewed" on declaration rows and on summarized file rows (a file row stands for every markable change of its summary; a container row for the changes under it, as outline/12 R3), and "Clear Reviewed Marks" on a file row. Several selected file rows are marked together. The actions are disabled on file rows without a summary, on rows that show a reason (`not analyzed: …`) and on rows with nothing markable. Space is not bound in the tree, since the Changes tree uses it for other things; check what Space does there and say so in the spec.
- **One store.** The tree reads and writes the same `ReviewedMarks` project service as the outline, with the same file key, path and fingerprint (outline/12 details). A mark set in the tree shows in every open outline of the file and the other way round, without comparing again (outline/12 R14). A mark is matched against the texts the tree compared, so a mark made in a PR diff shows in that PR's tree, and a mark made in Local Changes shows there; the spec says what happens when the same file is shown with different texts in two trees (the outline/12 details' "two outlines, different text" rule applies: only a new comparison drops a mark).
- **Hide Reviewed** (outline/12 R12) is part of the shared filter (changes-tree/04 R19). With it on, reviewed declaration rows are left out of the tree as a hidden change type is; file rows are never hidden (P3, changes-tree/02 R8).
- **Review trees.** The Git log and the GitHub and GitLab PR trees ([changes-tree/07](../../specs/changes-tree/07-review-tree-summaries.md)) get the same text, rows and actions. A file key for a file that is not in the project's working tree follows outline/12 R10 (marks only while the tree is open); say in the spec how PR files map to project paths.
- Marks never change matching, classification or labels, and never leave the IDE (outline/12 R15, P1). Nothing is sent to GitHub or GitLab, and the PR service's own "Viewed" state is not read or written (out of scope).

### Out of scope (write these into the spec)

- Syncing with GitHub's or GitLab's "Viewed" state, or sharing marks between people.
- A diff "since my last review" or review state per PR revision (a possible follow-up; the fingerprint rule already keeps marks on unchanged declarations).
- The merge outline and three-sided diffs.
- Marking files that have no summary.

## Where it plugs in

Read before writing: `AGENTS.md`, `docs/SPEC-GUIDE.md`, `docs/GLOSSARY.md`, `docs/adr/0006` and `0013`, `docs/specs/README.md` (product scope), `docs/specs/outline/12-reviewed-marks.md` and its details (closely), `docs/specs/changes-tree/01`, `02`, `04` and `07` with their details, and `docs/PLATFORM-API.md`.

| What | Where |
| --- | --- |
| Marks store, file key, fingerprint, `CHANGED` topic | `src/main/kotlin/io/github/agadek/smartdiff/ui/ReviewedMarks.kt` |
| Outline rows and summary with marks | `ui/OutlineModel.kt` (`build(reviewed = …)`, `summary`, `appendItem`), `ui/OutlineController.kt` |
| Changes tree summaries and rows | `ui/changes/ChangesSummary.kt` (`ChangesSummaryService`, `FileSummary`, `SummaryChangeNode`, `DeclarationNode`, `ChangesSummaryModifier`) |
| Tree actions and filter | `ui/changes/ChangesTreeActions.kt`, `ChangesTreeFilter.kt`, `ChangesTreeSetup.kt`, `plugin.xml` action groups |
| Review trees | `ui/changes/ReviewTrees.kt`, `GitLogTreeAdapter.kt`, `CodeReviewTreeAdapters.kt` |
| Tests to extend | `ReviewedMarksTest`, `ReviewedOutlineModelTest`, the Changes tree tests under `src/test/kotlin/io/github/agadek/smartdiff/ui/changes/` (`ChangesTreeFilterTest` currently asserts the tree draws no `reviewed` label; change that test only together with the spec requirement that replaces it), `OutlineIntegrationTest` |

`FileSummary` today keeps the summary text and items, not the comparison result or request; the fingerprint needs the node ranges and texts, so decide in the details file what the summary keeps (without holding whole file texts for 500 files longer than needed: changes-tree/01 R7, engines/03) and measure the memory on a 500-file tree.

## Steps

1. **Spec first.** `docs/specs/changes-tree/09-review-progress.md` and `-details.md` in the SPEC-GUIDE format: requirements R1… (one checkable sentence each), the out-of-scope list, the design (what the summary keeps for fingerprints, events, actions), and a tests table. Amend outline/12 (out of scope, and a reference to 09) and changes-tree/02 R3 with new IDs, add any new term to the glossary, list the spec in `docs/specs/README.md`. Commit alone: "docs: specify review progress in the Changes tree (changes-tree/09)".
2. **Model.** Summaries keep what fingerprints need; `ReviewedMarks` gets what the tree needs (marking a set of nodes for one file key from a tree's comparison). Unit tests: counts with hidden changes, `all reviewed`, no marks gives main's text, a stale mark (different text) is not counted and is not dropped by a tree rebuild.
3. **Tree.** Row labels, actions, Hide Reviewed and the events in both directions, in Local Changes, Commit, Git log and the PR trees. Tests: marking a file row marks every markable change and an open outline updates without a new comparison; marking in an outline updates the tree's summary text; Hide Reviewed leaves file rows in place; the actions are disabled where the spec says; commit inclusion is unchanged.
4. **Docs.** `docs/ROADMAP.md` (a delivered entry marked *(gap review)*; update "Reviewed marks in the outline"), `CHANGELOG.md` `[Unreleased]` → `### Added`, in user terms. Set the spec's status to `implemented, <date>` in the last commit.
5. **Local CI, all of it, before any push:** `./gradlew buildPlugin check`, then `./gradlew verifyPlugin` for every IDE family (`-Psmartdiff.verifier.ides=` idea, pycharm, rustrover, webstorm, goland, phpstorm, datagrip; it downloads several IDEs, so free disk space first if needed). Both must pass, with no new internal, experimental or deprecated API use; any new platform API goes through an adapter and `docs/PLATFORM-API.md` ([platform/01](../../specs/platform/01-platform-api-stability.md)). Golden fixtures, the corpus validation and the relationship benchmark must not change: never run with `-Psmartdiff.updateGolden=true` to make them pass. If a step cannot run on this machine, stop and report it; do not push and hope CI catches it.
6. **Manual check** in a running IDE (`./gradlew runIde`): mark a file reviewed in Local Changes and see the outline of that file show every change reviewed; mark one declaration in the outline and see `1 of M reviewed` in the tree; edit that declaration and see the mark drop; restart the IDE and see the marks kept. If a GitHub or GitLab account is configured, repeat in a PR's changes tree; otherwise report that row as not run. Report anything you could not check as not run, never as passed.
7. **Push** `feat/changes-tree-review-progress` and open one PR to `main` titled "feat: review progress in the Changes tree and review trees (changes-tree/09)". The body names the requirements, the choices you made where this task left one open, the memory measurement, what you verified locally (commands, results, date) and what you did not. Then stop and report the PR link. Do not review, approve or merge the PR; a separate review follows, and fixes it asks for come back to you as a list.

## Acceptance criteria

1. The spec and the amendments are committed before the code and set to implemented in the last commit.
2. Each requirement has a test named with it (`// changes-tree/09 R…`).
3. With no marks, every tree is exactly as on main; a test covers it.
4. Tree and outline always agree on a file's marks without a new comparison.
5. No file row is hidden and commit inclusion is unchanged.
6. Nothing is sent outside the IDE, and the PR service's state is untouched.
7. No test is skipped, disabled, weakened or deleted; golden fixtures, the corpus validation and the relationship benchmark are unchanged.
8. Local CI (step 5) passes before every push, recorded in the PR body.
9. One PR, opened and not merged by the agent.

## Rules

- The spec wins over the code until the spec is changed; change the spec first when the code must differ. When a case is unclear, choose the conservative answer (show a change as not reviewed), write it into the spec, and say so in the PR.
- Branch names are typed and descriptive; use `feat/changes-tree-review-progress` for this task.
- Never name a person in repository content, commit messages, PR titles or PR bodies; write "the maintainer" or leave the person out.
- Commit messages are descriptive, in the repository's style (`feat:`, `docs:`, `test:`, `fix:` prefixes).
- Run the full local CI (step 5) before every push, including pushes of later fixes.
- Do not skip, disable, weaken or delete any test to get green.
