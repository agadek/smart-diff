# SMART Diff Changelog

## [Unreleased]

### Added

- Conflict marks in the merge outline: in the merge window, each declaration that holds a conflict says `conflict` in red and is listed first, in a `Conflicts` group, and the summary line starts with the number of conflicts, such as `1 conflict · 1 in main only`. Once the conflict's lines in the result hold one side's version, or both sides' versions, the row turns grey with a check mark and says which side it took, such as `resolved, took feature/tax`, and the summary counts `1 resolved`. Ignored conflicts and hand edits stay marked. The filter never hides a conflict.
- Review keys in the outline: while the outline has the focus, Shift+Space marks the change reviewed and goes to the next unreviewed one, J and K step through the changes, L flags the change for later, C comments on it, N and Shift+N go to the next and previous unresolved comment, E expands the declaration, and `?` lists the keys. The status line shows them in one line instead of the long action names and chords. "Single-key review shortcuts in the outline", in the "Interface" group, is on by default; the Ctrl+Alt+Shift shortcuts keep working.
- Changes inside quiet declarations: a class that was only reformatted, moved or renamed, or had only comments or a rewrite changed, but holds changed, added or removed members ends its row with their number, such as `formatting-only, 7 changes inside`, in the outline, the Changes tree and the review trees, so a collapsed row no longer looks safe to skip. "Show changes inside quiet declarations", in the "Interface" group, is on by default.
- Step through moved code: "Compare Moved Code", in the outline's context menu and in the context menus of Local Changes, the Commit tool window, the Git log and the GitHub and GitLab pull request trees, opens one diff window with a comparison for each declaration moved or extracted to another file of the change set, or of the selected files, so "Compare Next File" and "Compare Previous File" step through them. "Open in Diff Window" in the "Compare with Original" popup opens the same diff window at that move.
- Review thread details in the outline: in a diff opened from a GitHub pull request or a GitLab merge request, a row's comment mark counts its review threads, resolved ones included, and shows the number of unresolved threads in the accent colour, such as `1/3`, or in grey when all are resolved. Its tooltip lists each thread's author and first line, unresolved ones first, with `resolved` and `+N replies`, and the status line counts the unresolved threads of the file. "Next Unresolved Comment" and "Previous Unresolved Comment", in the outline's context menu and in Keymap, step through the rows with unresolved threads, and "Show Only Unresolved Comments", in the change type filter menu, hides every other row in that diff window. Marks follow the plugin within a second when a thread is resolved, reopened or answered. "Show review thread details in the outline", under "Show review comments in the outline" in the "Interface" group, is on by default; without it, or when a plugin's thread classes change, the marks count commented lines as before.

### Changed

- Reviewed changes start with a grey check mark instead of ending with a `reviewed` label, in the outline, the Changes tree and the review trees, so the labels say only what changed and the row stays short. Review progress reads `2/4 reviewed` instead of `2 of 4 reviewed`, in the summary line, the status line and the trees' file summaries.
- File rows of the Changes tree and the review trees show the behaviour counts of their summary first, in their label colours, and the quieter counts after them in grey; a summary with more than 4 counts folds the quieter ones into `+N quiet`, and the row's tooltip lists the whole summary.
- A label in the code that does not fit after its line in a narrow diff pane, such as `rename candidate` cut to `rename cand`, is shown whole on its own line above the declaration, and moves back after the line when the pane is wide enough.
- A renamed usage in the refactorings view names the declaration that holds it, such as `greeting()  line 19`, instead of `usage  line 19  resolves to method displayName()`, which repeated the rename above it.
- A file region change that only touches imports is titled `imports` instead of "File region" in the outline, the Changes tree and the review trees, so the row says what changed.
- The Changes tree and the review trees group renamed usages as the diff does: in a file with a rename, a method whose only change is a call to the renamed method shows `usages renamed` instead of `changed`, and the file's summary counts it the same way, so the tree and the outline agree. Only files that contain a rename are resolved, within the usual 1 s per file.
- A removed declaration's label is red in the outline, its summary line, the label legend and the merge outline, instead of the grey of the IDE's deleted-lines colour, so a removal no longer looks like a quiet change such as `formatting-only`.
- Settings pages: Settings | Tools | SMART Diff is now a short overview page with child pages, "Outline", "In the Code", "Review", "Changes Tree and Git Log", "Merge" and "Analysis", so each setting sits where it shows. Each language's rewrite rules fold behind one row that says how many are on, such as `3 of 3 on`, with a checkbox that turns them all on or off and a "Show rules" link. The merge outline's "Group by side" and "Changed on both sides" choices are on the new "Merge" page. No stored setting changes.
- Consistent names: "Minimise" is now "Minimize", "Mark Reviewed and Go to Next Unreviewed" is now "Mark Reviewed and Next" (same shortcut), and Insert Refactorings in the commit message toolbar has the plugin's own icon.
- More renames and extractions are recognised: a field or property that took over an expression and is used in its place shows `extracted from <method>`; a method renamed while a new method takes its old name shows as the rename; a method renamed and rewritten whose callers now call the new name shows as a rename candidate.

