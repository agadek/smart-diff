# Hide and filter in the Changes tree: details

Status: implemented, 2026-11-06; one filter shared with the outline (R19 to R21), implemented 2026-11-25

Feature: [Hide and filter in the Changes tree](04-hide-and-filter.md)

## Design

### Where it plugs in

- `ChangesSummaryModifier`, the `vcs.changes.changesViewModifier` extension in `smartdiff-vcs.xml`, already runs while the platform builds the Local Changes and Commit trees. It reads the tree settings and decides what to put on each file row.
- `SummaryChangeNode` renders the platform's file row and, when the setting is on, appends the grey summary or reason. `DeclarationNode` renders one outline row and already exposes its label through `getTextPresentation` for speed search.
- `ChangesSummaryService` keeps the cache of computed `FileSummary` values. `FileSummary` keeps the summary text without a hidden suffix and the unfiltered outline rows, so the tree can filter and recount without asking an engine to compare again.
- `ChangesTreeFilter` is the pure pass over those rows. It returns `FilteredRows(items, hiddenCount)` and appends the hidden suffix to the summary.
- `SmartDiffSettings` holds the two toggles and the change types hidden from both the outline and the tree (R19). `SmartDiffConfigurable` shows the same settings on the Settings page.
- `smartdiff-vcs.xml` registers the new actions, so an IDE without VCS support does not load them.

### View Options actions

The target IDEs, 2025.1 and 2026.3, both expose the public `ChangesView.ViewOptions` group. The 2025.1 platform declares it in `META-INF/VcsActions.xml`, and `ChangesViewManager.createChangesToolbarActions` adds that group to the eye-icon View Options popup of the Local Changes and Commit tree. The plugin registers its actions in `smartdiff-vcs.xml` and puts them in one `SmartDiff.ChangesTree` group:

```xml
<action id="SmartDiff.ChangesTree.StructuralSummary" .../>
<action id="SmartDiff.ChangesTree.Declarations" .../>
<group id="SmartDiff.ChangesTree.HideChangeTypes" popup="true" .../>
<group id="SmartDiff.ChangesTree"><reference .../>...</group>
```

`ChangesTreeActions` adds that group to `ChangesView.ViewOptions` at runtime, so the actions sit below the platform's own "Show" options. Manual verification on IU 2025.1 and IU 2026.3 found the group on both and the SMART Diff group in it on both (`inViewOptions=true`, `inToolbar=false`). The `ChangesViewToolbar` fallback remains defensive: it is used only when the View Options group is absent or rejects plugin actions, and then the actions become toolbar buttons. The placement is idempotent, uses only public `ActionManager` and `DefaultActionGroup` API, and does not wrap the tree renderer or use `ChangesViewManager`'s internals. R1 accepts either placement.

The two toggles are `DumbAwareToggleAction`s with stable action IDs. Their `isSelected` reads `SmartDiffSettings.showChangesSummary` and `showChangesDeclarations`. Their `setSelected` writes the setting and publishes `SmartDiffSettings.CHANGED`, whose listener rebuilds every open Changes tree. The "Hide Change Types" group holds one `DumbAwareToggleAction` per `ChangeType`, with the same labels as the outline's menu. A checked item means hidden, as in the outline. All actions use `ActionUpdateThread.BGT`, so reading the settings stays off the UI thread.

### Toggles and the file row

`ChangesSummaryModifier.modifyTreeModelBuilder` reads both toggles:

| Structural Summary | Declarations | File row |
| --- | --- | --- |
| off | off | The platform's own row. The modifier returns without replacing anything. |
| on | off | The platform's row plus the grey summary or reason, with no children, so the row is a leaf again. |
| off | on | The platform's row with the declaration rows under it, and no grey text. |
| on | on | The platform's row, the grey summary or reason, and the declaration rows. |

- The modifier still considers only files that `ChangesSummaryService` can summarize: modified or moved files whose language has an engine, within the first 500 file nodes. A file with no known summary stays as the platform's row until the summary arrives, as today.
- `SummaryChangeNode.render` asks the original platform node to render itself, then appends the summary only when `showChangesSummary` is on. The existing summary text and the `not analyzed: …` reasons are both grey text; R3 hides both.
- Declaration children are added only when `showChangesDeclarations` is on and the filtered rows are not empty. `shouldExpandByDefault` stays false, so an expanded file can collapse.
- With Declarations off, the file node has no children and its selection, inclusion, checkbox, diff preview and double-click/Enter handling are the platform's. This is the path that depends on issue #111: before that fix, a file row with children could not open its diff, and the leaf check is only meaningful once the row's own behavior is fixed.
- A file with a reason instead of a summary has no rows either way; turning Declarations on does not create an empty expand arrow.

