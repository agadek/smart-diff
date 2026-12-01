# Review navigation: details

Status: implemented, 2026-11-30; R20 and R21 implemented 2026-12-01

**Feature:** [Review navigation](16-review-navigation.md)

## Design

### Order of rows (R2, R3, R5, R10, R11)

The order is the outline tree's visible order, depth first, as the user sees it: `OutlinePanel` walks the tree model from the root. Only rows the tree shows count, so rows hidden by the change type filter or Hide Reviewed are already gone (R10), and while the [find field](18-find-in-outline.md) has text the walk is over the filtered tree it shows, so the actions step through the matching rows (R16). A *change row* is an `OutlineItem` that is not a group (`isGroup`), not a container shown only because of changes under it, and not an `EVIDENCE` row; in the refactorings view a relationship row is a change row and its usage and evidence children are not (R11). Collapsed nodes still count: selecting a row inside a collapsed node expands its path, as `OutlinePanel` does for caret follow.

`ReviewNavigation.next(rows, from, wanted)`, `previous(...)` and `nextUnreviewed(rows, from, unreviewed)` are pure functions over that list, so they are unit-tested without a viewer. Only `nextUnreviewed` continues from the top; the other two stop at the ends (R18). A row is unreviewed while one of its markable nodes (`Reviewed.nodesOf`) is not in the reviewed set, so a row with no markable node, such as an unanalyzed range, never is (R19). With no selection, "next" starts before the first row and "previous" after the last.

### Mark and go (R2 to R4)

`OutlineController.markAndNext()`:

1. Take the selected row; if it is not a change row, act as "Next Unreviewed" without marking.
2. Before marking, take the list of change rows as the tree shows it and the selected row's index in it. Marking can remove the row from the tree when Hide Reviewed is on, so the search starts from this saved list and index, never from the row's position after marking (R17).
3. Mark it through the existing `markSelected(true)` path, so outline/12 R3 (children), R14 (no comparison, every outline of the file updated) hold.
4. In the saved list, find the next row after the saved index that is still unreviewed after marking (rows marked as children of the selected row count as reviewed), wrapping once to the top (R3). Select that row in the rebuilt tree: the row with the same kind, title, node and ranges, since titles alone are not unique in a file.
5. Select it through the same path a click uses (R6). With none left, keep the selection and show the status text "All changes reviewed" in the status line for 3 s, or, when the status line is hidden, a `Balloon` on the outline (R4).

### Hidden unreviewed changes (R20, R21)

When step 4 finds no row, `OutlineController.hiddenUnreviewed()` counts the markable nodes (`Reviewed.markable`) that are not reviewed and that no change row the tree shows stands for (`Reviewed.nodesOf`). A count above 0 gives the message of R20, 0 gives R4's, and with the setting off it is always R4's. Nodes are counted, not rows, so it agrees with the counts of `N of M reviewed`. Hide Reviewed alone hides only reviewed rows, so it adds nothing to N by itself; it counts together with the filter or the find field. The count reads the kept marks and the shown tree and compares nothing.

`SettingsState.mentionHiddenUnreviewed = true`, checkbox "Mention hidden unreviewed changes when all shown ones are reviewed", indented under "Review navigation in the outline" (settings/01 R36). It is read when the message is shown, so open outlines need no update.

### Showing the row (R6)

Selection goes through `OutlinePanel.select(item)` with `scrollEditorsOnSelection = true`, so the editors scroll and frame the row exactly as a click does (outline/07). Like the wheel (outline/08 R8) the actions do not move keyboard focus: pressed in an editor, focus stays in the editor.

### Actions and shortcuts (R7 to R9)

Three `DumbAwareAction`s in a new `ReviewNavigationActions.kt`, registered in `plugin.xml` with ids `SmartDiff.MarkReviewedAndNext`, `SmartDiff.NextChange`, `SmartDiff.PreviousChange`, in a `SmartDiff.ReviewNavigation` group added to the outline's popup group after "Unmark Reviewed". They find the controller from the editor's `OutlineController.EDITOR_KEY`, as `ExpandDeclarationAction` does, or else from the diff the focus is in (`DiffDataKeys.DIFF_VIEWER`), as `ToggleOutlineAction` does, so they work from either editor and the outline (R9). Without a controller, with the setting off, or while the outline shows no change row, `update` hides and disables them (R14).

Default shortcuts in `$default`, which the macOS keymaps inherit with `control` mapped to `meta`:

| Action | Shortcut |
| --- | --- |
| Mark Reviewed and Go to Next Unreviewed | `control alt shift SPACE` |
| Next Change | `control alt shift PERIOD` |
| Previous Change | `control alt shift COMMA` |

