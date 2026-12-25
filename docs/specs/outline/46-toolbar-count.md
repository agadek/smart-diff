# One count in the toolbar

Status: implemented, 2026-12-23; R2 and R4 amended and R7 added 2026-12-24; R8 added 2026-12-25; R9 added 2026-12-25

**Description:** In the [SMART Diff viewer](04-smart-diff-viewer.md), the diff toolbar counts what the outline lists, such as `13 changes · 2/13 reviewed`. The toolbar and the outline then give one count with one meaning. A setting brings back the native count.

**Use case:** A reviewer opens a diff whose outline says `7 changed · 3 added · 2 moved`, while the toolbar says `18 differences`. It is not clear which number to trust. With this feature the toolbar says `12 changes`, the outline's count, and its tooltip says what the toolbar's arrows step through.

## Requirements

- **R1** "Count the outline's changes in the toolbar", on the "Review" settings page right after the settings indented under "Review navigation in the outline", is on by default and does not depend on that setting.
- **R2** While it is on and the outline has a change that can be marked reviewed, also when the filter or the find field hides every row, the toolbar's count in the SMART Diff viewer reads `N changes`, then `R/N reviewed` while at least one is reviewed, separated by ` · ` as in the summary. N and R count what the outline's summary counts for its `R/N reviewed` part ([reviewed marks](12-reviewed-marks.md)). A count of 1 reads `1 change`.
- **R3** The count follows the outline: a new comparison, marking or unmarking a change, the change type filter and the setting itself update it at once.
- **R4** While the setting is off, while the outline shows no result or has no such change, and in every other viewer, the toolbar shows the native `N differences`.
- **R7** The count's tooltip says that it counts the outline's changes, that "Next Change" and "Previous Change" step through them, with their shortcuts, and that the toolbar's arrows step through the differences in the text.
- **R8** In a diff opened from a tree, the count ends with the change set's part of [outline/55](55-change-set-progress.md) R2.
- **R9** The count ends at least 12 px from the toolbar's right edge, so it does not run into the edge of the window or the tool window strip beside it.

## Out of scope

- Making the toolbar's up and down arrows step through the outline's changes. The platform's interface for them, `PrevNextDifferenceIterable`, and the viewer's `getDifferenceIterable()` are internal API, which the Plugin Verifier reports from 2026.3 on. The arrows keep stepping through the line blocks and keep their names, and "Next Change" and "Previous Change" ([review navigation](16-review-navigation.md)) step through the outline's changes.

- Changing the count or the arrows of the native side-by-side viewer, the unified viewer or the merge window.
- Counting the outline's changes in the diff window's file list.

## References

- [Details: design and tests](46-toolbar-count-details.md)
- [SMART Diff viewer](04-smart-diff-viewer.md)
- [Review navigation](16-review-navigation.md)
- [Reviewed marks](12-reviewed-marks.md)
- [Settings page](../settings/01-settings-page.md) R60
