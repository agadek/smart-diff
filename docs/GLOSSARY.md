# SMART Diff

A structure-aware addition to the IntelliJ diff that shows which declarations changed between two versions of a source file.

This glossary is the dictionary for the [feature specifications](specs/README.md). Each term is a heading, so a spec can link to it, for example `GLOSSARY.md#declaration`.

## Comparison

### Old side

The earlier of the two versions of a file being compared, as supplied by the IDE diff.
_Avoid_: left, base, before

### New side

The later of the two versions of a file being compared, as supplied by the IDE diff. It is often editable.
_Avoid_: right, target, after

### Native diff

The IDE's own line and word diff for the same comparison.
_Avoid_: text diff, default diff, raw diff

### Collapsed unchanged fragment

A run of unchanged lines that the native diff hides behind a separator when its "Collapse unchanged fragments" option is on; clicking the separator shows the lines again.
_Avoid_: fold, hidden lines, folded block

### One-sided diff

A diff of an added or deleted file that shows only the side where the file exists, the [new side](#new-side) for an added file and the [old side](#old-side) for a deleted file.
_Avoid_: one-side diff, single diff

### Comparison engine

One interchangeable way of comparing the old side and new side and producing a structural outline. A user can choose between engines that support the same language.
_Avoid_: diff engine, matcher, backend, algorithm, strategy

### Declaration engine

The comparison engine that SMART Diff ships. It compares the declarations of both sides, using the IDE's parser for the language.
_Avoid_: PSI engine, default engine

### Supported language

A language for which at least one comparison engine works in the current IDE.
_Avoid_: enabled language

### Analysis limits

The largest file size, the most declarations per side and the longest time a comparison may take. A comparison over a limit is not analyzed.
_Avoid_: thresholds, caps

### Structure-view fallback

The generic declaration provider that builds a declaration tree from the IDE's structure view for a language without a dedicated provider.
_Avoid_: generic engine, fallback engine

### Line comparison

The comparison that the structural outline uses for a file no comparison engine supports, which reads each line as one unit and reports moved blocks of lines.
_Avoid_: line engine, text engine, fallback diff

### Tree-sitter language

A language the IDE has no language support for, such as Swift in IntelliJ IDEA, that the Tree-sitter engine compares with a grammar bundled in the plugin, chosen by the file name's extension. Specified in [Tree-sitter engine](specs/engines/05-tree-sitter.md).
_Avoid_: TextMate language, unsupported language

## Structure

### Declaration

A named construct a reviewer would look for by name, such as a class, method, function, field or property. Local variables, lambdas and anonymous classes are part of their containing declaration, not declarations themselves. Keys, tags and sections of data files are declarations too.
_Avoid_: entity, node, element, member, symbol

### Kind

What sort of declaration it is, such as class, interface, trait, method, function, field or property.
_Avoid_: type, category

### Container

The declaration that directly encloses another declaration. A top-level declaration has no container.
_Avoid_: parent node, owner, scope

### Supertype

A class, interface or trait that a class, interface, trait or object names in its declaration as the one it extends or implements.
_Avoid_: parent class, base type

### Signature

The parameter types of a declaration as written in the source, used to tell overloads apart. The matching signature removes whitespace; the display signature keeps one space where the source separates words, for labels.
_Avoid_: descriptor, type signature

### File region

Source that belongs to no declaration, such as the package line, imports and top-level statements.
_Avoid_: header, preamble, top-level code

### Key

A named entry of a structured data file, such as a JSON object member.
_Avoid_: property, field, attribute

### Tag

A named element of an XML or HTML file, such as a Maven POM dependency or a Spring bean.
_Avoid_: element, node

### Section

A named container of a structured data file, such as a TOML table, a YAML document or a Markdown heading.
_Avoid_: block, group, header

### Rule set

A block of a CSS, SCSS or Less stylesheet named by its selectors, such as `.button { … }`.
_Avoid_: ruleset, style rule, selector block

### SQL dialect

The variant of SQL that a database accepts, such as PostgreSQL or MySQL, which decides how the SQL parser reads a file.
_Avoid_: flavour, SQL language, database type

### Parse error

Source that the language's parser could not read. Code with a parse error that changed is unanalyzed.
_Avoid_: syntax error, broken code

### Macro recovery

A second parse of a C or C++ file with a parse error, in which common macro patterns are read as blank space and still compared, so the grammar finds the declarations around them. Specified in [C and C++ macro recovery](specs/engines/06-c-cpp-macro-recovery.md).
_Avoid_: macro expansion, preprocessing

## Matching

### Counterpart

The declaration on the other side that a declaration is matched to.
_Avoid_: pair, mapping, partner

### Match

A declaration on the old side paired with its counterpart on the new side.
_Avoid_: mapping, correspondence

### Uncertain

A declaration whose counterpart cannot be determined unambiguously. It is always shown, never guessed.
_Avoid_: ambiguous, fuzzy match, unresolved

### Candidate

A declaration on the other side that could be the counterpart of an uncertain declaration.
_Avoid_: option, possible match

### Rename candidate

A removed and an added declaration of the same kind with similar content, shown as one declaration whose name changed, such as `method total → sum()`. The pairing may be wrong, so it is always shown.
_Avoid_: rename, renamed declaration

### Renamed

The label of a rename candidate whose usages in the file resolve to its old name on the old side and its new name on the new side, which confirms the pairing.
_Avoid_: confirmed rename, rename candidate (for a confirmed one)

## Change kinds

### Added

A declaration with no counterpart on the old side.
_Avoid_: inserted, new

### Removed

A declaration with no counterpart on the new side.
_Avoid_: deleted, gone

### Changed

A matched declaration whose own source differs beyond formatting.
_Avoid_: modified, updated, edited

### Signature changed

A matched declaration whose signature differs, such as a method with a new parameter. It also counts as changed.
_Avoid_: overload change, new signature

### Kind change

A matched declaration whose kind differs, such as a class turned into a trait. It is shown as `trait → class Shape` and counts as a signature change.
_Avoid_: type change, converted

### Formatting-only

A matched declaration whose own source differs only in whitespace the language treats as insignificant. It says nothing about runtime behaviour.
_Avoid_: whitespace change, cosmetic change, equivalent, semantically equal

### Comment-only

A changed declaration whose own source differs only in comments, and possibly in formatting, shown with this label in the structural outline when the user turns the option on. It says nothing about runtime behaviour.
_Avoid_: doc change, cosmetic change, equivalent

### Equivalence rule

An opt-in, language-specific rule that names one kind of rewrite that keeps a value, such as an integer literal written in another base, used only to mark rewrite-only declarations ([declarations/08](specs/declarations/08-equivalence-rules.md)).
_Avoid_: invariance, normalization, equivalence

### Rewrite-only

A changed declaration whose own source differs only in rewrites that the user's enabled equivalence rules name, and possibly in formatting, shown with this label in the structural outline when the user turns the option on. It claims only what each rule names, never that the two versions behave the same.
_Avoid_: equivalent, semantically equal, no-op change

### Changed run

A run of tokens inside a changed declaration that the declaration engine found different once whitespace is compared as for formatting-only changes, highlighted by the SMART Diff viewer ([declarations/10](specs/declarations/10-fine-grained-differencing.md)).
_Avoid_: token diff, word diff, inner change, hunk

### Moved

A matched declaration whose container or order among its siblings differs. It may also be changed or formatting-only.
_Avoid_: relocated, refactored

### Cross-file move

A declaration removed from one file of a change set and added, with the same kind, name and signature and mostly the same code, to another file of it. Both stay removed and added, with a note naming the other file ([relationships/09](specs/relationships/09-moves-across-files.md)).
_Avoid_: moved file, file move, cross-file relationship

### Cross-file extraction

An added method or function in one file of a change set whose body is mostly code removed from a changed declaration in another file of it. The new declaration stays added and the changed one changed, each with a note naming the other ([relationships/10](specs/relationships/10-extractions-across-files.md)).
_Avoid_: extract and move, moved extraction

### Pull up

A cross-file move of a member from a class into one of its supertypes, linked once for each class it left ([relationships/14](specs/relationships/14-pull-up-and-push-down.md)).
_Avoid_: hoist, move to parent

### Push down

A cross-file move of a member from a class into one or more of its subclasses, linked once for each subclass ([relationships/14](specs/relationships/14-pull-up-and-push-down.md)).
_Avoid_: move to child, sink

### Extracted group

An added class, superclass or interface whose members came from, or whose methods are already in, classes of other files of the change set, shown as one `extracted class`, `extracted superclass` or `extracted interface` ([relationships/15](specs/relationships/15-grouped-moves-across-files.md)).
_Avoid_: grouped refactoring, refactoring group, composite move

### Change set

The files a diff belongs to: every file of the Changes tree or review tree it was opened from, or of the local change list that holds its file.
_Avoid_: commit, file list, change list

### Moved-code marker

A gutter icon and a scrollbar mark that the structural outline adds in each editor at a moved declaration, linking its old and new positions.
_Avoid_: move arrow, move link

### Relationship marker

A gutter icon that the structural outline adds in each editor at a declaration that takes part in one or more relationships, showing how many and listing them when clicked.
_Avoid_: relationship icon, refactoring marker

### Moved block

A run of lines that the line comparison found removed in one place and added in another, with the same text apart from whitespace at the start and end of each line.
_Avoid_: moved hunk, moved chunk

### Code move

A run of whole statements removed from one place in a matched declaration and added at another place in the same or another matched declaration of the file, possibly with edits inside it ([relationships/08](specs/relationships/08-moves-inside-declarations.md)).
_Avoid_: statement move, moved block, moved hunk

### Extraction

An added method or function whose body is mostly code that a changed declaration on the old side had and no longer has. It stays added and is linked to that declaration, its extraction source. Specified in [extraction detection](specs/declarations/05-extraction-detection.md).
_Avoid_: refactored, moved code, split

### Extraction source

The changed declaration that an extraction's code came from. It is labelled `code extracted to <declaration>`.
_Avoid_: origin, original method

### Extraction target

The added declaration that code was extracted into. It stays added and is labelled `extracted from <source>`.
_Avoid_: destination, helper

### Unanalyzed

Source whose content could not be classified because it could not be parsed reliably. Its presence and kind are still known.
_Avoid_: broken, error region, unknown

## Merges

### Base

The common ancestor of the two versions being merged. In a merge, the old side of both comparisons is the base.
_Avoid_: ancestor, original, common version

### Side

One of the two versions being merged into the base, shown in the left or the right pane of the merge window. A side is named after the branch or revision it comes from, never "ours" or "theirs".
_Avoid_: ours, theirs, mine, local, remote

### Merge window

The IDE window that opens when a merge, rebase, cherry-pick or unstash stops on a conflict: the two sides around an editable result pane.
_Avoid_: merge dialog, conflict editor

### Result pane

The editable middle pane of the merge window, which starts as the base and holds the merged file.
_Avoid_: output, merged pane, center editor

### Three-sided diff

A read-only diff of three versions side by side, with the base in the middle, such as a patch or shelf conflict.
_Avoid_: three-way diff, 3-pane diff

### Changed on both sides

A base declaration that each side changed. It is where a merge is most likely to need the reviewer's attention, whether or not the merge window shows a conflict there.
_Avoid_: conflict, conflicting declaration (a [conflicting declaration](#conflicting-declaration) is one that holds a conflict)

### Same change on both sides

A declaration changed on both sides whose text is the same on the left and the right.
_Avoid_: duplicate change, identical conflict

### Merged without conflict

A declaration changed on both sides with no conflict of the merge window inside it.
_Avoid_: auto-merged, safe merge

### Conflicting declaration

The innermost declaration of a merge that holds a conflict of the merge window.
_Avoid_: conflicted method, clash

### Resolved conflict

A conflict of the merge window whose lines in the result pane now hold one side's version, or both sides' versions one after the other.
_Avoid_: fixed conflict, merged conflict

## Relationships

### Relationship

A link between declarations on the two sides that belong together, such as a rename, a move, a kind change, an extraction or an inlining. It adds to the change tree and never replaces or hides a change.
_Avoid_: mapping, correspondence, semantic match

### Confidence

How strong the evidence for a relationship is: high, medium or low. It is never a claim that the two versions behave the same.
_Avoid_: probability, certainty, score

### Evidence

The facts a relationship rests on, such as the old and new names, the shared code, the containers, the positions, a resolved usage or the engine's score; content and reference evidence carry source ranges.
_Avoid_: reason, proof

### Usage

A place in the compared file that refers to a declaration by name, such as a call or a type reference.
_Avoid_: call site, reference, occurrence

### Forced pair

A relationship the engine reports for a declaration that a benchmark label marks as ambiguous, where no pair is correct.
_Avoid_: false match, guess

### Smoke run

A relationship benchmark run on fewer cases than its minimums require. It shows that the benchmark works, and its numbers are never a baseline.
_Avoid_: partial baseline, quick run

### Inlining

A removed method or function whose body is mostly code that a changed declaration on the new side has and did not have. It stays removed and is linked to that declaration, its inlining target. Specified in [inlining detection](specs/relationships/05-inlining-detection.md).
_Avoid_: merged method, moved code

### Inlining target

The changed declaration that an inlining's code went into. It is labelled `code inlined from <declaration>`.
_Avoid_: destination, caller

### Refactoring group

A set of related changes that one refactoring made, such as a rename, its declaration and the usages it changed.
_Avoid_: refactoring set, change group

### Source coverage

The share of analyzed source that the nothing-hidden check covers, reported with each validation run.
_Avoid_: coverage score, hidden share

## Presentation

### Structural outline

The tree of changed declarations and file regions shown for one comparison.
_Avoid_: semantic view, structure diff, change tree

### Container tree

The structural outline's default view: the file's declarations in their containers, with no relationship rows first. The refactorings view is the other view.
_Avoid_: outline view, plain tree

### Refactorings view

The view of the structural outline that lists relationships first and the other changes after them. A toolbar button switches between it and the container tree.
_Avoid_: refactoring panel, semantic view

### Summary line

One line that counts the changes of a file by type, such as `2 changed · 1 added`. It starts the structural outline and follows the file in the Changes tree.
_Avoid_: stats, totals

### Label

A word after a declaration's name that says how it changed, such as `added`, `moved` or `rename candidate`.
_Avoid_: tag, badge, status

### Code label

A small chip at the end of a declaration's header line in a diff editor that repeats its quieter labels and note from the outline, such as `moved` or `formatting-only`, tinted by the kind of change. The framed declaration's code label names every label, `changed` and `added` included, and a reviewed declaration gets a grey `reviewed` chip.
_Avoid_: inlay, code annotation, editor badge

### Foldable declaration

A declaration whose outline row has only the labels moved, formatting-only, comment-only, rewrite-only or rename candidate, with no declaration under it with another label. "Fold Minor Declarations in Editors" folds it below its header line in the diff editors.
_Avoid_: quiet declaration, hidden declaration, collapsed change

### Refactoring-only

A set of changes, such as a commit, whose every file was analyzed and has only moved, renamed, high-confidence rename candidate, usages renamed, formatting-only, comment-only, rewrite-only, unchanged cross-file move or import changes. The Git log's commit details mark it `Refactoring only`, or name the comments when some changed; it claims what those labels claim, never that the code behaves the same.
_Avoid_: pure refactoring, safe commit, no-op commit

### Import-only change

A change of the file region in which every changed part lies inside a run of top-level import statements: imports added, removed, reordered or changed, and nothing else. "Fold Minor Declarations in Editors" folds the run with the placeholder `… imports only, N lines`.
_Avoid_: import noise, import diff

### Behaviour change

A change whose labels say the code may behave differently: changed, signature changed, added, removed, rename candidate, uncertain or unanalyzed. Moved, renamed, formatting-only, comment-only and rewrite-only changes are not.
_Avoid_: risky change, real change

### Minor change

A change that is not a behaviour change, so it can be skimmed: extracted, inlined, moved, renamed, usages renamed, formatting-only, comment-only or rewrite-only.
_Avoid_: quiet change, noise

### Overview

One list of a whole change set's changes, grouped into behaviour changes, moves and renames, other minor changes, and docs and imports, each listing its files with their counts, in the `SMART Diff Overview` tool window.
_Avoid_: dashboard, change set view

### Change type

A label the user can hide with the change type filter: changed, added, removed, moved or formatting-only, and in the structural outline also comment-only when that option is on.
_Avoid_: change category

### Change type filter

The menu of change types to hide, in the structural outline or in the Changes tree. Both views share one remembered filter; the merge outline has one of its own.
_Avoid_: hide filter, outline filter

### Change kind

The kind whose color a change of the SMART Diff viewer is drawn in: added, removed or changed, which need reading, or one of the minor kinds moved, comment-only, rewrite-only, formatting-only and usages renamed ([outline/41](specs/outline/41-colors-by-kind-of-change.md)).
_Avoid_: change color, change category

### Mostly different change

A change of the SMART Diff viewer whose word highlights cover most of its code on both sides, drawn as one filled block without them ([outline/61](specs/outline/61-mostly-different-changes.md)).
_Avoid_: rewritten change, rewrite (a rewrite-only declaration is something else)

### Word highlight contrast

The number of OKLCH lightness points by which every change kind's word highlights stand out from its line color in the SMART Diff viewer ([outline/41](specs/outline/41-colors-by-kind-of-change.md)).
_Avoid_: ΔL, delta, highlight strength

### Relationship kind filter

The menu of relationship kinds to hide in the refactorings view: rename, move, kind change, extraction and inlining.
_Avoid_: refactoring filter, relationship filter

### Reviewed mark

A mark the reviewer puts on a change in the structural outline, the Changes tree or a review tree to say they have read it, kept until that declaration's text changes again; the change is then [changed since review](#changed-since-review).
_Avoid_: approved, checked, done

### Review-later flag

A flag the reviewer puts on a change in the structural outline, the Changes tree or a review tree to come back to it, kept until that declaration's text changes again; a flagged change is not reviewed.
_Avoid_: bookmark, todo, pending

### Changed since review

A change that had a reviewed mark and whose text has changed since; it is not reviewed, and it keeps this state until it is marked reviewed again or the marks are cleared.
_Avoid_: stale, outdated, re-review

### Label legend

The popup, opened from the structural outline's help button, that explains each label, confidence word and row colour.
_Avoid_: help page, key, cheat sheet

### Outline toggle

The Structural Outline toolbar button or the outline's Hide button that shows or hides the structural outline in one diff window.
_Avoid_: outline switch, show outline button

### Minimized outline

The structural outline reduced to a thin strip at the edge of a diff where its panel sat; it keeps its result and comes back when the strip is clicked.
_Avoid_: collapsed outline, hidden outline

### Review bar

The bar above a viewer that has no structural outline, such as a rendered Markdown view, that shows the change set's progress and marks the whole file reviewed.
_Avoid_: strip, banner, review notice

### File list

The files a diff window, an editor-tab diff or a review diff shows one after another, in the order its "Compare Next File" and "Compare Previous File" step through them.
_Avoid_: chain, change list, file queue

### Engine dropdown

The outline toolbar's list of the comparison engines that support the file's language.
_Avoid_: engine picker, engine menu

### SMART Diff viewer

The side-by-side viewer "Side-by-side viewer (SMART Diff)": the native side-by-side viewer, with the changes the change type filter hides shown faded and the changed runs highlighted inside changed declarations.
_Avoid_: filtering viewer, custom viewer

### Changes tree

The tree of changed files in the Local Changes view and the Commit tool window.
_Avoid_: change list, commit tree

### Generated file

A file that a tool writes, such as a lock file, a file whose header says it is generated, a file with a name that common code generators use, or a path that `.gitattributes` marks `linguist-generated`, `linguist-vendored` or `gitlab-generated`. The trees show `generated` for it instead of its summary.
_Avoid_: auto-generated file, machine file, ignored file

### Review tree

A tree of changed files outside the [Changes tree](#changes-tree): the Git log's commit details, or the changes of a GitHub pull request or a GitLab merge request.
_Avoid_: change browser, commit tree, PR tree

### Review diff

A two-sided diff of a GitHub pull request or a GitLab merge request in which the bundled GitHub or GitLab plugin shows its review threads and lets the user comment.
_Avoid_: PR diff, review mode, request diff

### Review thread

A pull or merge request comment and its replies, anchored to a line, that the GitHub or GitLab plugin shows inside a review diff; SMART Diff never stores or sends one.
_Avoid_: comment, discussion, conversation, note

### Comment mark

The comment icon and count at the end of an outline row whose code has review threads in a review diff ([outline/28](specs/outline/28-comment-marks.md)).
_Avoid_: comment badge, comment counter, bubble

### Unresolved thread

A [review thread](#review-thread) that nobody has resolved yet in the pull or merge request ([outline/29](specs/outline/29-review-thread-details.md)).
_Avoid_: open comment, active discussion, pending thread

### Thread popup

SMART Diff's popup that lists an outline row's [review threads](#review-thread) with buttons to resolve, reopen and reply to each ([outline/64](specs/outline/64-reply-and-resolve-review-threads.md)).
_Avoid_: comment popup, thread dialog, discussion panel