The first choices were taken: `control alt shift UP` and `DOWN` by the tool window resizing and the VCS change markers in the default and macOS keymaps, and `control alt shift R`, as `meta alt shift R`, by Force Refresh in the macOS keymap. Space is also the outline's own mark key (outline/12 R2).

They are checked like outline/02 R12: a test asks the default keymap, each bundled macOS keymap and the bundled GNOME and KDE keymaps for every action bound to these keystrokes and expects only the SMART Diff action (R8). A desktop environment can take a shortcut before the IDE sees the keys; the IDE cannot detect that, so the manual check runs the shortcuts on one Linux desktop and the spec leaves it to Keymap (out of scope). If a keystroke turns out to be taken on a supported IDE, the implementation picks another free one, changes this table and says so in its PR.

### Status line (R12, R13)

A `JBLabel` under the tree (above the existing `absence` label), small font, context-help colour. It wraps as the compact header's summary does ([outline/15](15-compact-outline-header-details.md)), so it never widens the outline, and it is updated when the keymap changes. It is visible while the setting is on and the outline shows at least one change row, and hidden in fallback states, `Comparing…` and an outline with no change rows (R12). It shows `N of M reviewed` from the same counts the summary uses (outline/12 R6), then for each action with a shortcut `Name ⌨` using `KeymapUtil.getFirstKeyboardShortcutText(actionId)`, so a user's own shortcut shows (R13). With no change reviewed it shows only the shortcuts; with the setting off it is not visible (R14). It is not part of the minimised strip.

### Setting (R1, R14, R15)

`SettingsState.reviewNavigation = true`, checkbox "Review navigation in the outline" in the "Interface" group (settings/01 R30). Open outlines repaint and re-evaluate the actions on the settings change; nothing is compared again (R15).

## Tests

| Requirement | Check |
| --- | --- |
| R1 | `SmartDiffSettingsTest` `test outline 16 R1 review navigation is on by default` |
| R1 | `SmartDiffConfigurableTest` `test outline 16 R1 the review navigation checkbox is in the Interface group and is stored` |
| R2, R3, R5, R10, R18, R19 | `ReviewNavigationTest` (pure): next unreviewed below, wrap to the top, skipping groups, containers, evidence and hidden rows; previous and next change, stopping at the ends; a row no mark can be put on; `OutlineIntegrationTest` `test outline 16 R2 R3 R4 mark and next steps through the unreviewed changes` |
| R4 | `ReviewNavigationTest` `test outline 16 R4 nothing left keeps the selection` and `OutlineIntegrationTest` `test outline 16 R4 the last message shows for a while and in a balloon without a status line` |
| R20 | `OutlineIntegrationTest` `test outline 16 R20 the message counts hidden unreviewed changes`: the change type filter, Hide Reviewed alone and with the filter, the find field, a hidden container's children, the refactorings view, and the count |
| R21 | `SmartDiffSettingsTest` and `SmartDiffConfigurableTest` `test outline 16 R21 …` for the default, the stored value and the checkbox; `OutlineIntegrationTest` `test outline 16 R21 with the setting off the message is always the same` |
| R6 | `OutlineIntegrationTest` `test outline 16 R6 the action shows the row in the editors`: the new side's visible area contains the selected row's first line; keyboard focus unchanged |
| R7, R8 | `OutlineIntegrationTest` `test outline 16 R7 R8 the actions are registered and their shortcuts do not clash` |
| R9 | `OutlineIntegrationTest` `test outline 16 R9 the actions work from an editor`: action context with `CommonDataKeys.EDITOR` = new editor |
| R11 | `ReviewNavigationTest` on a refactorings view model |
| R16 | `OutlineIntegrationTest` `test outline 16 R16 the actions step through the find field's rows`: with text in the find field, Next Change skips rows the field hides |
| R17 | `ReviewNavigationTest` `test outline 16 R17 mark and next with Hide Reviewed on`: the marked row leaves the list and the next unreviewed row after its old place is selected; also when the marked row was last, wrapping to the top; `OutlineIntegrationTest` `test outline 16 R17 mark and next with Hide Reviewed goes on from the marked row's place` |
| R12, R13 | `OutlineIntegrationTest` `test outline 16 R12 R13 the status line shows progress and shortcuts` |
| R14, R15 | `OutlineIntegrationTest` `test outline 16 R14 R15 the setting off hides everything and switching does not compare` |

Manual check: in a Java diff, mark-and-next through every change from the new editor with the keyboard only, once with Hide Reviewed off and once on; the status line counts up and shows "All changes reviewed" at the end. Run the three shortcuts once on a Linux desktop (GNOME or KDE) and record whether the desktop takes any of them.
