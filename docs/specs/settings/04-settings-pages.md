# Settings pages

Status: implemented, 2026-12-22; R3 amended 2026-12-24; R1 to R3 amended with [calmer settings](05-calmer-settings.md), 2026-12-24

**Description:** Settings | Tools | SMART Diff is a short overview page with child pages that group the settings by where each one shows: the outline, the code, review, the Changes tree and Git log, merges and analysis. Each language's rewrite rules fold behind one row, and the merge outline's two remembered choices get a page of their own.

**Use case:** A reviewer wants to turn off the review buttons. They open Settings | Tools | SMART Diff, see "Review" in the tree under it, and find the checkbox there among six others, instead of scrolling past 41 rule checkboxes on one page.

## Requirements

- **R1** Settings | Tools | SMART Diff has six child pages, in this order: "Outline", "In the Editors", "Review", "Changes Tree and Git Log", "Merge" and "Analysis".
- **R2** The parent page holds the presets and the "Main" and "SMART Diff Viewer Only" groups of [settings/05](05-calmer-settings.md) R1, R7 and R8, and links to each child page with a line on what it holds.
- **R3** The child pages hold, each with the "Advanced" group of [settings/05](05-calmer-settings.md) R9 last where it has one:
  - "Outline": "List behavior changes first", "Outline position", "Formatting-only changes", a "Labels" group with "Mark comment-only changes" and "Mark rewrite-only changes" with its rules, "Hide from the outline and the Changes tree" and "Hide from the refactorings view".
  - "In the Editors": "Fold minor declarations in the editors", "Fade reviewed code in the editors" and "Mark moved code in the editors".
  - "Review": "Review navigation in the outline" with "Show what is left at the end of a review" indented under it, "Single-key review shortcuts in the outline" and "Show review comments in the outline".
  - "Changes Tree and Git Log": "Show declarations in the Changes tree", "Show declarations in the Git log and pull requests", "Follow the caret in the Changes tree", "Mark generated files" with "Summarize generated files in the Changes tree" indented under it, "Mark refactoring-only commits in the Git log" and "Mark fully reviewed files as viewed in pull requests".
  - "Merge": the settings of R8 and R9.
  - "Analysis": "Use the IDE's structure view for other languages", "Show moved lines in files without an engine", "Compare languages the IDE cannot parse with Tree-sitter", "Detect code moved inside declarations", "Link code moved or extracted to another file", "Default Comparison Engine" and "Limits".
- **R4** Each setting keeps its text, default, stored value, help icon and the setting it depends on; where another spec places a setting in the "Interface" group or at a place on the settings page, the setting is on the page R3 names, and a setting added later goes on the page where it shows.
- **R5** Under "Mark rewrite-only changes", each language has one row with an "All <language> rules" checkbox, how many of its rules are on and a "Show rules" link; its rules' checkboxes are hidden when the page opens, and the link shows or hides them ("Hide rules" while they show).
- **R6** The count reads such as `3 of 3 on` and follows each change.
- **R7** The "All <language> rules" checkbox is checked while all of the language's rules are on, clear while none is, and mixed otherwise; a click turns all of them on, or all of them off when all were on.
- **R8** "Group the merge outline by side", on by default, is the setting the merge window's "Group by side" button changes ([merge/02](../merge/02-merge-outline.md) R1, R2).
- **R9** "Hide rows changed on both sides in the container tree", off by default, is the setting the merge filter's "Changed on both sides" entry changes, and is enabled only while R8 is off ([merge/02](../merge/02-merge-outline.md) R15).
- **R10** Applying a change to R8 or R9 updates every open merge outline, as a change in the merge window does.

## Out of scope

- Moving a setting into the outline's or the Changes tree's own menus.
- Help pictures for the merge settings.

## References

- [Details: design and tests](04-settings-pages-details.md)
- [Settings page](01-settings-page.md), [setting help](02-setting-help.md), [setting help examples](03-setting-help-examples.md)
- [Opt-in equivalence rules](../declarations/08-equivalence-rules.md) R3
- [Merge outline](../merge/02-merge-outline.md) R1, R2, R15
