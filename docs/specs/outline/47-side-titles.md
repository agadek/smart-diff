# Say which side is which

Status: implemented, 2026-12-23; tags only where the left side is the earlier version (R6) implemented 2026-12-24

**Description:** In the [SMART Diff viewer](04-smart-diff-viewer.md), the title above the left code starts with a bold "Before" and the title above the right code with a bold "After", followed by the platform's own title, such as a commit hash or "Current version". The outline compares the left side as the old code and the right side as the new code, and the tags say so where the reviewer looks first.

**Use case:** A reviewer opens a diff whose titles are `14fbbdb6 src/main/java/shop/OrderSer…` and `Current version`. Both titles start with the same kind of text, and it takes a moment to see which side is old. With this feature they read `Before 14fbbdb6 …` and `After Current version`.

## Requirements

- **R1** "Label the sides Before and After", on the "In the Code" settings page right before "Highlight changed tokens in the SMART Diff viewer", is on by default.
- **R2** While it is on, a diff that opens in the SMART Diff viewer and whose left side is the earlier version (R6) shows "Before" in bold at the start of the left side's title and "After" at the start of the right side's title. The platform's title follows unchanged, with its read-only icon, encoding, line separator and notifications.
- **R3** A side without a title, as when the diff hides its titles, gets no tag.
- **R4** The setting applies to the diffs opened after it changes. With the setting off the titles are the platform's own.
- **R5** The native side-by-side viewer, the unified viewer and the merge window are unchanged.
- **R6** The left side is the earlier version in a diff of a version control change, such as in Local Changes, the Commit tool window, the Git log, a file's history, the shelf or a pull request. When the right side is the working copy, the left side must be the revision the file's local change starts from: Compare with Branch and Compare with Revision open another revision, which may be the newer one, and get no tags. Any other diff, such as Compare Files or a comparison with the clipboard, keeps the platform's titles.

## Out of scope

- Tagging a comparison of the working copy with a revision other than the one its local change starts from, even when that revision is older, as Compare with Revision often is: the diff does not say which side is newer.
- Labeling the sides Left and Right where the tags do not show.
- Rewriting the platform's titles, for example to show the commit subject, or the path once with `old/Path.java → new/Path.java` for a renamed or moved file. The titles come from the code that opens the diff, such as the Git plugin, in many forms; the tags leave them as they are.
- Updating the titles of diffs already open when the setting changes.

## References

- [Details: design and tests](47-side-titles-details.md)
- [SMART Diff viewer](04-smart-diff-viewer.md)
- [Settings page](../settings/01-settings-page.md) R61
