# Find in the outline: details

Status: implemented, 2026-11-30; R16 is checked once [review navigation](16-review-navigation.md) is merged too

**Feature:** [Find in the outline](18-find-in-outline.md)

## Design

### Opening the field (R2, R3)

`OutlinePanel` registers the platform's `IdeActions.ACTION_FIND` shortcut set on the tree with a `DumbAwareAction` (`registerCustomShortcutSet(ActionManager.getAction(ACTION_FIND).shortcutSet, tree)`), so the user's own Find shortcut works (R2). No `TreeSpeedSearch` is installed: typed keys keep their meaning, and Space keeps toggling the [reviewed mark](../../GLOSSARY.md#reviewed-mark) (outline/12 R2, R3).

The field is a `SearchTextField` (platform, public) in a panel between the header and the tree, hidden until opened. Opening it focuses it and selects its text. The count label `N matches` sits at its right end (R7).

### Filtering (R4, R5, R11 to R13)

The find text is a view filter over the model the outline already shows. `OutlineFind.filter(items, query, quiet)` (pure) returns a tree of `OutlineFind.Row` that keeps every row whose `title` or label text matches, and every ancestor of such a row; a group row such as `Formatting-only (3)` stays when a child matches (R4). A `Row` refers to the model's own `OutlineItem`, which is not copied, so a shown container still marks all its changes and stays a container. While the field has text every shown row is expanded. Labels are matched as they are drawn, so `high` does not match while quieter rows are on ([outline/17](17-quieter-outline-rows.md) R6). Matching uses `NameUtil.buildMatcher("*$text", NameUtil.MatchingCaseSensitivity.NONE)`, the platform's public speed-search matcher, which ignores case and matches camel-case initials (R5), and its `matchingFragments` give the ranges to highlight. A row that nothing matches leaves the tree with `No matching rows`.

The filtered copy is shown instead of the model; the model, the summary line, the filter settings and Hide Reviewed are untouched (R11). When the controller shows a new result (refresh, edit, settings change), `OutlinePanel` filters the new model again if the field is open (R12). The function works on any `OutlineItem` tree, so both views are covered (R13).

### Highlighting (R6)

The renderer gets the match fragments per row and draws them with `SpeedSearchUtil.applySpeedSearchHighlighting` or, where the row text is built in parts, appends those parts with `SimpleTextAttributes.STYLE_SEARCH_MATCH`, the platform's speed-search look in every theme. A shortened text ([outline/17](17-quieter-outline-rows.md) R7) is matched in full and highlighted in the part that is drawn.

### Keys (R8 to R10)

In the field: Up and Down move the tree selection among matching rows (rows with a match, not ancestors kept only for shape) and select with `scrollEditorsOnSelection = true`, as a click does, stopping at the first and last one (R8); Enter moves focus to the tree and keeps the selection (R9); Esc clears the text, hides the field, shows the full model again, re-selects the selected row in it and focuses the tree (R10). A row the text hides is remembered and selected again when it is back, so closing the field keeps the selection. Closing the field also happens when the outline is hidden or minimised (R17). Caret follow skips a row the tree does not show, and a moved marker's click closes the field when its row is hidden (R18).

### Setting (R1, R14, R15)

`SettingsState.findInOutline = true`, checkbox "Find in the outline" in the "Interface" group (settings/01 R32). With it off the shortcut is unregistered from the tree and the field removed, so Find does whatever the platform does there, as today (R14). Switching does not compare again (R15).

## Tests

| Requirement | Check |
| --- | --- |
| R1 | `SmartDiffSettingsTest` `test outline 18 R1 find is on by default`; `SmartDiffConfigurableTest` `test outline 18 R1 the find checkbox is in the Interface group and is stored` |
| R2, R3 | `OutlineIntegrationTest` `test outline 18 R2 R3 Find opens the field and typing does not`: dispatch the Find shortcut and a letter key to the tree |
| R4, R5, R13 | `OutlineFindTest` (pure): matches by title and by label, ancestors kept, case and camel-case initials, a refactorings view tree |
| R6 | `OutlineFindTest` match fragments; `OutlineIntegrationTest` `test outline 18 R4 R6 R7 the matching rows are shown, highlighted and counted` |
| R7 | `OutlineIntegrationTest` `test outline 18 R7 the count shows the matching rows` |
| R8, R9, R10 | `OutlineIntegrationTest` `test outline 18 R8 R9 R10 Up Down Enter and Esc` |
| R11 | `OutlineIntegrationTest` `test outline 18 R11 the summary and filters are untouched` |
| R17 | `OutlineIntegrationTest` `test outline 18 R8 R9 R10 Up Down Enter and Esc` |
| R18 | `OutlineIntegrationTest` `test outline 18 R18 the caret and markers do not select hidden rows` |
| R12 | `OutlineIntegrationTest` `test outline 18 R12 a new result is filtered again` |
| R16 | `OutlineIntegrationTest` `test outline 16 R16 the actions step through the find field's rows` (shared with outline/16; added with whichever of the two is merged second) |
| R14, R15 | `OutlineIntegrationTest` `test outline 18 R14 R15 the setting off removes the field and switching does not compare` |

Manual check: in a large Kotlin diff, Ctrl+F (Cmd+F on macOS) in the outline, type part of a name, step with the arrows, Esc.