### Fixed

- Labels in the code are shown once again: since labels moved above a line that is too narrow for them, a diff could show every label twice, such as `moved moved`.
- The merge outline no longer stays on "Comparing…" when the merge window opens from the Conflicts dialog or another dialog; before, it showed the rows only after it was turned off and on again.

## [0.6.0] - 2026-12-15

### Added

- Refactoring-only commits: when every change of the commit selected in the Git log is a move, a rename candidate, a renamed usage, a formatting-only, comment-only or rewrite-only change, or a declaration moved unchanged to another file of the commit, the commit details start with a `Refactoring only` row that counts the files and names the labels found, such as `3 files · moved, rename candidate`, so the commit can be skipped or read last. It comes from the summaries the commit details already show, so nothing is analyzed for commits that are not selected. A commit with a generated, binary or unanalyzed file, or with any other change, including a change to imports for now, gets no row. "Mark refactoring-only commits in the Git log", in the "Interface" group, is on by default.
- Review buttons: while the pointer is over a change row of the outline, the Changes tree or a review tree, or over a changed declaration in the diff editors, "Mark as Reviewed", "Review Later" and, in a pull request or merge request, "Comment on This Change" appear beside it. "Review Later" flags a change to come back to: the row shows `review later`, the summary line counts `K for later`, and "Show Only Review Later" in the change type filter shows only the flagged changes. "Show review buttons on changes", in the "Interface" group, is on by default.
- Refactorings for commit messages: "Insert Refactorings", in the commit message toolbar of the Commit tool window and the commit dialog, adds one line per rename, move, kind change, extraction and inlining of the changes included for commit to the end of the message, such as ``- Rename `total` to `sum` in `Cart.java` (12 usages)``, after one blank line; one Undo takes it out. "Copy Refactorings", next to "Copy Structural Summary" in the trees' context menus, copies the same list for the selected files, ready for a pull request description. Moves and extractions between the listed files are one line each, medium-confidence matches end with `(candidate)`, and low-confidence matches are left out.
- Pull request comments in the outline: in a diff opened from a GitHub pull request or a GitLab merge request, "Comment on This Change" (Ctrl+Alt+Shift+;), in the outline's and the review tree's context menus, opens the plugin's own comment editor on the selected declaration's first changed lines. Each outline row whose code has review threads ends with the number of commented lines and a comment icon, the status line counts them, "Next Commented Change" and "Previous Commented Change" step through those rows, and "Show Review Threads", or a double-click on the mark, shows or hides a row's threads in the editor, where they are answered and resolved. "Show review comments in the outline", in the "Interface" group, is on by default. Nothing changes without the GitHub and GitLab plugins.
- Edits in moved code: a declaration moved to another file says whether its code changed on the way, as `moved unchanged to OrderRepository.java` or `moved with 2 edits from OrderService.java`, in the outline, the Changes tree, the review trees, the gutter marker and copied summaries, so "Compare with Original" is needed only when there are edits. Whitespace and line breaks do not count as edits.
- Riskiest changes first: with "List behaviour changes first", in the "Interface" group on the settings page, the outline lists the changed, added, removed and signature-changed declarations of each class before the ones that were only moved, reformatted, rewritten or had comments changed. "Next Change" and "Mark Reviewed and Go to Next Unreviewed" follow the same order, so the review starts with what may change behaviour. It is off by default, and the file order stays the default.
- Fold quiet declarations: "Fold Quiet Declarations in Code", at the end of the outline's filter menu, folds each declaration that was only moved, reformatted, renamed, or changed in comments or by a rewrite rule below its header line in both editors, with a placeholder such as `… moved, 14 lines`, so the diff shows the code that needs reading. It applies to one diff window and the files it shows next; "Fold quiet declarations in the code", in the "Interface" group, is off by default and gives each new window's starting value. A click on a placeholder opens the declaration.
- Fold import-only changes: with "Fold Quiet Declarations in Code" on, a file's changed imports fold in both editors into the first import line and a placeholder such as `… imports only, 6 lines`, when the only changes outside declarations are imports added, removed, reordered or changed. A change to the package line, a top-level statement or a comment outside the imports keeps them open. It covers Java, Kotlin, Scala, Python, Go, Rust, PHP (imports outside a named namespace) and JavaScript and TypeScript.
- Labels in the code: a declaration that was moved, reformatted, rewritten, renamed or had its code extracted shows the outline's label, such as `moved`, `formatting-only` or `extracted from summary`, in grey at the end of its header line in each editor of the diff, so the reviewer knows what they are reading while scrolling the code. Changed, added and removed declarations get none, since the diff colours show them. "Show change labels in the code", in the "Interface" group, is on by default.
- Moves across files: a declaration removed from one file of a commit, pull request or change list and added to another shows `moved to OrderRepository.java` on the removed row and `moved from OrderService.java` on the added row, in the outline, the Changes tree and the review trees. Every file of the tree the diff was opened from is compared, not only the open ones. "Go to Moved Declaration" in the row's context menu and in its gutter marker opens the other file's diff with the declaration selected, and "Compare with Original" shows the old and the new code side by side in a popup, with "Open in Diff Window". "Link declarations moved to another file", in the "Interface" group, is on by default.
- Extractions across files: a method or function added to one file of a commit, pull request or change list whose code was removed from a method in another file shows `extracted from summary in OrderService.java`, and the method it came from shows `code extracted to costFor in PriceCalculator.java`, in the outline, the Changes tree and the review trees. "Go to Original Declaration" and "Go to Extracted Declaration" open the other file's diff with the declaration selected, and "Compare with Original" shows the extracted lines beside the new method. The setting is renamed "Link code moved or extracted to another file".
- Old and new signature: a method whose parameters changed shows what changed in its row, such as `applyDiscount(Order, double → BigDecimal)`, with `+int` for an added parameter and `−String` for a removed one, in the outline, the Changes tree, the review trees, find in the outline and "Copy Structural Summary". "Show old and new signature", in the "Interface" group, is on by default, and turning it off shows the new signature alone, as before.
- "Mark rewrite-only changes" has rules for CSS, SCSS and Less: hex colours in another case or short form (`#FFFFFF` and `#fff`), numbers with other zeros (`0.50` and `.5`), zero lengths without a unit (`margin: 0px` and `margin: 0`), strings with other quotes, the last semicolon of a block, and the case of property names, units and `!important`. A rule set that Prettier or a Stylelint fixer touched can show as `rewrite-only` instead of `changed`. Nothing in a selector, a custom property, an `@media` or other at-rule prelude, an SCSS or Less interpolation or a Less escape counts as a rewrite. Each rule has its own checkbox in a new "CSS, SCSS and Less" group on the settings page, on by default.
- More generated files: minified files such as `app.min.js`, source maps such as `app.js.map`, and the output of common code generators by file name, such as protobuf and gRPC stubs (`orders.pb.go`, `orders_pb2.py`), Dart build_runner files (`user.g.dart`, `user.freezed.dart`) and .NET designer files (`Form1.Designer.cs`), show `generated` in the Changes tree and the review trees without a `.gitattributes` line. Their tooltip says `generated: file name`. Files whose header says protoc, Thrift, ANTLR or Cython generated them show `generated` too. A `.gitattributes` line that unsets `linguist-generated` still wins, and "Mark generated files" off turns all of it off.
- "Mark rewrite-only changes" has rules for PHP: strings with other quotes or escapes, numeric literals in another base or format, `array(…)` written as `[…]`, trailing commas, keywords and `true`, `false` and `null` in another letter case, redundant parentheses, and the order of `use` imports. A function or a `use` block that PHP-CS-Fixer or PHP_CodeSniffer touched can show as `rewrite-only` instead of `changed`. Nothing inside an interpolated string, a heredoc or a nowdoc counts as a rewrite. Each rule has its own checkbox in a new "PHP" group on the settings page, on by default.
- Review across files from the keyboard: in a diff window, editor tab or pull request diff that shows several files, "Mark Reviewed and Go to Next Unreviewed" at the end of a file says "Press again to go to the next file", and the second press opens the next file that still has unreviewed changes and selects its first one, passing files whose changes are all reviewed. "Next Change" and "Previous Change" go on into the next and previous file the same way. "Continue review navigation in the next file", under "Review navigation in the outline" on the settings page, is on by default, and turning it off keeps the actions inside one file.
- Copy structural summaries as Markdown: "Copy Structural Summary" in Local Changes, the Commit tool window, the Git log, GitHub and GitLab pull request trees, and the structural outline puts the selected files' summaries and declaration rows on the clipboard, ready for a pull request description, review comment or commit message. It copies every reported change, whatever the current filter hides, and no source code.
- Setting help: each checkbox on the SMART Diff settings page has a help icon. Its tooltip says what the setting does while it is on and what changes when it is turned off, including the per change type, relationship kind and equivalence rule checkboxes.
- Setting help examples: the help of the settings whose effect can be seen, such as "Quieter outline rows", "Mark moved code in the editors" and "Show structural summary in the Changes tree", shows a small picture of the view with the setting on and with it off, in the current theme.
- Compact outline header: the summary has its own line under the buttons, wraps instead of being cut off, and shows each count in its change type's color. Refresh, Settings, Minimise and Hide are in a "More" menu. "Compact outline header", in a new "Interface" group on the settings page, is on by default, and turning it off restores the previous header.
- Quieter outline rows: a refactoring's evidence and confidence are in its row's tooltip instead of in rows under it, `high` is no longer written on rows, and a row too long for the outline is shortened with `…` instead of scrolling sideways, with the full text in its tooltip. "Quieter outline rows", in the "Interface" group on the settings page, is on by default, and turning it off restores the previous rows.
- Review navigation in the outline: "Mark Reviewed and Go to Next Unreviewed" (Ctrl+Alt+Shift+Space, on macOS Cmd+Alt+Shift+Space), "Next Change" (with Period) and "Previous Change" (with Comma) step through the changes from either editor or the outline, and are in the outline's context menu and in Keymap. A line at the bottom of the outline shows `N of M reviewed` and the shortcuts. When all shown changes are reviewed but a filter or the find field hides unreviewed ones, it says "All shown changes reviewed (N hidden)"; a checkbox under "Review navigation in the outline" turns that off. "Review navigation in the outline", in the "Interface" group on the settings page, is on by default, and turning it off removes all of it.
- Find in the outline: the Find shortcut (Ctrl+F, on macOS Cmd+F) with the focus in the outline opens a field that keeps only the rows whose title or labels match, highlights the matches and counts them. Up and Down step through them in the editors, Enter goes back to the outline and Esc shows every row again. "Find in the outline", in the "Interface" group on the settings page, is on by default, and turning it off removes the field.
- Label legend: a help button in the outline opens a short popup that explains each label, confidence word and row color, with a link to the documentation. A notice points to it once, the first time an outline shows rows. "Show label legend and first-run hint", in the "Interface" group on the settings page, is on by default, and turning it off removes both.
- Relationship gutter marker: a declaration that was moved, renamed with its usages, extracted from, inlined or otherwise related has one gutter icon in each editor, with the number of its relationships when there are several. The tooltip lists them, and a click jumps to the row or lets you choose one. "Group relationship markers in the editor gutter", in the "Interface" group on the settings page, is on by default; turning it off shows only the moved-code icons, as before.
- Review progress in the Changes tree: Local Changes, the Commit tool window, the Git log and the GitHub and GitLab pull request trees show `3 of 7 reviewed` or `all reviewed` after each file's summary and `reviewed` on reviewed declaration rows. "Mark as Reviewed", "Unmark Reviewed" and "Clear Reviewed Marks" in the tree's context menu mark a whole file or one declaration, and the marks are the same as in the outline. "Hide Reviewed" is in the tree's "Hide Change Types" menu.
- Generated files: lock files such as `package-lock.json` and `Cargo.lock`, files whose header says they are generated (`// Code generated … DO NOT EDIT.`, `@generated`, `<auto-generated>`) and paths `.gitattributes` marks `linguist-generated`, `linguist-vendored` or `gitlab-generated` show `generated` in Local Changes, the Commit tool window, the Git log and pull request trees, with no declaration rows, and are not compared there. Their rows stay and can be committed. The outline still compares them and ends its summary line with `· generated`. "Mark generated files" (on) and "Summarize generated files in the Changes tree" (off) are on the settings page.
- A short helper that names one condition or expression, such as `isEndMax()` for `end == Character.MAX_VALUE`, is shown as extracted from each method where a call to it replaced that code.
- "Mark rewrite-only changes" has rules for JavaScript and TypeScript, Python and Go: numeric literals in another base or format, strings with other quotes or escapes, trailing commas, redundant parentheses, and in Go the order of the imports in an import block. A function a formatter or a clean-up pass touched, such as Prettier, Black or `gofmt -s`, can show as `rewrite-only` instead of `changed`. Each rule has its own checkbox on the settings page, on by default.
- "Mark rewrite-only changes" has rules for Rust: numeric literals in another base or format, strings and characters with other escapes or quotes, trailing commas, redundant parentheses, and the order of `use` declarations. A function or a `use` block that `rustfmt` or a Clippy clean-up touched can show as `rewrite-only` instead of `changed`. Nothing inside a macro invocation such as `println!` or an attribute counts as a rewrite. Each rule has its own checkbox in a new "Rust" group on the settings page, on by default.
- Renames in Go, Rust, PHP, SQL, and JavaScript and TypeScript are grouped with the usages in the same file that changed only to follow them, as in Java, Kotlin, Scala and Python: the rename shows `rename candidate, 12 usages`, and selecting it frames every usage. Method calls on a value in Go and Rust, and member usages on a value other than `this` or `$this` in JavaScript, TypeScript and PHP, stay ordinary changes.
- Swift, C#, C and C++ files highlight only the changed tokens inside changed lines in the SMART Diff viewer, as the other languages do, so re-indented or re-wrapped code around an edit is not highlighted. A C or C++ declaration whose macros were read around differently on the two sides keeps the native word highlights.
- Moved code inside declarations for Swift, C#, C, C++ and Rust: a block of statements moved within a function or between functions of a file is listed as `moved code lines A–B → C–D`, with the edits inside it highlighted.

