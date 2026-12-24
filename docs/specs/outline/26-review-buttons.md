# Review buttons

Status: implemented, 2026-12-15; R20, R24, R26, R28 and R31 amended 2026-12-24; R5, R7, R21, R34, R37 and R44 amended 2026-12-24

**Description:** Each change row of the [structural outline](../../GLOSSARY.md#structural-outline), the [Changes tree](../../GLOSSARY.md#changes-tree) and the [review trees](../../GLOSSARY.md#review-tree), and each changed [declaration](../../GLOSSARY.md#declaration) in the diff editors, shows buttons while the pointer is over it: "Mark as Reviewed", which sets the [reviewed mark](../../GLOSSARY.md#reviewed-mark), "Review Later", which sets a new [review-later flag](../../GLOSSARY.md#review-later-flag), and, in a pull request or merge request, "Comment on This Change". A filter shows only the changes flagged for later.

**Use case:** A reviewer reads a pull request with the mouse. They tick each method they have read with one click on its row, flag a tricky one to come back to after lunch, and click the comment button on a third to ask the author a question, without opening a context menu or learning a shortcut. Later they choose "Review Later Only" and see just the method they flagged.

## Requirements

### Buttons on rows

- **R1** "Show review buttons on changes" on the settings page is on by default.
- **R2** While it is on, a row of the outline that has a change a reviewed mark can be put on shows the buttons while the pointer is over the row, and only then.
- **R3** The buttons are "Mark as Reviewed", "Review Later" and "Comment on This Change", in that order, at the right edge of the visible outline, on the row's own background.
- **R4** "Comment on This Change" is shown only where that action (outline/27) is enabled for the row; where it is disabled or hidden, the row shows the other two buttons.
- **R5** Each button has a tooltip with its name and its current shortcut from Keymap, and leaves out the shortcut when it has none. In the outline it names the single keys while they are on ([outline/54](54-one-key-per-action.md) R2), and in an editor only a key that works there ([outline/54](54-one-key-per-action.md) R12).
- **R6** Clicking a button selects its row as a click on the row does, then does the button's action on that row.
- **R7** "Mark as Reviewed" does what Shift+Space does on the row ([outline/12](12-reviewed-marks.md) R2): it marks the row's changes, or unmarks them when all of them are reviewed.
- **R8** "Review Later" sets the review-later flag on the row's changes, or removes it when all of them are flagged.
- **R9** Each button's icon shows whether its state is set on every change of the row, and its tooltip then names the action that undoes it.
- **R10** "Comment on This Change" runs that action on the row.
- **R11** Clicking a button never opens the row's declaration in an editor beyond what selecting the row does, and never compares the file again.
- **R12** The buttons cover the end of the row's text only while the pointer is over the row, and the row's full text is then in its tooltip.
- **R13** The buttons are readable in light and dark themes and on high-density screens, and use the IDE's own icons.
- **R14** With the setting off, the rows are the same as before this feature, and the review-later flag, its label, its actions and its filter still work.
- **R15** Changing the setting updates open outlines and trees without comparing again.

### Review-later flag

- **R16** A change row, a group row and the [file region](../../GLOSSARY.md#file-region) row can be flagged for later and unflagged again, with the same rule for rows with changes under them as reviewed marks ([outline/12](12-reviewed-marks.md) R3).
- **R17** A change is either reviewed, flagged for later or neither: setting one removes the other.
- **R18** A flagged row shows the label `review later` after its other [labels](../../GLOSSARY.md#label), and its title is not greyed.
- **R19** A container shown only because of changes under it shows `review later` when every change under it is flagged.
- **R20** While at least one change of the file is flagged, the [summary line](../../GLOSSARY.md#summary-line) shows `K to review later` right after `N/M reviewed`, or where `N/M reviewed` would be.
- **R21** "Review Later" and "Remove Review Later" are two actions in the outline's context menu after "Unmark Reviewed", and both are in Keymap under SMART Diff. "Review Later" has a default shortcut, which also removes the flag ([outline/54](54-one-key-per-action.md) R8).
- **R22** "Clear Reviewed Marks in This File…" removes the review-later flags of the file too.
- **R23** Flags are kept, dropped and shared between open outlines by the same rules as reviewed marks ([outline/12](12-reviewed-marks.md) R8 to R10 and R14).
- **R24** "Review Later Only" in the [change type filter](../../GLOSSARY.md#change-type-filter) menu, one of the choices of [outline/52](52-clear-outline-filters.md) R5, is off by default, and with it on the outline leaves out every change that is not flagged, as it does a hidden [change type](../../GLOSSARY.md#change-type).
- **R25** "Mark Reviewed and Next" passes flagged rows, and "Next Change" and "Previous Change" stop at them ([outline/16](16-review-navigation.md)).
- **R26** When no unreviewed change row is left except flagged ones, the message of outline/16 R4 or R20 ends with `, K to review later`.
- **R27** [Review across files](21-review-across-files.md) passes a file whose changes are all reviewed or flagged, as it passes a file whose changes are all reviewed.
- **R28** While at least one change of the file is flagged, the status line of outline/16 R12 shows `K to review later` right after `N/M reviewed`, or at its start when no change is reviewed.
- **R29** With no change of the file flagged, the outline, the summary line and the status line are the same as without the flag.

### Changes tree and review trees

- **R30** Declaration rows of the Changes tree and the review trees show the buttons of R2 to R13 while the pointer is over them, and summarized file rows show "Mark as Reviewed" and "Review Later" for the whole file; a tree button's tooltip shows the shortcut of the tree's own action, never Space ([changes-tree/09](../changes-tree/09-review-progress.md) R11).
- **R31** The trees show the label `review later` and the summary part `K to review later` by the rules of R18 to R20 and [changes-tree/09](../changes-tree/09-review-progress.md) R22.
- **R32** "Review Later" and "Remove Review Later" are in the trees' context menu next to "Mark as Reviewed", with the same rules as changes-tree/09 R6 to R10.
- **R33** "Review Later Only" is in the Changes tree's "SMART Diff Filter" menu and is the same setting as the outline's "Review Later Only"; file rows are never hidden.
- **R36** "Clear Reviewed Marks…" on a file row of a tree removes the file's review-later flags too, as R22 does in the outline.

### Diff editors

- **R37** While the setting is on and the outline is minimized, in each editor of a two-sided diff, the declaration under the pointer, or else the one at the caret, shows ([outline/54](54-one-key-per-action.md) R10, R11) the buttons of R3 at the end of its header line, after its [code label](../../GLOSSARY.md#code-label) when it has one.
- **R38** The header line is the line a code label goes on ([outline/24](24-labels-in-the-code.md) R5), whether code labels are on or off.
- **R39** Only a declaration whose row in the [container tree](../../GLOSSARY.md#container-tree) has a change a reviewed mark can be put on, and is shown by the [change type filter](../../GLOSSARY.md#change-type-filter), Hide Reviewed and Review Later Only as code labels are ([outline/24](24-labels-in-the-code.md) R2, R10), gets buttons; with nested declarations, the innermost such declaration under the pointer does.
- **R40** A removed declaration shows the buttons only in the old-side editor, an added one only in the new-side editor, and any other in each editor where it has a range.
- **R41** Clicking a button does the button's action on the declaration's container tree row, as R7 to R10 say for the outline, and leaves the caret and the scroll position as they are; it selects that row when the outline shows it, and otherwise, as in the [refactorings view](../../GLOSSARY.md#refactorings-view) or with the [find field](18-find-in-outline.md) hiding it, leaves the outline's selection as it is.
- **R42** The buttons show their state as R9 says, have the tooltips of R5, and cannot be selected, copied or edited; the document and the line numbers stay the same.
- **R43** An edit in either editor hides the buttons until the next comparison shows its result.
- **R44** With the outline open or hidden, with the setting off, in the unified diff viewer and in three-sided diffs, the editors show no buttons.

### Always

- **R34** Every button's action is also in a context menu and can be done from the keyboard (Space, Shift+Space or Keymap), the buttons are not in the focus order, and a flagged row's accessible name includes `review later`.
- **R35** Flags never change how a declaration is matched, classified or labelled, are never sent outside the IDE, and never set a pull request's or merge request's review state.

## Out of scope

- What "Comment on This Change" does, which outline/27 specifies, and comment marks on rows (outline/28).
- Private notes on a change outside a pull request or merge request.
- Approving a whole pull request or merge request, and GitHub's or GitLab's "Viewed" state.
- Buttons in the merge outline, the unified diff viewer and three-sided diffs.

## References

- [Details: design and tests](26-review-buttons-details.md)
- [Labels in the code](24-labels-in-the-code.md) (R37, R38)
- [Reviewed marks](12-reviewed-marks.md), [review navigation](16-review-navigation.md), [review across files](21-review-across-files.md)
- [Review progress in the Changes tree](../changes-tree/09-review-progress.md)
- [Settings page](../settings/01-settings-page.md) R43
- [Product scope](../README.md#product-scope) P1, P3 and P8
