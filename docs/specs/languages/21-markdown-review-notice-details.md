# Point Markdown diffs to Markdown Review: details

Status: implemented, 2026-12-30

**Feature:** [Point Markdown diffs to Markdown Review](21-markdown-review-notice.md)

## Design

### Where it attaches (R1, R6, R7)

`OutlineDiffExtension.onViewerCreated` runs before the viewer's `init`, and every text viewer's `init` builds its persistent notifications from the request's `DiffUserDataKeys.NOTIFICATION_PROVIDERS`. So `MarkdownReviewNotice.attach(request)` adds the `MarkdownReviewNotice` provider to a request of a Markdown file once, through the public `DiffUtil.addNotification`, before the first viewer of that request builds its notifications. The provider is one object and is added only when the request's list does not hold it, so switching viewers does not add it twice. It runs for every viewer type before the outline's own checks, so the notice does not depend on the outline (R6).

A request is a Markdown file's when it is a `ContentDiffRequest` with a `DocumentContent` whose language id is `Markdown`, or whose file, or the file the request's title names, ends in `.md` or `.markdown`, ignoring case. Everything else gets no provider (R7).

The provider's `createNotification` asks which notice is wanted now, if any, so a provider already on a request shows nothing after R4, R5, R12 or R13, and switches to the R10 notice once the plugin is installed and turned off. Otherwise it returns an `EditorNotificationPanel` in the Info style, in the diff window's notification area above the editors, where the platform's own notices, such as "Contents are identical", show.

### Links (R2 to R4)

"View plugin" calls `BrowserUtil.browse` with the Marketplace link (R3). The plugin's id, name and link come from Markdown Review's `plugin.xml` and its Marketplace listing (plugin 35246, listed and approved, checked on 2026-12-28).

"Don't show again" stores `dismissed` in `MarkdownReviewNoticeState`, an application service saved in `smartdiff.xml` under its own name, apart from `SmartDiffSettings`, so `resetTips` does not touch it (R8). It then hides every open notice panel, kept in a weak set while shown (R4).

### Which notice (R5, R10, R13)

`MarkdownReviewNotice.Kind` names the two notices: `GET` (R1) and `OFF` (R10). `wanted()` returns:

| Markdown Review | Notice |
| --- | --- |
| not installed | `GET`, unless dismissed (R4) |
| installed and disabled | `OFF`, unless its own choice is dismissed (R12) |
| installed and enabled | none (R13) |

`PluginManagerCore.isPluginInstalled` is true for an installed plugin whether it is enabled or not, and `PluginManagerCore.isDisabled` tells the two apart; both are public APIs, already used for IdeaVim and the review comments. They are read each time a viewer builds its notices, so the notice changes at the next diff after the reviewer installs, turns off or turns on the plugin.

### Turn it on (R11)

"Turn it on" calls `PluginManagerConfigurableService.showPluginConfigurableAndEnable(null, "pl.mdreview.markdown-review")`, a public platform service. It opens the Plugins settings in a dialog, with Markdown Review selected and ticked on; nothing is applied until the reviewer presses OK, and Cancel leaves the plugin off. Any restart the plugin needs is the IDE's own prompt. The service throws for an id it does not know, so `turnOn` first checks that the plugin is still installed and catches that error for an uninstall in between.

### Two choices (R12)

Each `Kind` carries its panel name (`smartdiff.markdownReview.notice` or `smartdiff.markdownReview.offNotice`), text, link and stored choice, and "Don't show again" hides only the open panels of its own name. `MarkdownReviewNoticeState` stores `dismissed` (R4) and `offDismissed` (R12) side by side.

### Privacy (R9)

The only stored values are `dismissed` and `offDismissed`. Nothing is counted, and no request is made; "View plugin" only opens the browser.

## Tests

| Requirement | Test |
| --- | --- |
| R1, R2, R6 | `MarkdownReviewNoticeTest`: a side-by-side and a unified diff of `README.md` show the notice with its text and both links; a request already holding the provider does not get it twice |
| R1, R7 | `MarkdownReviewNoticeTest`: a `.markdown` file gets the provider, a `.java` file and a request with no document content do not |
| R4, R8 | `MarkdownReviewNoticeTest`: "Don't show again" hides the shown panel, a new Markdown diff shows none, and `FirstRunTips.reset()` keeps it dismissed |
| R5 | `MarkdownReviewNoticeTest`: with the installed check faked true, a Markdown diff shows no notice |
| R10, R6 | `MarkdownReviewNoticeTest`: with Markdown Review installed and disabled, a side-by-side and a unified diff of `README.md` show the R10 text and both links |
| R11 | `MarkdownReviewNoticeTest`: "Turn it on" asks the Plugins settings to show and tick Markdown Review, and changes nothing itself |
| R11 | `MarkdownReviewNoticeTest`: once Markdown Review is uninstalled, "Turn it on" does not ask the Plugins settings, and an unknown-plugin error from them is not raised |
| R12 | `MarkdownReviewNoticeTest`: its "Don't show again" hides the shown panel and stores `offDismissed` only; with R4's choice stored, the R10 notice still shows |
| R13 | `MarkdownReviewNoticeTest`: with Markdown Review installed and enabled, no notice shows |
| R3 | Manual check: "View plugin" opens the Marketplace page of Markdown Review |
| R11 | Manual check: "Turn it on" opens the Plugins dialog with Markdown Review selected and ticked; OK turns it on, Cancel leaves it off |
