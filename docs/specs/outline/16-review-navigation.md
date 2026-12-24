# Review navigation

Status: implemented, 2026-11-30; R20 and R21 implemented 2026-12-01; R12, R13 and R20 amended 2026-12-24; R21 retired with [calmer settings](../settings/05-calmer-settings.md) R10, 2026-12-24

**Description:** Keyboard actions step through the [structural outline](../../GLOSSARY.md#structural-outline) like a review queue: "Mark Reviewed and Next", "Next Change" and "Previous Change", each with a default shortcut. A status line at the bottom of the outline shows the progress and the shortcuts. A setting turns it off.

**Use case:** A reviewer works through a file with twelve changed methods. After reading each one they press one shortcut: the method gets its [reviewed mark](../../GLOSSARY.md#reviewed-mark) and the editors jump to the next method they haven't reviewed, without the mouse and without passing the ones already done.

## Requirements

- **R1** "Review navigation in the outline" on the settings page is on by default.
- **R2** "Mark Reviewed and Next" marks the selected change row reviewed and selects the next unreviewed change row below it.
- **R3** When no unreviewed change row is below the selected row, it continues from the top of the outline.
- **R4** When no unreviewed change row is left, it marks the row, keeps the selection and shows "All changes reviewed".
- **R5** "Next Change" and "Previous Change" select the next or previous change row, skipping group rows and rows shown only because of changes under them.
- **R6** Each of the three actions shows the newly selected row in the editors the same way a click on the row does.
- **R7** The three actions are in the outline's context menu and in Keymap under SMART Diff.
- **R8** Each of the three actions has a default shortcut that no platform action has in the default and macOS keymaps.
- **R9** The shortcuts work while the focus is in either editor or in the outline of a diff with an outline.
- **R10** Rows hidden by the [change type filter](../../GLOSSARY.md#change-type-filter) or by Hide Reviewed are skipped.
- **R11** The actions work the same way in the [container tree](../../GLOSSARY.md#container-tree) and the [refactorings view](../../GLOSSARY.md#refactorings-view).
- **R12** While the setting is on and the outline shows at least one change row, a status line at the bottom of the outline is visible, and it starts with `N/M reviewed` while at least one change of the file is reviewed. It takes one line ([outline/53](53-roomier-outline.md) R4, R5).
- **R13** The status line shows each action's current shortcut from Keymap, and leaves out an action that has none or for which the line has no room; while single-key review shortcuts are on, [review keys in the outline](31-outline-review-keys.md) R9 replaces them.
- **R14** With the setting off, the actions are hidden and do nothing, no status line shows, and the outline is the same as before this feature.
- **R15** Changing the setting updates open outlines without reopening the diff and without comparing again.
- **R16** While the [find field](18-find-in-outline.md) has text, the three actions step through the rows the field leaves shown.
- **R17** With Hide Reviewed on, "Mark Reviewed and Next" moves to the next unreviewed change row after the marked row's place in the outline as it was before marking.
- **R18** "Next Change" on the last change row and "Previous Change" on the first one leave the selection as it is.
- **R19** "Mark Reviewed and Next" passes a row that no reviewed mark can be put on, so such a row does not keep "All changes reviewed" from showing.
- **R20** When no unreviewed change row is left but the change type filter, Hide Reviewed or the find field hides unreviewed changes, the message of R4 is "All shown changes reviewed (N hidden)", where N is the number of unreviewed changes that are hidden. In the last file, the panel of [outline/53](53-roomier-outline.md) R7 shows instead while [end of review](40-end-of-review.md) is on.
- **R21** *(retired)* "Mention hidden unreviewed changes when all shown ones are reviewed" is gone; the message of R20 always shows ([settings/05](../settings/05-calmer-settings.md) R10).

## Out of scope

- Review progress across files in the Changes tree and the review trees ([changes-tree/09](../changes-tree/09-review-progress.md)).
- Moving to the next file with unreviewed changes: [review across files](21-review-across-files.md) adds it.
- Shortcuts that a desktop environment takes before the IDE sees them; the user can change the shortcuts in Keymap.
- The merge outline and three-sided diffs.

## References

- [Details: design and tests](16-review-navigation-details.md)
- [Find in the outline](18-find-in-outline.md) (R16)
- [Reviewed marks](12-reviewed-marks.md), [outline caret follow](07-outline-caret-follow.md), [wheel steps through rows](08-wheel-steps-through-rows.md), [outline toggle](02-outline-toggle.md) R12
- [Settings page](../settings/01-settings-page.md) R30
- [Review across files](21-review-across-files.md): the actions go on into the next file
- [Product scope](../README.md#product-scope) P8
