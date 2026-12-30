# Name Markdown Review on the settings page: details

Status: implemented, 2026-12-30

**Feature:** [Name Markdown Review on the settings page](07-name-markdown-review.md)

## Design

`SmartDiffConfigurable` adds the row after the turned-off features and before the presets, only when `MarkdownReviewNotice.enabled()` is true: Markdown Review is installed and not disabled, the same checks, by plugin id and with no dependency, as the notices of [languages/21](../languages/21-markdown-review-notice.md) (R1, R3). The page is built each time the dialog opens it, so the line follows the plugin's state then.

The link uses the same `openPage` as the child page links: it selects the page with id `pl.mdreview.settings` in the open Settings dialog, and does nothing outside the dialog or when that page is missing (R2). Markdown Review keeps that id in its plugin.xml.

## Tests

`SmartDiffConfigurableTest`:

- `settings 07 R1 R3`: with `MarkdownReviewNotice.enabled` replaced, the line and its link show only while Markdown Review is on, before the presets.
- `settings 07 R2`: a recording `Settings` with a page of id `pl.mdreview.settings` is in the link's data context; clicking the link selects that page.
