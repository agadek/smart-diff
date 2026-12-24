# One filter button and a view switcher: details

Status: implemented, 2026-12-22

**Feature:** [One filter button and a view switcher](32-outline-filter-and-view-switcher.md)

## Design

### The filter menu

`OutlinePanel` builds one `DefaultActionGroup` named `FILTER`, shown as a popup button in both toolbars (R1, R7). Its children stay flat, so the entries keep their order and tests and menus find them as before (R3); each section starts with a `Separator` that carries its header text (R2). The relationship kinds are `kindsAction`, a non-popup group whose first child is its own header separator; its `update` hides it, header included, outside the refactorings view, as the former button was hidden (relationships/06 R1). Nothing changes in the entries' own actions.

### The dot

The group's `update` sets `DotIcon.FILTER`, the filter icon with a 6 px dot in the theme's `IconBadge.infoBackground` colour, and the `FILTER_ACTIVE` tooltip while `filterActive()` is true (R4). `filterActive()` reads the settings and the controller: a hidden change type counts only while its type can show (comment-only and rewrite-only need their labels on), and a hidden relationship kind only in the refactorings view. The icon is drawn by the plugin rather than with a platform badge class, so it is the same in every supported build. The toolbar updates its actions on its own schedule, so the dot follows a filter change within the toolbar's update interval.

### The view switcher

`viewAction` is a `ComboBoxAction` (`ViewSwitcherAction`): its `update` sets the text to `Structure` or `Refactorings`, and its popup holds two `ViewChoiceAction` toggles that call `OutlineController.setOutlineView` (R5, R6). Its template text, `Outline View`, is what Keymap and tests list. `isSelected` and `setSelected` keep the former toggle's meaning for callers that switched the view through it.

### Width

The dropdown is wider than the toggle and the kinds button together, so the compact header's first row grows by about one button; the outline's minimum width (outline/09) follows the first row as before (outline/15 R8).

## Tests

| Requirement | Test |
| --- | --- |
| R1, R7 | `OutlineIntegrationTest` outline/15 tests: both toolbars list `Outline View`, `Filter` and the rest, without the kinds button |
| R2, R3 | `OutlineIntegrationTest` `test outline 32 R2 the filter menu has its sections in order`; the existing comment-only, rewrite-only, fold, Hide Reviewed and Show Only Unresolved Comments tests find their entries in the `Filter` menu |
| R4 | `OutlineIntegrationTest` `test outline 32 R4 the filter button shows a dot while a filter hides rows` |
| R5, R6 | `OutlineIntegrationTest` `test outline 32 R5 the view switcher names the view`; relationships/06 R1 tests switch the view through it |
