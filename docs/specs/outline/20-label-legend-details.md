# Label legend: details

Status: implemented, 2026-12-01

**Feature:** [Label legend](20-label-legend.md)

## Design

### The button (R2)

A `DumbAwareAction` "What the Labels Mean", icon `AllIcons.Actions.Help`, tooltip "What the labels mean" and no description, which the tooltip would show as a second, identical line. With the [compact outline header](15-compact-outline-header.md) on, it is in the compact toolbar before the overflow button; with it off, in the classic toolbar before Settings. Its `update` hides it while this feature's setting is off (R11).

### The legend (R3 to R8)

A `JBPopupFactory.createComponentPopupBuilder(panel, null)` popup, movable, `setCancelOnClickOutside(true)` and `setCancelKeyEnabled(true)` so Esc and a click outside close it (R3), shown under the button.

The panel is a grid with one line per entry: the label drawn by `appendItem`'s own colour mapping into a `SimpleColoredComponent` (so it looks as in the rows, R4), then the explanation. Entries come from `LabelLegend.entries()`, which lists:

- every `Tag` the outline renderer can produce (`changed`, `signature changed`, `added`, `removed`, `moved`, `formatting-only`, `comment-only`, `rewrite-only`, `rename candidate`, `usages renamed`, `uncertain`, `unanalyzed` and any others in the enum), the reviewed check mark `✓`, and one example title for each relationship kind of the [refactorings view](../../GLOSSARY.md#refactorings-view), such as `extracted b() from a()`, made by `RefactoringsModel.title` as a row's is (R4);
- `high`, `medium` and `low`, and the colours of changed, added and removed rows (R5).

The entries are keyed by the same enums and constants the renderer uses (`Tag`, `RelationshipKind`, `Confidence`), and `LabelLegendTest` fails when a value of those enums has no entry, so a new label can't ship without a legend line. `comment-only` and `rewrite-only` get "(opt-in)" while their setting is off (R6). The explanation texts are in `LabelLegend`, written from the dictionary entries' first sentence in plain words. Each entry also names its dictionary term: the label itself where the names match (`changed` → Changed, `formatting-only` → Formatting-only), and an explicit mapping where they differ (`usages renamed` → Usage, `reviewed` → Reviewed mark, `high`, `medium` and `low` → Confidence, `signature changed` → Signature changed, the row colours → Change type, and the relationship kinds → Rename candidate, Moved, Kind change, Extraction, Inlining and Code move). `LabelLegendTest` reads `docs/GLOSSARY.md` from the repository at test time, collects its `###` headings, and fails when an entry's term has no heading (R7), so renaming or removing a dictionary entry fails the build. Whether an explanation still agrees in meaning with its entry is a review check, not a test.

The last line is a `HyperlinkLabel` "More in the documentation" that calls `BrowserUtil.browse` with the project README's feature section URL on GitHub (R8). The plugin itself makes no network request.

### The first-run notice (R9, R10)

A banner in the look of an editor notification (`JBUI.CurrentTheme.Banner.INFO_BACKGROUND`; `EditorNotificationPanel` itself has one line, which a narrow outline cuts off) added under the whole header, above the [find field](18-find-in-outline.md) and the rows, with the text "New to SMART Diff?", the link "See what the labels mean" that opens the legend, and a close icon, the link on a line of its own (R9). The unanalyzed banner belongs to the header and stays above it. The notice has no minimum width of its own, so it never widens the outline. It shows once an outline has reached `OutlineState.Shown` with at least one row while `SettingsState.labelLegendHintShown` is false, and then stays through later comparisons. Closing it or opening the legend (from anywhere) sets `labelLegendHintShown = true` in the application-level settings, which removes the notice from every open outline (R10). `labelLegendHintShown` is a hidden setting, not a checkbox.

### Setting (R1, R11, R12)

`SettingsState.labelLegend = true`, checkbox "Show label legend and first-run hint" in the "Interface" group (settings/01 R34). Off: the action is hidden and the notice is not added (R11). Switching updates open outlines' toolbars and notices without comparing (R12).

## Tests

| Requirement | Check |
| --- | --- |
| R1 | `SmartDiffSettingsTest` `test outline 20 R1 the legend is on by default`; `SmartDiffConfigurableTest` `test outline 20 R1 the legend checkbox is in the Interface group and is stored` |
| R2, R11 | `OutlineIntegrationTest` `test outline 20 R2 R11 the help button shows only while the setting is on`, in both header variants; `test outline 15 R8 row 1 fits the minimum width` with the button |
| R3 | `OutlineIntegrationTest` `test outline 20 R3 the legend opens and closes` |
| R4, R5, R6 | `LabelLegendTest`: every `Tag`, `RelationshipKind` and `Confidence` has an entry; colours listed; opt-in marked while off |
| R7 | `LabelLegendTest` `test outline 20 R7 each entry names a dictionary heading`: reads `docs/GLOSSARY.md` and checks every entry's term against its `###` headings |
| R8 | `LabelLegendTest` `test outline 20 R8 the documentation link` (URL, no request made) |
| R9, R10 | `OutlineIntegrationTest` `test outline 20 R9 R10 the notice shows once` |
| R12 | `OutlineIntegrationTest` `test outline 20 R12 switching does not compare again` |

Manual check: a fresh sandbox IDE shows the notice on the first diff; the legend in light and dark themes; the notice doesn't come back after closing it.
