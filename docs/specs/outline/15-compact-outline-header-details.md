# Compact outline header: details

Status: implemented, 2026-11-30

**Feature:** [Compact outline header](15-compact-outline-header.md)

## Design

### Today's header

`OutlinePanel.init` builds `header` as a `BorderLayout`: in the centre a panel with `summary` (north) and `usageNote` (south), in the east `actions` (the `engines` combo box and the `SmartDiffOutline` toolbar with `viewAction`, `filter`, `kindsAction`, `refresh`, `settingsAction`, `minimiseAction`, `hideAction`), and `banner` in the south. The summary label shares the row with the toolbar, so in a normal window it is cut off.

### The compact header (R2, R3, R9)

`OutlinePanel` builds both headers once and swaps them on the `compactOutlineHeader` setting, so switching needs no rebuild of the tree (R11). Both stay in one `BorderLayout`, which leaves out the hidden one, so the hidden header never adds to the height or the minimum width. `engines`, `usageNote` and `banner` are single components and move to the header that is shown; each header has its own summary component and toolbar:

- **Row 1:** a `BorderLayout` with, in the east, `engines` and a second toolbar `SmartDiffOutlineCompact` holding `viewAction`, `filter`, `kindsAction` and an overflow group. The west stays empty; the file name is not added, since the diff's own title already shows it.
- **Overflow group (R6, R7):** a `DefaultActionGroup` with `isPopup = true`, icon `AllIcons.Actions.More`, text "More", holding `refresh`, `settingsAction`, a separator, `minimiseAction` and `hideAction`, the same action instances, so their `update` logic and shortcuts are unchanged. The platform's popup shows a shortcut next to an action that has one in the keymap; Hide has none of its own, and the outline toggle's shortcut is not on it, so none is added by hand.
- **Row 2:** the summary component, then `usageNote`, then `banner`.

The summary component is a `SimpleColoredComponent` wrapped so it wraps lines: it is a `JBLabel` in HTML mode (`<html>` with one `<span>` per part, coloured) with `setAllowAutoWrapping(true)`, so a long summary takes a second line instead of an ellipsis (R3). `setAllowAutoWrapping` alone does not give an HTML label the height of its wrapped lines, so the component computes its preferred height for the panel's width, and the panel asks again when its width changes. Each part's `<span>` has `white-space:nowrap`, so a line breaks only at a separator and the text keeps its normal spaces (R12). Its accessible name is the plain summary text.

### Colours (R4, R5)

`OutlineModel.summary` joins `summaryParts` with ` · `. A new `OutlineModel.summaryParts(...)`, made public with the same arguments, returns the parts as `SummaryPart(text, tag: Tag?)`, and `summary` keeps returning `parts.joinToString(" · ") { it.text }`, so the text is the same (R4). A result with no structural change has the single part `No structural changes`, and the controller adds `generated` as a part. Each part's colour comes from the same mapping `appendItem` uses for a [label](../../GLOSSARY.md#label): `changed` and `signature changed` take `TextDiffType.MODIFIED`'s marker colour, `added` `INSERTED`'s, `removed` the red of [outline/01](01-structural-outline.md) R29 (`REMOVED_COLOR`, since `DELETED`'s marker colour is grey in the bundled themes); every other part, including `extracted`, `moved`, `formatting-only`, `N of M reviewed`, the hidden count and the engine note, stays `UIUtil.getContextHelpForeground()` (R5). The mapping is one function shared with `appendItem`, so the two never disagree. Text keeps the meaning on its own, so colour is never the only signal ([P8](../README.md#product-scope)).

### Width (R8)

Row 1 holds at most six buttons (view toggle, two filters, the [label legend](../../GLOSSARY.md#label-legend)'s help button from [outline/20](20-label-legend.md) and the overflow button) and the engine dropdown, narrower than today's single row of seven buttons. `outlineMinimumWidth()` stays the fixed 200 px floor of [outline/09](09-outline-minimum-width-details.md); `OutlinePanel.getMinimumSize()` is the larger of it and the visible header's computed minimum. Row 1's minimum is its preferred width, so the panel's minimum grows past 200 px when the dropdown and the buttons need it. The wrapping summary has no minimum width of its own.

### Setting (R1, R10, R11)

`SettingsState.compactOutlineHeader = true`, property `SmartDiffSettings.compactOutlineHeader`, checkbox "Compact outline header" in the new "Interface" group of `SmartDiffConfigurable` (settings/01 R29). Open outlines listen to the settings change the way outline/10 describes and swap the header card; no comparison starts. With the setting off the panel uses today's header component, unchanged (R10).

## Tests

| Requirement | Check |
| --- | --- |
| R1 | `SmartDiffSettingsTest` `test outline 15 R1 the compact header is on by default`; `SmartDiffConfigurableTest` `test outline 15 R1 the compact header checkbox is in the Interface group and is stored` |
| R2, R6, R7 | `OutlineIntegrationTest` `test outline 15 R2 R6 R7 the compact header's buttons and overflow menu` and `test outline 15 R2 R6 R7 the overflow menu's actions work`: the compact toolbar lists the view toggle, both filters and the overflow group; the overflow group lists Refresh, Settings, Minimise and Hide; the union equals the classic toolbar's actions |
| R3 | `OutlineIntegrationTest` `test outline 15 R3 the summary wraps instead of being cut off`: at the minimum width, the summary component's preferred height grows and its text has no ellipsis |
| R4, R5 | `OutlineModelTest` `test outline 15 R4 R5 summary parts keep the text and carry their colours`: the joined parts equal `summary`; `changed`, `added`, `removed` parts carry their tag, the rest none; `OutlineIntegrationTest` `test outline 15 R4 R5 the compact summary has the rows' colours` |
| R8 | `OutlineIntegrationTest` `test outline 15 R8 row 1 fits the minimum width`: in the refactorings view, with the engine dropdown shown and, once outline/20 is built, its help button present |
| R9 | `OutlineIntegrationTest` `test outline 15 R9 usage note and banner stay under the summary` |
| R10 | `OutlineIntegrationTest` `test outline 15 R10 with the setting off the header is unchanged`: the classic toolbar's action list and the summary label's text are as on main |
| R11 | `OutlineIntegrationTest` `test outline 15 R11 switching the setting swaps the header without comparing again`: the comparison count is unchanged |
| R12 | `OutlineIntegrationTest` `test outline 15 R3 the summary wraps instead of being cut off`: at every width from the minimum to one line, a part's first and last characters are on the same line |

Manual check: in light and dark themes, a Java diff with changed, added, removed and extracted declarations shows the coloured, unclipped summary; the overflow menu's actions work.
