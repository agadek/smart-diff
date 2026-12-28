# Point Markdown diffs to Markdown Review: details

Status: implemented, 2026-12-28

**Feature:** [Point Markdown diffs to Markdown Review](21-markdown-review-notice.md)

## Design

### Where it attaches (R1, R6, R7)

`OutlineDiffExtension.onViewerCreated` runs before the viewer's `init`, and every text viewer's `init` builds its persistent notifications from the request's `DiffUserDataKeys.NOTIFICATION_PROVIDERS`. So `MarkdownReviewNotice.attach(request)` adds the `MarkdownReviewNotice` provider to a request of a Markdown file once, through the public `DiffUtil.addNotification`, before the first viewer of that request builds its notifications. The provider is one object and is added only when the request's list does not hold it, so switching viewers does not add it twice. It runs for every viewer type before the outline's own checks, so the notice does not depend on the outline (R6).

A request is a Markdown file's when it is a `ContentDiffRequest` with a `DocumentContent` whose language id is `Markdown`, or whose file, or the file the request's title names, ends in `.md` or `.markdown`, ignoring case. Everything else gets no provider (R7).

The provider's `createNotification` returns null when the notice is dismissed or the plugin is installed, so a provider already on a request shows nothing after R4 or R5. Otherwise it returns an `EditorNotificationPanel` in the Info style, in the diff window's notification area above the editors, where the platform's own notices, such as "Contents are identical", show.

### Links (R2 to R4)

"View plugin" calls `BrowserUtil.browse` with the Marketplace link (R3). The plugin's id, name and link come from Markdown Review's `plugin.xml` and its Marketplace listing (plugin 35246, listed and approved, checked on 2026-12-28).

"Don't show again" stores `dismissed` in `MarkdownReviewNoticeState`, an application service saved in `smartdiff.xml` under its own name, apart from `SmartDiffSettings`, so `resetTips` does not touch it (R8). It then hides every open notice panel, kept in a weak set while shown (R4).

### Installed check (R5)

`PluginManagerCore.isPluginInstalled(PluginId.getId("pl.mdreview.markdown-review"))`, a public API, is true for an installed plugin whether it is enabled or not. It is read each time a viewer builds its notices, so the notice stops at the next diff after the reviewer installs the plugin.

### Privacy (R9)

The only stored value is `dismissed`. Nothing is counted, and no request is made; "View plugin" only opens the browser.

## Tests

| Requirement | Test |
| --- | --- |
| R1, R2, R6 | `MarkdownReviewNoticeTest`: a side-by-side and a unified diff of `README.md` show the notice with its text and both links; a request already holding the provider does not get it twice |
| R1, R7 | `MarkdownReviewNoticeTest`: a `.markdown` file gets the provider, a `.java` file and a request with no document content do not |
| R4, R8 | `MarkdownReviewNoticeTest`: "Don't show again" hides the shown panel, a new Markdown diff shows none, and `FirstRunTips.reset()` keeps it dismissed |
| R5 | `MarkdownReviewNoticeTest`: with the installed check faked true, a Markdown diff shows no notice |
| R3 | Manual check: "View plugin" opens the Marketplace page of Markdown Review |
