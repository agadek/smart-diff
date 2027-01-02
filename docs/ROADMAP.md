# SMART Diff Roadmap

Status: 2027-01-01. What each release contains is in the [changelog](../CHANGELOG.md), and the requirements are in the [feature specifications](specs/README.md).

The latest release is 0.8.0, a minor release published on 2027-01-01 on GitHub and on the [JetBrains Marketplace](https://plugins.jetbrains.com/plugin/36327-smart-diff). The manual checks of 0.7.0 and 0.6.0 are still open ([Close the open manual checks](#close-the-open-manual-checks)). 0.9.0-rc.1, a release candidate with the change set overview, pull up and push down across files, extracted classes, superclasses and interfaces, and replying to and resolving review threads from the outline, is pending its [manual check](releases/0.9.0-rc.1-manual-check.md).

## Releases

| Release | Date | Theme | Record |
| --- | --- | --- | --- |
| 0.1.0 | 2026-10-22 | Structural outline for Java, Kotlin and Scala, Changes tree summary, noise pass | [Validation](VALIDATION.md#2026-10-22-010-noise-pass) |
| 0.1.1 | 2026-10-23 | Extraction detection | [Changelog](../CHANGELOG.md#011---2026-10-23) |
| 0.2.0 | 2026-11-05 | Three-way merge outline, declaration rows in the Changes tree | [Merge validation](VALIDATION.md#2026-11-02-merge-validation-rerun), [corpus rerun](VALIDATION.md#2026-11-04-two-sided-corpus-rerun) |
| 0.3.0 | 2026-11-10 | Changes tree in the IDE: hide and filter, caret follow, rename grouping step 1 | [Manual check](releases/0.3.0-manual-check.md) |
| 0.4.0 | 2026-11-20 | Structural relationships, Python, Rust, data formats, Swift | [Validation](VALIDATION.md#2026-11-19-040-release-validation) |
| 0.5.0 | 2026-11-26 | JavaScript and TypeScript, Go, CSS, PHP, SQL, C#, C and C++, moves inside declarations, one shared filter, Marketplace distribution | [Validation](VALIDATION.md#2026-11-25-050-release-validation) |
| 0.6.0 | 2026-12-15 | Outline interface improvements, review progress and buttons, generated files, code moved or extracted to another file, pull request comments, labels and folding in the code, more rewrite-only rules | [Changelog](../CHANGELOG.md#060---2026-12-15), [manual check](releases/0.6.0-manual-check.md) (pending) |
| 0.7.0 | 2026-12-25 | Review loop with Space, J and K in the outline and editors, whole pull request progress, colors by kind, a calmer outline, settings presets, merge window conflict stepping, refactoring-only commits in the Git log | [Changelog](../CHANGELOG.md#070---2026-12-25), [manual check](releases/0.7.0-manual-check.md) (pending) |
| 0.7.1 | 2026-12-27 | Kind and reviewed chips in the diff editors; fixes for opening summarized files from the Git log and for framing a class changed only inside | [Changelog](../CHANGELOG.md#071---2026-12-27) |
| 0.7.2 | 2026-12-28 | On modified lines the SMART Diff viewer colors only the changed code; a notice about Markdown Review on Markdown diffs; a one-time request to rate SMART Diff on JetBrains Marketplace | [Changelog](../CHANGELOG.md#072---2026-12-28) |
| 0.8.0 | 2027-01-01 | CSS, JavaScript, Rust, Go, PHP and SQL outlines load again in IntelliJ IDEA Ultimate; code diffs keep the SMART Diff viewer when another plugin changes the viewer order; mostly different changes drawn without word highlights; joined word highlights; paired snippets from the clipboard; a review bar above viewers without an outline, such as rendered Markdown; Hide buttons back in the outline headers | [Changelog](../CHANGELOG.md#080---2027-01-01) |

## Open

The open items are candidates, not commitments, in the proposed order. Each gets a feature spec first ([SPEC-GUIDE.md](SPEC-GUIDE.md)). Delivered items are listed under [Delivered](#delivered) and in the [changelog](../CHANGELOG.md).

### Close the open manual checks

Several physical IDE rows are recorded as partial, inconclusive or pending. The code for each is merged and covered by automated tests; what is missing is a run in a real IDE:

- **Changes tree caret follow** ([changes-tree/05](specs/changes-tree/05-changes-tree-caret-follow.md), issue #110): R3 through the Local Changes splitter preview, R5 commit inclusion and R11 ([0.3.0 manual check](releases/0.3.0-manual-check.md#d-changes-tree-caret-follow-110-r1r11)).
- **Other 0.3.0 rows:** the outline filter toggle, the Structural Outline shortcut and its toolbar position, result-edit following in the merge window and the merge window's `not tracked` note ([0.3.0 manual check](releases/0.3.0-manual-check.md)).
- **The [refactorings view manual check](VALIDATION.md#2026-11-09-refactorings-view-manual-check).**
- **The 0.4.0 and 0.5.0 physical checks** on IC 2025.1.3 and IU 2026.3.
- **The 0.6.0 checks:** [rc.1](releases/0.6.0-rc.1-manual-check.md), [rc.2](releases/0.6.0-rc.2-manual-check.md) and [0.6.0](releases/0.6.0-manual-check.md), and the corpus validation and relationship benchmark that were not run before the release ([RELEASING.md](RELEASING.md) step 3).
- **The [0.7.0 manual check](releases/0.7.0-manual-check.md):** the changed defaults after an update, the review keys pressed by hand in the outline and the editors, and conflict stepping in the merge window. The corpus validation and the relationship benchmark were not run for 0.7.0 either.
- **The [0.9.0-rc.1 manual check](releases/0.9.0-rc.1-manual-check.md):** the change set overview, pull up and push down, extracted groups across files, and replying to and resolving review threads, none tried in a running IDE yet.

Re-run them, fix any real failure, and move the rows that can be driven through the real action path into UI tests.

### Usability validation

The check that the outline meets its main goal: a small study that compares finding changed declarations with the outline and with the native diff, by time and accuracy ([outline/06](specs/outline/06-usability-validation.md), accepted). The [study kit](usability-study/README.md) is ready; the sessions, with at least 6 participants, are pending. No release text may claim that the outline makes reviews faster until the study passes outline/06 R7. Its results also decide whether more outline controls can be merged.

### Relationship recall

The [2026-12-21 benchmark run](VALIDATION.md#2026-12-21-the-last-three-relationship-recall-misses) reports recall 0.980 (389 of 397, 0.960 held-out) with no wrong pair. Still missed are 8 pairs in 5 held-out cases: a value moved and renamed out of a removed object, two helpers split out of one function, an extraction found from only one of its two sources, a helper unified from two functions, and a Builder property renamed with its default changed.

### Code moved or extracted to another file

Moves of whole declarations ([relationships/09](specs/relationships/09-moves-across-files.md)), extractions ([relationships/10](specs/relationships/10-extractions-across-files.md)), and edits in moved code ([relationships/11](specs/relationships/11-edits-in-moved-code.md)) shipped in 0.6.0, and stepping through moved code ([relationships/12](specs/relationships/12-step-through-moved-code.md)) shipped in 0.7.0. Still open:

- **Group many-to-one moves:** methods pulled up into a new superclass read as one `extracted superclass` relationship, and members moved into a new class as one `extracted class`, with Compare with Original showing the source snippets stacked. Done as [grouped moves across files](specs/relationships/15-grouped-moves-across-files.md), with extracted interfaces too.
- **Pull up and push down:** the PSI providers can tell a move into a superclass or subclass from a plain move; the Tree-sitter languages show `moved`. Done as [pull up and push down](specs/relationships/14-pull-up-and-push-down.md) for Java, Kotlin and Scala.
- **Benchmark first:** done as the [cross-file benchmark](specs/relationships/13-cross-file-benchmark.md): cases from RefactoringMiner's list (move class, move and rename, extract and move, pull up and push down, extract superclass and interface) under the `no-new-wrong-pairs` gate, with today's baseline in [VALIDATION.md](VALIDATION.md).

### Pull request comments

Comment on a change ([outline/27](specs/outline/27-comment-on-a-change.md)) and comment marks ([outline/28](specs/outline/28-comment-marks.md)) shipped in 0.6.0, and review thread details ([outline/29](specs/outline/29-review-thread-details.md)) shipped in 0.7.0. A thread popup on the comment mark that resolves, reopens and starts a reply in the plugin's own reply editor, [outline/64](specs/outline/64-reply-and-resolve-review-threads.md), ships in the next release, through each plugin's thread view models ([ADR 0019](adr/0019-resolve-and-reply-through-each-plugins-thread-view-models.md)). Comment text filled in from the change and marks in the review trees stay open.

### Overview by change type across files

A view of a whole pull request or commit grouped by kind, each row opening its file's diff at the declaration. Implemented as [changes-tree/17](specs/changes-tree/17-change-set-overview.md), in a `SMART Diff Overview` tool window; it ships in the next release. Each group lists its files with their counts, and docs and imports have a group of their own.

### Fold changes outside declarations

Import-only changes fold for the PSI languages ([outline/25](specs/outline/25-fold-quiet-declarations.md) R17 to R28). Still open: C# `using` and Swift `import` (they need a token type from the Tree-sitter helper), and other file region changes such as package lines and top-level statements. C and C++ `#include` is [low priority](#low-priority).

### Low priority

Kept on the list, but after every item above.

- **Ruby:** phase B5 of the [format coverage plan](FORMAT-COVERAGE.md#5-phases): a Ruby provider on the JetBrains Ruby plugin's PSI, bundled in RubyMine, on the paid-IDE build pattern, with a RubyMine verifier family. RubyMine's licensing is open question F5.
- **C and C++ import folding:** fold `#include`-only changes, as [fold changes outside declarations](#fold-changes-outside-declarations) does for the other languages. It needs a token type from the Tree-sitter helper.

### Later

- **More stylesheet coverage:** rule sets inside SCSS control directives and the indented Sass syntax ([languages/18](specs/languages/18-css.md)).
- **Refactoring history:** a per-declaration history of refactorings, as RefactorInsight offers; not a review feature, so only if history becomes a goal.
- **Third-party engines:** consider making the `comparisonEngine` extension point public once a second production engine has used the result model without breaking changes (technical spec Q5).
- **Licence:** whether the PolyForm Noncommercial license, which rules out most use at work, stays as it is or gains a commercial option is the maintainer's decision and stays an open question.

## Delivered

Each item below is implemented and released; its spec holds the requirements and the design.

### Interface improvements

A compact header, quieter rows, review navigation, find in the outline, a label legend and one relationship marker per declaration in the gutter, each behind its own setting in the "Interface" group ([outline/15](specs/outline/15-compact-outline-header.md) to [outline/20](specs/outline/20-label-legend.md), 0.6.0), then review across files from the keyboard ([outline/21](specs/outline/21-review-across-files.md), 0.6.0). Two rounds of usability reviews followed in 0.7.0: the review keys in the outline and read-only editors, colors by kind, a roomier header, settings presets, whole pull request progress and the merge outline's own filter and conflict stepping, listed in the [changelog](../CHANGELOG.md#070---2026-12-25).

### Changes tree opening bugs

A double-click on a Changes tree row right of a declaration's label opened nothing (issue #111), fixed as [changes-tree/02](specs/changes-tree/02-changes-tree-declarations.md) R22; the single-click preview passed with both preview settings (issue #144, [validation](VALIDATION.md#2026-12-08-changes-tree-clicks-and-the-single-click-preview-111-144)).

### Old and new signature

The row shows what changed in the parameters, such as `applyDiscount(Order, double → BigDecimal)`, in the outline, the trees, find and copied summaries ([outline/22](specs/outline/22-old-and-new-signature.md), 0.6.0).

### Riskiest changes first

An optional order that lists behaviour changes before moved, formatting-only, rewrite-only and comment-only ones ([outline/23](specs/outline/23-riskiest-changes-first.md), 0.6.0).

### Labels and folding in the code

Change labels at the end of each declaration's header line in both editors ([outline/24](specs/outline/24-labels-in-the-code.md)), and minor declarations and import-only changes folded in both editors ([outline/25](specs/outline/25-fold-quiet-declarations.md), 0.6.0).

### Refactorings in commit messages

"Copy Refactorings" and an "Insert Refactorings" commit message button list the change set's renames, moves, extractions and inlinings as Markdown ([changes-tree/11](specs/changes-tree/11-refactorings-for-commit-messages.md), 0.6.0).

### Refactoring-only commits

A `Refactoring only` row in the Git log's commit details marks commits whose every change is a foldable declaration or an import-only change, without analysing commits while the log scrolls ([changes-tree/12](specs/changes-tree/12-refactoring-only-commits.md), 0.6.0). A log column that tags such commits ([changes-tree/14](specs/changes-tree/14-refactoring-only-commit-tags.md)) came with 0.7.0.

### Structural relationships

Relationships between declarations (renames, moves, kind changes, extractions, inlinings) are one list with a confidence and evidence, measured by the benchmark before any matcher change ([ADR 0008](adr/0008-relationships-are-the-source-of-truth-for-pairing.md)): the benchmark ([relationships/01](specs/relationships/01-relationship-benchmark.md)), the model ([relationships/02](specs/relationships/02-relationship-model.md)), whole-file matching ([relationships/03](specs/relationships/03-relationship-matching.md)), rename grouping ([relationships/04](specs/relationships/04-rename-grouping.md)), inlining ([relationships/05](specs/relationships/05-inlining-detection.md)), the refactorings view ([relationships/06](specs/relationships/06-refactorings-view.md)) and the release validation ([relationships/07](specs/relationships/07-relationship-validation.md)). Shipped across 0.3.0 and 0.4.0.

### Rename candidates

A removed and an added declaration of the same kind in the same container, with the same or a similar body, pair as an uncertain rename candidate, classes included ([declarations/03](specs/declarations/03-rename-candidates.md), 0.1.0). Overloads that all change signature at once pair by similarity ([declarations/01](specs/declarations/01-declaration-matching.md) R5).

### Rename grouping across usages

A rename is read once with every usage it changed, each rename with its own highlight colour, for Java, Kotlin K2, Scala 2, Scala 3 and Python ([relationships/04](specs/relationships/04-rename-grouping.md), 0.3.0 and 0.4.0), and Go, Rust, PHP, SQL, and JavaScript and TypeScript (R20, 0.6.0). The Tree-sitter languages have no reference resolution, so they stay out.

### Extraction detection

An added method linked to the code it was extracted from, labelled "extracted from <declaration>" and framed on the old side ([EXTRACTION-DETECTION.md](EXTRACTION-DETECTION.md), [declarations/05](specs/declarations/05-extraction-detection.md), 0.1.1). The reverse, inlining, is [relationships/05](specs/relationships/05-inlining-detection.md) (0.4.0).

### Moves inside declarations

Statements moved within or between declarations become `CODE_MOVE` relationships, listed as `moved code lines A–B → C–D` with markers and the edits inside highlighted, for Java, Kotlin, Scala 2, Scala 3 and Python ([relationships/08](specs/relationships/08-moves-inside-declarations.md), 0.5.0), then JavaScript and TypeScript, Go, PHP and CSS with their providers. Swift, C#, C and C++ get changed runs from the Tree-sitter engine and, with Rust, code moves ([declarations/10](specs/declarations/10-fine-grained-differencing.md) R24, R25, [relationships/08](specs/relationships/08-moves-inside-declarations.md) R22, R29, R30, 0.6.0).

### Fine-grained differencing

The declaration engine compares the tokens of each changed declaration under its whitespace policy and reports changed runs, which the SMART Diff viewer highlights in place of the native word highlights ([declarations/10](specs/declarations/10-fine-grained-differencing.md), [ADR 0014](adr/0014-changed-runs-come-from-the-declaration-engine.md), 0.5.0). The [validation against Difftastic and GumTree](VALIDATION.md#2026-11-23-fine-grained-differencing-against-difftastic-and-gumtree) found no edit outside the changed runs. Inside comments, strings, text blocks and docstrings the highlights narrow to the changed words, and runs lose whitespace at their edges (declarations/10 R26 to R32; [validated](VALIDATION.md#2026-12-23-highlighted-runs-against-difftastic-and-gumtree) with no edit outside the runs). The SMART Diff viewer draws each change in the color of its kind, from color scheme keys, with one word highlight contrast for every kind ([outline/41](specs/outline/41-colors-by-kind-of-change.md), 2026-12-23), replacing the grey of [outline/36](specs/outline/36-quiet-changes-in-code.md).

### Multi-file summary in the Changes tree

A summary line and expandable declaration rows for each file in Local Changes and the Commit tool window, through the public `changesViewModifier` extension point ([changes-tree/01](specs/changes-tree/01-changes-tree-summary.md), [changes-tree/02](specs/changes-tree/02-changes-tree-declarations.md), [ADR 0006](adr/0006-changes-tree-summary-through-changes-view-modifier.md), 0.1.0 and 0.2.0), with hide and filter ([changes-tree/04](specs/changes-tree/04-hide-and-filter.md)) and caret follow ([changes-tree/05](specs/changes-tree/05-changes-tree-caret-follow.md)) in 0.3.0. The modal commit dialog has no hook and shows no summary.

### Generated files

Lock files, minified files and source maps, the output of common code generators such as protobuf, gRPC, Dart build_runner and .NET designers (by file name), files with a generated-code header, including protoc, Thrift, ANTLR and Cython headers, and paths `.gitattributes` marks `linguist-generated`, `linguist-vendored` or `gitlab-generated` show `generated` in the Changes tree and the review trees instead of a summary, and are not compared there; the outline still compares them and ends its summary line with `· generated` ([changes-tree/08](specs/changes-tree/08-generated-files.md), 0.6.0).

### Summaries for added and deleted files

Added and deleted files get a summary and declaration rows, as every declaration added or removed ([changes-tree/06](specs/changes-tree/06-added-deleted-file-summaries.md), 0.4.0).

### Summary in pull request reviews and the Git log

The Git log's commit details and GitHub and GitLab pull request changes show the same summary and declaration rows as the Changes tree, through the tree's `model` property ([changes-tree/07](specs/changes-tree/07-review-tree-summaries.md), [ADR 0013](adr/0013-review-tree-summaries-through-the-tree-model-property.md), 0.4.0).

### Structural outline for three-way merges

The declarations changed on each side of a merge, in the merge window and in three-sided diffs, grouped by side, for Java, Kotlin, Scala 2 and Scala 3 and later every language with a provider ([THREE-WAY-MERGE.md](THREE-WAY-MERGE.md), [merge/01](specs/merge/01-merge-join.md) to [merge/06](specs/merge/06-merge-validation.md), [ADR 0007](adr/0007-merge-outline-attaches-through-a-delegating-merge-tool.md), 0.2.0). SMART Diff never resolves or edits anything.

### Scala

Scala 2 and Scala 3 through the Scala plugin's PSI, in an optional descriptor, with the dialect chosen from both texts ([languages/03](specs/languages/03-scala.md), 0.1.0).

### Python

Python through `PythonCore`, with the indentation-significant whitespace policy ([languages/04](specs/languages/04-python.md), 0.4.0).

### Rust

Rust through the JetBrains Rust plugin, in a `rust/` subproject on IntelliJ IDEA Ultimate ([languages/05](specs/languages/05-rust.md), [ADR 0011](adr/0011-rust-provider-build-target-spike.md), 0.4.0).

### More languages

The [format coverage plan](FORMAT-COVERAGE.md) is delivered except phase B5, [Ruby](#low-priority): the structure-view fallback for every other language ([languages/06](specs/languages/06-structure-view-fallback.md)); JSON, YAML, properties, TOML, XML and HTML with keys as declarations ([ADR 0009](adr/0009-structured-data-keys-are-declarations.md), [languages/07](specs/languages/07-json.md) to [languages/15](specs/languages/15-html.md)); Groovy and Gradle scripts, shell and Markdown (0.4.0); and, on the paid-IDE build pattern, JavaScript and TypeScript, Go, CSS, SCSS and Less, PHP and SQL ([languages/16](specs/languages/16-javascript-typescript.md) to [languages/20](specs/languages/20-sql.md), 0.5.0).

### Tree-sitter support

A `Declarations (Tree-sitter)` engine with bundled grammars for Swift (0.4.0) and C#, C and C++ (0.5.0) in files the IDE opens as plain text or TextMate files, run in a native helper process ([engines/05](specs/engines/05-tree-sitter.md), [ADR 0015](adr/0015-tree-sitter-languages-are-chosen-by-file-name.md), [ADR 0016](adr/0016-tree-sitter-runs-in-a-native-helper-process.md)). Changed runs and moves inside declarations for these languages came with 0.6.0 ([moves inside declarations](#moves-inside-declarations)).

### C and C++ macro recovery

*(T3 validation)* A C or C++ file that the grammar cannot fully parse is parsed again with common macro patterns, such as export and `constexpr` macros, namespace macros on lines of their own, `foreach`-style block macros and conditionals inside function bodies, read as blank space and still compared ([engines/06](specs/engines/06-c-cpp-macro-recovery.md), 0.6.0). Nothing is expanded. The [validation](VALIDATION.md#2026-11-26-c-and-c-macro-recovery) reran the T3 corpus.

### Moved lines in unsupported files

Files no engine can analyze are compared by lines, and moved blocks of at least 3 lines are listed and framed ([engines/04](specs/engines/04-moved-lines.md), 0.4.0).

### Hide comment-only changes

An opt-in `comment-only` label that the change type filter can hide ([outline/11](specs/outline/11-comment-only-changes.md), 0.4.0).

### Opt-in equivalence rules

Opt-in rules that mark numeric literal, string escape and redundant parenthesis rewrites `rewrite-only`, for Java ([declarations/08](specs/declarations/08-equivalence-rules.md), [ADR 0012](adr/0012-opt-in-equivalence-rules.md)) and Kotlin and Scala ([declarations/09](specs/declarations/09-kotlin-scala-equivalence-rules.md)), 0.4.0. JavaScript and TypeScript, Python and Go add quote, trailing comma and redundant parenthesis rules, and Go an import order rule ([declarations/11](specs/declarations/11-javascript-python-go-equivalence-rules.md)). Rust adds the same literal, trailing comma and parenthesis rules and a `use` order rule, leaving macro arguments and attributes alone ([declarations/12](specs/declarations/12-rust-equivalence-rules.md)). PHP adds quote, literal, short array syntax, trailing comma, keyword case, parenthesis and `use` import order rules, leaving interpolated strings, heredocs and nowdocs alone ([declarations/13](specs/declarations/13-php-equivalence-rules.md)). CSS, SCSS and Less add hex colour, number, zero length, string quote, last semicolon and letter case rules for property declarations, leaving selectors, custom properties, at-rule preludes, interpolations and Less escapes alone ([declarations/14](specs/declarations/14-css-equivalence-rules.md)).

### Formatting-only recall in Kotlin and Scala

Line breaks inside brackets and next to continuing tokens are formatting, and a Scala 3 declaration re-indented as a whole is formatting-only ([declarations/07](specs/declarations/07-kotlin-scala-formatting.md), 0.4.0).

### Reviewed marks in the outline

Mark changes reviewed, see `N of M reviewed` in the summary line and hide reviewed rows ([outline/12](specs/outline/12-reviewed-marks.md), 0.4.0). The Changes tree and the review trees show and set the same marks ([review progress](#review-progress-in-the-changes-tree)).

### Copy the structural summary as Markdown

"Copy Structural Summary" copies selected files from Local Changes, the Commit tool window, the Git log or the GitHub and GitLab pull request trees, or one file from its outline, as a Markdown list of file summaries and declaration rows. It includes every reported change, whatever the current filter hides, and copies no source code ([changes-tree/10](specs/changes-tree/10-copy-summary.md), 0.6.0).

### Review progress in the Changes tree

Local Changes, the Commit tool window, the Git log and the GitHub and GitLab pull request trees end each file's summary with `N of M reviewed` or `all reviewed`, show the `reviewed` label on declaration rows, mark a whole file or a declaration from the context menu, and hide reviewed rows with Hide Reviewed. The marks are the outline's, matched by declaration and text ([changes-tree/09](specs/changes-tree/09-review-progress.md), 0.6.0). A file whose changes are all reviewed can also be marked viewed in its GitHub pull request or GitLab merge request ([changes-tree/15](specs/changes-tree/15-viewed-when-reviewed.md), 0.7.0).

### Visual links for moved code

Gutter icons and scrollbar marks on both sides of a moved declaration ([outline/13](specs/outline/13-moved-code-markers.md), 0.4.0).

### Expand context to the enclosing declaration

An "Expand Declaration" action expands every collapsed unchanged fragment in a changed declaration ([outline/14](specs/outline/14-expand-to-declaration.md), 0.4.0).

### Settings button in the outline

A toolbar button that opens *Settings | Tools | SMART Diff*, with open outlines picking up applied settings ([outline/10](specs/outline/10-outline-settings-button.md), 0.4.0).

### Platform API stability

A weekly early-access Plugin Verifier run, an inventory in [PLATFORM-API.md](PLATFORM-API.md) with one adapter per API, and a guard that turns off only the feature whose API is missing ([platform/01](specs/platform/01-platform-api-stability.md), 0.4.0).

### Fewer controls

The outline and the Changes tree share one change type filter and one settings group ([changes-tree/04](specs/changes-tree/04-hide-and-filter.md) R19 to R21, [outline/03](specs/outline/03-change-type-filter.md) R11), replacing the tree's separate filter (0.5.0). Whether more controls can be merged waits for the [usability study](#usability-validation).

### Marketplace distribution

The plugin is published on the [JetBrains Marketplace](https://plugins.jetbrains.com/plugin/36327-smart-diff), so it can be found and updated from the IDE ([MARKETPLACE.md](MARKETPLACE.md), [RELEASING.md](RELEASING.md)).
