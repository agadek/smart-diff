# Changes inside quiet declarations: details

Status: implemented, 2026-12-22

**Feature:** [Changes inside quiet declarations](30-changes-inside-quiet-declarations.md)

## Design

### Where it plugs in

`ChangesInside` works on the [outline](../../GLOSSARY.md#structural-outline) rows that `OutlineModel.build` returns, after the change type filter, "Hide Reviewed", "Show Only Review Later" and "Show Only Unresolved Comments" have left rows out, so a hidden row is never counted (R6). Nothing in `OutlineItem` or the comparison result changes: the count is worked out when a row is drawn, as `SignatureTitles` does for old and new signatures (outline/22).

`rowLabels` and `rowLabelTexts` in `OutlinePanel.kt` add the count right after the row's tags. Every view that draws rows through them gets it: the outline, the Changes tree, the review trees (changes-tree/07) and find in the outline (R8). The count's `RowLabel` is drawn with the attributes of `changed` and is marked `separate`, so it gets a grey comma in front of it like a change label (R4).

### The count, step by step

1. A row is a candidate when its kind is `CHANGE`, it has at least one tag and every tag is in `ChangesInside.QUIET_TAGS` (R2). A container shown only for its children has no tags (outline/01 R8), so it gets no count, nor does a row with `changed`, `added`, `removed`, `signature changed`, `uncertain` or `unanalyzed` (R5).
2. The count walks the row's children at any depth, through Formatting-only groups too, and counts each `CHANGE` or `CODE_MOVE` row with a tag in `ChangesInside.BEHAVIOUR_TAGS` (R3). A changed container and a changed member inside it count as two.
3. A count of 0 gives no label (R5); 1 gives `1 change inside`, and more give `N changes inside` (R4).

### The setting

`SmartDiffSettings.showChangesInside`, on by default (R1), is read through `ChangesInside.enabled()`, which is true without an application so that plain unit tests see the feature. It is in `OutlineController`'s view snapshot, so open outlines redraw, and in the settings' tree signature, so the Changes tree and the review trees rebuild their rows from the kept summaries; neither compares a file again (R7). Off, `ChangesInside.label` returns null and every row is drawn as before (R9).

### Edge cases

- A declaration that is collapsed or expanded shows the same count; it describes what is inside, not what is shown.
- The count does not depend on reviewed marks, apart from "Hide Reviewed" leaving rows out (R6).
- Quieter rows (outline/17) shorten a long row from its end, so the count is kept before notes and confidence are cut.

## Tests

| Requirement | Test |
| --- | --- |
| R1 | `SmartDiffSettingsTest` default and stored value; `SettingHelpTest` checks the new toggle's help like every other |
| R2, R3, R4, R5, R6, R8 | `ChangesInsideTest` (pure): a formatting-only class with a changed, an added, a removed and a formatting-only method counts 3 and `rowLabelTexts` has the count after `formatting-only`; one change reads in the singular; a moved class and a renamed class count; a changed class and a container shown only for its children get none; no behaviour change inside gives none; the change type filter hiding added and removed leaves 1; find in the outline matches `changes inside` on the counted row and not on a quiet row without a count |
| R7, R9 | Manual check: turn the setting off and on with the README demo project open and see the outline and the Commit tool window update without a new analysis |
