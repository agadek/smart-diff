# Find in the outline: details

Status: accepted, 2026-11-30

**Feature:** [Find in the outline](18-find-in-outline.md)

## Design

### Opening the field (R2, R3)

`OutlinePanel` registers the platform's `IdeActions.ACTION_FIND` shortcut set on the tree with a `DumbAwareAction` (`registerCustomShortcutSet(ActionManager.getAction(ACTION_FIND).shortcutSet, tree)`), so the user's own Find shortcut works (R2). No `TreeSpeedSearch` is installed: typed keys keep their meaning, and Space keeps toggling the [reviewed mark](../../GLOSSARY.md#reviewed-mark) (outline/12 R2, R3).

The field is a `SearchTextField` (platform, public) in a panel between the header and the tree, hidden until opened. Opening it focuses it and selects its text. The count label `N matches` sits at its right end (R7).

### Filtering (R4, R5, R11 to R13)

The find text is a view filter over the model the outline already shows. `OutlineFind.filter(root, text)` (pure) returns a copy of the tree that keeps every row whose `title` or label text matches, and every ancestor of such a row; a group row such as `Formatting-only (3)` stays when a child matches (R4). Matching uses `NameUtil.buildMatcher("*$text", NameUtil.MatchingCaseSensitivity.NONE)`, the platform's public speed-search matcher, which ignores case and matches camel-case initials (R5), and its `matchingFragments` give the ranges to highlight.

The filtered copy is shown instead of the model; the model, the summary line, the filter settings and Hide Reviewed are untouched (R11). When the controller shows a new result (refresh, edit, settings change), `OutlinePanel` filters the new model again if the field is open (R12). The function works on any `OutlineItem` tree, so both views are covered (R13).

### Highlighting (R6)

The renderer gets the match fragments per row and draws them with `SpeedSearchUtil.applySpeedSearchHighlighting` or, where the row text is built in parts, appends those parts with `SimpleTextAttributes.STYLE_SEARCH_MATCH`, the platform's speed-search look in every theme.

### Keys (R8 to R10)

In the field: Up and Down move the tree selection among matching rows (rows with a match, not ancestors kept only for shape) and call `select(item)` with `scrollEditorsOnSelection = true`, as a click does (R8); Enter moves focus to the tree and keeps the selection (R9); Esc clears the text, hides the field, shows the full model again, re-selects the selected row in it and focuses the tree (R10). Closing the field also happens when the outline is hidden or minimised.

### Setting (R1, R14, R15)

`SettingsState.findInOutline = true`, checkbox "Find in the outline" in the "Interface" group (settings/01 R32). With it off the shortcut is unregistered from the tree and the field removed, so Find does whatever the platform does there, as today (R14). Switching does not compare again (R15).

## Tests

| Requirement | Check |
| --- | --- |
| R1 | `SmartDiffSettingsTest` `test outline 18 R1 find is on by default` |
| R2, R3 | `OutlineIntegrationTest` `test outline 18 R2 R3 Find opens the field and typing does not`: dispatch the Find shortcut and a letter key to the tree |
| R4, R5, R13 | `OutlineFindTest` (pure): matches by title and by label, ancestors kept, case and camel-case initials, a refactorings view tree |
| R6 | `OutlineFindTest` match fragments; `OutlineIntegrationTest` renderer fragments with the search match style |
| R7 | `OutlineIntegrationTest` `test outline 18 R7 the count shows the matching rows` |
| R8, R9, R10 | `OutlineIntegrationTest` `test outline 18 R8 R9 R10 Up Down Enter and Esc` |
| R11 | `OutlineIntegrationTest` `test outline 18 R11 the summary and filters are untouched` |
| R12 | `OutlineIntegrationTest` `test outline 18 R12 a new result is filtered again` |
| R16 | `OutlineIntegrationTest` `test outline 16 R16 the actions step through the find field's rows` (shared with outline/16) |
| R14, R15 | `OutlineIntegrationTest` `test outline 18 R14 R15 the setting off removes the field and switching does not compare` |

Manual check: in a large Kotlin diff, Ctrl+F (Cmd+F on macOS) in the outline, type part of a name, step with the arrows, Esc.