### Why declarations start off

In Local Changes and the Commit tool window people pick files and write a message. An expand arrow on every file, with rows that cannot be committed on their own, gets in the way of that, while the summary after the file name already says what changed. In a pull request or a commit people read, and the rows are the quickest way to a declaration, so they stay on there. The rows are one click away in View Options, and the choice is remembered. The former single setting stored nothing while it was on, so an earlier choice to keep them on cannot be told from the default, and Local Changes starts without them after an update too.

### The tree's filter

The tree reuses the outline's [change types](../outline/03-change-type-filter.md) and `ChangeType` enum, so the menu labels and the tags behind each type are the same. The rows kept in `FileSummary.items` are the outline's rows built without a filter. Filtering them is a pure tree pass:

1. An item is a change when it has at least one tag. Groups and containers have no tags.
2. A change is hidden when every one of its tags belongs to a hidden type. A tag that is not in any `ChangeType.tags` keeps the item shown: `UNCERTAIN`, `RENAME_CANDIDATE` and `UNANALYZED` are never hidden, and a rename candidate that also has `ADDED` or `REMOVED` stays because of its rename tag.
3. Hidden changes are removed. A hidden change whose children survive stays as a container without tags, without its note, with its title and ranges, and with the surviving children. This matches outline/03 R4.
4. Groups with no surviving children are removed. The Uncertain and Unanalyzed groups stay because their contents are never hidden.
5. The pass counts each hidden change, including a hidden change that stays as a container, into `hiddenCount`. It matches `OutlineModel.hiddenCount` for the outline.
6. When the filtered rows are empty and `hiddenCount > 0`, every change is hidden. A file with no structural changes has `hiddenCount == 0` and is not "all hidden".

The result is a `FilteredRows(rows, hiddenCount)` value. `ChangeType` has five entries, so the filter state has at most 32 combinations and no per-file recomputation is needed.

### One filter for the outline and the tree (R19 to R21)