### Changed

- C and C++ files with macros the grammar cannot read, such as export and `constexpr` macros, namespace macros on lines of their own and `foreach`-style block macros, are parsed again around those macros, so far fewer declarations are unanalyzed. Nothing is expanded, and the macros are still compared.

### Fixed

- Selecting the "File region" row, or placing the caret on unchanged code, no longer frames the whole file and highlights every comment in it. In YAML, JSON and other files whose comments sit between top-level keys, the row frames and highlights only the comments or other text outside the keys that changed, and the caret selects it only there.
- A double-click in the empty part of a declaration row in Local Changes, the Commit tool window or a review tree, right of its label, opens the declaration, as it does on the label.

## [0.5.0] - 2026-11-25

### Added

- JavaScript and TypeScript, JSX and TSX included, in the structural outline (with the JavaScript plugin, bundled in WebStorm, IntelliJ IDEA Ultimate and the other paid IDEs): functions, classes and their members, variables, interfaces, type aliases, enums, namespaces and `declare` modules. A line break that can end a statement, such as after `return`, counts as a change.
- CSS, SCSS and Less in the structural outline (with the CSS plugin, bundled in WebStorm, IntelliJ IDEA Ultimate and the other paid IDEs): rule sets named by their selectors, at-rules such as `@media` and `@keyframes`, nested rule sets, custom properties, SCSS and Less variables, mixins and functions. A renamed selector is a rename candidate.
- Go in the structural outline (with the Go plugin, bundled in GoLand): functions, methods shown as `Type.Name`, structs and their fields, interfaces, type aliases, defined types, constants and variables.
- PHP in the structural outline (with the PHP plugin, bundled in PhpStorm): namespaces, classes, interfaces, traits, enums and their cases, functions, methods, properties and constants, with PHPDoc comments and attributes as part of their declaration.
- SQL in the structural outline (with the Database Tools and SQL plugin, bundled in DataGrip, IntelliJ IDEA and the other paid IDEs): tables and their columns, views, indexes, sequences, functions and procedures, triggers, types and schemas. Each file is read in the first of the PostgreSQL, MySQL, SQLite, SQL Server, Oracle and Generic SQL dialects that parses both sides.
- Extraction, inlining, rename candidates, kind changes, moves, merges and the review trees work for the new languages as for the others.
- C#, C and C++ files get a structural outline through bundled Tree-sitter grammars when the IDE has no language support for them, as Swift files already do: namespaces, types, members, functions, macros and `typedef`s, with C++ methods defined outside their class named `Type::name`.
- Moved code inside declarations: statements moved within a method or between methods of a file are listed as `moved code lines A–B → C–D` under their new place, with moved-code markers in both editors, the edits inside the moved code highlighted, and a `Moved code` entry in the refactorings view. Java, Kotlin, Scala 2, Scala 3 and Python; on by default, with a setting to turn it off.

