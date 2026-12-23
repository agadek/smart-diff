# One count in the toolbar

Status: implemented, 2026-12-23

**Description:** In the [SMART Diff viewer](04-smart-diff-viewer.md), the diff toolbar counts what the outline lists, such as `13 changes · 2/13 reviewed`, with the platform's line blocks in grey after it, and the toolbar's up and down arrows step through the outline's changes as "Next Change" and "Previous Change" do ([review navigation](16-review-navigation.md)). The toolbar and the outline then give one count with one meaning, and both ways of moving agree. A setting brings back the native count and arrows.

**Use case:** A reviewer opens a diff whose outline says `7 changed · 3 added · 2 moved`, while the toolbar says `18 differences`. They press the toolbar's down arrow and it stops three times inside one changed method, while "Next Change" goes to the next declaration. With this feature the toolbar says `12 changes · 18 line blocks`, and the arrow goes to the next change the outline lists.

## Requirements

- **R1** "Count the outline's changes in the toolbar", on the "Review" settings page right after the settings indented under "Review navigation in the outline", is on by default and does not depend on that setting.
- **R2** While it is on and the outline lists a change row, the toolbar's count in the SMART Diff viewer reads `N changes`, then `R/N reviewed` while at least one is reviewed, then the line blocks in grey, as `M line blocks`. N and R count what the outline's summary counts for its `R/N reviewed` part ([reviewed marks](12-reviewed-marks.md)); M counts the line blocks the native viewer counts, without the ones faded by the outline filter. A count of 1 reads `1 change` and `1 line block`.
- **R3** While R2's count shows, the toolbar's up and down arrows, and the platform's Previous Difference and Next Difference actions in that viewer, select the previous or next change row of the outline, as "Previous Change" and "Next Change" do. At the first or last change row they report that there is none, so the platform goes on as it does at the first or last line block, for example to the previous or next file.
- **R4** The count follows the outline: a new comparison, marking or unmarking a change, the change type filter and the setting itself update it at once.
- **R5** While the setting is off, while the outline shows no result or lists no change row, and in every other viewer, the toolbar shows the native `N differences` and the arrows step through the line blocks.

## Out of scope

- Changing the count or the arrows of the native side-by-side viewer, the unified viewer or the merge window.
- Counting the outline's changes in the diff window's file list.

## References

- [Details: design and tests](46-toolbar-count-details.md)
- [SMART Diff viewer](04-smart-diff-viewer.md)
- [Review navigation](16-review-navigation.md)
- [Reviewed marks](12-reviewed-marks.md)
- [Settings page](../settings/01-settings-page.md) R60
