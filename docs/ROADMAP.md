# SMART Diff Roadmap

Status: 2026-12-15. The open items are candidates, not commitments, and their order is a proposal. Scope details live in the [product scope](specs/README.md#product-scope), the [feature specifications](specs/README.md) and the [technical specification](TECHNICAL-SPECIFICATION.md); what each release contains is in the [changelog](../CHANGELOG.md).

The latest release is 0.6.0, published on 2026-12-15 on GitHub and on the [JetBrains Marketplace](https://plugins.jetbrains.com/plugin/36327-smart-diff). It was released before the [0.6.0-rc.1](releases/0.6.0-rc.1-manual-check.md), [0.6.0-rc.2](releases/0.6.0-rc.2-manual-check.md) and [0.6.0](releases/0.6.0-manual-check.md) manual checks, the corpus validation and the relationship benchmark were run; they are listed under [Close the open manual checks](#close-the-open-manual-checks).

## Releases

| Release | Date | Theme | Record |
| --- | --- | --- | --- |
| 0.1.0 | 2026-10-22 | Structural outline for Java, Kotlin and Scala, Changes tree summary, noise pass | [Validation](VALIDATION.md#2026-10-22-010-noise-pass) |
| 0.1.1 | 2026-10-23 | Extraction detection | [Changelog](../CHANGELOG.md#011---2026-10-23) |
| 0.2.0 | 2026-11-05 | Three-way merge outline, declaration rows in the Changes tree | [Merge validation](VALIDATION.md#2026-11-02-merge-validation-rerun), [corpus rerun](VALIDATION.md#2026-11-04-two-sided-corpus-rerun) |
| 0.3.0 | 2026-11-10 | Changes tree in the IDE: hide and filter, caret follow, rename grouping step 1 | [Plan](releases/0.3.0-plan.md), [manual check](releases/0.3.0-manual-check.md) |
| 0.4.0 | 2026-11-20 | Structural relationships, Python, Rust, data formats, Swift | [Plan](releases/0.4.0-plan.md), [validation](VALIDATION.md#2026-11-19-040-release-validation) |
| 0.5.0 | 2026-11-26 | JavaScript and TypeScript, Go, CSS, PHP, SQL, C#, C and C++, moves inside declarations, one shared filter, Marketplace distribution | [Validation](VALIDATION.md#2026-11-25-050-release-validation) |
| 0.6.0 | 2026-12-15 | Outline interface improvements, review progress and buttons, generated files, code moved or extracted to another file, pull request comments, labels and folding in the code, more rewrite-only rules | [Changelog](../CHANGELOG.md#060---2026-12-15), [manual check](releases/0.6.0-manual-check.md) (pending) |

## Open

Items marked *(gap review)* came from a comparison with [SemanticDiff](RESEARCH.md#semanticdiff) on 2026-10-22, items marked *(weak-point review)* from a review of the plugin's strengths and weaknesses on 2026-11-13, and items marked *(UI idea N)* from the [UI ideas](UI-IDEAS.md) of 2026-12-03, ranked there and refined by a comparison with [RefactorInsight](RESEARCH.md#refactorinsight) on 2026-12-04; items marked *(RefactorInsight review)* came from a second review of RefactorInsight's features on 2026-12-14. The UI ideas follow the 0.6.0 work, in the ranking of UI-IDEAS.md; each gets a feature spec first ([SPEC-GUIDE.md](SPEC-GUIDE.md)) and its own setting in the "Interface" group that restores today's interface when turned off.

| Item | Spec |
| --- | --- |
| [Close the open manual checks](#close-the-open-manual-checks) | Each feature's details file |
| [Usability study sessions](#usability-validation) | [outline/06](specs/outline/06-usability-validation.md) (accepted) |
| [Relationship recall](#relationship-recall) | [relationships/03](specs/relationships/03-relationship-matching.md), [relationships/05](specs/relationships/05-inlining-detection.md), [declarations/05](specs/declarations/05-extraction-detection.md) R19 |
| [Interface improvements](#interface-improvements) | [outline/15](specs/outline/15-compact-outline-header.md) to [outline/20](specs/outline/20-label-legend.md) (implemented) |
| [Ruby](#ruby) | [Format coverage plan](FORMAT-COVERAGE.md) phase B5; not specified yet |
| [Changes tree opening bugs](#changes-tree-opening-bugs) | Issues #111 and #144 |
| [Code moved or extracted to another file](#code-moved-or-extracted-to-another-file) | Steps 1 and 2 specified and implemented: [relationships/09](specs/relationships/09-moves-across-files.md), [relationships/10](specs/relationships/10-extractions-across-files.md); of the RefactorInsight points, edits in moved code is [relationships/11](specs/relationships/11-edits-in-moved-code.md), the others are not specified yet; [UI idea 6](UI-IDEAS.md#6-links-and-previews-for-code-moved-or-extracted-to-another-file) |
| [Pull request comments](#pull-request-comments) | Steps 1 and 2 implemented: [outline/27](specs/outline/27-comment-on-a-change.md), [outline/28](specs/outline/28-comment-marks.md); step 3's thread details implemented as [outline/29](specs/outline/29-review-thread-details.md), the popup not specified yet; [UI idea 7](UI-IDEAS.md#7-pr-comments-in-smart-diff) |
| [Old and new signature](#old-and-new-signature) | Specified and implemented: [outline/22](specs/outline/22-old-and-new-signature.md); [UI idea 2](UI-IDEAS.md#2-old-and-new-signature) |
| [Riskiest changes first](#riskiest-changes-first) | Specified and implemented: [outline/23](specs/outline/23-riskiest-changes-first.md); [UI idea 3](UI-IDEAS.md#3-riskiest-changes-first) |
| [Labels and folding in the code](#labels-and-folding-in-the-code) | Specified and implemented: [outline/24](specs/outline/24-labels-in-the-code.md), [outline/25](specs/outline/25-fold-quiet-declarations.md); [UI idea 4](UI-IDEAS.md#4-labels-on-the-code-itself) |
| [Overview by change type across files](#overview-by-change-type-across-files) | Not specified yet; [UI idea 5](UI-IDEAS.md#5-overview-by-change-type-across-files) |
| [Refactorings in commit messages](#refactorings-in-commit-messages) | Specified and implemented: [changes-tree/11](specs/changes-tree/11-refactorings-for-commit-messages.md) |
| [Fold changes outside declarations](#fold-changes-outside-declarations) | Imports specified and implemented: [outline/25](specs/outline/25-fold-quiet-declarations.md) R17 to R28; other file region changes are not specified |
| [Refactoring-only commits](#refactoring-only-commits) | Specified and implemented: [changes-tree/12](specs/changes-tree/12-refactoring-only-commits.md); import-only file region changes count ([outline/25](specs/outline/25-fold-quiet-declarations.md) R17 to R28) |
| [Later](#later) | Not specified yet |

### Close the open manual checks

*(weak-point review)* Several physical IDE rows are recorded as partial, inconclusive or pending. The code for each is merged and covered by automated tests; what is missing is a run in a real IDE:

- **Changes tree caret follow** ([changes-tree/05](specs/changes-tree/05-changes-tree-caret-follow.md), issue #110, closed as delivered): R3 through the Local Changes splitter preview, R5 commit inclusion and R11. The splitter preview could not be produced on IC 2025.1 in the 0.3.0 runs ([manual check](releases/0.3.0-manual-check.md#d-changes-tree-caret-follow-110-r1r11)).
- **Other 0.3.0 rows:** the outline filter toggle, the Structural Outline shortcut and its toolbar position, result-edit following in the merge window and the merge window's `not tracked` note, listed in the [0.3.0 manual check](releases/0.3.0-manual-check.md).
- **The [refactorings view manual check](VALIDATION.md#2026-11-09-refactorings-view-manual-check).**
- **The corpus validation and the relationship benchmark for 0.6.0**, not run before the release ([RELEASING.md](RELEASING.md) step 3).
- **The 0.4.0 and 0.5.0 physical checks** on IC 2025.1.3 and IU 2026.3, pending since each release's validation.
- **The [0.6.0-rc.1 manual check](releases/0.6.0-rc.1-manual-check.md):** the six outline interface improvements, the settings help, copy as Markdown, review progress, generated files, Rust equivalence rules and Tree-sitter code moves.
- **The [0.6.0-rc.2 manual check](releases/0.6.0-rc.2-manual-check.md):** review across files from the keyboard, generated files by file name, and the PHP and CSS, SCSS and Less equivalence rules.
- **The [0.6.0 manual check](releases/0.6.0-manual-check.md):** code moved or extracted to another file, old and new signatures, riskiest changes first, labels and folding in the code, review buttons, pull request comments, refactorings for commit messages and refactoring-only commits.
- **Generated files** ([changes-tree/08](specs/changes-tree/08-generated-files.md), PR #239): a project with a `.gitattributes` marking one file `linguist-generated`, a changed `package-lock.json`, a Go file with the `Code generated … DO NOT EDIT.` header and an ordinary changed file; what Local Changes and the Commit tool window show with "Summarize generated files" off and on, and the outline's summary line for the generated file.
- **Review progress in the Changes tree** ([changes-tree/09](specs/changes-tree/09-review-progress.md), PR #242): marking a file in Local Changes marks every change in its outline; marking one declaration in the outline shows `1 of M reviewed` in the tree; editing it drops the mark; the marks survive a restart; the same in a pull request's changes tree when an account is configured.

Re-run them, fix any real failure, and move the rows that can be driven through the real action path into UI tests, so fewer release rows depend on a manual run.

### Usability validation

Decided 2026-11-01 as the check that the outline meets its main goal. A small, repeatable study compares finding changed declarations with the outline and with the native diff, and records time and accuracy. Specified in [outline/06](specs/outline/06-usability-validation.md) (accepted, 2026-11-10; revised 2026-11-26 so each participant does each task once); the study kit is prepared in [docs/usability-study](usability-study/README.md), and the sessions, with at least 6 participants, are pending. No release text may claim that the outline makes reviews faster until the study passes outline/06 R7. Its results also show which outline controls are used, which decides whether more of them can be merged after the [shared filter](#fewer-controls).

### Relationship recall

*(weak-point review)* The 0.5.0 benchmark run reported precision 1.000 and recall 0.966 (0.924 held-out), with 12 labelled relationships missed. The [2026-11-28 run](VALIDATION.md#2026-11-28-short-extraction-helpers-and-label-fixes) links short helpers that replaced their code with a call ([declarations/05](specs/declarations/05-extraction-detection.md) R18) and fixes three labels, for recall 0.992 (0.981 held-out) with no wrong pair. The [2026-12-21 run](VALIDATION.md#2026-12-21-the-last-three-relationship-recall-misses) recovers those 3 (a condition extracted into a property, declarations/05 R19; a rename whose old name a new declaration took, relationships/03 R22; a rename known from its uses, R23) and fixes one label, for recall 0.980 (389 of 397, 0.960 held-out) on the 666-case list with no wrong pair. Still missed are 8 pairs in 5 held-out cases labelled since: a value moved and renamed out of a removed object, two helpers split out of one function, an extraction found from only one of its two sources, a helper unified from two functions, and a Builder property renamed with its default changed.

### Interface improvements

*(UI review)* A review of the outline's interface on 2026-11-30 found six changes, each behind its own setting in a new "Interface" group, on by default, and each restoring today's interface when turned off ([settings/01](specs/settings/01-settings-page.md) R29 to R35): a compact header with the summary on its own line ([outline/15](specs/outline/15-compact-outline-header.md)), keyboard review navigation ([outline/16](specs/outline/16-review-navigation.md)), quieter rows ([outline/17](specs/outline/17-quieter-outline-rows.md)), find in the outline ([outline/18](specs/outline/18-find-in-outline.md)), one relationship marker per declaration in the gutter ([outline/19](specs/outline/19-relationship-gutter-marker.md)) and a label legend ([outline/20](specs/outline/20-label-legend.md)). They are built one at a time in the order 15, 17, 16, 18, 20, 19. Delivered: the compact header ([outline/15](specs/outline/15-compact-outline-header.md), 2026-11-30), quieter rows ([outline/17](specs/outline/17-quieter-outline-rows.md), 2026-11-30), review navigation ([outline/16](specs/outline/16-review-navigation.md), 2026-11-30), find in the outline ([outline/18](specs/outline/18-find-in-outline.md), 2026-11-30), the label legend ([outline/20](specs/outline/20-label-legend.md), 2026-12-01) and the relationship gutter marker ([outline/19](specs/outline/19-relationship-gutter-marker.md), 2026-12-01). Review across files from the keyboard ([outline/21](specs/outline/21-review-across-files.md), 2026-12-03), UI idea 1, follows in 0.6.0-rc.2.

### Ruby

Phase B5 of the [format coverage plan](FORMAT-COVERAGE.md#5-phases): a Ruby provider on the JetBrains Ruby plugin's PSI (`org.jetbrains.plugins.ruby`), bundled in RubyMine, built on the paid-IDE pattern the other B phases use, with a RubyMine verifier family. Modules, classes, methods, singleton methods and constants are declarations; `attr_*` and DSL calls stay content. RubyMine's licensing is open question F5.

### Changes tree opening bugs

Before the other UI ideas: a double-click on a Changes tree file or declaration row opens nothing (issue #111), and the single-click preview is not verified with both preview settings (issue #144). Both sit on the review path that review across files uses. Checked by hand on 2025.1.3 and 2026.3.1 on 2026-12-08: a double-click right of a declaration's label opened nothing and is fixed ([changes-tree/02](specs/changes-tree/02-changes-tree-declarations.md) R22); the rest passed ([VALIDATION.md](VALIDATION.md#2026-12-08-changes-tree-clicks-and-the-single-click-preview-111-144)).

### Code moved or extracted to another file

*(UI idea 6)* A declaration moved to another file shows today as `removed` in one file and `added` in the other. The idea links the two on both sides (`moved to OrderRepository.java`, `moved from OrderService.java`, `extracted to PriceCalculator.costFor`) in the outline, the gutter marker popup and the Changes tree rows, with a "Compare with Original" diff of just the moved code. Step 1 covers whole declarations moved across files, step 2 code extracted into another file; each is L. Both need the product scope extended, since [specs/README.md](specs/README.md) leaves cross-file refactoring detection out; this item replaces "Relationships across files" in [Later](#later). Step 1 is [relationships/09 Moves across files](specs/relationships/09-moves-across-files.md), 2026-12-04: it matches the whole change set and guards short declarations, with whole-declaration moves of the same kind, name and signature only. Step 2 is [relationships/10 Extractions across files](specs/relationships/10-extractions-across-files.md), 2026-12-08: an added method or function whose body is mostly code removed from a changed declaration in another file, with the extraction detection thresholds and the same notes, actions and setting. The other points below remain for later steps. The RefactorInsight comparison adds:

- **Match the whole change set:** every file of Local Changes, the commit or the pull request, not only those of the open diff window, within the Changes tree's 500-file limit. Pair moved and renamed files and classes first, then pool the remaining removed and added declarations, as RefactoringMiner does.
- **Say whether the code changed:** `moved unchanged` or `moved with 3 edits` on the link, so the reviewer opens Compare with Original only when needed. Specified and implemented as [relationships/11 Edits in moved code](specs/relationships/11-edits-in-moved-code.md), 2026-12-14, for moves of whole declarations.
- **Compare with Original as a chain:** one diff chain over every cross-file relationship in the change set, so Next and Previous step through them, opened from the outline, the Changes tree and the Git log rows. Specified and implemented as [relationships/12 Step through moved code](specs/relationships/12-step-through-moved-code.md), 2026-12-21: "Compare Moved Code" in the outline's and the trees' context menus, and "Open in Diff Window" of the popup, open the platform's diff chain with one comparison per move or extraction.
- **Group many-to-one moves:** methods pulled up into a new superclass read as one `extracted superclass` relationship with its members, not as separate moves, and members moved from one class into a new class read as one `extracted class`. Compare with Original shows such a group with the source snippets stacked on one side, in SMART Diff's own panel rather than by rewiring the platform viewer.
- **Guard short declarations:** across a whole change set, one-statement accessors are the main source of wrong pairs. A getter or setter pairs across files only on an exact match with a single candidate, and the pairing floor reuses the extraction thresholds ([EXTRACTION-DETECTION.md](EXTRACTION-DETECTION.md) §4.5) before any new one is tuned.
- **Pull up and push down need the type hierarchy:** the PSI providers can tell a move into a superclass or subclass from a plain move; the Tree-sitter languages cannot, so they show `moved`.
- **Benchmark first:** cross-file cases in the [relationship benchmark](RELATIONSHIP-BENCHMARK.md) from RefactoringMiner's list (move class, move method, move and rename, extract and move, pull up and push down, extract superclass and interface), under the `no-new-wrong-pairs` gate. RefactoringMiner (MIT) can flag cases the labels miss on the Java and Kotlin commits, as a check on the labels, not as an engine.

In the RAID field study of refactoring-aware diffs (Brito and Valente, 2021), 71.8% of moves crossed files, which is why this item ranks above the smaller ideas.

### Pull request comments

*(UI idea 7)* Pull request review comments from SMART Diff, in three steps: a "Comment on This Change" action that opens the GitHub or GitLab plugin's own comment editor at the declaration's first changed line (S–M); comment badges on outline rows, "Next Unresolved Comment" and a "with unresolved comments" filter (M–L); and, optionally, SMART Diff's own comment popup (L). Steps 1 and 2 were specified on 2026-12-14 as [outline/27](specs/outline/27-comment-on-a-change.md) and [outline/28](specs/outline/28-comment-marks.md), through the collaboration tools' editor model that both plugins share ([ADR 0017](adr/0017-review-comments-through-the-collaboration-tools-editor-model.md)): "Comment on This Change" opens the plugin's comment editor over the declaration's first changed lines, also from a pull request tree row; rows with review threads get a comment mark that follows the plugin live, with "Next Commented Change", "Previous Commented Change" and "Show Review Threads". Replying and resolving stay in the plugins' inline threads. That model gives lines only, so resolved state, comment previews, a "with unresolved comments" filter, comment text filled in from the change, marks in the review trees and SMART Diff's own popup form step 3, which needs adapters on each plugin's internal view models. The read-only part of step 3 is specified and implemented as [outline/29](specs/outline/29-review-thread-details.md), 2026-12-21: comment marks count threads, stand out while any is unresolved and preview authors and first lines in the tooltip; "Next Unresolved Comment", "Previous Unresolved Comment" and a per-window "Show Only Unresolved Comments" filter entry, behind "Show review thread details in the outline" in the "Interface" group, through each plugin's thread view models ([ADR 0018](adr/0018-review-thread-details-through-each-plugins-thread-view-models.md)). Replying, resolving, prefilled text, marks in the review trees and the popup stay open.

### Old and new signature

*(UI idea 2)* Show what changed in a signature, such as `applyDiscount(Order, double → BigDecimal)`, in the outline row or its tooltip, and in the Changes tree rows and the Markdown summary. Size S. Reviewers in the RAID study rarely opened signature changes, so it ranks below the cross-file work. Specified and implemented as [outline/22](specs/outline/22-old-and-new-signature.md), 2026-12-08: the row shows the parameters with `old → new`, `−old` and `+new`, in the outline, the trees, find and copied summaries, behind "Show old and new signature" in the "Interface" group; return types stay out, as signatures leave them out.

### Riskiest changes first

*(UI idea 3)* An optional order that lists behaviour changes (changed, signature, added, removed) before moved, formatting-only, rewrite-only and comment-only ones. Size S–M. Whether it earns a control next to the change type filter waits for the [usability study](#usability-validation). Specified and implemented as [outline/23](specs/outline/23-riskiest-changes-first.md), 2026-12-09: inside each container, rows with a behaviour change come before moved, formatting-only, rewrite-only and comment-only ones, in the container tree and under the refactorings view's Other changes, and review navigation follows the order. It is behind "List behaviour changes first" in the "Interface" group, off by default; the toolbar control still waits for the study.

### Labels and folding in the code

*(UI idea 4)* An inlay next to each changed declaration's header in the diff editors, such as `formatting-only`, `moved from Foo` or `extracted to describeItems`; and, from the RefactorInsight comparison, a setting that folds moved, renamed and formatting-only declarations in both panes, switched per diff, so the change type filter reaches the code. Size M. The labels are specified and implemented as [outline/24](specs/outline/24-labels-in-the-code.md), 2026-12-13: the quieter labels and the note of each declaration row, without `changed`, `signature changed`, `added` and `removed`, which the diff colours show, at the end of the declaration's header line in both editors, behind "Show change labels in the code" in the "Interface" group, next to the gutter marker of [outline/19](specs/outline/19-relationship-gutter-marker.md), which stays as it is. The folding is specified and implemented as [outline/25](specs/outline/25-fold-quiet-declarations.md), 2026-12-13: declarations that were only moved, reformatted, renamed, or changed in comments or by a rewrite rule fold below their header line in both editors, with the labels and the hidden line count as the placeholder; "Fold Minor Declarations in Editors" at the end of the change type filter menu switches it per diff window, and "Fold minor declarations in the code" in the "Interface" group, off by default, gives its starting value.

### Overview by change type across files

*(UI idea 5)* A view of the selected files or a whole pull request grouped by label, for example every signature change, with each row opening its file's diff at the declaration. Size L. Where it lives and its cost on large change sets are open.

### Refactorings in commit messages

*(RefactorInsight review)* A Markdown list of the change set's relationships (renames, moves, extractions and inlinings, across files too), ready for a commit message or pull request description, building on [copy as Markdown](#copy-the-structural-summary-as-markdown). Size S. RefactorInsight users ask for it (issue #141); moved up from [Later](#later) because the Markdown summary already holds most of it. Specified and implemented as [changes-tree/11](specs/changes-tree/11-refactorings-for-commit-messages.md): a separate "Copy Refactorings" action in the trees' context menus, next to "Copy Structural Summary", and an "Insert Refactorings" button in the commit message toolbar that appends the list for the changes included for commit.

### Fold changes outside declarations

*(RefactorInsight review)* RefactorInsight's "Hide non-functional changes" also folds changed imports. [outline/25](specs/outline/25-fold-quiet-declarations.md) folds only [foldable declarations](GLOSSARY.md#foldable-declaration), so a [file region](GLOSSARY.md#file-region) change that only adds, removes or reorders imports stays open in both editors. The idea folds such a change with the same switch, with a label such as `imports only` as the placeholder. Size S. Delivered 2026-12-15 as [outline/25](specs/outline/25-fold-quiet-declarations.md) R17 to R28: the Java, Kotlin, Scala, Python, Go, Rust, PHP and JavaScript and TypeScript providers tell imports apart, the other languages fold nothing, and an import the new code uses folds like any other. Left open: C and C++ `#include`, C# `using` and Swift `import` (they need a token type from the Tree-sitter helper), and folding other file region changes such as package lines and top-level statements.

### Refactoring-only commits

*(RefactorInsight review)* A marker on Git log commits in which every changed declaration is a [foldable declaration](GLOSSARY.md#foldable-declaration) (moved, formatting-only, comment-only, rewrite-only or rename candidate), so a reviewer can skip them or read them last; RefactorInsight has the same idea as its issue #9. Rename candidates count, although the glossary counts them as [behaviour changes](GLOSSARY.md#behaviour-change), because a rename is what such a commit usually does; since 2026-12-24 only those with high confidence do. [File region](GLOSSARY.md#file-region) changes that only add, remove or reorder imports count, as in [Fold changes outside declarations](#fold-changes-outside-declarations), since nearly every move or rename also changes imports; any other file region change keeps the commit unmarked. Size M. The analysis runs only for a commit the user selects or asks about, never for every row the log shows: RefactorInsight's worst bugs came from analysing commits while the user scrolled the log (its issues #41, #36 and #8). Specified as [changes-tree/12](specs/changes-tree/12-refactoring-only-commits.md): a `Refactoring only` row at the top of the Git log's commit details tree, built from the summaries that tree already computes for the selected commit, so no commit is analyzed while the user scrolls; a log column or filter would need every listed commit analyzed, and the details panel's status API is experimental. Since 2026-12-24, [changes-tree/14](specs/changes-tree/14-refactoring-only-commit-tags.md) also tags the commits on screen in a log column, with limits that keep scrolling free of analysis. A generated file keeps the commit unmarked, as do extractions, inlinings, cross-file moves with edits and usages in other files of a renamed declaration.

### Later

- **More stylesheet coverage:** rule sets inside SCSS control directives and the indented Sass syntax ([languages/18](specs/languages/18-css.md)).
- **Refactoring history:** a per-declaration history of refactorings, as RefactorInsight offers; not a review feature, so only if history becomes a goal.
- **Third-party engines:** consider making the `comparisonEngine` extension point public once a second production engine has used the result model without breaking changes (technical spec Q5).
- **Licence:** whether the PolyForm Noncommercial license, which rules out most use at work, stays as it is or gains a commercial option is the maintainer's decision and stays an open question.

## Delivered

Each item below is implemented and released; its spec holds the requirements and the design.

### Structural relationships

Relationships between declarations (renames, moves, kind changes, extractions, inlinings) are one list with a confidence and evidence, measured by the benchmark before any matcher change ([STRUCTURAL-RELATIONSHIPS.md](STRUCTURAL-RELATIONSHIPS.md), [RELATIONSHIP-BENCHMARK.md](RELATIONSHIP-BENCHMARK.md), [ADR 0008](adr/0008-relationships-are-the-source-of-truth-for-pairing.md)): the benchmark ([relationships/01](specs/relationships/01-relationship-benchmark.md)), the model ([relationships/02](specs/relationships/02-relationship-model.md)), whole-file matching ([relationships/03](specs/relationships/03-relationship-matching.md)), rename grouping ([relationships/04](specs/relationships/04-rename-grouping.md)), inlining ([relationships/05](specs/relationships/05-inlining-detection.md)), the refactorings view ([relationships/06](specs/relationships/06-refactorings-view.md)) and the release validation ([relationships/07](specs/relationships/07-relationship-validation.md)). Shipped across 0.3.0 and 0.4.0.

### Rename candidates

A removed and an added declaration of the same kind in the same container, with the same or a similar body, pair as an uncertain rename candidate, classes included ([declarations/03](specs/declarations/03-rename-candidates.md), 0.1.0). Overloads that all change signature at once pair by similarity ([declarations/01](specs/declarations/01-declaration-matching.md) R5).

### Rename grouping across usages

*(gap review)* A rename is read once with every usage it changed, each rename with its own highlight colour, for Java, Kotlin K2, Scala 2, Scala 3 and Python ([relationships/04](specs/relationships/04-rename-grouping.md), 0.3.0 and 0.4.0), and Go, Rust, PHP, SQL, and JavaScript and TypeScript (R20, 0.6.0). The Tree-sitter languages have no reference resolution, so they stay out.

### Extraction detection

An added method linked to the code it was extracted from, labelled "extracted from <declaration>" and framed on the old side ([EXTRACTION-DETECTION.md](EXTRACTION-DETECTION.md), [declarations/05](specs/declarations/05-extraction-detection.md), 0.1.1). The reverse, inlining, is [relationships/05](specs/relationships/05-inlining-detection.md) (0.4.0).

### Moves inside declarations

*(gap review)* Statements moved within or between declarations become `CODE_MOVE` relationships, listed as `moved code lines A–B → C–D` with markers and the edits inside highlighted, for Java, Kotlin, Scala 2, Scala 3 and Python ([relationships/08](specs/relationships/08-moves-inside-declarations.md), 0.5.0), then JavaScript and TypeScript, Go, PHP and CSS with their providers. Swift, C#, C and C++ get changed runs from the Tree-sitter engine and, with Rust, code moves ([declarations/10](specs/declarations/10-fine-grained-differencing.md) R24, R25, [relationships/08](specs/relationships/08-moves-inside-declarations.md) R22, R29, R30, 0.6.0).

### Fine-grained differencing

*(gap review)* The declaration engine compares the tokens of each changed declaration under its whitespace policy and reports changed runs, which the SMART Diff viewer highlights in place of the native word highlights ([declarations/10](specs/declarations/10-fine-grained-differencing.md), [ADR 0014](adr/0014-changed-runs-come-from-the-declaration-engine.md), 0.5.0). The [validation against Difftastic and GumTree](VALIDATION.md#2026-11-23-fine-grained-differencing-against-difftastic-and-gumtree) found no edit outside the changed runs. Inside comments, strings, text blocks and docstrings the highlights narrow to the changed words, and runs lose whitespace at their edges (declarations/10 R26 to R32; [validated](VALIDATION.md#2026-12-23-highlighted-runs-against-difftastic-and-gumtree) with no edit outside the runs). The SMART Diff viewer draws each change in the color of its kind, from color scheme keys, with one word highlight contrast for every kind ([outline/41](specs/outline/41-colors-by-kind-of-change.md), 2026-12-23), replacing the grey of [outline/36](specs/outline/36-quiet-changes-in-code.md).

### Multi-file summary in the Changes tree

A summary line and expandable declaration rows for each file in Local Changes and the Commit tool window, through the public `changesViewModifier` extension point ([changes-tree/01](specs/changes-tree/01-changes-tree-summary.md), [changes-tree/02](specs/changes-tree/02-changes-tree-declarations.md), [ADR 0006](adr/0006-changes-tree-summary-through-changes-view-modifier.md), 0.1.0 and 0.2.0), with hide and filter ([changes-tree/04](specs/changes-tree/04-hide-and-filter.md)) and caret follow ([changes-tree/05](specs/changes-tree/05-changes-tree-caret-follow.md)) in 0.3.0. The modal commit dialog has no hook and shows no summary.

### Generated files

*(gap review)* Lock files, minified files and source maps, the output of common code generators such as protobuf, gRPC, Dart build_runner and .NET designers (by file name), files with a generated-code header, including protoc, Thrift, ANTLR and Cython headers, and paths `.gitattributes` marks `linguist-generated`, `linguist-vendored` or `gitlab-generated` show `generated` in the Changes tree and the review trees instead of a summary, and are not compared there; the outline still compares them and ends its summary line with `· generated` ([changes-tree/08](specs/changes-tree/08-generated-files.md), 0.6.0).

### Summaries for added and deleted files

Added and deleted files get a summary and declaration rows, as every declaration added or removed ([changes-tree/06](specs/changes-tree/06-added-deleted-file-summaries.md), 0.4.0).

### Summary in pull request reviews and the Git log

*(gap review)* The Git log's commit details and GitHub and GitLab pull request changes show the same summary and declaration rows as the Changes tree, through the tree's `model` property ([changes-tree/07](specs/changes-tree/07-review-tree-summaries.md), [ADR 0013](adr/0013-review-tree-summaries-through-the-tree-model-property.md), 0.4.0).

### Structural outline for three-way merges

The declarations changed on each side of a merge, in the merge window and in three-sided diffs, grouped by side, for Java, Kotlin, Scala 2 and Scala 3 and later every language with a provider ([THREE-WAY-MERGE.md](THREE-WAY-MERGE.md), [merge/01](specs/merge/01-merge-join.md) to [merge/06](specs/merge/06-merge-validation.md), [ADR 0007](adr/0007-merge-outline-attaches-through-a-delegating-merge-tool.md), 0.2.0). SMART Diff never resolves or edits anything.

### Scala

Scala 2 and Scala 3 through the Scala plugin's PSI, in an optional descriptor, with the dialect chosen from both texts ([languages/03](specs/languages/03-scala.md), 0.1.0).

### Python

Python through `PythonCore`, with the indentation-significant whitespace policy ([languages/04](specs/languages/04-python.md), 0.4.0).

### Rust

Rust through the JetBrains Rust plugin, in a `rust/` subproject on IntelliJ IDEA Ultimate ([languages/05](specs/languages/05-rust.md), [ADR 0011](adr/0011-rust-provider-build-target-spike.md), 0.4.0).

### More languages

The [format coverage plan](FORMAT-COVERAGE.md) is delivered except phase B5, [Ruby](#ruby): the structure-view fallback for every other language ([languages/06](specs/languages/06-structure-view-fallback.md)); JSON, YAML, properties, TOML, XML and HTML with keys as declarations ([ADR 0009](adr/0009-structured-data-keys-are-declarations.md), [languages/07](specs/languages/07-json.md) to [languages/15](specs/languages/15-html.md)); Groovy and Gradle scripts, shell and Markdown (0.4.0); and, on the paid-IDE build pattern, JavaScript and TypeScript, Go, CSS, SCSS and Less, PHP and SQL ([languages/16](specs/languages/16-javascript-typescript.md) to [languages/20](specs/languages/20-sql.md), 0.5.0).

### Tree-sitter support

A `Declarations (Tree-sitter)` engine with bundled grammars for Swift (0.4.0) and C#, C and C++ (0.5.0) in files the IDE opens as plain text or TextMate files, run in a native helper process ([engines/05](specs/engines/05-tree-sitter.md), [ADR 0015](adr/0015-tree-sitter-languages-are-chosen-by-file-name.md), [ADR 0016](adr/0016-tree-sitter-runs-in-a-native-helper-process.md)). Changed runs and moves inside declarations for these languages came with 0.6.0 ([moves inside declarations](#moves-inside-declarations)).

### C and C++ macro recovery

*(T3 validation)* A C or C++ file that the grammar cannot fully parse is parsed again with common macro patterns, such as export and `constexpr` macros, namespace macros on lines of their own, `foreach`-style block macros and conditionals inside function bodies, read as blank space and still compared ([engines/06](specs/engines/06-c-cpp-macro-recovery.md), 0.6.0). Nothing is expanded. The [validation](VALIDATION.md#2026-11-26-c-and-c-macro-recovery) reran the T3 corpus.

### Moved lines in unsupported files

*(gap review)* Files no engine can analyze are compared by lines, and moved blocks of at least 3 lines are listed and framed ([engines/04](specs/engines/04-moved-lines.md), 0.4.0).

### Hide comment-only changes

*(gap review)* An opt-in `comment-only` label that the change type filter can hide ([outline/11](specs/outline/11-comment-only-changes.md), 0.4.0).

### Opt-in equivalence rules

*(gap review)* Opt-in rules that mark numeric literal, string escape and redundant parenthesis rewrites `rewrite-only`, for Java ([declarations/08](specs/declarations/08-equivalence-rules.md), [ADR 0012](adr/0012-opt-in-equivalence-rules.md)) and Kotlin and Scala ([declarations/09](specs/declarations/09-kotlin-scala-equivalence-rules.md)), 0.4.0. JavaScript and TypeScript, Python and Go add quote, trailing comma and redundant parenthesis rules, and Go an import order rule ([declarations/11](specs/declarations/11-javascript-python-go-equivalence-rules.md)). Rust adds the same literal, trailing comma and parenthesis rules and a `use` order rule, leaving macro arguments and attributes alone ([declarations/12](specs/declarations/12-rust-equivalence-rules.md)). PHP adds quote, literal, short array syntax, trailing comma, keyword case, parenthesis and `use` import order rules, leaving interpolated strings, heredocs and nowdocs alone ([declarations/13](specs/declarations/13-php-equivalence-rules.md)). CSS, SCSS and Less add hex colour, number, zero length, string quote, last semicolon and letter case rules for property declarations, leaving selectors, custom properties, at-rule preludes, interpolations and Less escapes alone ([declarations/14](specs/declarations/14-css-equivalence-rules.md)).

### Formatting-only recall in Kotlin and Scala

*(weak-point review)* Line breaks inside brackets and next to continuing tokens are formatting, and a Scala 3 declaration re-indented as a whole is formatting-only ([declarations/07](specs/declarations/07-kotlin-scala-formatting.md), 0.4.0).

### Reviewed marks in the outline

Mark changes reviewed, see `N of M reviewed` in the summary line and hide reviewed rows ([outline/12](specs/outline/12-reviewed-marks.md), 0.4.0). The Changes tree and the review trees show and set the same marks ([review progress](#review-progress-in-the-changes-tree)).

### Copy the structural summary as Markdown

*(gap review)* "Copy Structural Summary" copies selected files from Local Changes, the Commit tool window, the Git log or the GitHub and GitLab pull request trees, or one file from its outline, as a Markdown list of file summaries and declaration rows. It includes every reported change, whatever the current filter hides, and copies no source code ([changes-tree/10](specs/changes-tree/10-copy-summary.md), 0.6.0).

### Review progress in the Changes tree

*(gap review)* Local Changes, the Commit tool window, the Git log and the GitHub and GitLab pull request trees end each file's summary with `N of M reviewed` or `all reviewed`, show the `reviewed` label on declaration rows, mark a whole file or a declaration from the context menu, and hide reviewed rows with Hide Reviewed. The marks are the outline's, matched by declaration and text ([changes-tree/09](specs/changes-tree/09-review-progress.md), 0.6.0). A file whose changes are all reviewed can also be marked viewed in its GitHub pull request or GitLab merge request ([changes-tree/15](specs/changes-tree/15-viewed-when-reviewed.md)).

### Visual links for moved code

*(gap review)* Gutter icons and scrollbar marks on both sides of a moved declaration ([outline/13](specs/outline/13-moved-code-markers.md), 0.4.0).

### Expand context to the enclosing declaration

*(gap review)* An "Expand Declaration" action expands every collapsed unchanged fragment in a changed declaration ([outline/14](specs/outline/14-expand-to-declaration.md), 0.4.0).

### Settings button in the outline

A toolbar button that opens *Settings | Tools | SMART Diff*, with open outlines picking up applied settings ([outline/10](specs/outline/10-outline-settings-button.md), 0.4.0).

### Platform API stability

*(weak-point review)* A weekly early-access Plugin Verifier run, an inventory in [PLATFORM-API.md](PLATFORM-API.md) with one adapter per API, and a guard that turns off only the feature whose API is missing ([platform/01](specs/platform/01-platform-api-stability.md), 0.4.0).

### Fewer controls

*(weak-point review)* The outline and the Changes tree share one change type filter and one settings group ([changes-tree/04](specs/changes-tree/04-hide-and-filter.md) R19 to R21, [outline/03](specs/outline/03-change-type-filter.md) R11), replacing the tree's separate filter (0.5.0). Whether more controls can be merged waits for the [usability study](#usability-validation).

### Marketplace distribution

*(weak-point review)* The plugin is published on the [JetBrains Marketplace](https://plugins.jetbrains.com/plugin/36327-smart-diff), so it can be found and updated from the IDE ([MARKETPLACE.md](MARKETPLACE.md), [RELEASING.md](RELEASING.md)).
