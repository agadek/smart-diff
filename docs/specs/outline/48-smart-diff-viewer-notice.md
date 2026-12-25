# Point people to the SMART Diff viewer

Status: implemented, 2026-12-24; R1 amended 2026-12-25

**Description:** While the native side-by-side viewer shows a diff with the [structural outline](../../GLOSSARY.md#structural-outline), a notice under the outline's header says what the [SMART Diff viewer](04-smart-diff-viewer.md) adds and switches to it in one click. It comes back in each kind of diff until the reviewer picks the viewer there or says "Not now".

**Use case:** A reviewer installs SMART Diff and opens a commit's diff from the Git log. The IDE opens it in the native side-by-side viewer, which is its own default there ([outline/04](04-smart-diff-viewer.md) R2), so the changes are not colored by kind and the sides are not labeled Before and After, and nothing says these exist. The notice in the outline says so, and one click on "Switch to SMART Diff viewer" shows the same diff in it. The IDE remembers the choice for diffs from the Git log. The same reviewer once picked the native viewer for pull request diffs, and the notice shows there too.

## Requirements

- **R1** While the native side-by-side viewer shows a diff whose outline is visible and open, from the second diff on ([outline/56](56-first-run-tips.md) R2), the outline shows a notice under its header that says what the viewer adds (R8), such as `See changes colored by kind, with Before and After titles.`, followed by the links "Switch to SMART Diff viewer" and "Not now".
- **R2** "Switch to SMART Diff viewer" shows the same diff in the SMART Diff viewer in the same window, as picking "Side-by-side viewer (SMART Diff)" from the viewer list does, so the IDE remembers it for that kind of diff ([outline/04](04-smart-diff-viewer.md) R3).
- **R3** A kind of diff is the place the diff window says it was opened from, such as Local Changes, the Git log, a file's history or the shelf. Diffs that name no place, such as Compare Files, a pull request or a diff the Commit tool window opens in an editor tab, count as one kind.
- **R4** "Not now" takes the notice away from every open outline of that kind of diff, and the notice no longer shows in that kind.
- **R5** Once the SMART Diff viewer has shown a diff of a kind, the notice no longer shows in that kind, whichever way the viewer was picked.
- **R6** The notice is not shown when the window cannot change its viewer: a diff that names its viewer, a diff panel outside a diff window, or an IDE build in which the plugin cannot reach the window's viewer list.
- **R7** The notice is never shown in the SMART Diff viewer, the unified viewer, a one-sided or three-sided diff, or the merge window.
- **R8** The notice names only what the viewer would add to this diff: `See changes colored by kind, with Before and After titles.` when "Color changes by kind" is on and the titles would get their tags ([outline/47](47-side-titles.md) R1, R6), `See changes colored by kind.` when only the colors apply, and `See Before and After titles above the code.` when only the tags do. When neither applies, the notice is not shown. It follows the settings while the diff is open.

## Out of scope

- Making the SMART Diff viewer the default where the IDE or the reviewer put another viewer first ([outline/04](04-smart-diff-viewer.md) R2).
- A setting for the notice; "Not now" is how it goes away.
- Saying on the settings pages where the SMART Diff viewer is picked, which belongs to the settings clean-up.

## References

- [Details: design and tests](48-smart-diff-viewer-notice-details.md)
- [SMART Diff viewer](04-smart-diff-viewer.md)
- [Label legend](20-label-legend.md)
