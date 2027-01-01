# A SMART Diff submenu in the trees' context menus

Status: implemented, 2026-12-22; R2 amended 2026-12-25; R2 amended 2027-01-01 to add Show Overview, accepted and not built yet

**Description:** In the context menus of Local Changes, the Commit tool window, the Git log and the pull and merge request trees, SMART Diff keeps Mark as Reviewed and Unmark Reviewed at the top level and puts its other actions in one "SMART Diff" submenu. Its View Options entries get a "SMART Diff" header.

**Use case:** A developer right-clicks a file in Local Changes to roll back. The platform's long menu has two SMART Diff entries instead of eight, and the plugin's others are one hover away under "SMART Diff".

## Requirements

- **R1** Each tree's context menu has, after a separator, Mark as Reviewed, Unmark Reviewed and a "SMART Diff" submenu, each shown while it applies.
- **R2** The submenu holds Review Later, Remove Review Later, Clear Reviewed Marks…, Next Unreviewed File ([changes-tree/16](16-change-set-total.md) R5) and Show Overview ([changes-tree/17](17-change-set-overview.md) R1), then Copy Structural Summary, Copy Refactorings and Compare Moved Code, then, in pull and merge request trees, the comment actions.
- **R3** Each action keeps its text, visibility and effect; where another spec adds an action to these menus, the action is where R1 and R2 put it.
- **R4** The plugin's entries in the Changes tree's View Options start with a "SMART Diff" header.

## Out of scope

- The outline's context menu ([outline/33](../outline/33-shorter-outline-context-menu.md)).
- The commit message toolbar's Insert Refactorings button.

## References

- [Details: design and tests](13-smart-diff-submenu-details.md)
- [Review progress](09-review-progress.md) R6, R8, [copy summary](10-copy-summary.md) R1, [refactorings for commit messages](11-refactorings-for-commit-messages.md) R1, [step through moved code](../relationships/12-step-through-moved-code.md) R4, [review buttons](../outline/26-review-buttons.md) R32, [comment on a change](../outline/27-comment-on-a-change.md) R11
- [Hide and filter](04-hide-and-filter.md) R1