### Changed

- The structural outline and the Changes tree share one change type filter: hiding a type in either "Hide Change Types" menu hides it in both, and the Settings page has one "Hide from the outline and the Changes tree" group. A Changes tree filter saved by 0.4.x carries over when the outline's filter hides nothing.
- More renames and inlinings are found: a short field, property or constant with an initializer that is otherwise unchanged is paired as a rename candidate, and an inlined helper is linked even when only a few of its tokens are kept.

### Fixed

- With the caret on unchanged code inside a changed class, such as a field or an unchanged method of a class whose header was reformatted, the outline and the Changes tree no longer select and frame the whole class.

## [0.4.0] - 2026-11-19

### Added

- More languages and formats in the structural outline: Rust (with the Rust plugin), Python (with the Python plugin), Groovy and Gradle `.gradle` and `.gradle.kts` scripts, shell scripts, JSON with comments and JSON5, YAML, TOML, Java properties, XML and HTML. Files whose language has a structure view but no dedicated provider get an outline from that structure view, and plain-text and unsupported files get moved lines listed as `lines A–B → C–D`.
- Swift files get a structural outline through a bundled Tree-sitter grammar when the IDE has no Swift language support, with added, removed, changed, moved and renamed declarations.
- The refactorings view: one toolbar toggle lists each rename with its grouped usages, each move, extraction and inlining before `Other changes`, with confidence words, evidence and its own kind filter.
- Reviewed marks: mark a change reviewed from the context menu or with Space, see `N of M reviewed` in the summary line, and hide reviewed rows with the off-by-default filter.
- Structural summaries in more review trees: Local Changes, the Commit tool window, the Git log's commit details and GitHub and GitLab pull request changes show each file's summary and declaration rows, including added and deleted files.
- Outline conveniences: moved-code markers in both editors, an Expand Declaration action for collapsed unchanged fragments, a settings button in the outline toolbar, mouse-wheel stepping through changes, and opt-in "rewrite-only" rules for Java, Kotlin and Scala that the change type filter can hide.
- Platform API stability: a weekly early-access Plugin Verifier run and an inventory of reviewed API uses, so a missing API turns off only the feature that needs it while the native diff keeps working.

