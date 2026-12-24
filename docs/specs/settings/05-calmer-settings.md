# Calmer settings

Status: implemented, 2026-12-24

**Description:** Settings | Tools | SMART Diff starts with three presets that set the switches of every SMART Diff page at once, then a short "Main" group and a group of the settings that show only in the SMART Diff viewer, with a line on how to pick that viewer. Fine-tuning switches fold into a collapsed "Advanced" group on their pages, and two child switches are folded into the setting they depend on.

**Use case:** A reviewer installs the plugin, opens a diff and finds it busy: colors, chips, markers, hints and buttons all at once. They open the settings, press "Minimal", and keep only the outline, its labels, the review buttons and the Changes tree summaries. A week later they want the colors by kind back, and find "Color changes by kind" on the same page, under a heading that tells them where it shows.

## Requirements

- **R1** The parent page starts with a "Start from:" row with the buttons "Minimal", "Reviewer" and "Everything", followed by `Now: <preset>` while the stored switches match a preset, or `Now: your own choice` otherwise. The label follows the stored switches whenever any SMART Diff page is applied, without reopening the page.
- **R2** A preset button stores the preset's value of each switch it sets at once, tells open diffs, and shows the new values on every SMART Diff page open in the dialog; a change not yet applied on those pages is dropped.
- **R3** After a preset button, an "Undo" link on the same row puts back the switches as they were before the click, and then hides. Applying a change on any SMART Diff page after the click also hides it, so Undo never reverts a later change.
- **R4** A line under the row says that the presets set the switches of every SMART Diff page right away, that each switch can still be changed, and that filters, rules, engines and limits stay as they are.
- **R5** "Reviewer" gives each switch its default; "Everything" turns on every switch a preset sets; "Minimal" keeps on the outline, the labels in the editors, the review buttons, the Changes tree summaries and the switches that make the plugin quieter, and turns the rest off.
- **R6** No preset changes the change type and relationship filters, the review filters, the equivalence rules, the default engines, the limits, the merge settings, the "Analysis" page's switches, "Formatting-only changes", "Outline view", "Word highlight contrast", "Summarize generated files in the Changes tree" or "Mark fully reviewed files as viewed in pull requests".
- **R7** The "Main" group on the parent page holds "Show structural outline automatically", "Outline view", "Show change labels in the editors", "Show review buttons on changes", "Show structural summary in the Changes tree" and "Show label legend and first-run hint".
- **R8** The "SMART Diff Viewer Only" group on the parent page starts with the line `These show only in the "Side-by-side viewer (SMART Diff)". Pick it from the viewer menu at the top left of a diff.` and holds "Color changes by kind" with "Word highlight contrast" and "Change colors…" indented under it, "Label the sides Before and After", "Highlight changed tokens in the SMART Diff viewer", "Show apply arrows only where you point" and "Count the outline's changes in the toolbar".
- **R9** A collapsed "Advanced" group ends the "Outline" page with "Minimize the outline in narrow diff windows", "Quieter outline rows", "Show old and new signature", "Show changes inside minor declarations" and "Find in the outline"; the "In the Editors" page with "Group relationship markers in the editor gutter" and "Follow moved code in the editors"; and the "Review" page with "Continue review navigation in the next file" and "Show key hints at the bottom of the outline".
- **R10** "Mention hidden unreviewed changes when all shown ones are reviewed" and "Show review thread details in the outline" are gone: hidden unreviewed changes are always mentioned while review navigation is on, and comment marks always show thread details while "Show review comments in the outline" is on and the plugin gives them. Settings saved with either retired switch still load, and keep all their other values.
- **R11** The "In the Code" page is called "In the Editors", and its settings and "Show change labels in the editors" say "in the editors"; the outline's "More" menu says "Fold Minor Declarations in Editors".
- **R12** The outline's view switcher and the "Outline view" setting both call the container tree "Structure".
- **R13** Setting texts use American spelling, such as "List behavior changes first", "accent color" and "Hex colors in another case or short form".

## Out of scope

- A "Turn this off…" entry in the context menu of each decoration.
- Dropping the switches in "Advanced": that waits for a release without complaints about them.
- Moving a switch between the outline's own menus and the settings.

## References

- [Details: design and tests](05-calmer-settings-details.md)
- [Settings pages](04-settings-pages.md), [settings page](01-settings-page.md), [setting help](02-setting-help.md), [setting help examples](03-setting-help-examples.md)
- [Review navigation](../outline/16-review-navigation.md) R21, [review thread details in the outline](../outline/29-review-thread-details.md) R1, R2, [a roomier outline](../outline/53-roomier-outline.md) R7
