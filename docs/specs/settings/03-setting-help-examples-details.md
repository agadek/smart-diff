# Setting help examples: details

Status: implemented, 2026-12-01

**Feature:** [Setting help examples](03-setting-help-examples.md)

## Design

### The pictures (R1, R3, R4)

`SettingExamples` (in `io.github.agadek.smartdiff.ui`) lists the checkbox texts that have a picture in `TEXTS`, and `of(text)` builds a `SettingExample(on, off)` for each of them. An `ExampleView` is either tree rows or editor lines; an `ExampleLine` holds `RowLabel` fragments, as the outline's rows and the label legend draw them, with a row icon, an indent, a toolbar of icons, or, for an editor line, a line number, a gutter icon and a line highlight.

The pictures reuse what the plugin draws:

- outline and Changes tree labels use `tagAttributes`, so the labels and the summary counts have the colors of their change kinds ([outline/51](../outline/51-one-color-per-kind.md));
- the hidden-changes message uses `OutlinePanel.allReviewedText`, which the outline's status line uses too;
- the gutter icons are `AllIcons.Actions.MoveTo2` and `RelationshipCountIcon.of(2)`, as [moved-code markers](../outline/13-moved-code-markers.md) and the [relationship gutter marker](../outline/19-relationship-gutter-marker.md) draw them;
- the changed-token picture highlights with `TextDiffType.MODIFIED`'s colors, and the editor lines use the editor scheme's font, background, gutter background and line number color.

`of` builds the picture each time it is called, and the popup calls it each time it opens, so a theme or scheme change shows in the next popup. Everything is Swing painting with `JBUI` scaled sizes and the IDE's icons, so HiDPI screens need no extra images.

### The help icon (R2, R5)

`SmartDiffConfigurable`'s `Row.toggle` adds a `SettingHelpIcon` instead of the UI DSL's `contextHelp` for a text in `SettingExamples.TEXTS`. It is a `JBLabel` with the same `AllIcons.General.ContextHelp` icon and carries the help as `SettingHelp.KEY`, so the settings/02 tests treat it as the other help icons.

The platform's `HelpTooltip` shows only text, so hovering the icon for 300 ms opens a `JBPopup` built with `createComponentPopupBuilder` that takes no focus and is cancelled by Esc or a click outside. While it is open, a 250 ms timer closes it once the pointer is on neither the icon nor the popup, so the pointer can move into the popup. The popup's content is the two paragraphs, then the `On` and `Off` pictures side by side, each in a framed panel with the tree's or the editor's background, on the tooltip background.

All APIs used are public, stable UI APIs in 2025.1, so the [platform API inventory](../../PLATFORM-API.md) gets no row.

### Failure

There is no runtime failure: the pictures are constants drawn with the current colors. A text added to `TEXTS` without a picture, or a renamed checkbox, fails the tests (R6).

## Tests

`SettingExamplesTest` (a `BasePlatformTestCase`):

- every text in `TEXTS` is a checkbox on the page, and `of` returns a picture exactly for them (R1, R6);
- on the page, the help icons of those checkboxes are `SettingHelpIcon`s with their checkbox's help (R1, R2);
- each setting's On and Off pictures differ (R3, R6);
- an editor picture has the editor scheme's background and a tree picture the tree's (R4);
- each popup contains the On and Off texts, the two captions and every picture line (R2).

`SettingHelpTest` keeps checking that every checkbox has exactly one help icon with its help (settings/02 R8).