### Fixed

- Python classes and functions are no longer reported as changed when statements are inserted before them, including before a decorator or after an indented block.
- Python: a rename on a group of same-body declarations is no longer forced into a pair by position; the matcher now leaves the group as ties, as the Java, Kotlin and Scala matchers do.
- Extraction detection links a helper to every method its code was taken from, including when the call that replaced the code repeats a few of its tokens.
- The outline follows the caret without scrolling the editors or snapping back when rows rebuild, and keeps a minimum width of 200 px so the summary stays readable.
- Low-confidence links in the refactorings view no longer attach to unrelated declarations, and the relationship-kind filter is hidden where it has no effect.
- Scala 2 rename-only comparisons use the same line-break policy as the Scala 2 parser, and the rename tokenizer recognizes Kotlin and Scala backtick identifiers, symbols, characters and nested comments.
- TOML outlines no longer mix up array-of-tables names when two files are analysed at the same time.

## [0.3.0] - 2026-11-08

### Added

- The Changes tree follows the caret in the editor and in both sides of a two-sided diff, selecting the changed declaration under the caret or the file row, while respecting the tree's filter and Declarations toggle.
- The Changes view's View Options menu has Structural Summary and Declarations toggles and a Hide Change Types submenu. The same controls are on Settings | Tools | SMART Diff, as the "Show declarations in the Changes tree" checkbox and the separate "Hide from the Changes tree" group. The tree's filter is separate from the outline's, keeps hidden changes counted in the summary as `· N hidden` or `· all hidden`, and changing it rebuilds the tree without comparing files again.
- Rename grouping, step 1 for Java: a high-confidence rename is shown once with its changed same-file usages, such as `method total → sum()  rename candidate, 12 usages`, and a declaration whose only change is those usages is labelled `usages renamed`. Selecting the rename frames every grouped usage on both sides. This first release groups Java usages only; Kotlin and Scala usages are not grouped yet.
- The outline panel has its own Hide and Minimise buttons. Minimising leaves a thin strip at the right edge with the summary line or fallback reason, and clicking it or pressing Enter restores the panel at its previous width without comparing again. The Structural Outline toggle has the default shortcut `Ctrl+Alt+Shift+O` (`Cmd+Option+Shift+O` on macOS), is first in the diff toolbar, and the minimised state and panel width are remembered for the next diff.
- The SMART Diff viewer has its own side-by-side-with-filter icon, with light and dark variants, so it can be told apart from the native viewer where the viewer switcher shows icons (2026.2 and later).
- Renamed or reordered methods and functions whose body also changed are more often shown as one `rename candidate` row, for example two tests renamed in the same commit, instead of one removed and one added row. When several renames or reordered declarations compete, the outline chooses over the whole file and leaves a genuine tie as two changes.

