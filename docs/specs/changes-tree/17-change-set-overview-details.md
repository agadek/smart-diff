# Overview of a change set by kind: details

Status: proposed, 2026-12-25

Feature: [Overview of a change set by kind](17-change-set-overview.md)

## Design

- The overview reads the tree's `ChangeSet` ([changes-tree/16 details](16-change-set-total-details.md)) and each file's `FileSummary.items`, which the tree already has; it compares nothing itself.
- Grouping uses each row's tags (`OutlineModel.tags`) and `SummaryOrder.rank`: a row with several labels goes to the group of the label that needs reading first.
- A row opens through the tree's `DeclarationOpener`, the same path a declaration row of the tree takes.

## Tests

To be written with the feature: a fixture tree of three files with each group, and the open path of R5.

## Open questions

- Where it lives: a tab of the pull request's tool window, a popup from the tree, or a diff-window-sized editor tab. A popup is the cheapest; a tab survives switching files.
- Whether the Changes tree of Local Changes gets it too, where the set is every change list.
- Whether a row can be marked reviewed from the overview.
