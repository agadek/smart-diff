# First-run tips in one order

Status: implemented, 2026-12-25

**Description:** The outline's first-run tips come one step at a time instead of all at once: the first diff shows the [structural outline](../../GLOSSARY.md#structural-outline) alone, the second may show the notice about the [SMART Diff viewer](04-smart-diff-viewer.md), and the key hints and the dot on the help button follow from the third. "Reset tips and notices" brings every tip and offer back at once.

**Use case:** A new user opens their first pull request diff. Instead of a viewer notice, a dot on the help button, key hints and a balloon competing for attention, the first diff shows just the outline; each next diff adds one thing. A tester who dismissed the viewer notice resets the tips to see the flow again.

## Requirements

- **R1** Each diff whose outline shows a result counts once among the first-run diffs, until 3 have been counted.
- **R2** The notice about the SMART Diff viewer ([outline/48](48-smart-diff-viewer-notice.md)) shows from the second counted diff on.
- **R3** The key hints of the status line ([outline/35](35-key-hints-toggle.md)) and the dot on the help button ([outline/20](20-label-legend.md) R9) show from the third counted diff on.
- **R4** While the notice about the SMART Diff viewer shows, the help button has no dot, so the outline shows one tip at a time.
- **R5** Warnings and counts, such as `changed since review`, `2 not analyzed` and `2 hidden · Show all`, are not tips and show from the first diff on.
- **R6** An installation that stored SMART Diff settings before this feature shows every tip at once, as before; one with nothing stored cannot be told from a new one and gets the order of R1.
- **R7** The offer to mark files Viewed ([changes-tree/15](../changes-tree/15-viewed-when-reviewed.md) R4) stays at the first fully reviewed file.
- **R8** "Reset tips and notices" at the end of the top SMART Diff settings page, and "Show the tips again" in the [label legend](../../GLOSSARY.md#label-legend), show the legend's dot, the viewer notice in every place and the Viewed offer again, all at once, in every open outline; the order of R1 does not start again.

## Out of scope

- Queueing every notice of the outline in one slot with a `1 of 3` counter; the outline's other lines are counts and warnings (R5).
- Opening diffs in the SMART Diff viewer by default, which would remove the viewer notice.

## References

- [Details: design and tests](56-first-run-tips-details.md)
- [Label legend](20-label-legend.md), [key hints](35-key-hints-toggle.md), [SMART Diff viewer notice](48-smart-diff-viewer-notice.md)
- [Mark fully reviewed files as viewed](../changes-tree/15-viewed-when-reviewed.md)