### Fixed

- Following the caret in a diff no longer logs `Read access is allowed from inside read-action only`: the diff viewer lookup builds one data context inside an application read action.
- Opening a Java, Kotlin or Scala diff no longer logs `Slow operations are prohibited on EDT`: the outline checks the project file index on its pooled thread, and a file outside the project keeps the engine result.
- A selected moved declaration's frames stay aligned on both sides while scrolling, in a two-sided diff and in the three-sided merge outline, instead of drifting apart when the unchanged code around them differs.
- Following the caret in either platform Changes preview, the editor tab or the Local Changes splitter, keeps the preview open by selecting the file row, instead of a declaration row that used to close or empty it.
- Following the caret in an added or deleted file's one-sided diff now selects that file's row, including a deleted file opened without a diff viewer in the Commit tool window.
- A caret event from the platform Changes preview, or from an editor without focus, no longer replaces a follow that is waiting for a rebuilt summary, so the declaration under the caret is still selected when the summary arrives.
- When the platform's Changes diff action cannot open a declaration, the fallback diff reads the committed revisions off the UI thread, so a slow VCS does not freeze the IDE.
- Double-click or Enter on a changed file with a structural summary in Local Changes or the Commit tool window now uses the platform's own preview, diff or source choice, so it opens the same editor preview as a file without a summary, and Enter works on 2025.1. Declaration rows open their diff through the tree's real selection.
- A large group of similar renamed declarations no longer makes the analysis time out: the assignment stops at its work limit and leaves that group unpaired, as it does for a group over the pair limit.
- A low-confidence container rename keeps its members paired and shows them moved, instead of leaving them unchanged under the added container.
- The declaration engine version names the installed Scala plugin's real version from its descriptor, instead of `Scala unknown`, so a Scala plugin update changes the version.

