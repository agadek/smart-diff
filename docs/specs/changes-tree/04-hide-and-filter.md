# Hide and filter in the Changes tree

Status: implemented, 2026-11-06; one filter shared with the outline (R16, R17 retired; R19 to R21), implemented 2026-11-25; declarations off by default (R23) and the outline filter's name and entries (R12, R24, R25), implemented 2026-12-24

**Description:** The [Changes tree](../../GLOSSARY.md#changes-tree) has its own View Options toggles for the [summary line](../../GLOSSARY.md#summary-line) and the [declaration](../../GLOSSARY.md#declaration) rows, and the [change type filter](../../GLOSSARY.md#change-type-filter) it shares with the outline for the declaration rows.

**Use case:** Before committing, a developer sees the platform's compact file list, each file with its summary. To look closer they switch the declaration rows on, or hide formatting-only and moved changes so only the edits they care about remain, from the tree's View Options menu, and the tree changes at once, without another comparison.

## Requirements

- **R1** The Changes tree's View Options menu, the eye icon, has the SMART Diff actions, or the tree's toolbar has them when the menu cannot be extended through public API.
- **R2** The actions include two independent toggles, "Structural Summary" and "Declarations".
- **R3** "Structural Summary" off hides the grey text after each file name, whether that text is a summary or a reason.
- **R4** "Declarations" off hides the declaration rows, and each file becomes a leaf that behaves as the platform's row.
- **R5** Each toggle changes the same setting as the Settings page, so either place changes both, and the value is remembered.
- **R6** Changing a toggle rebuilds the tree without comparing a file again.
- **R7** The declaration rows can hide changed, added, removed, moved and formatting-only changes.
- **R8** Hiding changed also hides signature changes.
- **R9** A change is hidden only when all of its labels are hidden.
- **R10** A hidden change with shown changes inside it stays as a container without labels.
- **R11** Uncertain, [rename candidate](../../GLOSSARY.md#rename-candidate) and [unanalyzed](../../GLOSSARY.md#unanalyzed) changes are never hidden.
- **R12** The tree's filter is set from the same menu as the toggles, in a "SMART Diff Filter" submenu. While the filter hides changes, the submenu's icon has a dot and its description is "SMART Diff Filter: some changes are hidden", as on the outline's button ([outline/32](../outline/32-outline-filter-and-view-switcher.md) R4).
- **R13** The summary still counts every change and, when the filter hides some, ends with how many are hidden, such as `· 2 hidden`.
- **R14** A file whose every change is hidden stays in the tree, with no declaration rows, and its summary, when shown, ends with `· all hidden`.
- **R15** Speed search in the tree finds declaration rows by their labels.
- **R16** *(retired 2026-11-25, replaced by R19)* Changing the tree's filter never changes the outline's filter.
- **R17** *(retired 2026-11-25, replaced by R19)* The tree's filter is remembered separately from the outline's, and starts with nothing hidden.
- **R18** Changing the filter rebuilds the tree without comparing a file again.
- **R19** The Changes tree and the outline share one change type filter, remembered as one setting that starts with nothing hidden.
- **R20** Hiding a change type in the tree or in an outline updates every open tree and outline at once.
- **R21** A tree filter remembered by an earlier version becomes the shared filter only when the outline's remembered filter hides nothing.
- **R22** With "Hide Reviewed" on, the tree also leaves out reviewed declaration rows, as [changes-tree/09](09-review-progress.md) specifies.
- **R23** "Structural Summary" starts on and "Declarations" starts off. [Review trees](../../GLOSSARY.md#review-tree) have their own setting ([changes-tree/07](07-review-tree-summaries.md) R12).
- **R24** The submenu has the name, sections and entries of the outline's filter menu ([outline/32](../outline/32-outline-filter-and-view-switcher.md) R2) and the same settings: "Hide Change Types", "Hide by Review State" (Hide Reviewed), "Show" (All Changes, Review Later Only, Changed Since Review Only) and, under the header "Shared with the Outline", "Clear Filter". Relationship kinds and unresolved comments, which only an outline shows, are only in the outline's menu. Every open tree and outline follows a change at once, without another comparison.
- **R25** While "Mark comment-only changes" or "Mark rewrite-only changes" is on, the submenu offers that type as the outline does, and hiding it hides those changes in the tree too. The rows and the summary still call them changed.

## Out of scope

- Filtering the file rows, or hiding a file from the tree. The filter applies to declaration rows only.
- The labels [comment-only](../../GLOSSARY.md#comment-only) and rewrite-only on the tree's rows and in its summary.
- The modal commit dialog and the Git log's commit details, which have no hook for the tree.
- Following the caret into the tree (issue #110) and opening a file row with double-click or Enter (issue #111), which are separate features.

## References

- [Details: design and tests](04-hide-and-filter-details.md)
- [Change type filter in the outline](../outline/03-change-type-filter.md)
- [Settings page](../settings/01-settings-page.md)
- [Technical specification §9.4](../../TECHNICAL-SPECIFICATION.md#94-changes-tree-summary)
- [ADR 0006](../../adr/0006-changes-tree-summary-through-changes-view-modifier.md)
- [Issue #112](https://github.com/agadek/smart-diff/issues/112)
- [Issue #111](https://github.com/agadek/smart-diff/issues/111)
- [Issue #110](https://github.com/agadek/smart-diff/issues/110)
