# Consistent action names

Status: implemented, 2026-12-22; R1 amended with [outline position](65-outline-position.md), 2027-01-02

**Description:** Every SMART Diff action and menu is named in title case with American spelling, the longest action name is shortened, and Insert Refactorings has an icon of its own.

**Use case:** A reviewer looks for "Minimize" in the outline's menu, as every other IDE window spells it, and finds Mark Reviewed and Next beside Next Change in a menu that is no wider than the platform's own. In the commit message toolbar, the Insert Refactorings button looks like the plugin's outline button, not like a generic list.

## Requirements

- **R1** The outline's Minimise action is named "Minimize", with the description "Minimize the outline to a strip at the edge of the diff"; text that names it, in tooltips, help and comments on the settings page, uses the same spelling.
- **R2** "Mark Reviewed and Go to Next Unreviewed" is named "Mark Reviewed and Next"; its description still says what it does in full, and every text that names the action uses the new name.
- **R3** Stored settings, action ids and shortcuts do not change.
- **R4** "Insert Refactorings" in the commit message toolbar shows the plugin's outline icon with a plus, in a light and a dark version.

## Out of scope

- The outline's filter menu name and the view toggle ([outline/32](32-outline-filter-and-view-switcher.md)).
- Hiding Insert Refactorings when the included changes hold no refactoring: finding out needs the comparison the button runs.

## References

- [Details: design and tests](34-consistent-action-names-details.md)
- [Outline toggle](02-outline-toggle.md) R8, [review navigation](16-review-navigation.md) R2, [refactorings for commit messages](../changes-tree/11-refactorings-for-commit-messages.md) R3
