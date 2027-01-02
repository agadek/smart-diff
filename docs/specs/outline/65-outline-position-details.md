# Outline position: details

Status: implemented, 2027-01-02

**Feature:** [Outline position](65-outline-position.md)

## Design

### The setting (R1, R11)

`SmartDiffSettings.outlinePosition` stores an `OutlinePosition` name, `RIGHT`, `LEFT` or `BELOW`; an unknown name reads as `RIGHT`. The "Outline" page binds it to a `buttonsGroup` of three radio buttons, as "Formatting-only changes" is bound. It is not a `PresetSwitch`, so no preset sets it (R11).

### The splitter (R2 to R7)

`insertOutlineSplitter` reads the position once and builds an `OutlineSplitter`, a `OnePixelSplitter` that knows where the outline goes:

| Position | Orientation | First component | Second component | Proportion key | Default |
| --- | --- | --- | --- | --- | --- |
| `RIGHT` | side by side | editors | outline | `<key>` | 0.75 |
| `LEFT` | side by side | outline | editors | `<key>.left` | 0.25 |
| `BELOW` | stacked | editors | outline | `<key>.below` | 0.7 |

`<key>` is the key the host passed, `smartdiff.outline.proportion` or `smartdiff.merge.outline.proportion`, so the right position keeps the sizes remembered before this feature (R2, R6). The proportion is always the first component's share, so each default gives the outline a quarter of the width or 30 percent of the height (R7).

Controllers set `splitter.outline` instead of `secondComponent`, and `splitter.editors` is the component the editors sit in. `removeOutlineSplitter` puts `editors` back, whatever the position.

The position is read when the viewer is built, so a viewer that exists keeps its layout, and the next file of a diff window, which builds a new viewer, uses the new position (R5).

### The strip (R8, R9)

`OutlinePosition.stripEdge` is `BorderLayout.EAST`, `WEST` or `SOUTH`. `insertOutlineSplitter` puts the splitter in its own `host` panel, which takes the viewer's centre, and `OutlineController.addStrip` adds the strip at that edge of `host`. The platform panel's own edges stay as they were: `DiffPanelBase` keeps its bottom panel at `SOUTH`, which the strip below the code would otherwise replace. `OutlineStrip` takes the position: below the code it is 24 px high and fills the width, with the count to the right of the icon; otherwise it is 24 px wide, with the count under the icon.

### Narrow windows (R10)

`OutlineController.diffShown` returns at once when the splitter is stacked.

### Minimum size (R12)

The outline panel keeps its minimum width (outline/09) in every position. Below the code, the width is the diff's own, so the minimum only matters while the window is narrower than 200 px.

`OutlinePanel` and `MergeOutlinePanel` report their minimum through `outlineMinimumSize`. When the panel's parent is a stacked `OutlineSplitter`, the height is capped at 100 px, scaled, because the splitter honors the minimum and the header, find field and status lines together can be taller than 30 percent of a short window. 100 px leaves the header and a few rows.

## Tests

| Requirement | Test |
| --- | --- |
| R1, R11 | `SmartDiffSettingsTest` `test outline 65 R1 the position defaults to the right and survives a reload`; `SettingsPresetsTest` `test outline 65 R11 presets keep the position` |
| R2, R3, R4, R7 | `OutlineSplitterTest` `test outline 65 R2 R3 R4 R7 each position places the outline and its default size` |
| R3, R4, R8 | `OutlineIntegrationTest` `test outline 65 R3 R4 R8 the outline and its strip follow the position` |
| R4 | `MergeOutlineIntegrationTest` `test outline 65 R4 the merge outline sits below the code` |
| R5 | `OutlineIntegrationTest` `test outline 65 R5 a new position applies to the next file` |
| R6 | `OutlineSplitterTest` `test outline 65 R6 each position remembers its own size` |
| R9 | `OutlineIntegrationTest` `test outline 65 R9 the strip below the code is a horizontal bar` |
| R10 | `OutlineIntegrationTest` `test outline 65 R10 a narrow diff keeps the outline below the code` |
| R8 | `OutlineIntegrationTest` `test outline 65 R8 the strip leaves the viewer's bottom panel in place` |
| R12 | `OutlineIntegrationTest` `test outline 65 R12 below the code the outline can be made short`; `MergeOutlineIntegrationTest` `test outline 65 R4 the merge outline sits below the code` |
