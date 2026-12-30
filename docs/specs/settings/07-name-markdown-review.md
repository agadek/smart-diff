# Name Markdown Review on the settings page

Status: implemented, 2026-12-30

**Description:** While Markdown Review is installed and turned on, Settings | Tools | SMART Diff says in one line that Markdown Review handles Markdown and AsciiDoc diffs, with a link to its settings page. Markdown Review's page says the same about SMART Diff.

**Use case:** A reviewer with both plugins wonders why Markdown files open rendered and looks in SMART Diff's settings. The first line there names Markdown Review and takes them to its page, where the default viewer for Markdown is set.

## Requirements

- **R1** While Markdown Review is installed and enabled, the main settings page shows the line `Markdown and AsciiDoc diffs: Markdown Review` at the top, after the turned-off features of [platform/02](../platform/02-turned-off-features.md).
- **R2** "Markdown Review" in that line is a link that shows Markdown Review's page, id `pl.mdreview.settings`, in the open Settings dialog.
- **R3** While Markdown Review is not installed, or is turned off, the line is not shown.

## Out of scope

- Naming any other plugin.
- The notices in Markdown diffs, which are in [languages/21](../languages/21-markdown-review-notice.md).

## References

- [Details: design and tests](07-name-markdown-review-details.md)
- [Settings pages](04-settings-pages.md)