## [0.2.0] - 2026-11-05

### Added

- Each changed Java, Kotlin or Scala file in Local Changes and the Commit tool window can be expanded to show its changed declarations, labelled as in the outline. Double-click or Enter on one opens the file's diff with that declaration selected in the outline.
- Three-sided diffs for Java, Kotlin, Scala 2 and Scala 3 show the merge outline: declarations grouped by side, side names from the pane titles, a container-tree layout, the change-type filter and three-pane navigation.
- The merge window shows the same outline for Java, Kotlin, Scala 2 and Scala 3. Selecting a row frames the declaration in the editable result, follows edits, says `not tracked` when the result no longer contains it, and marks rows changed on both sides without a conflict as `merged without conflict`.
- The structural outline also appears for a same-language text diff that no engine supports, such as YAML, showing why no engine applies while the native diff stays in place.

### Fixed

- A changed file in the Changes tree that was not analyzed shows the reason in place of its summary, such as `not analyzed: too large`, `not analyzed: timed out`, `not analyzed: parse errors` or `not analyzed: analysis failed`.
- Scala and Kotlin: adding a declaration above another no longer marks the unchanged declaration as changed; the line break before it is shown as formatting-only.
- A failed analysis names the engine that failed in the outline's reason.

## [0.1.1] - 2026-10-23

