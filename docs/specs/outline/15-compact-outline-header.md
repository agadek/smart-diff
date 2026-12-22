# Compact outline header

Status: implemented, 2026-11-30

**Description:** The [structural outline](../../GLOSSARY.md#structural-outline)'s header gets two rows: the buttons on the first, and the [summary line](../../GLOSSARY.md#summary-line) on its own on the second, with each count in its [change type](../../GLOSSARY.md#change-type)'s colour. Refresh, Settings, Minimise and Hide move into an overflow menu. A setting turns it off.

**Use case:** A reviewer opens a diff in a normal-sized window. Today the summary shares one row with seven buttons and is cut off at "1 removed…". With the compact header they read the whole summary at a glance, and the buttons they rarely use wait in one menu.

## Requirements

- **R1** "Compact outline header" on the settings page is on by default.
- **R2** While it is on, the header's first row holds the [engine dropdown](../../GLOSSARY.md#engine-dropdown) when it shows, the view toggle, the [change type filter](../../GLOSSARY.md#change-type-filter), the [relationship kind filter](../../GLOSSARY.md#relationship-kind-filter) in the [refactorings view](../../GLOSSARY.md#refactorings-view) (one filter button and a view dropdown from [outline/32](32-outline-filter-and-view-switcher.md)), an overflow button, and the help button of the [label legend](20-label-legend.md) while that feature is on.
- **R3** While it is on, the summary line is on the header's second row, alone, and wraps instead of being cut off when the panel is narrow.
- **R4** The summary line's text is the same as with the setting off.
- **R5** Each count of the summary line has the colour its change type has in the rows, and parts with no row colour stay grey.
- **R6** The overflow menu holds Refresh, the settings action `SMART Diff Settings`, Minimise and Hide, with their shortcuts where they have one.
- **R7** Every action reachable from the header with the setting off is reachable with it on.
- **R8** The header's first row fits in the outline's [minimum width](09-outline-minimum-width.md).
- **R9** The usage note and the unanalyzed banner stay under the summary line.
- **R10** With the setting off, the header is the same as before this feature.
- **R11** Changing the setting updates open outlines without reopening the diff and without comparing again.
- **R12** A summary line that wraps breaks only between its parts, so a count stays on one line with its label.

## Out of scope

- Merging the change type filter and the relationship kind filter into one menu.
- Changing the summary line's text or how it counts.
- The Changes tree, the review trees and the merge outline.

## References

- [Details: design and tests](15-compact-outline-header-details.md)
- [Structural outline](01-structural-outline.md), [outline toggle](02-outline-toggle.md), [minimum width](09-outline-minimum-width.md), [settings button](10-outline-settings-button.md)
- [Settings page](../settings/01-settings-page.md) R29
- [Product scope](../README.md#product-scope) P8