The tree first had its own filter (decision of 2026-11-05, issue #112). The [fewer controls](../../ROADMAP.md#fewer-controls) review found that this gave two "Hide Change Types" menus and two settings groups for the same rules, each to test and to keep in step, so the tree now reads the outline's filter.

- The tree's menu, the outline's menu, the merge outline's menu and the Settings page all read and write `SmartDiffSettings.hiddenChangeTypes`. `ChangesTreeFilter.filter` takes that set. The tree's rows say `changed` for a comment-only or rewrite-only change, so the filter looks at the row's node and takes the label the outline would give it (R25). Without that, hiding comment-only changes left them in the tree while the outline hid them.
- `hiddenChangeTypes`, `hideReviewed`, `onlyReviewLater` and `onlyChangedSinceReview` are in `treeSignature`, so a change moves the tree revision and the listener rebuilds every open tree (R20). It is still not in `analysisSignature`, so the summary cache is kept (R18).
- `OutlineController.setHidden` and `MergeOutlineController.setHidden` rebuild their own rows, store the new display snapshot so their own listener sees no change, and publish `SmartDiffSettings.CHANGED`. Every other open outline rebuilds through its `settingsChanged`, and every open tree through `ChangesSummarySettingsListener` (R20). The tree's actions already published `CHANGED`.
- The settings page has one group, "Hide from the outline and the Changes tree", with the comment-only and rewrite-only boxes enabled only while those labels are marked (settings/01 R26).

**One menu (R12, R24).** `ChangesTreeFilterGroup` takes its name, section headers and choices from the constants of `OutlinePanel`, so the two menus cannot drift apart. The header above "Clear Filter" says where else the filter applies, because clearing it in one place changes the other. The group keeps the action ID `SmartDiff.ChangesTree.HideChangeTypes`, so a customised menu still finds it. `ChangesTreeFilter.filter(items, settings)` is the one place that reads the filter, for the file rows and for the caret follow (changes-tree/05 R10).

**Migration (R21).** `SettingsState.hiddenChangesTreeChangeTypes` stays as a field only so a stored value can be read. `SmartDiffSettings.loadState` moves it: when the outline's stored filter is empty and the tree's is not, the tree's value becomes `hiddenChangeTypes`; when both are set, the outline's value wins, because it is the one the outline and the SMART Diff viewer already follow. The field is then cleared, so it is never written again. Taking the union instead would hide changes in the outline that the user never hid there, against product rule P3.

### Summary line and all hidden

`FileSummary` keeps the summary text that the service computes without a filter, for example `2 changed · 1 added`. The modifier adds the suffix from the filter pass:

- no hidden changes: the summary is unchanged;
- some hidden changes: `· N hidden`;
- every change hidden: `· all hidden`, and the file has no declaration rows.

The base summary still counts every change, because it is computed before filtering. The hidden count counts changes, not labels, exactly as in the outline. A file whose summary is a reason has no rows and no hidden suffix. A file whose every change is hidden remains in the tree, selectable, includable and openable, because the filter only removes declaration rows (product rule P3).

### Settings and rebuilds

`SmartDiffSettings.SettingsState` gains:

| Field | Default | Meaning |
| --- | --- | --- |
| `localChangesDeclarations` | `false` | Show the declaration rows under each file, through the accessor `showChangesDeclarations`; the tree's "Declarations" toggle (R23) |
| `reviewTreeDeclarations` | `true` | The same for review trees, through `showReviewTreeDeclarations` (changes-tree/07 R12) |
| `showChangesDeclarations` | `true` | The former setting for both kinds of tree; read once when it is off, then cleared (changes-tree/07 R23) |
| `hiddenChangesTreeChangeTypes` | `""` | The former tree filter; read once to migrate it into `hiddenChangeTypes`, then cleared (R21) |

`showChangesSummary` already exists and keeps its `true` default. Before R19 the tree's filter was the separate `hiddenChangesTreeChangeTypes` field; it is now the shared `hiddenChangeTypes`, parsed the same way: unknown names are ignored, and an empty value means nothing is hidden. It starts empty, which keeps product rule P3.

The Settings page adds a "Show declarations in the Changes tree" checkbox under the existing summary checkbox. Its change type checkboxes are the one "Hide from the outline and the Changes tree:" group (R19, settings/01 R26). Both the page and the tree actions bind to the same accessors, so changing either place changes the other after the page is applied or the action runs. The existing comment that hidden changes still count in the summary applies to both filters.

Rebuilds go through `refreshChangesView`, which publishes `ChangesViewModifier.TOPIC`; the modifier runs again and reuses the cached `FileSummary`. The cache is not cleared for the two toggles or the tree's filter. To keep the existing "engine or limit change gives a new summary" behavior without clearing on every Apply:

- `SmartDiffSettings` marks a revision when an analysis-affecting setting changes: the limits and the formatting-only layout, which changes the cached rows. Display-only settings such as the two toggles, the shared filter, the outline toggle and the merge settings do not mark it.
- `EngineDefaults` marks a revision when a language's engine changes.
- `ChangesSummaryService` records the `AnalysisStamp` made from both revisions and the confidence policy with the cache entries it guards. Both `summaries()` and `settingsChanged()` compare the current stamp with the recorded one and clear the cache when it differs. A request also carries its stamp, so a comparison that finishes after the cache was cleared is not stored under the new stamp.
- `ChangesSummarySettingsListener` keeps only the last tree and analysis revisions, engine revision and confidence value it saw, to decide whether a change affects the tree; it holds no summaries. On `SmartDiffSettings.CHANGED` it asks each open project's existing service to apply the current stamp, then rebuilds every open project's tree when the tree display/filter revision, an analysis revision, `EngineDefaults.revision` or the confidence policy changed; it skips the rebuild when only the caret-follow setting or another display-only outline or merge setting changed (changes-tree/05 R4, settings/01 R14).

The toggle and filter actions publish the same `CHANGED` event, so they rebuild every open tree, but they do not move an analysis revision and do not clear the cache. A test with a counting engine checks that a toggle or filter change leaves the call count unchanged; an engine or limit change still recomputes.

### Speed search

The tree already asks each node for `getTextPresentation`; `DeclarationNode` returns `item.label`, which includes the title and the labels, for example `method isEmpty()  added`. The filtered rows keep their labels, so speed search finds a shown declaration row by its label. A row the filter hides is not in the tree and is not found; with Declarations off there are no declaration rows to find. No new speed-search component is added.

### Dependencies and interactions

- **Issue #111 (file row double-click and Enter):** R4 and the "Declarations off" path assume the platform's file row behavior, including opening a diff from a file that used to have children. This feature should land after #111, and its tests should run against the fixed behavior. #111 also covers file rows with Declarations on, which still have children.
- **Issue #110 (tree follows the caret):** the caret-to-row selection uses the filtered rows. If the declaration under the caret is hidden by the tree's filter, or the declaration rows are off, the nearest shown row above is selected, as in [changes-tree/02](02-changes-tree-declarations.md) R12; if there is none, the file row is selected (changes-tree/05 R10).

## Tests

The tests name the requirement they check, for example `// changes-tree/04-hide-and-filter R7`. They build trees with `TreeModelBuilder` and the platform's `NoneChangesGroupingFactory`, as `ChangesSummaryTest` does. The tree tests use a scripted test engine that reports a changed, an added, a moved and a formatting-only method under an unchanged class, and a counting engine where a comparison must not run. The row rules are checked directly on `ChangesTreeFilter` in `OutlineModelTest`, which also covers removed changes.

| Requirement | Check |
| --- | --- |
| R1 | `ChangesTreeFilterTest` `test the view options group has the smart diff toggles and filter`: the group is in `ChangesView.ViewOptions`; `test the toolbar is the fallback when the view options group is absent`: the defensive placement rule; M1 verifies the eye menu on both target IDEs. |
| R2 | `ChangesTreeFilterTest` `test the summary and declaration toggles are independent`: all four combinations of the two settings give the expected summary and rows. |
| R3 | `ChangesTreeFilterTest` `test the structural summary toggle hides the grey text and keeps the rows`: a rendered file row has no summary or reason text, and its declaration children remain. |
| R4 | `ChangesTreeFilterTest` `test declarations off makes each file a leaf and leaves the row to the platform`: the file node is a leaf with no children, and `DeclarationNodeAction` leaves the row to the platform; M3 checks double-click and Enter after #111. |
| R5 | `SmartDiffSettingsTest` `test the changes tree toggles share the settings page values`; `ChangesTreeFilterTest` `test a tree toggle writes the same setting as the settings page` |
| R6 | `ChangesTreeFilterTest` `test toggling rebuilds without another comparison`: a counting engine runs once per file, and changing a toggle leaves the count unchanged; `test the first analysis setting change clears the cache`, `test a setting changed before the listener is created still clears the cache`, `test summaries clear the cache when the analysis stamp changes` |
| R7 | `OutlineModelTest` `test the tree filter hides each change type`; `test a shown change with a hidden child stays with its own labels in the tree`; `ChangesTreeFilterTest` `test a shown change with a hidden child stays with its own labels in the tree` |
| R8 | `OutlineModelTest` `test hiding changed also hides a signature change from the tree` |
| R9 | `OutlineModelTest` `test a change with one shown label stays in the tree`; the same shown-change regression above |
| R10 | `OutlineModelTest` `test a hidden container with a shown child stays without labels in the tree` |
| R11 | `OutlineModelTest` `test uncertain rename candidate and unanalyzed rows are never hidden from the tree` |
| R12 | `ChangesTreeFilterTest` `test the filter has the outline filter's name, sections and entries`: the group has one toggle per `ChangeType` and lives in the same action group as the toggles, and its description says when changes are hidden; M1 checks it in the running IDE. |
| R13 | `ChangesTreeFilterTest` `test the tree summary counts hidden changes and ends with the hidden count`: `· 2 hidden`; the base counts do not change. |
| R14 | `ChangesTreeFilterTest` `test a file whose changes are all hidden stays with all hidden in its summary and no rows`: the file remains in the tree, has no children, is still includable, and ends with `· all hidden`. |
| R15 | `ChangesTreeFilterTest` `test speed search text of a declaration row is its label`: `getTextPresentation` equals the outline label for shown rows, and a hidden row is absent. |
| R16 | Retired; replaced by R19. |
| R17 | Retired; replaced by R19. |
| R18 | `ChangesTreeFilterTest` `test changing the filter rebuilds without another comparison`: a counting engine runs once per file, and changing the filter leaves the count unchanged. |
| R19 | `SmartDiffSettingsTest` `test the outline and the Changes tree share one filter`: the filter starts empty and only `hiddenChangeTypes` is written; `ChangesTreeFilterTest` `test the tree filter is the outline's filter`: the tree's menu writes and reads the outline's setting. |
| R20 | `ChangesTreeFilterTest` `test the tree filter is the outline's filter`; `OutlineIntegrationTest` `test hiding a change type in the outline tells the Changes trees and the other outlines`: one `CHANGED` event, the tree revision moves and a second open outline drops its added row; `SmartDiffSettingsTest` `test only the changes tree and analysis settings move the tree revision`; `ChangesSummarySettingsListenerTest` `test the change type filter rebuilds the review trees` |
| R21 | `SmartDiffSettingsTest` `test a stored tree filter moves into the shared filter only when the outline's is empty` |
| R24 | `ChangesTreeFilterTest` `test the filter has the outline filter's name, sections and entries`, `test the filter's Show choices and Clear Filter change the shared filter and rebuild the trees`; `ReviewProgressTest` `test changes-tree 04 R24 …` |
| R25 | `ChangesTreeFilterTest` `test the filter offers comment-only and rewrite-only only while they are marked`, `test hidden comment-only and rewrite-only changes leave the tree while they are marked` |
| R23 | `SmartDiffSettingsTest` `test defaults`; `ChangesTreeFilterTest` `test a new installation leaves the files of the Changes tree as leaves` |

### Manual checks

M1 is the View Options placement check and M2 checks the toggles; the rest cover behavior that a platform test cannot see end to end.

| Check | Steps |
| --- | --- |
| M1 View Options placement | On IU 2025.1 and IU 2026.3, in Local Changes and in the Commit tool window, click the eye icon and confirm "Structural Summary", "Declarations" and the "SMART Diff Filter" submenu appear below the platform's own options. Verified on both: `inViewOptions=true`, `inToolbar=false`. The toolbar fallback is defensive only and is not expected when the group exists (R1, R12). |
| M2 Toggles rebuild at once | Toggle each action and watch the tree change without a comparison progress bar or a recomputed summary. Confirm the other toggle and the filter keep their state (R2, R6). |
| M3 Declarations off | Turn Declarations off: no file has an expand arrow; double-click and Enter on a summarized file row open its diff as for a file without a summary; selection, checkbox and commit include the file only. Turn it on: children return and the file row keeps its diff behavior (R4; after #111). |
| M4 Structural Summary off | Turn Structural Summary off: no grey summary after any file, and a file with a reason shows no grey reason either; if Declarations is on, its rows remain (R3). |
| M5 Settings page mirrors the tree | Open Settings \| Tools \| SMART Diff. Confirm the same two checkboxes and the one "Hide from the outline and the Changes tree" group. Change one place, apply, and confirm the tree, the outline and the page agree (R5, R19). |
| M6 Filter rules | Hide each type in turn. Confirm hiding changed also hides a signature change; a moved and changed method stays while either type is shown; uncertain, rename candidate and unanalyzed rows never disappear; a hidden container with shown children stays without labels (R7 to R11). |
| M7 Hidden counts and all hidden | Hide one type with two matching changes: the summary ends `· 2 hidden` and keeps its full counts. Hide every type for a file whose changes are all of those types: it stays in the tree, is still included in the commit, has no rows, and its summary ends `· all hidden` (R13, R14). |
| M8 Shared filter and persistence | Hide changed in the tree, then open a diff: its outline hides changed rows too. With the diff and the Local Changes tree both open, show changed again from the outline's menu: the tree's changed rows come back at once. Restart the IDE and confirm the filter and both toggles are remembered (R19, R20). Starting from a profile saved by 0.4.x with only a tree filter set, confirm the outline now hides the same types (R21). |
| M9 Speed search | Type a shown declaration's name in the tree: the row is found. Hide its type or turn Declarations off: the row is not found (R15). |

Both target IDEs expose the View Options group, so M1 checks the eye menu on each; the toolbar fallback is only for a build where the group is absent or rejects the actions. The filter stays enabled while Declarations are off, so the user can set it before turning the rows on. Turning Declarations back on uses the rebuilt tree, with files and containers collapsed as changes-tree/02 R6 describes.
