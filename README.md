# SMART Diff

[![JetBrains Marketplace](https://img.shields.io/jetbrains/plugin/v/36327-smart-diff?label=JetBrains%20Marketplace&logo=jetbrains)](https://plugins.jetbrains.com/plugin/36327-smart-diff)
[![Downloads](https://img.shields.io/jetbrains/plugin/d/36327-smart-diff?logo=jetbrains)](https://plugins.jetbrains.com/plugin/36327-smart-diff)
[![Sponsor on GitHub](https://img.shields.io/badge/Sponsor-GitHub-ea4aaa?logo=githubsponsors&logoColor=white)](https://github.com/sponsors/agadek)
[![Support on Ko-fi](https://img.shields.io/badge/Support-Ko--fi-ff5e5b?logo=kofi&logoColor=white)](https://ko-fi.com/gadek)

A structure-aware diff viewer for IntelliJ-based IDEs.

SMART Diff lets you review a change by the declarations it touches instead of line by line. Beside the side-by-side
diff it lists the classes, methods, functions and keys that were added, removed, changed or moved. A brace-style
reformat or re-indentation is grouped as formatting-only, apart from the changes that alter content, and moves,
extractions, inlinings and renames show up as single rows. The native text diff stays one toolbar click away.

![A dark-theme IntelliJ IDEA diff of OrderService.java in the SMART Diff side-by-side viewer. Above the structural outline on the right, the summary line on its own line reads "7 changed · 2 extracted · 3 added · 1 removed · 2 moved · 6 formatting-only". The outline marks class OrderService "formatting-only, 8 changes inside" and lists under it the changed, added, removed and moved methods, summary with its code extracted to describeItems, and describeItems extracted from summary, which is selected and framed in both editors. The brace-style reformat of the remaining members is grouped as Formatting-only, class OrderRepository is "formatting-only, 1 change inside", and the new class ShippingRates holds costFor, extracted from shippingCost.](docs/screenshots/readme/hero.png)

*A noisy change to `OrderService.java`: the brace style was reformatted throughout, and a few methods were added,
moved, extracted or removed. The outline marks each reformatted class as formatting-only with the number of real
changes inside, and names the moves and extractions on the rows of the methods they touch.*

JetBrains Marketplace: [plugins.jetbrains.com/plugin/36327-smart-diff](https://plugins.jetbrains.com/plugin/36327-smart-diff)

Source code: [github.com/agadek/smart-diff](https://github.com/agadek/smart-diff)

Plugin ID: `io.github.agadek.smartdiff`

## Features

### Structural outline

Open a two-sided diff (local changes, VCS history or "Compare with…") and the outline appears beside the editors: a
summary line, then the declarations that changed, each with its kind: added, removed, changed, moved, signature
changed, formatting-only or rename candidate. Select a row to frame the declaration on both sides, or press Enter to
jump to it. Moved code gets markers in both editors, and *Expand Declaration* opens collapsed unchanged fragments of
the declaration at the caret.

A method whose parameters changed shows what changed in its row, such as `applyDiscount(Order, double → BigDecimal)`.
Declarations that were only moved, reformatted, rewritten or renamed carry their label, such as `moved` or
`formatting-only`, at the end of their header line in the code, and *Fold Minor Declarations in Editors* folds them, and
import-only changes, so the diff shows the code that needs reading. Find (Ctrl+F, on macOS Cmd+F) in the outline keeps
only the matching rows, and a help button explains each label.

### Rewrite-only changes

A declaration whose only edits are ones a formatter or clean-up pass makes, such as other string quotes, numeric
literals in another form, trailing commas, redundant parentheses or reordered imports, shows as `rewrite-only` instead
of `changed` when *Mark rewrite-only changes* is on; it is off by default. There are rules for Java, Kotlin, Scala,
JavaScript and TypeScript, Python, Go, Rust, PHP, and CSS, SCSS and Less, each with its own checkbox on the settings
page.

### Refactorings view

One toolbar toggle lists the refactorings before the other changes: each rename with its grouped usages, each move,
each extraction (`extracted from <source>`) and each inlining (`inlined into <target>`), with a confidence word, the
evidence behind it and a filter by kind. Selecting a row frames every endpoint on both sides. A declaration with
several relationships gets one gutter icon in each editor that lists them.

![The SMART Diff side-by-side viewer for Customer.java with the refactorings view on. The outline lists, under Refactorings, the row "rename fullName → displayName, 2 usages" with its two usages, and under Other changes the methods greeting() and mailHeader() as usages renamed and isCorporate() as changed. The selected rename is framed in both editors.](docs/screenshots/readme/refactorings-view.png)

### Moves and extractions across files

A declaration removed from one file of a commit, pull request or change list and added to another shows
`moved to OrderRepository.java` and `moved from OrderService.java`, and says whether its code changed on the way:
`moved unchanged` or `moved with 2 edits`. A method whose code came from a method in another file shows
`extracted from summary in OrderService.java`. *Go to Moved Declaration* opens the other file's diff,
*Compare with Original* shows the old and new code side by side, and *Compare Moved Code* opens one diff window with
every moved or extracted declaration of the change set, so *Compare Next File* steps through them.

### Reviewed marks and filters

In the outline and in read-only editors, Space marks a change reviewed and goes to the next one, and Shift+Space marks or
unmarks it. Follow `N/M reviewed` in the summary line, and hide
reviewed rows with the reviewed filter. The change type filter hides chosen kinds from the outline, the SMART Diff
side-by-side viewer can fade them, and formatting-only changes stay apart from content changes.

While the pointer is over a change in the outline, *Mark as Reviewed*, *Review Later* and, in a pull request, *Comment on This Change*
appear beside it. *Mark Reviewed and Next* (Ctrl+Alt+Shift+Space, on macOS Cmd+Alt+Shift+Space),
*Next Change* and *Previous Change* step through the changes from the editors or the outline and go on into the next
file of a multi-file diff. With *List behaviour changes first* on, changed, added and removed declarations come before
the ones that were only moved or reformatted.

![The structural outline for Customer.java with "2/4 reviewed" in the summary line. The rename and greeting() are greyed out and start with a check mark, while mailHeader() and isCorporate() are still to review.](docs/screenshots/readme/reviewed-marks.png)

### Pull request comments

In a diff opened from a GitHub pull request or a GitLab merge request, *Comment on This Change* opens a comment editor
on the selected declaration's changed lines. Each row whose code has review threads shows a comment mark, such as
`1/3` for one unresolved thread of three, with each thread's author and first line in its tooltip.
*Next Unresolved Comment* steps through them, *Show Only Unresolved Comments* hides every other row, and
*Show Review Threads* opens a row's threads in the editor, where they are answered and resolved.

### Summaries in review trees

Local Changes, the Commit tool window, the Git log's commit details and the changes of a GitHub pull request or GitLab
merge request show each changed file's summary, such as `2 changed · 1 added`. Expand a file to see its changed
declarations, and double-click one to open the diff with that declaration selected. Lock files, files with a
generated-code header and paths `.gitattributes` marks `linguist-generated`, `linguist-vendored` or `gitlab-generated`
show `generated` instead, and are not compared there, as do minified files, source maps and the output of common
code generators. Each file also shows its review progress, a small ring before its name, and the marks are shared with
the outline. If you turn it on, a fully reviewed file is also marked viewed in its pull or merge request.

In the Git log, a commit whose every change is a move, rename, reformat or rewrite starts its details with a
`Refactoring only` row, so it can be skipped or read last, and the log's *SMART Diff* column tags it in the list. *Copy Structural Summary* copies the selected files'
summaries as Markdown for a pull request description, and *Insert Refactorings*, in the commit message toolbar, adds
one line per rename, move, extraction and inlining to the commit message.

![The Commit tool window listing five changed files, each with its summary: application.yaml "4 changed · 1 added", Customer.java "3 changed · 1 rename candidate", Discounts.kt "1 changed · 2 extracted", gradle.lockfile "generated", and OrderService.java "7 changed · 2 extracted · 3 added · 1 removed · 2 moved · 6 formatting-only". Customer.java and Discounts.kt are expanded to their changed declarations, such as the rename fullName → displayName and the functions loyaltyRate() and couponRate() extracted from discountFor().](docs/screenshots/readme/review-tree-summaries.png)

### Merge and three-sided diffs

The merge window and three-sided diffs show a structural outline grouped by side, so changes on both sides stay
visible.

![The merge window for a conflict in PriceRules.java between main and feature/tax. Beside the three editors the outline groups the declarations as Changed on both sides (method tax(int)), Changed in main only (method shipping(int)) and Changed in feature/tax only (method isTaxFree(int), added). The selected tax(int) is framed in all three editors.](docs/screenshots/readme/merge-outline.png)

### Languages and formats

- Java, Kotlin (including `.gradle.kts` scripts), Scala 2 and Scala 3, Groovy and Gradle scripts, Python, Rust,
  JavaScript and TypeScript (JSX and TSX included), Go, PHP
- SQL: tables and their columns, views, indexes, sequences, functions, procedures, triggers, types and schemas
- CSS, SCSS and Less: rule sets, at-rules such as `@media` and `@keyframes`, custom properties, variables and mixins
- Swift, through a bundled Tree-sitter grammar when the IDE has no Swift support
- Shell scripts, JSON, JSON with comments and JSON5, YAML, TOML, Java properties, XML and HTML, Markdown; for JSON and
  YAML, keys are declarations, including keys inside identified array items
- Other languages get an outline from the IDE's structure view; plain text and unsupported files list moved lines as
  `lines A–B → C–D`

Scala, Python, Rust, JavaScript, TypeScript, Go, the stylesheet languages, PHP and SQL need their IDE plugins (Python
and Rust are bundled in PyCharm and RustRover, JavaScript, TypeScript, CSS, SCSS and Less in WebStorm, IntelliJ IDEA
Ultimate and the other paid IDEs, Go in GoLand, PHP in PhpStorm, SQL in DataGrip, IntelliJ IDEA and the other paid
IDEs); the other formats use language support bundled with the IDE. Unsupported, malformed or oversized files stay in the plain
native diff with the reason shown.

### Settings

*Settings | Tools | SMART Diff* starts with three presets, Minimal, Reviewer (the defaults) and Everything, that set
every switch at once. Below them are the main settings and the settings of the SMART Diff viewer; the child pages hold
the rest, with fine-tuning folded into an Advanced group, including how formatting-only changes are shown, the default
engine per language and the analysis limits. The **Structural Outline** toolbar button switches any diff
back to the plain native view.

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