### Added

- Extraction detection: a method or function added with code taken out of a changed declaration in the same file is labelled `extracted from <declaration>`, and the source `code extracted to <declaration>`. Selecting the extraction frames the extracted code on the old side; selecting the source highlights it. The summary line counts extractions as `extracted`.

### Fixed

- Scala: Scaladoc markup the Scala plugin flags, such as `[[F[A]]]` in prose, no longer marks declarations unanalyzed.
- A declaration with a parse error is shown as unchanged when its source is the same on both sides, so a parse error marks only code that changed.
- A class turned into a trait or interface, or a Scala `def` turned into a `val`, is shown as one declaration that changed kind, such as `trait → class Shape`, instead of being removed and added with all its members moved.
- Scala 2 code that the Scala 3 parser also accepts is now read as Scala 2, so re-indenting it is shown as formatting-only.

## [0.1.0] - 2026-10-22

### Added

- Structural outline beside the native side-by-side diff for Java, Kotlin and Scala files: a summary line, then the changed declarations, each labelled added, removed, changed, moved, signature changed, formatting-only, rename candidate, uncertain or unanalyzed.
- Renamed declarations with similar content are shown once, as `method total → sum()` rename candidates that the filter never hides, and overloads whose signatures all changed are paired.
- Selecting a declaration frames it on both sides of the diff; Enter jumps to it.
- Formatting-only changes are kept apart from changes in content, in a collapsed group by default.
- A filter that hides chosen change types from the outline, and a SMART Diff side-by-side viewer that fades the changes the filter hides.
- A Structural Outline toolbar button in every diff to switch back to the plain native diff.
- Settings under Settings | Tools | SMART Diff: whether the outline opens automatically, how formatting-only changes are shown, the default engine per language and the analysis limits.
- Each changed Java, Kotlin or Scala file in Local Changes and the Commit tool window shows its structural summary, such as `2 changed · 1 added`, with a setting to turn it off.
- Scala 2 and Scala 3 support, when the Scala plugin is installed: classes, traits, objects, enums, methods, values, type aliases, givens and extension methods, with Scala 3 indentation changes never shown as formatting-only.
- Unsupported, malformed or oversized files fall back to the native diff with the reason shown.

[Unreleased]: https://github.com/agadek/smart-diff/compare/v0.6.0...HEAD
[0.6.0]: https://github.com/agadek/smart-diff/compare/v0.5.0...v0.6.0
[0.5.0]: https://github.com/agadek/smart-diff/compare/v0.4.0...v0.5.0
[0.4.0]: https://github.com/agadek/smart-diff/compare/v0.3.0...v0.4.0
[0.3.0]: https://github.com/agadek/smart-diff/compare/v0.2.0...v0.3.0
[0.2.0]: https://github.com/agadek/smart-diff/compare/v0.1.1...v0.2.0
[0.1.1]: https://github.com/agadek/smart-diff/compare/v0.1.0...v0.1.1
[0.1.0]: https://github.com/agadek/smart-diff/commits/v0.1.0
