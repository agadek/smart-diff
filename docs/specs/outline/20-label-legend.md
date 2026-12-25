# Label legend

Status: implemented, 2026-12-01; R9, R10 and R11 amended with [a roomier outline](53-roomier-outline.md), 2026-12-24; R9 amended 2026-12-25

**Description:** A help button in the [structural outline](../../GLOSSARY.md#structural-outline)'s header opens the [label legend](../../GLOSSARY.md#label-legend), a short popup that explains each [label](../../GLOSSARY.md#label), colour and [confidence](../../GLOSSARY.md#confidence) word. A dot on the button points to it until it is opened once. A setting turns both off.

**Use case:** A developer installs SMART Diff and opens a diff. Rows say `formatting-only`, `rewrite-only` and `rename candidate`. A dot on the help button points to the explanation; one click shows what each means, without leaving the IDE.

## Requirements

- **R1** "Show label legend and first-run hint" on the settings page is on by default.
- **R2** While it is on, the outline's header has a help button with the tooltip "What the labels mean".
- **R3** The help button opens the label legend, which closes with Esc or a click outside it.
- **R4** The legend has one line for each label the outline can show, drawn as the rows draw it, followed by a one-sentence explanation.
- **R5** The legend also explains the confidence words and the colours of changed, added and removed rows.
- **R6** Opt-in labels are listed with "(opt-in)" while their setting is off.
- **R7** Each legend entry names an existing entry of the dictionary.
- **R8** The legend ends with a link to the documentation, which opens in the browser.
- **R9** Until the legend was opened once, and as the [first-run tips](56-first-run-tips.md) R3 and R4 allow, the help button has a dot and its tooltip is "New to SMART Diff? See what the labels mean". No notice takes room above the rows.
- **R10** The dot goes from every open outline once the legend is opened, and never comes back in the IDE installation. Whoever closed the notice of an earlier version sees no dot.
- **R11** With the setting off, no help button or legend shows.
- **R12** Changing the setting updates open outlines without reopening the diff and without comparing again.
- **R13** While "Color changes by kind" is on, the legend shows each change kind's current color, the kinds that need reading first, and a link to the colors ([outline/41](41-colors-by-kind-of-change.md) R19).

## Out of scope

- Tours, tutorials and videos.
- Changing label texts.
- The Changes tree, the review trees and the merge outline.

## References

- [Details: design and tests](20-label-legend-details.md)
- [Change labels](../declarations/06-change-labels.md), [labels in the product scope](../README.md#product-scope), [dictionary](../../GLOSSARY.md)
- [Compact outline header](15-compact-outline-header.md), for where the button sits
- [Settings page](../settings/01-settings-page.md) R34
