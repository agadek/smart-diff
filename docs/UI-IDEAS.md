# UI Ideas

Status: 2026-12-07. Ideas to be refined. Idea 1 is specified and delivered ([outline/21](specs/outline/21-review-across-files.md)); the others are on the [roadmap](ROADMAP.md#open) after the 0.6.0 work, in the ranking below, and none is specified yet. Each idea that goes ahead gets a feature spec first ([SPEC-GUIDE.md](SPEC-GUIDE.md)) and, like the [interface improvements](ROADMAP.md#interface-improvements), its own setting in the "Interface" group that restores today's interface when turned off.

These ideas came from a UI discussion on 2026-12-03, after the six outline interface improvements ([outline/15](specs/outline/15-compact-outline-header.md) to [outline/20](specs/outline/20-label-legend.md)), the settings help ([settings/02](specs/settings/02-setting-help.md), [settings/03](specs/settings/03-setting-help-examples.md)), review progress in the Changes tree ([changes-tree/09](specs/changes-tree/09-review-progress.md)) and copy as Markdown ([changes-tree/10](specs/changes-tree/10-copy-summary.md)) were delivered. They do not repeat that work.

Sizes are rough: S is a day or less of work, M a few days, L a week or more, including spec, tests and validation.

## Ranking

| Rank | Idea | Size |
| --- | --- | --- |
| 1 | [Review across files from the keyboard](#1-review-across-files-from-the-keyboard) | M |
| 2 | [Links and previews for code moved or extracted to another file](#6-links-and-previews-for-code-moved-or-extracted-to-another-file) | L, in two steps |
| 3 | [PR comments in SMART Diff](#7-pr-comments-in-smart-diff) | S–M, then M–L, then L |
| 4 | [Old and new signature](#2-old-and-new-signature) | S |
| 5 | [Riskiest changes first](#3-riskiest-changes-first) | S–M |
| 6 | [Labels on the code itself](#4-labels-on-the-code-itself) | M |
| 7 | [Overview by change type across files](#5-overview-by-change-type-across-files) | L |

The ideas keep the numbers they were discussed under; the ranking is the order proposed for refinement.

**Before any of these:** fix the open Changes tree bugs #111 (a double-click on a file or declaration row opens nothing) and #144 (verify the single-click preview with both preview settings). They sit on the same review path as idea 1.

**Already there:** a quick "accept and move on" exists. "Mark Reviewed and Go to Next Unreviewed" ([outline/16](specs/outline/16-review-navigation.md), default shortcut Ctrl+Alt+Shift+Space, also in the outline's context menu) marks the selected change reviewed and shows the next unreviewed one; "Next Change" and "Previous Change" (Ctrl+Alt+Shift+Period and Comma) step without marking. It stays inside one file, which idea 1 changes.

## 1. Review across files from the keyboard

**Today:** at the last unreviewed change of a file, "Mark Reviewed and Go to Next Unreviewed" shows "All changes reviewed" and stops ([outline/16](specs/outline/16-review-navigation.md) R4).

**Idea:** when the diff window shows several files (opened from Local Changes, the Commit tool window, the Git log or a pull request), the action moves on to the next file in the window's order that still has unreviewed changes and selects its first one. "Next Change" and "Previous Change" could cross files the same way.

**Benefit:** a whole commit or pull request can be reviewed from the keyboard without going back to the Changes tree.

**Size:** M.

**Specified:** [outline/21 Review across files](specs/outline/21-review-across-files.md), 2026-12-03; its details answer the open questions below.

**Open questions:**
- How to get the diff window's file list and switch file through the platform's diff chain, and whether that works the same in the pull request diff.
- Whether files without an outline (binary, not analyzed) are skipped or stopped at.
- Whether crossing to the next file needs a confirmation step, such as a status line hint, so it is not surprising.

## 2. Old and new signature

**Today:** a signature change shows the new signature and a `signature` label. Renames and kind changes already show `old → new` in the row title ([declarations/04](specs/declarations/04-kind-changes.md), [declarations/03](specs/declarations/03-rename-candidates.md)).

**Idea:** show what changed in the signature, for example `applyDiscount(Order, double → BigDecimal)`, in the row, or in its tooltip while quieter rows ([outline/17](specs/outline/17-quieter-outline-rows.md)) are on. The Changes tree rows and the Markdown summary could use the same text.

**Benefit:** API changes can be read in the outline without opening the code.

**Size:** S.

**Specified:** [outline/22 Old and new signature](specs/outline/22-old-and-new-signature.md), 2026-12-08: changed parameters as `old → new`, removed ones as `−old` and added ones as `+new`, in the row text, which quieter rows shorten with the full text in the tooltip.

**Open questions:**
- How to show added, removed and reordered parameters and changed return types compactly.
- Whether long signatures fall back to the tooltip only.

## 3. Riskiest changes first

**Today:** the outline lists changes in file order.

**Idea:** an optional order that lists behaviour changes (changed, signature, added, removed) before moved, formatting-only, rewrite-only and comment-only ones.

**Benefit:** the reviewer sees what matters first and can stop early.

**Size:** S–M.

**Specified:** [outline/23 Riskiest changes first](specs/outline/23-riskiest-changes-first.md), 2026-12-09: the order applies inside each container, so the tree is kept, and it is a setting off by default, without a control next to the change type filter until the usability study.

**Open questions:**
- Whether the order applies inside each container or flattens the tree.
- How it fits with the [change type filter](specs/outline/03-change-type-filter.md), which can already hide the quieter labels, and whether the usability study shows that a second control is worth it.

## 4. Labels on the code itself

**Today:** labels such as `formatting-only` or `moved` are shown in the outline; the editor gutter has one relationship marker per declaration ([outline/19](specs/outline/19-relationship-gutter-marker.md)).

**Idea:** a small inlay next to each changed declaration's header in the diff editors, such as `formatting-only`, `moved from Foo` or `extracted to describeItems`.

**Benefit:** the reviewer knows what they are reading while scrolling the code, without looking at the outline.

**Size:** M.

**Decided** in [outline/24](specs/outline/24-labels-in-the-code.md), 2026-12-13: the label adds to the gutter marker of outline/19 and has its own setting; only the quieter labels and the row's note earn one, since the diff colours already show `changed`, `added` and `removed`. The folding of the RefactorInsight comparison is decided in [outline/25](specs/outline/25-fold-quiet-declarations.md), 2026-12-13: it is switched per diff window from the change type filter menu, with a setting for its starting value, and folds only declarations without a behaviour change other than a rename, below their header line.

## 5. Overview by change type across files

**Today:** the Changes tree and the review trees group declaration rows by file.

**Idea:** a view of the selected files, or of a whole pull request, grouped by label, for example every signature change in the pull request, with each row opening its file's diff at the declaration.

**Benefit:** answers "what API changed?" for a whole change set in one place.

**Size:** L.

**Open questions:**
- Where it lives: a tool window tab, a mode of the Changes tree, or a popup.
- Cost on large change sets, given the Changes tree's limit of 500 files ([changes-tree/03](specs/changes-tree/03-coverage-and-scale.md)).

## 6. Links and previews for code moved or extracted to another file

**Today:** relationships are found inside one file only. A method moved to another file shows as `removed` in the old file and `added` in the new one, with nothing linking them. The product scope leaves cross-file refactoring detection out ([specs/README.md](specs/README.md), [roadmap](ROADMAP.md#code-moved-or-extracted-to-another-file)), so this idea needs the scope extended.

**Idea:**
- **Detection:** when a diff is opened for a set of changes (Local Changes, the Commit tool window, the Git log or a pull request), the removed declarations of each file are compared with the declarations added in the other files of the same set, with the matcher used inside one file.
- **Link, on both sides:** a match turns the row in the file the code was removed from into `moved to OrderRepository.java`, and the row in the file it was added to into `moved from OrderService.java`. An extraction shows `extracted to PriceCalculator.costFor` on the method the code came from and `extracted from OrderService.summary` on the new one. Each is a link that opens the other file's diff with the declaration selected. The link also shows in the gutter marker popup and on the Changes tree's declaration rows.
- **Compare with Original, on both sides:** next to the link, in the gutter popup and in the row's context menu, an action opens a small side-by-side diff of just that code: the original from the old file on the left and the new code from the other file on the right, each titled with its file and lines, with edits highlighted as the SMART Diff viewer does. A pure move shows no changes; a move with edits shows only the edits. For an extraction the left side is the extracted lines, not the whole old method. It is available from both the removed side and the added side, and may also open as a quick popup, like Quick Definition, with a button to open the full diff window.

**Benefit:** a move or extraction across files reads as one change instead of an unrelated removal and addition, and the reviewer can check that the code came over unchanged.

**Size:** L in two steps. Step 1, whole declarations moved across files with links and Compare with Original, is L; most of the work is detection, the preview adds S–M. Step 2, code extracted into another file, is L.

**Specified:** step 1 as [relationships/09 Moves across files](specs/relationships/09-moves-across-files.md), 2026-12-04: the change set is every file of the tree the diff was opened from, not only the open files, and the other file's diff opens with the declaration selected. Step 2 as [relationships/10 Extractions across files](specs/relationships/10-extractions-across-files.md), 2026-12-08: the note names the declaration and its file, `extracted from summary in OrderService.java`, and the source's side of Compare with Original is the extracted lines. Whether the moved code changed, from the RefactorInsight comparison, as [relationships/11 Edits in moved code](specs/relationships/11-edits-in-moved-code.md), 2026-12-14: `moved unchanged to OrderRepository.java` or `moved with 2 edits from OrderService.java`. Compare with Original as one diff chain with Next and Previous, as [relationships/12 Step through moved code](specs/relationships/12-step-through-moved-code.md), 2026-12-21.

**Open questions:**
- The [relationship benchmark](RELATIONSHIP-BENCHMARK.md) needs cross-file cases, and the `no-new-wrong-pairs` gate still applies.
- Which change sets are compared: only the files of the open diff window, or every file of the commit or pull request, and the cost of that on large sets.
- What the outline shows when the other file is not part of the change set or cannot be analyzed.
- How a cross-file match interacts with rename grouping, which resolves only inside one file ([relationships/04](specs/relationships/04-rename-grouping.md) R13).

## 7. PR comments in SMART Diff

**Today:** SMART Diff adds summaries and declaration rows to the GitHub and GitLab pull request trees ([changes-tree/07](specs/changes-tree/07-review-tree-summaries.md)) through an experimental platform class ([PLATFORM-API.md](PLATFORM-API.md)). No public API was found in the GitHub or GitLab plugins for reading or posting review comments.

**Idea:** add, read, reply to and resolve pull request review comments from SMART Diff, in three steps:

- **Step 1, the plugins' own threads (S–M):** a "Comment on This Change" action, with a shortcut, on an outline row puts the caret on the declaration's first changed line and opens the GitHub or GitLab plugin's own new-comment editor there. Existing threads stay inline in the diff, where the reviewer replies and resolves them. Posting, accounts and threads stay in the plugins' UI, the same for GitHub and GitLab.
- **Step 2, comments in the outline (M–L):** a row whose code has comment threads shows a badge such as `2 comments`, highlighted while any thread is unresolved, with the comments previewed in its tooltip. The badge jumps to the thread. "Next Unresolved Comment" steps through them, and the change type filter gains "with unresolved comments". Comments on moved code follow it to its new place.
- **Step 3, SMART Diff's own comment popup (L):** add, reply and resolve from the outline row, prefilled with the change's context such as `applyDiscount: signature changed`, including comments on moved or extracted code and on the summary. Optional: steps 1 and 2 already cover reading, replying and resolving.

**Benefit:** the structural review and the pull request conversation happen in the same place.

**Size:** step 1 S–M, step 2 M–L, step 3 L.

**Open questions:**
- First check, in a real IDE: whether the GitHub and GitLab plugins still show their gutter comment icons and inline threads in the SMART Diff viewer for a pull request. The viewer is built on the platform's side-by-side viewer, so they are expected to, but this is not verified. *(2026-12-14: the plugins' sources confirm it; the manual check of [outline/27](specs/outline/27-comment-on-a-change.md) R13 runs it in an IDE.)*
- How to open the plugins' new-comment editor at a line from another plugin's action. *(2026-12-14: through the collaboration tools' editor model, [ADR 0017](adr/0017-review-comments-through-the-collaboration-tools-editor-model.md).)*
- Steps 2 and 3 read and write through the plugins' internal account and API classes: each needs an entry in [PLATFORM-API.md](PLATFORM-API.md) and an `ApiGuard` feature that turns it off when the classes change, with separate adapters for GitHub and GitLab.
- How a comment's line maps to a declaration when the pull request's head has moved on.
- *(2026-12-21)* Resolved state, comment previews, "Next Unresolved Comment" and "Show Only Unresolved Comments" are specified as [outline/29](specs/outline/29-review-thread-details.md), reading each plugin's thread view models ([ADR 0018](adr/0018-review-thread-details-through-each-plugins-thread-view-models.md)); SMART Diff's own popup, replying and resolving stay open.
