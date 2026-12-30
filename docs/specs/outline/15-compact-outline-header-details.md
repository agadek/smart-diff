# Compact outline header: details

Status: implemented, 2026-11-30; amended 2026-12-24; R2 and R6 amended 2026-12-30

**Feature:** [Compact outline header](15-compact-outline-header.md)

## Design

### The header (R2, R3, R9)

`OutlinePanel` builds one `BorderLayout` header with a toolbar `SmartDiffOutline`. The classic header and the setting that brought it back were removed with [a roomier outline](53-roomier-outline-details.md).

- **Row 1:** a `BorderLayout` with, in the east, `engines` and the toolbar `SmartDiffOutline` holding `viewAction`, `filter`, `kindsAction` and an overflow group. The west stays empty; the file name is not added, since the diff's own title already shows it.
- **Overflow group (R6, R7):** a `DefaultActionGroup` with `isPopup = true`, icon `AllIcons.Actions.More`, text "More", holding `refresh`, `settingsAction`, a separator and `minimiseAction`, the same action instances, so their `update` logic and shortcuts are unchanged. The platform's popup shows a shortcut next to an action that has one in the keymap.
- **Hide button (R2):** `hideAction`, with `AllIcons.General.HideToolWindow`, is the toolbar's last action, after the overflow group, where a tool window's header has its Hide button. It is not in the overflow group.
- **Row 2:** the summary component, then `usageNote`.

The summary component is a `SimpleColoredComponent` wrapped so it wraps lines: it is a `JBLabel` in HTML mode (`<html>` with one `<span>` per part, coloured) with `setAllowAutoWrapping(true)`, so a long summary takes a second line instead of an ellipsis (R3). `setAllowAutoWrapping` alone does not give an HTML label the height of its wrapped lines, so the component computes its preferred height for the panel's width, and the panel asks again when its width changes. Each part's `<span>` has `white-space:nowrap`, so a line breaks only at a separator and the text keeps its normal spaces (R12). Its accessible name is the plain summary text.

### Colours (R4, R5)

`OutlineModel.summary` joins `summaryParts` with ` · `. A new `OutlineModel.summaryParts(...)`, made public with the same arguments, returns the parts as `SummaryPart(text, tag: Tag?, role: SummaryRole?)`, and `summary` keeps returning `parts.joinToString(" · ") { it.text }`, so the text is the same (R4). A result with no structural change has the single part `No structural changes`, and the controller adds `generated` as a part. Each part's colour comes from the same mapping `appendItem` uses for a [label](../../GLOSSARY.md#label), `tagColor`, or from the part's `role` for `extracted`, `inlined` and `changed since review`; every other part, such as `N/M reviewed`, the hidden count and the engine note, takes `LabelColors.secondary()` (R5; [outline/51](51-one-color-per-kind-details.md)). The mapping is one function shared with `appendItem`, so the two never disagree. Text keeps the meaning on its own, so colour is never the only signal ([P8](../README.md#product-scope)).

### Width (R8)

Row 1 holds at most five buttons (the view dropdown, Filter, the [label legend](../../GLOSSARY.md#label-legend)'s help button from [outline/20](20-label-legend.md), the overflow button and Hide) and the engine dropdown, narrower than the former single row of seven buttons. `outlineMinimumWidth()` stays the fixed 200 px floor of [outline/09](09-outline-minimum-width-details.md); `OutlinePanel.getMinimumSize()` is the larger of it and the header's computed minimum. Row 1's minimum is its preferred width, so the panel's minimum grows past 200 px when the dropdown and the buttons need it. The wrapping summary has no minimum width of its own.

## Tests

| Requirement | Check |
| --- | --- |
| R2, R6, R7 | `OutlineIntegrationTest` `test outline 15 R2 R6 R7 the compact header's buttons and overflow menu` and `test outline 15 R2 R6 R7 the overflow menu's actions work`: the compact toolbar lists the view toggle, both filters and the overflow group; the Hide button is last; the overflow group lists Refresh, Settings and Minimize, without Hide |
| R3 | `OutlineIntegrationTest` `test outline 15 R3 the summary wraps instead of being cut off`: at the minimum width, the summary component's preferred height grows and its text has no ellipsis |
| R4, R5 | `OutlineModelTest` `test outline 15 R4 R5 summary parts keep the text and carry their colours`: the joined parts equal `summary`; `changed`, `added`, `removed` parts carry their tag, the rest none; `OutlineIntegrationTest` `test outline 15 R4 R5 the compact summary has the rows' colours` |
| R8 | `OutlineIntegrationTest` `test outline 15 R8 row 1 fits the minimum width`: in the refactorings view, with the engine dropdown shown and, once outline/20 is built, its help button present |
| R9 | `OutlineIntegrationTest` `test outline 15 R9 and outline 53 R2 the usage note stays under the summary and nothing else does` |
| R12 | `OutlineIntegrationTest` `test outline 15 R3 the summary wraps instead of being cut off`: at every width from the minimum to one line, a part's first and last characters are on the same line |

Manual check: in light and dark themes, a Java diff with changed, added, removed and extracted declarations shows the coloured, unclipped summary; the overflow menu's actions work.
