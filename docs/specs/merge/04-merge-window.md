# Merge outline in the merge window

Status: implemented, 2026-10-31

**Description:** Shows the [merge outline](02-merge-outline.md) in the [merge window](../../GLOSSARY.md#merge-window), and keeps its rows pointing at the right code in the [result pane](../../GLOSSARY.md#result-pane) while the reviewer edits it.

**Use case:** A rebase stops on a conflict in `OrderService.java`. The merge window opens with the outline beside it. The reviewer selects `validate()`, sees both sides' versions and the result at once, and edits the result.

## Requirements

- **R1** The outline appears in the merge window for a text merge whose three versions are in one language with an engine.
- **R2** The platform's own merge viewer stays the window's viewer, so its actions keep working.
- **R3** When the outline cannot attach, the merge window shows as usual.
- **R4** The [outline toggle](../../GLOSSARY.md#outline-toggle) is in the merge window's toolbar.
- **R5** In a Git merge or cherry-pick, each [side](../../GLOSSARY.md#side) is named after the branch shown above its pane.
- **R6** When no pane title names a branch, the side is named from the window's content title.
- **R7** The outline is computed once from the [base](../../GLOSSARY.md#base) and the two sides, and edits to the result do not change it.
- **R8** Selecting a row frames the declaration in the result pane where the base declaration now is.
- **R9** The frame follows the reviewer's edits to the result.
- **R10** A declaration whose code the edits removed shows "not tracked" when selected.
- **R11** When the result no longer equals the base on opening, declarations inside changed lines show "not tracked".
- **R12** A row changed on both sides with no conflict inside it is marked [merged without conflict](../../GLOSSARY.md#merged-without-conflict).
- **R13** Rows merged without conflict come after the rows with conflicts in their group.
- **R14** When the conflicts cannot be read, the note is left out.
- **R15** Enter moves the caret into the result pane.
- **R16** The outline never edits the result pane.
- **R17** Closing the merge window releases the outline and all its text.
- **R18** Selecting a row also frames the declaration in the left and right panes.
- **R19** A row with no base declaration names every pane where it is absent, the result pane included.
- **R20** Accepting a side's change over a declaration keeps the declaration framed over the accepted code.
- **R21** When one edit replaces several declarations, each one whose lines the edit left unchanged stays framed.
- **R22** Code inserted right before or after a declaration is not part of its frame.
- **R23** Changing the [change type filter](../../GLOSSARY.md#change-type-filter) keeps every frame where the edits left it.
- **R24** Changing the layout keeps every frame where the edits left it.
- **R25** The merge window keeps the [engine dropdown](../../GLOSSARY.md#engine-dropdown).
- **R26** The frames are right even when the merge window fills the result pane after the outline is computed.
- **R27** Selecting a row scrolls the result pane to the declaration.
- **R28** The side panes follow the result pane through the window's synchronized scrolling.
- **R29** The outline finishes comparing when the merge window opens over another dialog, such as the Conflicts dialog.

## Out of scope

- Conflicted files in the Changes tree.
- Comparing the result with the base or the sides.
- Following a declaration added on one side after the reviewer accepts it into the result.
- Re-mapping declarations after the reviewer chooses another engine once the result has been edited.
- Following a declaration whose own lines an edit over several declarations rewrote; it shows "not tracked".

## References

- [Three-way merge plan §6.2 and §6.3](../../THREE-WAY-MERGE.md#62-the-merge-window)
- [Spike S6 results](../../THREE-WAY-MERGE.md#12-spike-s6-results)
- [ADR 0007](../../adr/0007-merge-outline-attaches-through-a-delegating-merge-tool.md)
