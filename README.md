# SMART Diff

[![JetBrains Marketplace](https://img.shields.io/jetbrains/plugin/v/36327-smart-diff?label=JetBrains%20Marketplace&logo=jetbrains)](https://plugins.jetbrains.com/plugin/36327-smart-diff)
[![Downloads](https://img.shields.io/jetbrains/plugin/d/36327-smart-diff?logo=jetbrains)](https://plugins.jetbrains.com/plugin/36327-smart-diff)
[![Sponsor on GitHub](https://img.shields.io/badge/Sponsor-GitHub-ea4aaa?logo=githubsponsors&logoColor=white)](https://github.com/sponsors/agadek)
[![Support on Ko-fi](https://img.shields.io/badge/Support-Ko--fi-ff5e5b?logo=kofi&logoColor=white)](https://ko-fi.com/gadek)

A structure-aware diff viewer for IntelliJ-based IDEs.

**See which methods changed, moved or were only reformatted, and review a change declaration by declaration instead
of line by line.**

- **An outline of every changed declaration** beside the side-by-side diff, with each kind of change in its own colour,
  so a reformat or a move no longer hides the one method that changed.
- **A review loop**: Space marks a change reviewed and goes to the next one, J and K step through the changes, and the
  outline counts what is left in the file and in the whole pull request.
- **Refactorings found for you**: renames, moves, extractions and inlinings are single rows, also across files, and the
  Git log tags commits that only refactor.

![The SMART Diff side-by-side viewer on a change to OrderService.java, with the summary line 7 changed · 3 added · 1 removed · +10 minor above the structural outline, each kind of change in its own colour. J steps through the changed declarations, framing each in both editors, from imports changed past class OrderService formatting-only, 8 changes inside, to the method describeItems added, extracted from summary(Order).](docs/screenshots/readme/outline.gif)

JetBrains Marketplace: [plugins.jetbrains.com/plugin/36327-smart-diff](https://plugins.jetbrains.com/plugin/36327-smart-diff)

Source code: [github.com/agadek/smart-diff](https://github.com/agadek/smart-diff)

Plugin ID: `io.github.agadek.smartdiff`

## Features

### Structural outline

Open a two-sided diff (local changes, a commit, a pull request or "Compare with…") and the outline appears beside the
editors: a summary line, such as `7 changed · 3 added · 1 removed · +10 minor`, then the declarations that changed, each
with its kind: added, removed, changed, moved, signature changed, renamed, formatting-only and more. Select a row to
frame the declaration on both sides, or press Enter to jump to it. A class that was only reformatted but holds real
changes says so, such as `formatting-only, 8 changes inside`, so a collapsed row never looks safe to skip.
*Structural Outline* (Ctrl+Alt+Shift+G, on macOS Cmd+Option+Shift+G) shows or hides it.

In the SMART Diff side-by-side viewer each change is drawn in the colour of its kind, in both editors and on the
scrollbar: added, removed and changed code is strong, while code that was only moved, reformatted, renamed or rewritten
is faint, so what needs reading stands out. On a modified line only the code that changed is coloured, not the whole
line. The sides are titled Before and After, labels such as `moved` sit as chips
at the end of their declaration's line, and *Fold Minor Declarations in Editors* folds what only moved or was
reformatted. Pick the viewer in the diff's viewer menu; the outline offers it the first time a diff opens in the native
viewer. The outline sits right of the code, or left of it or below it with *Outline position*. In narrow windows a side outline starts minimized to a strip at its edge that counts what is left.

### Review loop

With the outline focused, or in a read-only editor, Space marks the change reviewed and goes to the next unreviewed
one, Shift+Space marks or unmarks it, J and K step through the changes, and L flags one for later. Reviewed rows get a
grey check mark and their code fades in the editors. The toolbar counts `13 changes · 2/13 reviewed`, a diff opened
from a review tree adds `File 4 of 15 · 52/130 reviewed in all`, and at the end of a file a panel says
`All 13 changes reviewed` and what is left to do. A change whose text changes after you reviewed it, such as after a
new push, says `changed since review`.

![Reviewing Customer.java and then Discounts.kt in one diff window: Space marks each change reviewed with a grey check, fades its code and goes to the next, while the toolbar counts up to 4 changes · 4/4 reviewed and the status line says All changes reviewed. Press again to go to the next file. The next Space opens Discounts.kt, and after its third change the outline shows the panel All 3 changes reviewed with the link Copy Structural Summary.](docs/screenshots/readme/review.gif)

The *SMART Diff Filter* hides chosen kinds of change, or shows only the changes to review later or changed since review;
the header says `2 hidden · Show all`. *Mark Reviewed and Next* (Ctrl+Alt+Shift+Space, on macOS Cmd+Option+Shift+Space)
does the same as Space from anywhere, and *Start This Review Over…* clears a review's marks with an Undo.

### Refactorings view

One toolbar toggle lists the refactorings before the other changes: each rename with its grouped usages, each move,
each extraction (`extracted from <source>`) and each inlining (`inlined into <target>`), with a confidence word, the
evidence behind it and a filter by kind. Selecting a row frames every endpoint on both sides.

![The Refactorings view of the outline for Customer.java, with the row rename fullName → displayName, 2 usages selected and expanded to its usages in greeting() and mailHeader(), which are listed only there, so Other changes holds just method isCorporate(). The renamed method is framed in both editors.](docs/screenshots/readme/refactorings-view.png)

### Moves and extractions across files

A declaration removed from one file of a commit, pull request or change list and added to another shows
`moved to OrderRepository.java` and `moved from OrderService.java`, and says whether its code changed on the way:
`moved unchanged` or `moved with 2 edits`. A method whose code came from a method in another file shows
`extracted from summary in OrderService.java`. *Go to Moved Declaration* opens the other file's diff,
*Compare with Original* shows the old and new code side by side, and *Compare Moved Code* opens one diff window with
every moved or extracted declaration of the change set. When the caret enters moved code, the other editor follows it.

### Git log and review trees

In the Git log, the *SMART Diff* column tags each commit whose every change is a move, rename, reformat or rewrite as
`refactoring only`, so it can be skipped or read last, and its details start with a `Refactoring only` row.

![The Git log, where the SMART Diff column tags the commit "Rename Inventory.count to stockLevel" as refactoring only. Selecting "Round tax, flat shipping for light parcels" shows PriceRules.java 2 changed with method tax(int) changed and method shipping(int) changed in the details; selecting the rename commit shows the row Refactoring only 1 file · renamed, usages renamed, then Inventory.java 1 renamed · 1 with usages renamed and the renamed method count → stockLevel(String).](docs/screenshots/readme/git-log.gif)

Local Changes, the Commit tool window, the Git log's commit details and the changes of a GitHub pull request or GitLab
merge request show each changed file's summary, such as `2 changed · 1 added`, and its review progress as a small ring
before its name. In the Git log and pull requests a file expands to its changed declarations, and in Local Changes and
the Commit tool window too once *Declarations* is on in the tree's View Options; double-click one to open the diff
with it selected. *Next Unreviewed File* goes to the next file with something left. Lock files, minified files and
files marked generated show `generated` instead and are not compared. *Copy Structural Summary* copies the summaries as
Markdown for a pull request description, and *Insert Refactorings*, in the commit message toolbar, adds one line per
rename, move, extraction and inlining to the commit message.

![The Commit tool window with a summary after each changed file, such as OrderService.java 7 changed · 3 added · 1 removed · +10 minor and Customer.java 1 changed · 1 renamed · 2 with usages renamed, gradle.lockfile shown as generated, and a half review ring in place of Customer.java's file icon. With the tree's Declarations option on, OrderService.java expands to its changed declarations, and a double-click on method describeItems(Order,StringBuilder) opens the diff in an editor tab with that row selected and File 5 of 5 · 2/31 reviewed in all in the toolbar.](docs/screenshots/readme/commit-tree.gif)

### Pull request comments

In a diff opened from a GitHub pull request or a GitLab merge request, *Comment on This Change* opens a comment editor
on the selected declaration's changed lines. Each row whose code has review threads shows a comment mark, such as
`1/3` for one unresolved thread of three, with each thread's author and first line in its tooltip.
*Next Unresolved Comment* steps through them, and *Show Only Unresolved Comments* hides every other row. When you finish
a file, SMART Diff can also mark it viewed in its pull request.

### Merge window

The merge window and three-sided diffs show a structural outline grouped by side, such as
`Changed on both sides · main | feature/tax`, with every conflicting declaration listed first and marked `conflict`
until its result takes a side. J and K step through the conflicts, and the header counts what is left across files.

![The merge window for PriceRules.java between main and feature/tax, with the header 1 conflict · 1 in main only · 1 in feature/tax only on its own line below the outline's buttons, and Conflict 1 of 1 in this file. The outline groups the changes under Conflicts · main | feature/tax, Changed in main only and Changed in feature/tax only, and the conflicting method tax(int) is selected and framed in all three editors.](docs/screenshots/readme/merge-outline.png)

### Rewrite-only changes

A declaration whose only edits are ones a formatter or clean-up pass makes, such as other string quotes, numeric
literals in another form, trailing commas, redundant parentheses or reordered imports, shows as `rewrite-only` instead
of `changed` when *Mark rewrite-only changes* is on; it is off by default. There are rules for Java, Kotlin, Scala,
JavaScript and TypeScript, Python, Go, Rust, PHP, and CSS, SCSS and Less.

### Languages and formats

- Java, Kotlin (including `.gradle.kts` scripts), Scala 2 and Scala 3, Groovy and Gradle scripts, Python, Rust,
  JavaScript and TypeScript (JSX and TSX included), Go, PHP
- SQL: tables and their columns, views, indexes, sequences, functions, procedures, triggers, types and schemas
- CSS, SCSS and Less: rule sets, at-rules such as `@media` and `@keyframes`, custom properties, variables and mixins
- Swift, C#, C and C++, through bundled Tree-sitter grammars when the IDE has no support for them
- Shell scripts, JSON, JSON with comments and JSON5, YAML, TOML, Java properties, XML and HTML, Markdown; for JSON and
  YAML, keys are declarations, including keys inside identified array items
- Other languages get an outline from the IDE's structure view; plain text and unsupported files list moved lines as
  `lines A–B → C–D`

Scala, Python, Rust, JavaScript, TypeScript, Go, the stylesheet languages, PHP and SQL need their IDE plugins (Python
and Rust are bundled in PyCharm and RustRover, JavaScript, TypeScript, CSS, SCSS and Less in WebStorm, IntelliJ IDEA
Ultimate and the other paid IDEs, Go in GoLand, PHP in PhpStorm, SQL in DataGrip, IntelliJ IDEA and the other paid
IDEs); the other formats use language support bundled with the IDE. Unsupported, malformed or oversized files stay in
the plain native diff with the reason shown.

### Settings

*Settings | Tools | SMART Diff* starts with three presets, Minimal, Reviewer (the defaults) and Everything, that set
every switch at once. Below them are the main settings and the settings of the SMART Diff viewer; the child pages hold
the rest, with fine-tuning folded into an Advanced group. The colours are on *Settings | Editor | Color Scheme |
SMART Diff*. The **Structural Outline** toolbar button switches any diff back to the plain native view.

## Compatibility

IntelliJ-based IDEs from version 2025.1.3 (build 251) onward, including IntelliJ IDEA, PyCharm, RustRover, WebStorm,
GoLand, PhpStorm and DataGrip.

## Install

Install SMART Diff from the [JetBrains Marketplace](https://plugins.jetbrains.com/plugin/36327-smart-diff): in the IDE
open *Settings | Plugins | Marketplace*, search for **SMART Diff** and click **Install**.

To install a release by hand, download `smart-diff-<version>-signed.zip` from the
[latest release](https://github.com/agadek/smart-diff/releases/latest), then in *Settings | Plugins* click the gear
icon, choose **Install Plugin from Disk…** and select the zip. Don't unpack it first.

## Requirements

- An IntelliJ-based IDE, 2025.1.3 or newer
- JDK 21 to build from source

## Build and run

```shell
./gradlew buildPlugin
./gradlew runIde
```

The distributable plugin is written to `build/distributions/`.

## Test and verify

```shell
./gradlew check         # unit, platform and architecture tests
./gradlew verifyPlugin  # Plugin Verifier on IntelliJ IDEA 2025.1 and the latest release
```

CI runs both on every pull request (`.github/workflows/build.yml`).

## Documentation

- [Technical specification](docs/TECHNICAL-SPECIFICATION.md)
- [Product scope](docs/specs/README.md#product-scope)
- [Writing specifications](docs/SPEC-GUIDE.md)
- [Feature specifications](docs/specs/README.md)
- [Roadmap](docs/ROADMAP.md)
- [Changelog](CHANGELOG.md)
- [Releasing](docs/RELEASING.md)
- [Decision records](docs/adr/)
- [Glossary](docs/GLOSSARY.md)
- [Validation on real commits](docs/VALIDATION.md)
- [Usability study: guide for participants](docs/usability-study/participant-guide.md)

## Take part in the usability study

Volunteers who read Java, Kotlin and Scala are wanted for a 15–25 minute session that measures whether the structural
outline helps reviewers find changed declarations faster. Names are never recorded. See the
[participant guide](docs/usability-study/participant-guide.md) for what happens and how to volunteer.

## Support

SMART Diff is free for noncommercial use and maintained in spare time. It is developed with the help of Claude Code,
and sponsorships help cover the AI token budget that goes into new features and fixes. If the plugin saves you time in
reviews, you can chip in through [GitHub Sponsors](https://github.com/sponsors/agadek) or [Ko-fi](https://ko-fi.com/gadek).

## License

[PolyForm Noncommercial License 1.0.0](LICENSE). Noncommercial use (personal, educational, research, nonprofit
organizations) is allowed free of charge. Commercial use requires a separate license from the author.
