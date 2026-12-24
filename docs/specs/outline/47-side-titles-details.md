# Say which side is which: details

Status: implemented, 2026-12-23; R6 implemented 2026-12-24

**Feature:** [Say which side is which](47-side-titles.md)

## Design

### The tags (R2, R3, R5)

`TwosideTextDiffViewer` builds the side titles in the protected `createTitles()`, which `TwosideDiffViewer.onInit` hands to the platform's `DiffTitleHandler`; the handler calls it again whenever it rebuilds the titles. `FilteringDiffViewer` overrides it and passes the platform's titles, left then right, to `SideTitles.tag`. While the setting is on, each title that is there is put in a `BorderLayoutPanel` with a bold `JBLabel` tag at its left, "Before" for the left side and "After" for the right (R2). A missing title stays missing (R3), and any list that does not have two titles is left as it is. Only `FilteringDiffViewer` overrides `createTitles` (R5).

### Which diffs are tagged (R6)

`FilteringDiffViewer.createTitles` passes `SideTitles.leftIsEarlier(change, place)` to `SideTitles.tag`. The change is the request's `ChangeDiffRequestProducer.CHANGE_KEY`, which every diff built from a version control change carries, pull request diffs included; the place is the context's `DiffUserDataKeys.PLACE`. The left side is the earlier version when there is a change, unless the place is missing or `Default` and the change's right side is a `CurrentContentRevision`, which is recognised by its class name because 2026.3 moved the class to a module the plugin does not link against: that is how Compare with Branch, Compare with Revision and the other comparisons with the working copy outside the version control tool windows open. Without a change, as in Compare Files, there are no tags.

### The setting (R1, R4)

`sideTitleTags` is display-only and read when the titles are built, so it applies to diffs opened after it changes (R4).

## Tests

| Requirement | Test |
| --- | --- |
| R1 | `SmartDiffSettingsTest` default and stored value; `SmartDiffConfigurableTest` place, checkbox and page order; `SettingHelpTest` checks the toggle's help like every other |
| R2, R4 | `OutlineIntegrationTest` `test outline 47 the SMART Diff viewer's side titles start with Before and After`: one tag per side, "Before" beside the left title and "After" beside the right, and no tag in a diff opened with the setting off |
| R2, R3, R4 | `SideTitlesTest`: a missing left title stays missing while the right one is tagged "After" around the platform's title, a list without exactly two titles comes back unchanged, and the setting off leaves the titles as they are |
| R6 | `SideTitlesTest` `test outline 47 R6 only a diff whose left side is the earlier version is tagged`: no change, a working-copy change without a place and one with the `Default` place give no tags; a working-copy change in Local Changes and a change between two revisions without a place give tags; `tag` with the left side not earlier leaves the titles as they are |
| R5 | Manual check: the native viewer |
| R6 | Manual check: Compare with Branch on a file shows the platform's titles; a diff from the Commit tool window and from a pull request shows the tags |
