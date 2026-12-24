# Clear outline filters and counts

Status: implemented, 2026-12-24

**Description:** The [structural outline](../../GLOSSARY.md#structural-outline) says what its filter hides and clears it in one click, from the header, from the empty outline and from the filter menu. The filter menu holds only filters, and its choices of which changes to show exclude each other. The header's [summary line](../../GLOSSARY.md#summary-line) starts with the changes that need reading, folds the [minor changes](../../GLOSSARY.md#minor-change) when there are many, and does not repeat the review progress shown elsewhere.

**Use case:** A reviewer turned on "Review Later Only" in the morning. In the afternoon another file opens with an empty outline. It says `The filter hides every change`, `Only review later`, with "Clear Filter" under it. One click shows every change. In a large file the header reads `7 changed · 3 added · +14 minor · 2 hidden · Show all` in one line, and "Show all" does the same.

## Requirements

- **R1** While the filter hides changes, "Show all" follows `N hidden` in the compact header as a link, and clicking it does what R3 says.
- **R2** An outline whose changes are all hidden shows, under its message ([outline/03](03-change-type-filter.md) R7, [outline/29](29-review-thread-details.md) R18), one short line for each thing the filter hides or shows only, such as `Hidden: Added, Moved` or `Only review later`, and a "Clear Filter" link. Each line fits an outline 200 px wide.
- **R3** "Clear Filter", which ends the filter menu after a separator and is enabled only while the filter hides something, shows every [change type](../../GLOSSARY.md#change-type) and relationship kind again, turns off "Hide Reviewed" and "Show Only Unresolved Comments" and chooses "All Changes", without comparing the file again. The filter that the outlines and the [Changes tree](../../GLOSSARY.md#changes-tree) share is cleared in all of them.
- **R4** The headers of the filter menu's sections say that a checked entry hides changes: "Hide Change Types", "Hide Relationship Kinds" and "Hide by Review State".
- **R5** The section "Show" has three choices, of which exactly one is on: "All Changes", the default, "Review Later Only" ([outline/26](26-review-buttons.md) R24) and "Changed Since Review Only" ([outline/39](39-changed-since-review.md) R5).
- **R6** Turning on either of the last two in any place, such as the Changes tree's menu, turns the other off. Settings of an earlier version with both on show every change.
- **R7** The filter menu has no entry that hides nothing: "Mark comment-only changes" and "Mark rewrite-only changes" are only on the settings page ([settings/01](../settings/01-settings-page.md) R19, R22).
- **R8** "Fold Minor Declarations in Code" ([outline/25](25-fold-quiet-declarations.md)) is in the "More" menu, after Copy Structural Summary; the classic header has a "More" button for it.
- **R9** The compact header shows the counts of the summary line in the order and with the folding of the file rows of the Changes tree ([changes-tree/01](../changes-tree/01-changes-tree-summary.md) R15, R16, [changes-tree/09](../changes-tree/09-review-progress.md) R22): changes since the review first, then behaviour changes, and with more than 4 counts the minor ones as one `+N minor`.
- **R10** While the header shows less than the summary line, its tooltip has the whole line. The accessible name is always the whole line.
- **R11** The compact header leaves out `R/N reviewed` while the diff toolbar ([outline/46](46-toolbar-count.md)) or the status line ([outline/16](16-review-navigation.md) R12) shows it, and `K to review later` and `C changed since review` while the status line shows them.

## Out of scope

- The menu "Hide Change Types" of the Changes tree and the filter of the [merge outline](../merge/02-merge-outline.md).
- The classic header, which shows the whole summary line without the link.
- The structural summary that Copy Structural Summary writes.

## References

- [Details: design and tests](52-clear-outline-filters-details.md)
- [One filter button and a view switcher](32-outline-filter-and-view-switcher.md), [compact outline header](15-compact-outline-header.md), [one count in the toolbar](46-toolbar-count.md)
