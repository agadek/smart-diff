# Feature specifications

One file per feature, in one folder per context, plus a details file for each new feature, written as described in the [specification guide](../SPEC-GUIDE.md). Key words link to the [glossary](../GLOSSARY.md).

## Product scope

SMART Diff adds a [structural outline](../GLOSSARY.md#structural-outline) to the IntelliJ diff. It shows which [declarations](../GLOSSARY.md#declaration) changed and how, and the [native diff](../GLOSSARY.md#native-diff) stays the detail view and the fallback. These rules hold for every feature below:

- **P1** No source code leaves the computer, it reaches no process but the IDE and the plugin's own helpers, and the plugin sends no telemetry.
- **P2** The plugin never claims that two versions behave the same. An opt-in [equivalence rule](../GLOSSARY.md#equivalence-rule) claims only the rewrite it names ([ADR 0012](../adr/0012-opt-in-equivalence-rules.md)).
- **P3** The plugin never hides a change by default, and every change stays reachable in the native diff.
- **P4** The plugin never edits code, resolves merge conflicts or applies patches.
- **P5** Unsupported, malformed or oversized files still open in the native diff.
- **P6** The plugin works in IntelliJ Platform 2025.1 and newer, checked by Plugin Verifier on 2025.1 and the latest release.
- **P7** Comparisons never run on the UI thread, and the IDE stays responsive.
- **P8** The outline is usable from the keyboard, every row has an accessible name, and labels never rely on color alone.

Out of scope for now: AI explanations, cloud processing, syntax-tree matching inside a declaration (changed tokens are highlighted by [fine-grained differencing](declarations/10-fine-grained-differencing.md)), and cross-file refactoring detection other than [moves of whole declarations across files](relationships/09-moves-across-files.md), [methods extracted into another file](relationships/10-extractions-across-files.md), [pull up and push down](relationships/14-pull-up-and-push-down.md), and [grouped moves](relationships/15-grouped-moves-across-files.md). Later work is in the [roadmap](../ROADMAP.md).

### Change labels

The outline and the Changes tree use one set of [labels](../GLOSSARY.md#label). The full semantics are in [declarations/06](declarations/06-change-labels.md).

| Label | Meaning | Summary count | Can be hidden |
| --- | --- | --- | --- |
| added | No counterpart on the old side | added | yes |
| removed | No counterpart on the new side | removed | yes |
| changed | A matched declaration whose content differs beyond formatting | changed | yes |
| signature changed | The parameter types differ; the declaration is also changed | changed | yes |
| kind change | The kind differs, shown as `trait → class Shape`; also signature changed | changed | yes |
| moved | The container or order among siblings differs | moved | yes |
| formatting-only | Only whitespace the language treats as insignificant differs | formatting-only | yes |
| comment-only | Opt-in, outline only: only comments, and possibly formatting, differ; otherwise the declaration is changed ([outline/11](outline/11-comment-only-changes.md)) | comment-only | yes, while the option is on |
| rewrite-only | Opt-in, outline only: only rewrites an enabled equivalence rule names, and possibly formatting, differ; otherwise the declaration is changed ([declarations/08](declarations/08-equivalence-rules.md)) | rewrite-only | yes, while the option is on |
| extraction | An added declaration linked to code removed from a changed declaration | extracted, not added | as added |
| rename candidate | A removed and an added declaration paired by similar content, with no grouped usage to confirm the pairing | rename candidate | never |
| renamed | A rename candidate whose grouped usages confirm the pairing, such as `method total → sum()  renamed, 12 usages` ([relationships/04](relationships/04-rename-grouping.md) R25) | renamed | never |
| usages renamed | A declaration whose only changes are usages renamed with it | usages renamed | never; a declaration with grouped usages is also never hidden |
| uncertain | The counterpart cannot be determined unambiguously | uncertain | never |
| unanalyzed | The content could not be classified, though presence and kind are known | unanalyzed | never |

The summary counts every change, hidden or not, and ends with how many are hidden. The outline and the Changes tree share one remembered filter. Signature changes and kind changes count as changed; an extraction counts as extracted instead of added. A declaration with grouped usages is never hidden, even when its other labels are a hidden type: a declaration whose only changes are grouped usages counts as `usages renamed`, shown as `1 with usages renamed`, and the rename row shows `12 usages`. The [relationship model](relationships/02-relationship-model.md) keeps these labels when it replaces the extraction and rename fields, and [rename grouping](relationships/04-rename-grouping.md) adds the usage count and `usages renamed` without hiding a change.


## Engines

| Feature | Status |
| --- | --- |
| [01 Comparison engines](engines/01-comparison-engines.md) | implemented, 2026-10-21 |
| [02 Engine contract](engines/02-engine-contract.md) | implemented, 2026-10-21 |
| [03 Analysis limits](engines/03-analysis-limits.md) | implemented, 2026-10-21 |
| [04 Moved lines in unsupported files](engines/04-moved-lines.md) | implemented, 2026-11-16 |
| [05 Tree-sitter engine](engines/05-tree-sitter.md) | implemented, 2026-11-24; R32 2026-11-30 |
| [06 C and C++ macro recovery](engines/06-c-cpp-macro-recovery.md) | implemented, 2026-11-26 |

## Declaration engine

| Feature | Status |
| --- | --- |
| [01 Declaration matching](declarations/01-declaration-matching.md) | implemented, 2026-10-21 |
| [02 Change classification](declarations/02-change-classification.md) | implemented, 2026-10-21 |
| [03 Rename candidates](declarations/03-rename-candidates.md) | implemented, 2026-10-22 |
| [04 Kind changes](declarations/04-kind-changes.md) | implemented, 2026-10-23 |
| [05 Extraction detection](declarations/05-extraction-detection.md) | implemented, 2026-10-23; R19 2026-12-21 |
| [06 Change labels](declarations/06-change-labels.md) | implemented, 2026-11-04 (`usages renamed` with 04) |
| [07 Kotlin and Scala formatting](declarations/07-kotlin-scala-formatting.md) | implemented, 2026-11-16 |
| [08 Opt-in equivalence rules](declarations/08-equivalence-rules.md) | implemented, 2026-11-17 |
| [09 Kotlin and Scala equivalence rules](declarations/09-kotlin-scala-equivalence-rules.md) | implemented, 2026-11-17 |
| [10 Fine-grained differencing](declarations/10-fine-grained-differencing.md) | implemented, 2026-11-23; R24 and R25 2026-11-30; R26 to R32 2026-12-23 |
| [11 JavaScript, Python and Go equivalence rules](declarations/11-javascript-python-go-equivalence-rules.md) | implemented, 2026-11-27 |
| [12 Rust equivalence rules](declarations/12-rust-equivalence-rules.md) | implemented, 2026-11-30 |
| [13 PHP equivalence rules](declarations/13-php-equivalence-rules.md) | implemented, 2026-12-03; R10, R11, R13 and R15 amended 2026-12-03 |
| [14 CSS, SCSS and Less equivalence rules](declarations/14-css-equivalence-rules.md) | implemented, 2026-12-04 |

## Languages

| Feature | Status |
| --- | --- |
| [01 Java](languages/01-java.md) | implemented, 2026-10-21 |
| [02 Kotlin](languages/02-kotlin.md) | implemented, 2026-11-15 |
| [03 Scala](languages/03-scala.md) | implemented, 2026-10-22 |
| [04 Python](languages/04-python.md) | implemented, 2026-11-15 |
| [05 Rust](languages/05-rust.md) | implemented, 2026-11-15; R19 and R20 2026-11-30 |
| [06 Structure-view fallback](languages/06-structure-view-fallback.md) | implemented, 2026-11-13 |
| [07 JSON](languages/07-json.md) | implemented, 2026-11-13 |
| [08 Groovy](languages/08-groovy.md) | implemented, 2026-11-15 |
| [09 Shell](languages/09-shell.md) | implemented, 2026-11-14 |
| [10 YAML](languages/10-yaml.md) | implemented, 2026-11-14 |
| [11 Properties](languages/11-properties.md) | implemented, 2026-11-15 |
| [12 TOML](languages/12-toml.md) | implemented, 2026-11-15 |
| [13 XML](languages/13-xml.md) | implemented, 2026-11-16 |
| [14 Markdown](languages/14-markdown.md) | implemented, 2026-11-16 |
| [15 HTML](languages/15-html.md) | implemented, 2026-11-16 |
| [16 JavaScript and TypeScript](languages/16-javascript-typescript.md) | implemented, 2026-11-24 |
| [17 Go](languages/17-go.md) | implemented, 2026-11-24 |
| [18 CSS, SCSS and Less](languages/18-css.md) | implemented, 2026-11-24 |
| [19 PHP](languages/19-php.md) | implemented, 2026-11-24 |
| [20 SQL](languages/20-sql.md) | implemented, 2026-11-25 |
| [21 Point Markdown diffs to Markdown Review](languages/21-markdown-review-notice.md) | implemented, 2026-12-30 |

## Outline

| Feature | Status |
| --- | --- |
| [01 Structural outline](outline/01-structural-outline.md) | implemented, 2026-11-05 |
| [02 Outline toggle](outline/02-outline-toggle.md) | implemented, 2026-11-05; R7 amended 2026-12-30 |
| [03 Change type filter](outline/03-change-type-filter.md) | implemented, 2026-10-22 |
| [04 SMART Diff viewer](outline/04-smart-diff-viewer.md) | implemented, 2026-10-22 |
| [05 Analysis fallback states](outline/05-analysis-fallback.md) | implemented, 2026-11-04 |
| [06 Usability validation](outline/06-usability-validation.md) | accepted, 2026-11-26 |
| [07 Outline caret follow](outline/07-outline-caret-follow.md) | implemented, 2026-11-13 |
| [08 Wheel steps through rows](outline/08-wheel-steps-through-rows.md) | implemented, 2026-11-14 |
| [09 Outline minimum width](outline/09-outline-minimum-width.md) | implemented, 2026-11-14 |
| [10 Outline settings button](outline/10-outline-settings-button.md) | implemented, 2026-11-15 |
| [11 Comment-only changes](outline/11-comment-only-changes.md) | implemented, 2026-11-16 |
| [12 Reviewed marks](outline/12-reviewed-marks.md) | implemented, 2026-11-16; amended with the check mark, implemented 2026-12-22; marks per review, implemented 2026-12-24 |
| [13 Moved-code markers](outline/13-moved-code-markers.md) | implemented, 2026-11-16 |
| [14 Expand to declaration](outline/14-expand-to-declaration.md) | implemented, 2026-11-16 |
| [15 Compact outline header](outline/15-compact-outline-header.md) | implemented, 2026-11-30; R2 and R6 amended 2026-12-30 |
| [16 Review navigation](outline/16-review-navigation.md) | implemented, 2026-11-30 |
| [17 Quieter outline rows](outline/17-quieter-outline-rows.md) | implemented, 2026-11-30 |
| [18 Find in the outline](outline/18-find-in-outline.md) | implemented, 2026-11-30 |
| [19 Relationship gutter marker](outline/19-relationship-gutter-marker.md) | implemented, 2026-12-01 |
| [20 Label legend](outline/20-label-legend.md) | implemented, 2026-12-01 |
| [21 Review across files](outline/21-review-across-files.md) | implemented, 2026-12-03 |
| [22 Old and new signature](outline/22-old-and-new-signature.md) | implemented, 2026-12-08 |
| [23 Riskiest changes first](outline/23-riskiest-changes-first.md) | implemented, 2026-12-09 |
| [24 Labels in the code](outline/24-labels-in-the-code.md) | implemented, 2026-12-13; R15 implemented 2026-12-22; R2, R4 amended 2026-12-27 |
| [25 Fold quiet declarations](outline/25-fold-quiet-declarations.md) | implemented, 2026-12-13; amended with import-only file region changes, implemented 2026-12-15; amended with the `imports` title, implemented 2026-12-22 |
| [26 Review buttons](outline/26-review-buttons.md) | implemented, 2026-12-15 |
| [27 Comment on a change](outline/27-comment-on-a-change.md) | implemented, 2026-12-14 |
| [28 Comment marks in the outline](outline/28-comment-marks.md) | implemented, 2026-12-14 |
| [29 Review thread details in the outline](outline/29-review-thread-details.md) | implemented, 2026-12-21 |
| [30 Changes inside quiet declarations](outline/30-changes-inside-quiet-declarations.md) | implemented, 2026-12-22 |
| [31 Review keys in the outline](outline/31-outline-review-keys.md) | implemented, 2026-12-22 |
| [32 One filter button and a view switcher](outline/32-outline-filter-and-view-switcher.md) | implemented, 2026-12-22 |
| [33 A shorter outline context menu](outline/33-shorter-outline-context-menu.md) | implemented, 2026-12-22 |
| [34 Consistent action names](outline/34-consistent-action-names.md) | implemented, 2026-12-22 |
| [35 Hide and show the key hints](outline/35-key-hints-toggle.md) | implemented, 2026-12-23 |
| [36 Quiet changes in the code](outline/36-quiet-changes-in-code.md) | implemented, 2026-12-23; to be replaced by 41 |
| [37 Reviewed code fades in the editors](outline/37-reviewed-code-fades.md) | implemented, 2026-12-23 |
| [38 Minimized outline in narrow windows](outline/38-minimised-outline-in-narrow-windows.md) | implemented, 2026-12-23 |
| [39 Changed since review](outline/39-changed-since-review.md) | implemented, 2026-12-23 |
| [40 End of review](outline/40-end-of-review.md) | implemented, 2026-12-23 |
| [41 Colors by kind of change](outline/41-colors-by-kind-of-change.md) | implemented, 2026-12-23 |
| [42 Follow moved code](outline/42-follow-moved-code.md) | implemented, 2026-12-23 |
| [43 Code labels as chips](outline/43-code-label-chips.md) | implemented, 2026-12-23 |
| [44 A calmer divider](outline/44-calmer-divider.md) | implemented, 2026-12-23 |
| [46 One count in the toolbar](outline/46-toolbar-count.md) | implemented, 2026-12-23 |
| [47 Say which side is which](outline/47-side-titles.md) | implemented, 2026-12-23 |
| [48 Point people to the SMART Diff viewer](outline/48-smart-diff-viewer-notice.md) | implemented, 2026-12-24 |
| [49 Say why the outline is missing in the unified viewer](outline/49-unified-viewer-notice.md) | implemented, 2026-12-24 |
| [51 One color per kind](outline/51-one-color-per-kind.md) | implemented, 2026-12-24 |
| [52 Clear outline filters and counts](outline/52-clear-outline-filters.md) | implemented, 2026-12-24 |
| [53 A roomier outline](outline/53-roomier-outline.md) | implemented, 2026-12-24 |
| [54 One key per review action](outline/54-one-key-per-action.md) | implemented, 2026-12-24 |
| [55 Progress of the whole change set](outline/55-change-set-progress.md) | implemented, 2026-12-25 |
| [56 First-run tips in one order](outline/56-first-run-tips.md) | implemented, 2026-12-25 |
| [57 Start a review over, and marks of committed files](outline/57-start-review-over.md) | implemented, 2026-12-25 |
| [58 Kind of change and reviewed mark in code labels](outline/58-kind-and-reviewed-in-code-labels.md) | implemented, 2026-12-27 |
| [59 Keep the SMART Diff viewer's rank in the viewer order](outline/59-keep-smart-diff-viewer-rank.md) | implemented, 2026-12-29 |
| [60 Review bar for files without an outline](outline/60-review-bar.md) | implemented, 2026-12-29 |
| [61 Mostly different changes without word highlights](outline/61-mostly-different-changes.md) | implemented, 2026-12-31 |
| [62 Joined word highlights](outline/62-joined-word-highlights.md) | implemented, 2026-12-31 |
| [63 Snippet comparisons](outline/63-snippet-comparisons.md) | implemented, 2026-12-31 |
| [64 Reply to and resolve review threads](outline/64-reply-and-resolve-review-threads.md) | implemented, 2027-01-02 |
| [65 Outline position](outline/65-outline-position.md) | implemented, 2027-01-02 |

## Changes tree

| Feature | Status |
| --- | --- |
| [01 Changes tree summary](changes-tree/01-changes-tree-summary.md) | implemented, 2026-10-22; R15 to R18 implemented 2026-12-22, amended with `+N minor`, implemented 2026-12-24; R19 implemented 2026-12-30 |
| [02 Declarations in the Changes tree](changes-tree/02-changes-tree-declarations.md) | implemented, 2026-11-01; R23 implemented 2026-12-22; off by default since 2026-12-24 |
| [03 Coverage and scale](changes-tree/03-coverage-and-scale.md) | implemented, 2026-11-04 |
| [04 Hide and filter](changes-tree/04-hide-and-filter.md) | implemented, 2026-11-06; R23 to R25 implemented 2026-12-24 |
| [05 Changes tree caret follow](changes-tree/05-changes-tree-caret-follow.md) | implemented, 2026-11-07; R14 implemented 2026-12-24 |
| [06 Summaries for added and deleted files](changes-tree/06-added-deleted-file-summaries.md) | implemented, 2026-11-15 |
| [07 Summaries in the Git log and pull requests](changes-tree/07-review-tree-summaries.md) | implemented, 2026-11-17; R23 implemented 2026-12-24 |
| [08 Generated files](changes-tree/08-generated-files.md) | implemented, 2026-11-30; R13 amended and R21 to R24 added 2026-12-03 |
| [09 Review progress in the Changes tree](changes-tree/09-review-progress.md) | implemented, 2026-11-30; amended with the check mark, implemented 2026-12-22; amended with the progress ring, implemented 2026-12-24 |
| [10 Copy the structural summary](changes-tree/10-copy-summary.md) | implemented, 2026-11-30 |
| [11 Refactorings for commit messages](changes-tree/11-refactorings-for-commit-messages.md) | implemented, 2026-12-14; R27 amended, R28 and R29 added 2026-12-24 |
| [12 Refactoring-only commits](changes-tree/12-refactoring-only-commits.md) | implemented, 2026-12-15; R1, R3 and R6 amended, R20 and R21 added 2026-12-24 |
| [13 A SMART Diff submenu in the trees' context menus](changes-tree/13-smart-diff-submenu.md) | implemented, 2026-12-22 |
| [14 Refactoring-only tags in the commit list](changes-tree/14-refactoring-only-commit-tags.md) | implemented, 2026-12-24 |
| [15 Mark fully reviewed files as viewed](changes-tree/15-viewed-when-reviewed.md) | implemented, 2026-12-24 |
| [16 Total in the review trees](changes-tree/16-change-set-total.md) | implemented, 2026-12-25 |
| [17 Overview of a change set by kind](changes-tree/17-change-set-overview.md) | implemented, 2027-01-01 |

## Settings

| Feature | Status |
| --- | --- |
| [01 Settings page](settings/01-settings-page.md) | implemented, 2026-10-22 |
| [02 Setting help](settings/02-setting-help.md) | implemented, 2026-12-01 |
| [03 Setting help examples](settings/03-setting-help-examples.md) | implemented, 2026-12-01 |
| [04 Settings pages](settings/04-settings-pages.md) | implemented, 2026-12-22 |
| [05 Calmer settings](settings/05-calmer-settings.md) | implemented, 2026-12-24 |
| [06 Ask for a rating on JetBrains Marketplace](settings/06-rate-smart-diff.md) | implemented, 2026-12-30 |
| [07 Name Markdown Review on the settings page](settings/07-name-markdown-review.md) | implemented, 2026-12-30 |

## Platform

| Feature | Status |
| --- | --- |
| [01 Platform API stability](platform/01-platform-api-stability.md) | implemented, 2026-11-17 |
| [02 Turned-off features on the settings page](platform/02-turned-off-features.md) | implemented, 2026-12-25 |
| [03 Tests on the newest IDE](platform/03-newest-ide-tests.md) | implemented, 2026-12-25 |
| [04 Language modules load in the packaged plugin](platform/04-language-module-packaging.md) | implemented, 2026-12-29 |

## Merges

| Feature | Status |
| --- | --- |
| [01 Merge join](merge/01-merge-join.md) | implemented, 2026-10-31 |
| [02 Merge outline](merge/02-merge-outline.md) | implemented, 2026-10-31 |
| [03 Merge outline in three-sided diffs](merge/03-three-sided-diffs.md) | implemented, 2026-11-06 |
| [04 Merge outline in the merge window](merge/04-merge-window.md) | implemented, 2026-10-31 |
| [05 Scala merges and merge fixtures](merge/05-scala-merges.md) | implemented, 2026-11-01 |
| [06 Merge validation](merge/06-merge-validation.md) | implemented, 2026-11-02 |
| [07 Conflict marks in the merge outline](merge/07-conflict-marks.md) | implemented, 2026-12-22 |
| [08 Merge outline header and filter](merge/08-merge-outline-header.md) | implemented, 2026-12-25; R19 implemented 2026-12-31 |
| [09 Step through conflicts with the review keys](merge/09-step-through-conflicts.md) | implemented, 2026-12-25 |
| [10 Conflict summaries in the Conflicts dialog](merge/10-conflicts-dialog-summaries.md) | implemented, 2026-12-25 |

## Relationships

| Feature | Status |
| --- | --- |
| [01 Relationship benchmark](relationships/01-relationship-benchmark.md) | implemented, 2026-11-02 (usage labels and R44 with 04) |
| [02 Relationship model](relationships/02-relationship-model.md) | implemented, 2026-11-04 (reference evidence with 04) |
| [03 Relationship matching](relationships/03-relationship-matching.md) | implemented, 2026-11-04; R21 2026-11-23; R22, R23 2026-12-21 |
| [04 Rename grouping](relationships/04-rename-grouping.md) | implemented, 2026-11-28; R25 implemented 2026-12-22 |
| [05 Inlining detection](relationships/05-inlining-detection.md) | implemented, 2026-11-08; R21 2026-11-23 |
| [06 Refactorings view](relationships/06-refactorings-view.md) | implemented, 2026-11-09; R21 implemented 2026-12-22 |
| [07 Relationship validation](relationships/07-relationship-validation.md) | implemented, 2026-11-19 |
| [08 Moves inside declarations](relationships/08-moves-inside-declarations.md) | implemented, 2026-11-23; R22 and R23 amended and R29 and R30 added 2026-11-30 |
| [09 Moves across files](relationships/09-moves-across-files.md) | implemented, 2026-12-04; R26 added 2026-12-24 |
| [10 Extractions across files](relationships/10-extractions-across-files.md) | implemented, 2026-12-08 |
| [11 Edits in moved code](relationships/11-edits-in-moved-code.md) | implemented, 2026-12-14 |
| [12 Step through moved code](relationships/12-step-through-moved-code.md) | implemented, 2026-12-21 |
| [13 Cross-file benchmark](relationships/13-cross-file-benchmark.md) | implemented, 2027-01-01 |
| [14 Pull up and push down](relationships/14-pull-up-and-push-down.md) | implemented, 2027-01-01 |
| [15 Grouped moves across files](relationships/15-grouped-moves-across-files.md) | implemented, 2027-01-02 |
