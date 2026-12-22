# Settings pages: details

Status: implemented, 2026-12-22

**Feature:** [Settings pages](04-settings-pages.md)

## Design

### Pages

Each child page is a `SmartDiffSettingsPage`, a `BoundConfigurable` whose `apply` publishes `SmartDiffSettings.CHANGED` as the single page did, so an open diff or merge outline follows the change (R10). `SmartDiffConfigurable` stays the parent page's class, so "SMART Diff Settings" in the outline still opens it. plugin.xml registers the six children with the parent's id as `parentId` and a descending `groupWeight`, which orders them in the Settings tree (R1). The parent page's links select a child in the open Settings dialog through `Settings.KEY` (R2).

The checkbox helper `Row.toggle` moves to a shared function, so every page keeps the help icon and picture of settings/02 and settings/03 (R4). A checkbox that is enabled only while another is on sits on the same page as that one, because a page can follow only its own unsaved checkboxes; that is why the comment-only and rewrite-only labels sit on "Outline" next to the hide boxes they enable.

### Rules

Each language is a row with a `ThreeStateCheckBox` that is not bound to a setting, a count label and a link, followed by its rule rows, which are visible while an `AtomicBooleanProperty` the link flips is true (R5). The DSL's collapsible group is not used because its title cannot change in 2025.1, and the count must follow each click (R6). The box's action sets every rule box of the language, and an item listener on each rule box sets the box's state and the count (R6, R7). A page reset that leaves a box unchanged fires no item event, so an `onReset` callback refreshes them too. The rule boxes keep their bindings and help icons; the rows are enabled only while "Mark rewrite-only changes" is on, as the rules were.

### Merge

The two checkboxes bind `mergeGroupedBySide` and `mergeHideBothSides`, the settings the merge window's toolbar already writes (R8, R9); the merge controller compares its display settings on `CHANGED` and rebuilds the outline when one differs (R10).

## Tests

| Requirement | Test |
| --- | --- |
| R1, R2 | `SmartDiffConfigurableTest` `test settings 04 R1 R2 the child pages are registered under SMART Diff in order` |
| R2, R3 | `SmartDiffConfigurableTest` `test settings 04 R2 R3 each page holds its settings` |
| R4 | The settings/01, settings/02 and settings/03 tests, run over every page through `AllSettingsPages` |
| R5 to R7 | `SmartDiffConfigurableTest` `test settings 04 R5 R6 R7 each language's rules are behind one row`; `SmartDiffSettingsTest` `test the settings page round-trips rewrite-only marking and its rules` |
| R8 to R10 | `SmartDiffConfigurableTest` `test settings 04 R8 R9 R10 the merge options are on the Merge page` |
