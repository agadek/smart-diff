# Relationship gutter marker: details

Status: implemented, 2026-12-01

**Feature:** [Relationship gutter marker](19-relationship-gutter-marker.md)

## Design

### Inventory of today's gutter icons

In the SMART Diff viewer and the native side-by-side viewer, SMART Diff adds one kind of gutter icon: `MovedCodeGutterIcon` (`AllIcons.Actions.MoveTo2`) from `MovedCodeMarkers`, at the first line of each declaration the shown view lists as moved (outline/13). Rename usages, extractions and changed runs are text highlights (`RelationshipHighlights`, `ChangedRuns`) and the orange frames are `OutlineNavigator`'s, not gutter icons. The apply and revert arrows (`»`) in the divider and any other divider or gutter icons come from the platform's diff and stay as they are (R12). The code adds no other gutter icon: `MovedCodeMarkers` is the only place that sets a `gutterIconRenderer`. The check in a running IDE is part of the manual check.

### Targets (R2, R3, R8)

`MovedCodeMarkers` takes its targets from the shown rows, so the filters apply without repeating their rules (outline/13 R3). The relationship marker does the same with a wider set: `RelationshipTargets.from(items, result, view)` (pure) takes the relationships of the shown rows: in the refactorings view those of its relationship rows, which carry their `Relationship`; in the container tree every relationship of the result, for each declaration the tree lists with a label of its own, so a row the change type filter hides or reduces to a container counts nothing (R8, R15). Each filter applies in its own view only, as it does to the rows: the kind filter in the refactorings view, the change type filter in the container tree, so a kind hidden in the refactorings view earlier never removes a declaration's marker from the container tree. A rename without grouped usages and without another kind is left out (R2). Each is mapped to the declarations it links through the change nodes at its endpoints' ranges, so a declaration matched on both sides is one target with both ranges. A declaration's target is `RelationshipTarget(oldRange, newRange, rows: List<RelationshipRow>)`, where `RelationshipRow` has the row title from the refactorings view (`RefactoringsModel` title functions, so the wording matches, R5) and the `OutlinePath` of its row. Declarations with no relationship left after the filters get no target (R8). A code move inside a declaration is listed on that declaration.

With the setting on, `MovedCodeMarkers` draws `RelationshipGutterIcon`s for these targets instead of `MovedCodeGutterIcon`s for the declarations they cover (R3); the scrollbar marks keep coming from the moved targets exactly as today (R9). The moved highlighters stay in place for their scrollbar marks and only lose their gutter icon, on each side where a relationship target starts at the same offset; a code move's highlighter is at its statements and keeps its icon (R16). The relationship markers are highlighters of their own, without a scrollbar mark.

### The icon (R4, R10)

One relationship: `AllIcons.Actions.MoveTo2` for a move, as today, or `AllIcons.Nodes.Related`, which every supported IDE has, for any other kind. Two or more: a `LayeredIcon` of `AllIcons.Nodes.Related` with a text icon of the count in the gutter's small font, scaled with `JBUIScale` so it is crisp on high-density screens, in `JBColor` foreground colours with light and dark values, on a badge that covers the icon under it (R10). Counts above 9 show `9+`.

### Tooltip and click (R5 to R7)

Tooltip: one line per relationship, the row title, joined with `<br>` (R5). Click: with one relationship, `onClick(row.path)` as today, which selects the row and restores a minimised outline (outline/13 R7, R8) (R6). With more, a `JBPopupFactory.createPopupChooserBuilder(rows)` list under the icon, rendered with the same titles; choosing a row calls the same `onClick` for its path (R7). The click never changes the outline view: in the [container tree](../../GLOSSARY.md#container-tree) it selects the row R15 names, so a list of several relationships leads to different rows, and in the refactorings view the relationship's row, as clicking a moved-code marker does today (outline/13 R7).

### Settings (R1, R11, R13, R14)

`SettingsState.groupRelationshipMarkers = true`, checkbox "Group relationship markers in the editor gutter" in the "Interface" group (settings/01 R33). "Mark moved code in the editors" (settings/01 R20) stays the master switch: when it is off no gutter marker of either kind is drawn (R11). It already means "no SMART Diff gutter markers" to a user who turned it off, and the relationship marker replaces the moved-code marker on the same lines, so a second switch would let a user who turned off gutter markers get them back by an update. The new checkbox is the last of the "Interface" group, where the other settings of the review are, and is enabled only while "Mark moved code in the editors" is on (settings/01 R33), which makes the dependency visible. With the new setting off, `MovedCodeMarkers` draws exactly today's moved-code markers (R13). Both settings update open diffs through the existing `MovedCodeMarkers` refresh, without a comparison (R14).

Platform APIs used (`LayeredIcon`, the text icon, `JBPopupFactory`, the chosen `AllIcons` icon) are public; new ones get an entry in `docs/PLATFORM-API.md`.

## Tests

| Requirement | Check |
| --- | --- |
| R1 | `SmartDiffSettingsTest` `test outline 19 R1 grouped markers are on by default`; `SmartDiffConfigurableTest` `test outline 19 R1 the grouped markers checkbox is in the Interface group and follows moved code` |
| R2, R3, R8 | `RelationshipTargetsTest` (pure): a moved, extracted-from and renamed method is one target with three rows; hiding a kind removes its row; a declaration left with none has no target |
| R15 | `RelationshipTargetsTest`: the rows a container tree's relationships lead to, and no target for a row the tree does not list |
| R16 | `RelationshipTargetsTest` and `MovedCodeMarkersTest` `test outline 19 R3 R16 a covered declaration has one icon` |
| R4, R10 | `MovedCodeMarkersTest` `test outline 19 R4 R10 the count shows on the icon`: icon size scales and the layered icon has the count |
| R5 | `MovedCodeMarkersTest` `test outline 19 R5 the tooltip lists the relationships` |
| R6, R7 | `MovedCodeMarkersTest` `test outline 19 R6 R7 click jumps or opens the list` |
| R9 | `MovedCodeMarkersTest` `test outline 19 R9 scrollbar marks are unchanged` |
| R11, R13 | `MovedCodeMarkersTest` `test outline 19 R11 R13 the settings off`: no markers with R20 off; today's markers with this setting off |
| R12 | Manual check: the platform's divider and gutter icons are the same with the setting on and off |
| R14 | `MovedCodeMarkersTest` `test outline 19 R14 switching does not compare again` |

Manual check: the README demo diff shows one numbered marker on `summary` and `shippingCost`, the list jumps to each relationship, and the » arrows are unchanged.
