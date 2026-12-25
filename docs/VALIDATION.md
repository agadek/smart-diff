# SMART Diff Validation

Classification quality beyond this release corpus is measured by the labelled [relationship benchmark](specs/relationships/01-relationship-benchmark.md); this file stays the record of the release runs. Every run below that includes Scala uses the pinned Scala plugin version (`scalaPluginVersion` in `gradle.properties`, currently 2025.1.32).

Results of running the declaration engine on real commits before a release, and what they changed. Rerun with
`CorpusValidationTest` (technical specification §12):

```shell
./gradlew test --tests '*CorpusValidationTest*' -Psmartdiff.validation.corpus=<list>
```

Each line of the list is a local Git repository followed by `git rev-list` arguments, for example
`/src/okhttp --no-merges --max-count=40 HEAD`. The report is written to `build/reports/smartdiff-validation/`.

Merge validation uses the same list format. The merge mode adds `--merges` itself, so the list arguments should not add
`--no-merges`:

```shell
./gradlew test --tests '*CorpusValidationTest*' -Psmartdiff.validation.merges=<list>
```

Its report is written to `build/reports/smartdiff-validation/merge/`.

The fine-grained differencing validation uses the same list format and needs Difftastic (`difft`) and GumTree (`gumtree`) on the `PATH`:

```shell
./gradlew fineGrainedBaselines -Psmartdiff.fineGrained.corpus=<list>
```

Its report is written to `build/reports/smartdiff-fine-grained/`.

The Tree-sitter languages have their own run, with the same list format and the helper the build makes:

```shell
./gradlew :test --tests '*TreeSitterCorpusValidationTest*' -Psmartdiff.validation.treesitter.corpus=<list>
```

Its report is written to `build/reports/smartdiff-treesitter-validation/`.

## 2026-12-23: highlighted runs against Difftastic and GumTree

The validation of [declarations/10](specs/declarations/10-fine-grained-differencing.md) R32: the [2026-11-23 run](#2026-11-23-fine-grained-differencing-against-difftastic-and-gumtree) repeated with the *highlighted runs* of engine `smartdiff.declarations` **30**, which compare comments, strings, text blocks and docstrings word by word (R26 to R31). **R22 still passes:** no declaration of the run has an edit outside its highlighted runs.

### Tools, corpus and command

- Difftastic **0.72.0** and GumTree **4.1.0**, run as on 2026-11-23; GumTree has no Scala parser.
- Corpus: the same 2026-11-04 pins and selection as on 2026-11-23 (the last 40, zio 80, non-merge commits touching `*.java *.kt *.scala *.py`, plus the 30 Python commits of [validation/fine-grained-python-commits.txt](validation/fine-grained-python-commits.txt)): 450 commits, 390 of them with measured declarations.
- `./gradlew fineGrainedBaselines -Psmartdiff.fineGrained.corpus=<list>`; it ran in 10.4 minutes. The numbers below are from the run on the final engine, after the fixes to closing comment stars and to whitespace next to punctuation (R28); its shares and counts equal the run before those fixes.
- The own-text check now leaves out a comment line's leading `*` as whitespace, since R28 compares comments that way, but only inside block comments: a `*` that starts a line of code, such as Kotlin's spread operator, still counts.

### Results

1540 modified files with **3552** declarations (3546 on 2026-11-23; the engine's newer versions pair a few more). Shares are medians over declarations, as before; the native, Difftastic and GumTree columns barely move, so the change is ours.

| Language | Files | Declarations | Ours (2026-11-23 → now) | Native | Difftastic | GumTree | Missed > 0 | Ours > every baseline | Text outside runs differs |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Java | 349 | 770 | 10.3% → **8.0%** | 7.9% | 10.3% | 9.4% | 239 | 5 | 0 |
| Kotlin | 552 | 1593 | 3.0% → **0.8%** | 1.3% | 2.6% | 7.8% | 611 | 193 | 0 |
| Scala 2 | 412 | 743 | 3.7% → **2.9%** | 2.9% | 3.8% | not supported | 250 | 64 | 0 |
| Scala 3 | 185 | 382 | 7.9% → **4.0%** | 3.9% | 8.9% | not supported | 180 | 8 | 0 |
| Python | 42 | 64 | 16.0% → **5.6%** | 4.3% | 16.0% | 36.6% | 33 | 2 | 0 |

- The median share falls in every language; Python's falls to a third, Kotlin's below the native viewer's, and Java's to 0.1 points above the native viewer's 7.9%.
- *Missed* (characters every available baseline marks and the highlighted runs do not) rises, as expected when runs narrow: Difftastic and GumTree mark a changed comment or string whole. The last column is the check that settles R22 for every declaration.
- A first run of this validation found 4 Kotlin declarations whose text outside the runs differed. Three were an engine fault: the word split read every `*` after a line break as a comment leader, so KDoc emphasis at the start of a line counted as whitespace (moshi `fb33dde3a8` `AvlBuilder`, Exposed `203419a22e` `batchInsert` twice). The fourth was the check's own fault: it dropped the `*` of a spread argument at the start of a line (moshi `fb33dde3a8` `COMMON_SUPPRESS`). With both fixed, the table above has none.
- Difftastic fell back to a line diff for the same 33 files as on 2026-11-23.

### Manual review

As on 2026-11-23, `review.md` lists per language the 30 declarations with the most missed characters, then the largest gap between our share and the nearer baseline's. Each was checked against its old and new source, and against `git diff -w` of its commit for comments, strings and docstrings; [validation/fine-grained-review-2026-12-23.md](validation/fine-grained-review-2026-12-23.md) lists all 150 with their shares, classification and a note:

- **135 baseline noise**: mostly a comment, docstring or string that Difftastic and GumTree mark whole while the runs mark only the changed words, or nothing for a pure re-wrap (attrs `f38b8a3f16`, whose `.. deprecated::` notice was only re-wrapped, and the KDoc re-wrapped by moshi's ktfmt migration); the rest are declarations moved in their file, which the engine pairs by name.
- **15 alignment difference**: Myers matched a different equal token than a baseline did; both cover the edit.
- No **real edit outside the runs**, so the review confirms R22. The flask `bfc8f98387` rows, *agreement* on 2026-11-23, are now baseline noise: their docstring gained a `versionchanged:: 3.2` note, which the runs mark word by word.

### Analysis time (R29, criterion A6)

The median, over three alternating runs, of the analysis time of each language's files with the word comparison of R26 on and off:

| Language | On | Off | Growth |
| --- | --- | --- | --- |
| Java | 6070 ms | 5980 ms | +1.5% |
| Kotlin | 5722 ms | 5617 ms | +1.9% |
| Scala 2 | 21636 ms | 21632 ms | +0.0% |
| Scala 3 | 8672 ms | 8652 ms | +0.2% |
| Python | 689 ms | 667 ms | +3.3% |

### What it changed

The engine fix to comment leaders (declarations/10 R28) and the fix to the own-text check, both with tests.

## 2026-12-21: the last three relationship recall misses

The [roadmap's relationship recall item](ROADMAP.md#relationship-recall) recovers the three misses left by the [2026-11-28 run](#2026-11-28-short-extraction-helpers-and-label-fixes). The engine is `smartdiff.declarations` **29**, with three rules:

- [declarations/05](specs/declarations/05-extraction-detection.md) R19: an added field or property is a target of the rule for short helpers, with its type, initializer and getter as its body, when the source's new version uses its name in place of the removed code ([extraction detection §4.4a](EXTRACTION-DETECTION.md#44a-short-helpers-that-replace-their-code)).
- [relationships/03](specs/relationships/03-relationship-matching.md) R22: a declaration whose name a new declaration took is paired with the added declaration that has its old code. The target must have another name and must not be called or named by the new declaration of the old name. That guard was found on the benchmark: without it the first run gave 44 wrong pairs, on the extraction cases (a helper extracted from the method and called by it) and on cats `f394412` and okhttp `f131fae` (an overload the old method now forwards to).
- relationships/03 R23: a removed and an added declaration pair as a medium-confidence rename when every use of the old name in the matched declarations became a use of the new name, and of no other.

`RelationshipBenchmarkTest` on `relationships-corpus-full.txt` (666 cases, corpus revision `ce456d70c6dd` after the label fix below; main ran on `f7da2d9ce0c3`, before it) with `no-new-wrong-pairs` against the checked-in baseline: the gate **passes**, with no wrong pair, no wrong usage and 0 forced pairs. Main was run on the same machine at `af4669a`.

| | Main (engine 28) | Engine 29 |
| --- | --- | --- |
| Precision | 1.000 | 1.000 |
| Recall | 0.967 (383 of 396) | 0.980 (389 of 397) |
| Held-out precision | 1.000 | 1.000 |
| Held-out recall | 0.934 | 0.960 |
| Usages | 79 matched, 0 wrong | 79 matched, 0 wrong |

**Recovered.**

- Exposed `deb65b9` `H2.kt`: the condition extracted into the property `isH2Oracle` links to `update` (R19).
- okhttp `7ef4fb4` `CallTest.kt`: `httpWithExcessiveHeaders` renamed to `httpWithExcessiveStatusLine` while a new test takes the old name (R22).
- moshi `5a46cd6` `JsonUtf8Reader.java`: `skipTo(String)` renamed to `skipToEndOfBlockComment()` with a new body, known from its one call site (R23).
- cats `2fd530b` `Eval.scala`: `raise` renamed to `raiseError`.
- scala3 `5fcc152` `AbstractFileClassLoaderTest.scala`: `NoClassLoader` renamed to `noResourcesParent`.

**Label fix.** cats `41d24a8` `set.scala`: the new private `val alleycatsStdInstancesForSet_` of `object SetInstances` holds the old `val`'s initializer, and the old member, now a `def`, uses its name in that place. That is an extraction under R19, so the label gains an `EXTRACT` from the old `alleycatsStdInstancesForSet` to `alleycatsStdInstancesForSet_`; the engine was right. A second review of this label is asked for in the pull request ([labelling](specs/relationships/01-relationship-benchmark-details.md#labelling)).

**Still missed (8 pairs in 5 cases).** All five are held-out cases labelled after the 2026-11-28 run, and none was changed:

- cats `9e71472` `Chain.scala`: `ChainMonoid.singleton` moves into `ChainInstances` as `theMonoid` while its object is removed (a rename and a move).
- commons-lang `13e38e1` `CharRange.java`: `isEmpty()` is found as extracted from the `CharacterIterator` constructor but not from `contains(CharRange)`.
- okhttp `59b1dc7` `ExchangeFinder.kt`: of the three helpers split out of `findConnection`, `routeNewConnection` and `findPooledConnection` are not linked.
- okhttp `6846f1f` `DnsOverHttps.kt`: the Builder property `includeHttps` renamed to `includeServiceMetadata`, whose default also changes; the function of the same rename is found.
- scala3 `3b8e20e` `Space.scala`: `resolveCaseDef`, unified from code of `projectCaseDef` and `checkReachability`, is linked to neither.

**Limits.** `LimitsBenchmarkTest` on the six large files of the 0.5.0 run, main and engine 29 one after the other on the same machine: the same statuses and declaration counts as main, medians at most 11.3% slower than main's per file and variant (the slowest change was the formatting variant of `ZManaged.scala`, from 71 to 79 ms; the largest median is 246 ms for `ZIO.scala`, main 225 ms for that variant), well inside the 20% bound.

## 2026-12-08: Changes tree clicks and the single-click preview (#111, #144)

This run re-checked the Changes tree's open behavior on `main` at `3dea507` (the content of `d3a013b`) in running IDEs,
then checked the fix for the one failure it found. Every click, double-click, Enter and arrow key was real OS input,
sent through a CGEvent helper with macOS Accessibility. Screen Recording was not available, so there are no
screenshots: the results were read from the IDE's accessibility tree (window and tab titles, the outline's selected
row), and the selected tree row was confirmed with Cmd+C in the tree before each double-click or Enter.

**Fixture.** A Git repository with a modified `Cart.java` (changed class header, changed `total()`, added
`isEmpty()` and `iterator()`), a modified plain `notes.txt` and an intent-to-add `Added.java`, all uncommitted.

### IntelliJ IDEA Community 2025.1.3, before the fix

The sandbox IDE from `./gradlew runIde`, Commit tool window, default settings unless a row says otherwise.

| Check | Result |
| --- | --- |
| R17, R18: double-click and Enter on the summarized `Cart.java` | Pass. Both open `Commit: Cart.java`, the diff with the outline shown. |
| R17, R18: the plain `notes.txt` | Pass. Both open `Commit: notes.txt`, as for `Cart.java`. |
| R17, R18 with *diff preview on double-click* off | Pass. Both rows open their plain source editor (`Cart.java`, `notes.txt`). |
| R9: Enter on `method total()` | Pass. Opens `Cart.java` with `method total()  changed` selected in the outline. |
| R14: double-click on a declaration row | **Fail.** On `method total()`, `class Cart` and `method isEmpty()`, a double-click on the label text opened the diff with the row selected, but a double-click right of the label, in the empty part of the row, opened nothing, with the preview setting on and off. `idea.log` had no warning. |
| R20: Right and Left on `Cart.java` | Pass. Right expands it to `class Cart`, `total()`, `isEmpty()`, `iterator()`; Left collapses it. |
| Single click with the editor-tab preview off | Pass. Three single clicks each on `Cart.java` and `notes.txt` opened no tab. |
| R19 / #144, editor tab | Pass. With the registry key `show.diff.preview.as.editor.tab.with.single.click=true`, a single click opens `Commit: notes.txt` and `Commit: Cart.java`. |
| R19 / #144, splitter | Pass. With the advanced setting *Use modal commit interface for Git and Mercurial* (`git.non.modal.commit`) on, Git → Local Changes shows the Preview Diff splitter, and it follows single clicks: `notes.txt` (1 difference), `Cart.java` (3 differences), `Added.java`. Unchecking *Use non-modal commit interface* alone did not produce the splitter. |
| #144, SMART Diff off control | Pass. With `showChangesSummary` and `showChangesDeclarations` off, the editor-tab and splitter previews behave as with them on, for both rows. |
| R16: the declaration diff cannot be opened | Pass. In a local build with the platform action's class name deliberately broken (not committed), Enter on `method total()` opened the file's diff with no outline row selected, and `idea.log` logged `Cannot call the platform's Changes diff action; opening the file's diff instead` with `ClassNotFoundException`. |

**Cause of the R14 failure.** The plugin's double-click and press handlers looked the row up with
`JTree.getPathForLocation`, which only hits a row's label, while the tree draws and selects the row across its full
width and the platform's own double-click listener finds the row there too. A double-click right of a declaration's
label therefore fell through to the platform's handler, which skips helper nodes, so nothing opened. A file row right
of its label also opened nothing, through the same path. The fix looks the row up across the full width
([changes-tree/02](specs/changes-tree/02-changes-tree-declarations.md) R22).

### IntelliJ IDEA Community 2025.1.3, with the fix

| Double-click on | Result |
| --- | --- |
| `method total()`, label | Opens `Cart.java` with `method total()  changed` selected. |
| `method total()`, far right of the row | Opens `Cart.java` with `method total()  changed` selected (failed before the fix). |
| `class Cart`, far right of the row | Opens `Cart.java` with `class Cart  changed` selected (failed before the fix). |
| `Cart.java`, label and far right | Opens `Commit: Cart.java`. |
| Inclusion checkbox and icon at the row's left edge | Nothing opens, on declaration rows, `Cart.java` and the plain `notes.txt` alike: the platform keeps that area for the inclusion toggle. |
| `Cart.java`'s expand arrow | A single click only expands or collapses; a double-click toggles twice and opens nothing. |
| Enter on `method total()` | Opens `Cart.java` with `total()` selected. |

`./gradlew buildPlugin check` passed (1868 tests), and `verifyPlugin` passed for the idea, pycharm, rustrover,
webstorm, goland, phpstorm and datagrip families on 251 and 263.

### IntelliJ IDEA Ultimate 2026.3.1, with the fix

`IU-263.8311.190`, a copy of the cached distribution with its own config, system, plugins and log folders and the
plugin from the fixed build, Commit tool window, default settings.

| Check | Result |
| --- | --- |
| R17, R18: double-click and Enter on `Cart.java` and `notes.txt` | Pass. All four open `Commit: <file>`, the same for both rows. |
| R9, R14, R22: `method total()` | Pass. A double-click on the label, a double-click far right of the row and Enter each open `Cart.java` with `method total()  changed` selected. |
| R20: Right and Left on `Cart.java` | Pass. |
| R19 / #144, editor tab | Not applicable. 2026.3 has no single-click editor-tab preview: the registry key `show.diff.preview.as.editor.tab.with.single.click` is gone and the Commit tool window only offers *Show on Double-Click: Diff / Source*. Single clicks on `notes.txt` and `Cart.java` open nothing, the same for both rows. |
| R19 / #144, splitter | Pass. With `git.non.modal.commit` on, the Git → Local Changes preview follows single clicks on `notes.txt`, `Cart.java` and `Added.java`. |

#111 and #144 are covered: every changes-tree/02 row-opening requirement (R9, R14, R16 to R20, R22) passed by hand on
2025.1.3, and all but R16 on 2026.3.1; the single-click preview behaves the same for summarized and plain rows in both
of its forms, with SMART Diff on and off.

## 2026-11-30: changed runs and code moves for Tree-sitter languages and Rust

[Fine-grained differencing](specs/declarations/10-fine-grained-differencing.md) R24 and R25 and [moves inside
declarations](specs/relationships/08-moves-inside-declarations.md) R22, R29 and R30 for Swift, C#, C, C++ and Rust, on
the engines `smartdiff.treesitter` **4** and `smartdiff.declarations` **28**, each run against main (`99a92d7`, engines 3
and 27) on the same machine.

**Relationship benchmark.** The full list (`relationships-corpus-full.txt`, 623 cases) with the `no-new-wrong-pairs`
gate and main's report as the baseline: precision 1.000 and recall 0.992 on both, tp 351, fp 0, fn 3, no wrong, forced
or wrong-usage pair, the gate passed, and `summary.tsv` is identical to main's. The three misses are the ones of the
[2026-11-28 run](#2026-11-28-short-extraction-helpers-and-label-fixes). `TreeSitterRelationshipBenchmarkTest` now has 10
cases per language, with `code-move-1` (a reordered block), `code-move-2` (a block moved between two functions) and
`code-move-4` (a duplicated block that must give none): tp=9, fp=0, fn=0 in each of `swift`, `c-sharp`, `c` and `cpp`
(main: tp=7 on 7 cases). The Rust list gained the same three cases: 10 cases, tp=9, fp=0, fn=0.

**Corpus validation.** `TreeSitterCorpusValidationTest` on the T3 list of the
[2026-11-24 run](#2026-11-24-tree-sitter-merge-fixtures-benchmark-cases-and-corpus-validation), the 40 most recent
non-merge commits of `apple/swift-argument-parser` (`d225b6fe`), `App-vNext/Polly` (`ad7d87bf`), `jqlang/jq`
(`5c001b18`) and `fmtlib/fmt` (`3be6709f`). The language table and every file's status and flags are the same as on
main:

| Language | Files | ANALYZED | PARTIAL | FAILED | hidden | empty |
| --- | --- | --- | --- | --- | --- | --- |
| Swift | 206 | 206 | 0 | 0 | 0 | 0 |
| C# | 176 | 168 | 6 | 2 | 0 | 0 |
| C | 51 | 43 | 8 | 0 | 0 | 0 |
| C++ | 89 | 79 | 10 | 0 | 0 | 0 |

No new `hidden` or `empty` flag, and no new link. 1,322 changed declarations were compared by tokens, 1,254 of them with
changed runs. The run found one code move, reviewed by hand: in jq `12cdd950e9`, `src/linker.c`, two statements of
`load_library` (`state_idx = lib_state->ct++;` and the `jv_mem_realloc` of `lib_state->entries`) moved unchanged to
another place in the function, `moved code in load_library`, high, which is correct. The report now writes every code
move with its moved text to `code-moves.md` for this review. The median file took 5 ms, the slowest 281 ms (main
278 ms).

**Limits.** `LimitsBenchmarkTest` on the six large files of the 0.5.0 run: the same statuses and declaration counts as
main, medians at most 11% slower than main's per file and variant (largest 240 ms for `ZIO.scala`, main 239 ms; the
slowest change was one variant of `LocalCacheTest.java`, from 87 to 96 ms, +10.3%), well inside the 20% bound.

## 2026-11-28: short extraction helpers and label fixes

The [roadmap's relationship recall item](ROADMAP.md#relationship-recall) works through the 12 misses of the [0.5.0 run](#2026-11-25-050-release-validation). [declarations/05](specs/declarations/05-extraction-detection.md) R18 links a helper of 5 to 9 tokens to a source when at least half of its body, in one run, is code removed from the source and the source's new version calls the helper in that place ([extraction detection §4.4a](EXTRACTION-DETECTION.md#44a-short-helpers-that-replace-their-code)). The engine is `smartdiff.declarations` **27**.

`RelationshipBenchmarkTest` on `relationships-corpus-full.txt` (623 cases, corpus revision `a317b6110906`) with `no-new-wrong-pairs` against the checked-in baseline: the gate **passes**, with no wrong pair, no wrong usage and 0 forced pairs.

| | Main (engine 26) | Engine 27 |
| --- | --- | --- |
| Precision | 1.000 | 1.000 |
| Recall | 0.966 (345 of 357) | 0.992 (351 of 354) |
| Held-out recall | 0.924 | 0.981 |
| Usages | 78 matched, 0 wrong | 78 matched, 0 wrong |

**Recovered.** The 6 commons-lang `CharRange` extractions (commit `e66ad3d`): `isStartMin` and `isEndMax`, 9-token bodies such as `{ return end == Character.MAX_VALUE; }`, each linked to the three methods whose comparison a call to them replaced. This case showed the gap, so R18 was designed on the held-out split. It adds no threshold: a run of 5 tokens is always more than half of a body under 10, so the existing `MIN_TILE` and `MIN_TOKENS` bound it, and `ShortExtractionTest` checks the rule on cases of its own.

**Label fixes.** Three labels contradicted the specification and were corrected; the engine was right in each. A second review of these labels is asked for in the pull request ([labelling](specs/relationships/01-relationship-benchmark-details.md#labelling)).

- cats `e74b301` `apply.scala`: `ApplyOps2` moves after `IfApplyOps` and `ApplyOps`. Only `ApplyOps2` leaves the longest common order, so only it is moved ([declarations/01](specs/declarations/01-declaration-matching.md) R11); the label also listed `IfApplyOps` and `ApplyOps` as moved.
- cats `9bd7dce` `parallel.scala`: `ParallelApOps` already had `parReplicateA` on the old side, unchanged; `ParallelApOps1` and its copy are removed. The label read the removed copy as a move.

**Still missed (3).** Each needs evidence the engine does not use, and none was changed:

- Exposed `deb65b9` `H2.kt`: a condition extracted into the extension property `isH2Oracle`, with `!=` turned into `==`. Properties are not extraction targets ([extraction detection §4.1](EXTRACTION-DETECTION.md#41-candidates)).
- moshi `5a46cd6` `JsonUtf8Reader.java`: `skipTo(String)` is renamed to `skipToEndOfBlockComment()` with a new body; only its one call site links the two.
- okhttp `7ef4fb4` `CallTest.kt`: a new test takes the old name `httpWithExcessiveHeaders`, so the same-name rule pairs them first ([relationships/03](specs/relationships/03-relationship-matching.md) R1).

## 2026-11-26: C and C++ macro recovery

[C and C++ macro recovery](specs/engines/06-c-cpp-macro-recovery.md) on the engine `smartdiff.treesitter` 3, with the
same grammars as the 2026-11-24 run. `TreeSitterCorpusValidationTest` ran again on the T3 corpus's C and C++ commits:
the 40 most recent non-merge commits of `jqlang/jq` (head `5c001b18`) and `fmtlib/fmt` (head `3be6709f`), with the
2026-11-24 list. The 2026-11-24 results are in brackets.

| Language | Files | ANALYZED | PARTIAL | FAILED | hidden | empty |
| --- | --- | --- | --- | --- | --- | --- |
| C | 51 | 43 (33) | 8 (18) | 0 (0) | 0 | 0 |
| C++ | 89 | 79 (54) | 10 (34) | 0 (1) | 0 | 0 |

Partly unanalyzed C and C++ files fell from 52 of 140 to 18, and jq's `opcode_list.h`, a file of macro invocations, no
longer fails. No file was flagged `hidden`, `empty` or `slow`; the slowest were fmt's `format.h` (291 ms) and jq's
`builtin.c` (226 ms), against 145 ms before, since a file with a parse error is now parsed twice. One C++ file is
`same-name` and 7 are `noisy`, as listed in the report.

The 18 `PARTIAL` files are jq's `builtin.c` (5 commits, a `#define` and `#include` inside an initializer list), the
generated `parser.c`, `lexer.c` and `lexer.h`, and fmt's `format.h` (6 commits, `extern template` declarations the
grammar does not read), `fmt.cc`, `fmt-c.h` and `test/xchar-test.cc`. These are preprocessor directives inside
expressions and grammar gaps that are not macros, out of scope for engines/06.

Before the corpus run, the rules were measured on the default branches of jq, fmt, redis, curl, nlohmann/json, leveldb
and libuv (1,052 C and C++ files, each parsed alone): files with unanalyzed source went from 366 to 165 and unanalyzed
characters fell by 72%. Local CI passed: `buildPlugin check` and `verifyPlugin` for each of the seven verifier families.

## 2026-11-25: 0.5.0 release validation

The release checks of [RELEASING.md](RELEASING.md) step 3 and 4 on `chore/release-0.5.0`, cut from main at `120258e` (PR #228). Matching and classification changed since 0.4.0 (moves inside declarations, relationship recall, the new languages), so none of the gates was skipped.

### Versions and corpus

- Engine: `smartdiff.declarations` **26**; Tree-sitter engine `smartdiff.treesitter` **2** (tree-sitter v0.25.3; swift 0.7.4; c-sharp v0.23.1; c v0.23.2; cpp v0.23.4). Reference pass: **2**.
- IDE builds checked by Plugin Verifier: `IC-251.26927.53`, `IU-263.7307.353`, `PY-251.26927.74`, `PY-263.7307.351`, `RR-251.25410.170`, `RR-263.7307.349`, `WS-251.26927.40`, `WS-263.7307.348`, `GO-251.26927.50`, `GO-263.7307.354`, `PS-251.26927.60`, `PS-263.7307.352`, `DB-251.26094.87`, `DB-263.7307.336`. Scala plugin **2025.1.32** on 2025.1, Python plugin `251.26927.70`. The latest [early-access verifier run](https://github.com/agadek/smart-diff/actions/workflows/eap-verifier.yml) is **green** (2026-11-23, scheduled).
- Full benchmark corpus revision: **`60f29d157c12`** (after the label fix below). The two-sided and merge corpora use the [0.4.0 lists](#2026-11-19-040-release-validation) with every clone's HEAD pinned to the same commits (okhttp `2b6399483639`, guava `b157643c41f9`, commons-lang `b9b30efb01e8`, Exposed `09f814c61c22`, moshi `889013ec2edb`, spring-petclinic `500158f73241`, cats `e28985fe2a0d`, zio `df4c5b29ddaa`, scala3 `3e003afbf385`).

### Benchmark

`RelationshipBenchmarkTest` on `relationships-corpus-full.txt` with `no-new-wrong-pairs` against the checked-in baseline: **623 cases**, precision **1.000**, recall **0.966**, 345 reported pairs of 357 labelled, wrong share 0.000, **0 forced pairs**; the gate **passes**. Held-out precision 1.000 and recall 0.924, tuning precision and recall 1.000. Usages 78 reported, 78 matched, 0 wrong. Reference evidence: `GROUPED=26`, `NOT_GROUPED=591`, `NONE=6`, usage median 0 ms / p95 5 ms / slowest 80 ms of the 1000 ms budget.

| | 0.4.0 | 0.5.0 |
| --- | --- | --- |
| Cases | 583 | 623 |
| Precision | 1.000 | 1.000 |
| Recall | 0.943 (312 of 331) | 0.966 (345 of 357) |
| Wrong / forced pairs | 0 / 0 | 0 / 0 |

The 40 new cases are the `code-move` cases of [relationships/08](specs/relationships/08-moves-inside-declarations.md); the recall gain is the [2026-11-23 relationship recall](#2026-11-23-relationship-recall) work. The language subprojects' benchmarks (Go, PHP, SQL and the Tree-sitter languages) run in `check` and passed with it.

**Label fix.** The first run reported one wrong pair, a `CODE_MOVE` inside scala3 `CheckCaptures.testAdapted` (commit `0b4d1a2`, held-out), and failed the gate. Checked against the commit: the `if debugSuccesses then tree match …` block, 45 of 45 adjacent token pairs the same, moves from the end of `testAdapted` into its new local `tryType`, so the move is right. The case was labelled before code moves existed and listed no relationship; its label now lists the code move. No engine change was made, and the rerun above has no wrong pair.

### Two-sided corpus

`CorpusValidationTest` with every clone's HEAD pinned:

- Java and Kotlin list: **5114 files** from 234 commits with a modified file; 5109 `ANALYZED`, 1 `TOO_LARGE` and 4 `UNSUPPORTED`, no `hidden` or `empty` flag. 139 flagged: 3 extraction, 3 extraction-near-miss, 99 noisy, 7 rename, 23 rename-candidate, 1 same-name, 1 slow (the same generated HTML file as 0.4.0, 1748 ms, under the 5000 ms limit), 5 status and 1 uncertain. The harness now also selects commits touching `.go`, `.css`, `.scss`, `.less`, `.php` and `.sql` files, so the last-40 window of each clone moved slightly (0.4.0: 5128 files, 136 flagged). The 4 new `status` files are spring-petclinic `schema.sql` files, `UNSUPPORTED` because the root test IDE has no SQL plugin (SQL is validated in `:sql:test`); the native diff is shown for them. The Java and Kotlin flags are the reviewed kinds and files of 0.4.0 (guava `AbstractBiMapTest`, the spring-petclinic test renames, the Exposed and commons-lang extractions); no new wrong link or hidden change was found.
- Scala list: **509 files** from 159 commits; 502 `ANALYZED`, 1 `PARTIAL` (the known scala3 `LazyListIterable.scala`) and 6 `UNSUPPORTED` zio website `.css` files, for the same reason as the `.sql` files. 39 flagged (0.4.0: 33 of 507): 4 extraction, 3 extraction-near-miss, 14 noisy, 13 rename, 7 rename-candidate, 2 same-name and 7 status; the 6 extra are the `.css` status rows. No `hidden` or `empty` flag and no new wrong link.

### Merge validation

`CorpusValidationTest` in merge mode on the 2026-11-02 list with the same pinned HEADs: **275 files from 121 merge commits**, 2 files missing from a parent or the base, no skipped merge commit. Flags: 47 `both-sides-clean`, 12 `conflict-one-side`, 6 `status`; coverage Java 50, Kotlin 67, Scala 2 117, Scala 3 41, all as in 0.4.0. There is **no `join-mismatch`** and no `hidden` flag; the report says `not ready` only because the flagged files require review, as before. Median merge comparison 35 ms against 28 ms for one base-side comparison, within the twice-the-side limit.

### Limits

`LimitsBenchmarkTest` on the six large files of 0.4.0 with the reference pass on: every comparison `ANALYZED`, or `PARTIAL` for the two Scala files' changed variants as before; median 62–258 ms per file and variant, slowest **258 ms** (0.4.0: 221 ms) against the 5000 ms analysis limit; the reference pass is 0–5 ms and never times out. R7 holds.

### Build and Plugin Verifier

- `./gradlew clean buildPlugin check` **passed**, including the language subprojects' tests and benchmarks; `build/distributions/smart-diff-0.5.0.zip`.
- `./gradlew verifyPlugin -Psmartdiff.verifier.ides=<family>` **passed** for each of `idea`, `pycharm`, `rustrover`, `webstorm`, `goland`, `phpstorm` and `datagrip`, one family at a time as CI and the release workflow run it: all 14 IDE builds above `Compatible`, with no internal or deprecated API usage. Experimental API usages: IC/IU 50/52, PyCharm 25/51, RustRover 49/51, WebStorm 49/51, GoLand 49/51, PhpStorm 12/14, DataGrip 50/50; all are uses listed in [PLATFORM-API.md](PLATFORM-API.md).
- `./gradlew checkPlatformApiInventory` **passed** after each family, with no inventory change.
- `./gradlew verifyPluginProjectConfiguration verifyPluginStructure` **passed**.

### Manual checks

The physical checks on **IC 2025.1.3** and **IU 2026.3** — the 0.4.0 rows plus one code move, the shared change type filter and the caret-follow fix of #227, and one file each in JavaScript or TypeScript, Go, CSS, PHP, SQL, C# and C++ in their IDEs — are **pending, maintainer**. No manual result is claimed here.

## 2026-11-25: SQL provider, fixtures, benchmark cases and corpus validation

[SQL](specs/languages/20-sql.md) R1 to R14 are implemented in the `sql/` subproject, built on IntelliJ IDEA Ultimate
2025.1.3 with its bundled Database Tools and SQL plugin `251.26927.53`, without raising the build target.
`SqlDeclarationProviderTest` (R1 to R13, LF and CRLF offsets), 31 golden fixtures in `src/test/testData/sql/` and 12
merge fixtures in `src/test/testData/sql/merge/` (every case of merge/05 R11 and three SQL cases) pass in `:sql:test`;
every expected file was read and matches the spec. `CorpusValidationTest` and the benchmark's real-commit lines accept
`.sql` files. The engine is `smartdiff.declarations` 26 (unchanged): SQL adds declaration kinds and two kind-family
entries that only SQL declarations have, so no other language's results change.

**Relationship benchmark.** Five SQL cases (`class-rename` for a table, `method-rename` and `rename-with-body-change`
for a function, `move-in-file`, `kind-change` for a table turned into a view) are in
`src/test/testData/sql/relationships/`, listed in `src/test/testData/relationships-corpus-sql.txt` with `corpus: sql`
and run by `SqlRelationshipBenchmarkTest` in `:sql:test`, which passed with the `no-new-wrong-pairs` gate and no wrong
or missed pair. A sixth case, a column renamed with only its type, was dropped: such a column is too short to be a rename
candidate (languages/20 details §10).

**Corpus validation.** `SqlCorpusValidationTest` ran on the 20 most recent non-merge commits that touch `.sql` files
of two open-source projects, cloned shallowly outside the repository: `sqlc-dev/sqlc` (a code generator with schemas
and queries in several dialects, head `3ad8b20f`, 2026-10-22) and `pgvector/pgvector` (a PostgreSQL extension, head
`e8f84dc`, 2026-11-24). The run covered 94 modified `.sql` files from 26 commits: 89 `ANALYZED`, 2 `PARTIAL` and 3 that
fell back, with no `hidden` or `empty` flag. All 5 files that were not `ANALYZED` are sqlc test data for GoogleSQL and ClickHouse, dialects
outside the list of details §2; every pgvector file was `ANALYZED`.

**Plugin Verifier.** `verifyPlugin` passed for every family, run one family at a time on the macOS IDE builds,
including the new `datagrip` family (DataGrip 2025.1.3 and 2026.3.0.1, `DB-263.7307.336`): all 14 IDE builds
`Compatible`, with no problems and no internal API use, and 12 to 52 experimental-API usages per build, none of them in
the SQL provider. The latest IntelliJ IDEA (`IU-263.7307.353`) and DataGrip bundle `com.intellij.database`
(`263.7307.353` and `263.7307.336`), and the optional dependency that loads `smartdiff-sql.xml` resolves in both.
`checkPlatformApiInventory` passed after each family, so [PLATFORM-API.md](PLATFORM-API.md) gains only the
`com.intellij.sql..` package row.

## 2026-11-24: Tree-sitter merge fixtures, benchmark cases and corpus validation

Phase T3 of the [Tree-sitter engine](specs/engines/05-tree-sitter.md) (R30) for Swift, C#, C and C++, on the engine
`smartdiff.treesitter` 2 (tree-sitter v0.25.3; swift 0.7.4; c-sharp v0.23.1; c v0.23.2; cpp v0.23.4), unchanged by this
run. The tests run with the helper the build makes, as the golden fixtures do.

**Merge fixtures.** `TreeSitterMergeFixturesTest` runs 36 merge fixtures, the nine cases of merge/05 R11 for each
language, in `src/test/testData/treesitter/<language>/merge/`. Every expected file was read: both sides are `ANALYZED`,
nothing is hidden, a rename on one side is a rename candidate, a formatting-only side beside a changed one is
`CHANGED_ON_BOTH_SIDES`, and changed imports and `#include` lines are the file region on both sides.

**Relationship benchmark.** Seven cases per language (`method-rename`, `class-rename`, `rename-with-body-change`,
`kind-change`, `move-in-file`, `extraction`, `inlining`) are in `src/test/testData/treesitter/<language>/relationships/`,
listed in `src/test/testData/relationships-corpus-treesitter.txt` and run by `TreeSitterRelationshipBenchmarkTest`, which
gives the benchmark the Tree-sitter engine for the four language ids. The kind changes are a Swift and a C# class
becoming a struct, a C struct becoming a union and a C++ class becoming a struct. The run passed the
`no-new-wrong-pairs` gate with, in every language, tp=7, fp=0, fn=0, precision 1.000, recall 1.000 and presence
accuracy 1.000; every relationship is high confidence except one Swift rename, which is medium. Moves inside
declarations are not in the cases: their detection reads fine-grained changed runs, which the Tree-sitter engine does
not compute (engines/05, out of scope), and four draft `code-move` cases, one per language, reported the changed method
with no code move.

**Corpus validation.** `TreeSitterCorpusValidationTest` ran on the 40 most recent non-merge commits touching a
Tree-sitter extension in each of four open-source projects, cloned outside the repository: `apple/swift-argument-parser`
(Swift, head `d225b6fe`), `App-vNext/Polly` (C#, head `ad7d87bf`), `jqlang/jq` (C, head `5c001b18`) and `fmtlib/fmt`
(C++, head `3be6709f`). jq's `.h` files are compared as C++, as R3 says.

| Language | Files | ANALYZED | PARTIAL | FAILED | hidden | empty |
| --- | --- | --- | --- | --- | --- | --- |
| Swift | 206 | 206 | 0 | 0 | 0 | 0 |
| C# | 176 | 168 | 6 | 2 | 0 | 0 |
| C | 51 | 33 | 18 | 0 | 0 | 0 |
| C++ | 89 | 54 | 34 | 1 | 0 | 0 |

No file had a nothing-hidden violation or an empty result, and none was slow: the slowest, fmt's `format.h`, took
145 ms. The flags were 61 `status` (the `PARTIAL` and `FAILED` files), 20 `noisy` and 5 `same-name`, all reviewed:

- The two C# failures are Polly's `cake.cs`, a Cake build script whose old side the C# grammar could not parse; the
  C++ failure is jq's `opcode_list.h`, a file of macro invocations. Each shows the native diff with `Analysis failed`,
  as R20 and R24 allow.
- `PARTIAL` C and C++ files sit where the grammars meet macros they cannot parse: jq's `builtin.c` and fmt's `ranges.h`
  became one unanalyzed file region, and single functions such as jq's `f_match` were unanalyzed while the rest of the
  file was analyzed (R20). In jq's `jv_print.c` the unanalyzed function is `jv_dump_term`, next to the changed
  `jv_dump_string_trunc`, and in fmt's `format.h` the unanalyzed `format_dragon` sits under a `struct size_padding` whose
  range runs far past its end, so error recovery appears to move declaration boundaries. In fmt's `os.cc` a
  `FMT_CATCH(...) { … }` macro block is an added function. None of them hid a change.
- The 20 `noisy` files (9 in Swift tests, 3 in C#, 8 in C and C++) and the 5 `same-name` files (4 in Swift tests, 1 in
  fmt's `format.h`) are listed in the report for review; none hid a change.

Partly unanalyzed C and C++ files are the main weakness found: about a third of the changed C and C++ files were `PARTIAL`,
against none in Swift. It is recorded as a [roadmap](ROADMAP.md#tree-sitter-support) follow-up, and the setting stays
on by default, since every failure stays inside one comparison.

## 2026-11-24: PHP provider, fixtures, benchmark cases and corpus validation

[PHP](specs/languages/19-php.md) R1 to R14 are implemented in the `php/` subproject, built on IntelliJ IDEA Ultimate
2025.1.3 with the PHP plugin `251.26927.70`. `PhpDeclarationProviderTest` (R1 to R13, LF and CRLF offsets), 42 golden
fixtures in `src/test/testData/php/` and 13 merge fixtures in `src/test/testData/php/merge/` (every case of merge/05 R11
and four PHP cases) pass in `:php:test`; every expected file was read and matches the spec. `CorpusValidationTest` and the
benchmark's real-commit lines accept `.php` files. The engine is `smartdiff.declarations` 26 (unchanged): PHP adds no
declaration kind and no matcher rule.

**Relationship benchmark.** Eight PHP cases (`extraction`, `inlining`, `kind-change`, `move-in-file`, `method-rename`,
`rename-with-body-change`, `class-rename`, `code-move`) are in `src/test/testData/php/relationships/`, listed in
`src/test/testData/relationships-corpus-php.txt` with `corpus: php` and run by `PhpRelationshipBenchmarkTest` in
`:php:test`. PHP has benchmark cases but is not held to the case matrix or the real-commit minimum. The run passed with
the `no-new-wrong-pairs` gate: 8 cases, tp=8, fp=0, fn=0, precision=1.000, recall=1.000.

**Corpus validation.** `PhpCorpusValidationTest` ran on the 20 most recent non-merge commits of two open-source PHP
projects of different styles, cloned shallowly outside the repository: `symfony/console` (a library, head `ea18602770`,
2026-11-24) and `slimphp/Slim` (a web framework, head `e257f61f94`, 2026-11-20). The run covered 102 modified `.php`
files from 39 commits that touch PHP files (57 files in console, 45 in Slim). All 102 were `ANALYZED`, none was
`PARTIAL` or fell back, and none had a `hidden`, `empty` or `slow` flag; the slowest file took 304 ms. No
machine-specific paths were recorded.

**Plugin Verifier.** `verifyPlugin` passed for every family, run one family at a time on the macOS IDE builds: PhpStorm
2025.1.3 (`PS-251.26927.60`) and 2026.3 (`PS-263.7307.352`), both `Compatible` with 12 and 13 experimental-API usages,
and the PHP plugin resolved as bundled on both; IntelliJ IDEA (`IC-251.26927.53`, `IU-263.7307.353`) `Compatible` with
50 and 51, PyCharm (`PY-251.26927.74`, `PY-263.7307.351`) with 25 and 50, RustRover (`RR-251.25410.170`,
`RR-263.7307.349`) with 49 and 50, WebStorm (`WS-251.26927.40`, `WS-263.7307.348`) with 49 and 50, and GoLand
(`GO-251.26927.50`, `GO-263.7307.354`) with 49 and 50. None of the usages is in the PHP provider: the verifier reports
no internal, experimental or deprecated `com.jetbrains.php` use, so [PLATFORM-API.md](PLATFORM-API.md) gains only the
`com.jetbrains.php..` package row. `checkPlatformApiInventory` passed after each family.

## 2026-11-24: Go provider, fixtures, benchmark cases and corpus validation

[Go](specs/languages/17-go.md) R1 to R17 are implemented in the `go/` subproject, built on IntelliJ IDEA Ultimate
2025.1.3 with the Go plugin `251.26927.53`. `GoDeclarationProviderTest` (R1 to R16, LF and CRLF offsets), 39 golden
fixtures in `src/test/testData/go/` and 13 merge fixtures in `src/test/testData/go/merge/` (every case of merge/05 R11
and four Go cases) pass in `:go:test`; every expected file was read and matches the spec. `CorpusValidationTest` and the
benchmark's real-commit lines accept `.go` files. The engine is `smartdiff.declarations` 26 (unchanged): the new `TYPE`
kind and its place in the M4b type family only reach Go trees.

**Relationship benchmark.** Eight Go cases (`extraction`, `inlining`, `kind-change`, `move-in-file`, `method-rename`,
`rename-with-body-change`, `class-rename`, `code-move`) are in `src/test/testData/go/relationships/`, listed in
`src/test/testData/relationships-corpus-go.txt` with `corpus: go` and run by `GoRelationshipBenchmarkTest` in `:go:test`.
Go has benchmark cases but is not held to the case matrix or the real-commit minimum. The run passed with the
`no-new-wrong-pairs` gate: 8 cases, tp=8, fp=0, fn=0, precision=1.000, recall=1.000. The root benchmark on
`relationships-corpus-full.txt` (623 cases) gave the same report on this branch as on main (`3b0a6ca`), and the gate
against main's report passed with no new pair: tuning precision 1.000 and recall 1.000, held-out precision 0.993 and
recall 0.924, as before.

**Corpus validation.** `GoCorpusValidationTest` ran on the 20 most recent non-merge commits touching `.go` files in each
of two open-source Go projects of different styles, cloned shallowly outside the repository: `spf13/cobra` (a CLI
library, head `adbc881390`, 2026-07-11) and `gin-gonic/gin` (a web framework, head `0f09c3a9b4`, 2026-10-10). The run
covered 82 modified `.go` files from 40 commits (38 in cobra, 44 in gin). All 82 were `ANALYZED`, none was `PARTIAL` or
fell back, and none had a `hidden`, `empty` or `slow` flag; the slowest file took 205 ms. No machine-specific paths
were recorded.

**Plugin Verifier.** `verifyPlugin` passed for every family, run one family at a time: GoLand 2025.1.3
(`GO-251.26927.50`) and 2026.3 (`GO-263.7307.211`), both `Compatible` with 49 experimental-API usages, and the Go plugin
resolved as bundled on both; IntelliJ IDEA (`IC-251.26927.53`, `IU-263.7307.200`) `Compatible` with 50, PyCharm
(`PY-251.26927.74`, `PY-263.7307.329`) with 25 and 49, and RustRover (`RR-251.25410.170`, `RR-263.7307.313`) with 49.
None of the usages is in the Go provider: the verifier reports no internal, experimental or deprecated `com.goide` use,
so [PLATFORM-API.md](PLATFORM-API.md) gains only the `com.goide..` package row. `checkPlatformApiInventory` passed after
each family.

## 2026-11-23: fine-grained differencing against Difftastic and GumTree

The validation of [declarations/10](specs/declarations/10-fine-grained-differencing.md) R21 and R22: the changed runs of engine `smartdiff.declarations` **26** (with the moves inside declarations of [relationships/08](specs/relationships/08-moves-inside-declarations.md)) compared with the native word highlights, Difftastic and GumTree, then a hand review. **R22 passes:** no reviewed declaration, and no declaration of the whole run, has a real edit outside its changed runs. This validation changed nothing in the engine.

The run was first made on engine 25 and repeated on engine 26 with the same corpus, pins and tools. **No number changed:** `declarations.tsv` is identical row for row, the review set is the same 150 declarations, and the check of the text outside the runs again finds no declaration with an edit outside its runs. The numbers below are from engine 26.

### Tools, corpus and command

- Difftastic **0.72.0** (Homebrew), run as `DFT_UNSTABLE=yes difft --display json old new`. GumTree **4.1.0** (release zip), run as `gumtree textdiff -f JSON old new` with its default generators: `java-jdt` for Java and the tree-sitter generators for Kotlin and Python. GumTree has **no Scala parser**, so Scala 2 and Scala 3 are measured against Difftastic alone.
- Corpus: the [2026-11-04 two-sided lists](#2026-11-04-two-sided-corpus-rerun) with the pins recorded there (okhttp `2b6399483639`, guava `b157643c41f9`, commons-lang `b9b30efb01e8`, Exposed `09f814c61c22`, moshi `889013ec2edb`, spring-petclinic `500158f73241`, cats `e28985fe2a0d`, zio `df4c5b29ddaa`, scala3 `3e003afbf385`), the last 40 (zio 80) non-merge commits touching `*.java *.kt *.scala *.py`, plus 30 Python commits (15 flask, 15 attrs) given to `git rev-list --no-walk`, listed with their SHAs in [validation/fine-grained-python-commits.txt](validation/fine-grained-python-commits.txt).
- `./gradlew fineGrainedBaselines -Psmartdiff.fineGrained.corpus=<list>` with `difft` and `gumtree` on the `PATH`; the report is `build/reports/smartdiff-fine-grained/` (`declarations.tsv`, `report.md`, `review.md`). It ran in 8 minutes.

### Results

1540 modified files with **3546** declarations that are matched, changed and compared by tokens. Shares are the median, over declarations, of the share of each declaration's own non-whitespace characters (both sides together) that each tool highlights.

| Language | Files | Declarations | Ours | Native | Difftastic | GumTree | Missed > 0 | Ours > every baseline | Text outside runs differs |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Java | 349 | 767 | 10.3% | 7.8% | 10.2% | 9.1% | 140 | 5 | 0 |
| Kotlin | 552 | 1592 | 3.0% | 1.3% | 2.6% | 7.8% | 403 | 210 | 0 |
| Scala 2 | 412 | 742 | 3.7% | 2.8% | 3.8% | not supported | 175 | 65 | 0 |
| Scala 3 | 185 | 381 | 7.9% | 3.9% | 8.9% | not supported | 111 | 9 | 0 |
| Python | 42 | 64 | 16.0% | 4.3% | 16.0% | 36.6% | 8 | 2 | 0 |

- *Missed* characters are those every available baseline marks and the runs do not. They are mostly alignment and baseline effects, as the review below shows; the check that settles R22 for every declaration is the last column: the own text outside the runs is the same on both sides for all 3546, with rename candidates' names read as one placeholder. (The first run flagged three declarations here; all three were harness errors, a plain-text name replacement and a child moved under another parent, fixed before the run recorded here.)
- Difftastic gave no tokens for 3 Java and 30 Kotlin files: it fell back to a line diff for 24 Kotlin files with parse errors and 7 files over its graph limit, and printed no output for two moshi Kotlin files. Those files are measured against GumTree alone.
- The runs highlight more than every baseline in **291** declarations. 172 of the 210 Kotlin ones and 32 of the 65 Scala 2 ones mark at most 4 characters, nearly all from formatter commits: ktfmt and ktlint adding or removing trailing commas (moshi `fb33dde3a8`, `2894cd1539`) and `: _*` becoming `*` (cats `01a9f8d8b9`). These are real token edits that Difftastic and GumTree do not mark. The larger ones are declarations whose code moved to another declaration, such as moshi `bf16751535` splitting `generateFromJsonFun` and cats `bffd62344d` moving each `Deferred` class out of its `catsDefer…Cache` property: the runs follow the declaration match, while the baselines diff the file by position. The review did not settle the open question on widening runs to expressions; it stays open.

### Review (R22)

`review.md` lists, per language, the 30 declarations with the most missed characters, then the largest gap between our share and the nearer baseline's (Python has only 8 with missed characters, so 22 are taken by gap). Each was checked against its old and new source; [validation/fine-grained-review-2026-11-23.md](validation/fine-grained-review-2026-11-23.md) lists all 150 with their shares, classification and a note:

| Language | Real edit outside runs | Alignment difference | Baseline noise | Rename | Agreement |
| --- | --- | --- | --- | --- | --- |
| Java | 0 | 14 | 8 | 8 | 0 |
| Kotlin | 0 | 21 | 7 | 2 | 0 |
| Scala 2 | 0 | 13 | 17 | 0 | 0 |
| Scala 3 | 0 | 23 | 6 | 1 | 0 |
| Python | 0 | 8 | 5 | 0 | 17 |

- **Alignment difference:** Myers matched a different equal token than a baseline, for example the `)` of `f.toProperString()` or the `[Symbol]` of `new HashSet[Symbol]` → `Set.empty[Symbol]`; both cover the edit.
- **Baseline noise:** a baseline marks unchanged code: GumTree or Difftastic marking a whole string literal or string concatenation whose parts our lexer compares separately (guava `PublicSuffixPatterns`, cats boilerplate templates, Scala interpolated strings, a Kotlin raw test string); a method moved in the file, which the baselines see as deleted and inserted while the engine pairs it by name (commons-lang `FastDatePrinter.isMonthOnlyPattern`); and code moved to another declaration (cats `catsDefer…Cache`, moshi `generateFromJsonFun`).
- **Rename:** a rename candidate's name, which step 3 leaves out of the runs because its label and selection frame it (guava `testIdentityEntrySetIteratorRemove` → `testEntryNotAccessedAfterEntrySetIteratorRemove`).
- **Agreement:** the runs equal both baselines, such as re-indented Python bodies, where indentation is significant.

No real miss was found, so no fix, test or golden fixture was added. Our run was larger than the edit only where the declaration match differs from the file-level pairing, as recorded above.

## 2026-11-23: relationship recall

[relationships/03](specs/relationships/03-relationship-matching.md) R21 pairs a field, property, variable or constant that is too short for the content score when it has an initializer and is otherwise the same on both sides, and [relationships/05](specs/relationships/05-inlining-detection.md) R21 counts an inlining target's kept tokens in runs shorter than `MIN_TILE` as added, as extraction sources already do. The engine is `smartdiff.declarations` **25**.

`RelationshipBenchmarkTest` on `relationships-corpus-full.txt` (583 cases) with `no-new-wrong-pairs` against a report of the same corpus on main (engine 24): the gate **passes**, with no wrong pair, no new gate pair and 0 forced pairs.

| | Main (engine 24) | Engine 25 |
| --- | --- | --- |
| Precision | 1.000 | 1.000 |
| Recall | 0.943 (312 of 331) | 0.964 (319 of 331) |
| RENAME tp/fn | 130/6 | 134/2 |
| INLINE tp/fn | 27/3 | 30/0 |
| Kotlin recall | 0.952 | 0.968 |
| Python recall | 0.898 | 1.000 |
| Usage tp/fn | 77/1 | 78/0 |
| Classification mismatches | 50 | 44 |

MOVE, KIND_CHANGE and EXTRACT and the Java, Scala 2 and Scala 3 rows are unchanged. The seven recovered pairs are the Python `field-rename-1` to `-3` renames and Kotlin `Exposed-865749f-ReplaceExamples` `LOW_RAITING_THRESHOLD` → `LOW_RATING_THRESHOLD` with its usage (R21 of relationships/03), and the Python `inlining-1` and both `inlining-2` links (R21 of relationships/05). The Python `inlining-1` case was a label error: its helper body had 7 tokens, under the 10-token floor of relationships/05 R5 that `inlining-5` checks, so its fixture was lengthened to the inlining it labels. This was measured on the corpus used to find the misses; no threshold was tuned.

The 12 remaining misses are the same as on main and were not changed here: 6 commons-lang `CharRange` extractions, Kotlin `Exposed-deb65b9-H2` `isH2Oracle`, the moshi `skipTo` and okhttp `httpWithExcessiveHeaders` renames, and 3 cats moves (`IfApplyOps`, `ApplyOps`, `parReplicateA`).

## 2026-11-19: 0.4.0 release validation

The release checks of [relationships/07](specs/relationships/07-relationship-validation.md) on `chore/release-0.4.0`, which includes the Tree-sitter Swift engine from PR #213 and the matcher fix from `fix/python-ambiguous-rename-pairing` (merged on 2026-11-19, commit `28c47ed`). Results below are from the branch's head after that merge.

### Versions and corpus

- Engine: `smartdiff.declarations` **24** (the matcher fix for the Python ambiguous-group pairs). Reference pass: **2**.
- IDE builds checked by Plugin Verifier: `IC-251.26927.53`, `IU-263.7307.200`, `PY-251.26927.74`, `PY-263.7307.206`, `RR-251.25410.170`, `RR-263.7307.313`. Scala plugin **2025.1.32** on 2025.1, resolved by the verifier on the newer families as before. The latest [early-access verifier run](https://github.com/agadek/smart-diff/actions/workflows/eap-verifier.yml) is **green** (2026-11-17, on demand).
- Full benchmark corpus revision: **`357430c56bb4`**. The two-sided and merge corpora use the 2026-11-04 and 2026-11-2x lists with every clone's HEAD pinned to the commits in [0.3.0](#2026-11-08-030-release-checks) and [2026-11-02](#2026-11-02-merge-validation-rerun).

### Benchmark

`RelationshipBenchmarkTest` on `relationships-corpus-full.txt` with `no-new-wrong-pairs` against the checked-in baseline: **583 cases**, precision **1.000**, recall **0.943**, 312 reported pairs of 331 labelled, wrong share 0.000. High-confidence held-out precision is **1.000 for every kind and language**, including Python (held-out recall 0.891, tuning recall 0.984; Python overall precision 1.000, recall 0.898). The baseline's `wrongPairs` is empty and there are **0 forced pairs**, so the `no-new-wrong-pairs` gate **passes**. Reference evidence: `GROUPED=25`, `NOT_GROUPED=552`, `NONE=6`, usage median 0 ms / p95 4 ms / slowest 69 ms of the 1000 ms budget.

### Two-sided corpus

`CorpusValidationTest` with every clone's HEAD pinned, compared with the [0.3.0 run](#2026-11-08-030-release-checks):

- Java and Kotlin list: **5128 files** from 240 commits; 5127 `ANALYZED` and 1 `TOO_LARGE`, no `hidden` or `empty` flag. 136 flagged: 3 extraction, 3 extraction-near-miss, 99 noisy, 7 rename, 24 rename-candidate, 1 same-name, 1 slow (a generated HTML file, 1761 ms, under the 5000 ms limit), 1 status (`docs/api/scripts/pages.json`, `TOO_LARGE`) and 1 uncertain. The file count is larger than 0.3.0's because the harness now also walks JSON, YAML, Groovy, shell, Python, Rust, properties, TOML, Markdown, XML and HTML files, not only Java, Kotlin and Scala. The Java/Kotlin/Scala flags are the reviewed set from 0.3.0; no new wrong link or hidden change was found.
- Scala list: **507 files** from 120 commits; 33 flagged, of the same reviewed kinds as 0.3.0, with no new wrong link or hidden change.

### Merge validation

`CorpusValidationTest` in merge mode on the 2026-11-02 list with the same pinned HEADs: **275 files from 121 merge commits**, 2 files missing from a parent or the base, no skipped merge commit. Flags: 47 `both-sides-clean`, 12 `conflict-one-side`, 6 `status`; coverage Java 50, Kotlin 67, Scala 2 117, Scala 3 41, matching 0.3.0. There is **no `join-mismatch`** and no thrown comparison. The report says `not ready` only because the flagged files require review, as in 0.3.0. Median merge comparison 31 ms against 26 ms for one base-side comparison, within the twice-the-side limit.

### Limits

`LimitsBenchmarkTest` on the six 0.3.0 large files with the reference pass on: every comparison `ANALYZED` or the known Scala 3 `PARTIAL`; median 61–75 ms, slowest **221 ms** against the 5000 ms analysis limit; the reference pass is 0–4 ms and never times out. R7 holds.

### Build and Plugin Verifier

- `./gradlew clean buildPlugin check` **passed** (rerun on 2026-11-19, engine 24).
- `./gradlew verifyPlugin` (all families) **passed**: Compatible on all six IDEs above. IC/IU report 50 experimental API usages, PyCharm 25/49 and RustRover 49, with no internal or deprecated usage; all are the reviewed optional-plugin PSI and platform usages in [PLATFORM-API.md](PLATFORM-API.md).
- `./gradlew checkPlatformApiInventory` **passed**.
- `./gradlew verifyPluginProjectConfiguration` **passed**; `./gradlew verifyPluginStructure` **passed**.

### Wrong relationships (R10)

The first full run reported 9 wrong pairs in the Python cases: 2 `forced` in `ambiguous-rename-group-1` (`alpha→gamma`, `beta→delta`) and 7 label errors — `ambiguous-rename-group-2/3` named the wrong class and methods, and `extraction-1/2` and `method-rename-1` omitted the signatures that the Python provider reports. The 7 label errors were corrected on the release branch, and they were the only held-out wrong pairs: the forced pairs were in tuning-split cases. The real forced pairs are gone now: the engine fix in `fix/python-ambiguous-rename-pairing` (commit `8c5891a`, merged on 2026-11-19 as `28c47ed`) makes `DeclarationMatcher.bigrams()` skip empty-text tokens, so the Python duplicate-body groups take the same duplicate-body path the Java, Kotlin and Scala matchers already use, and the assignment leaves the equally-plausible candidates unpaired. The 2026-11-19 rerun has **0 wrong pairs and 0 forced pairs**, so the `no-new-wrong-pairs` gate passes. `PythonAmbiguousGroupTest` (`io.github.agadek.smartdiff.engine.declarations.psi`) now covers the three cases.

### Manual checks

The physical checks on **IC 2025.1.3** and **IU 2026.3** — one rename with usages, one extraction and one inlining in each language, in both outline views, plus the 0.3.0 Changes tree rows — are **pending, maintainer**. No manual result is claimed here.

## 2026-11-17: summaries in the Git log and pull requests

[changes-tree/07](specs/changes-tree/07-review-tree-summaries.md) adds summaries to the review trees through the tree's `model` property ([ADR 0013](adr/0013-review-tree-summaries-through-the-tree-model-property.md)). `ReviewTreeSummaryTest`, `ReviewTreeRevisionsTest`, `SummaryScopeTest`, `ReviewTreeOpenTest`, `ChangesSummarySettingsListenerTest` and `OptionalDescriptorTest` cover the behaviour automatically, and Plugin Verifier checks the optional descriptors on IntelliJ IDEA, PyCharm and RustRover. **Manual checks: outstanding.** On IntelliJ IDEA Community 2025.1 and the latest release, with a commit and a pull request or merge request that change a Java and a Kotlin file:

| Tree | Check |
| --- | --- |
| Git log commit details | Select the commit: each file shows its summary within a second or two; expand a file to its declaration rows; double-click a row to open the diff with it selected in the outline; hide a change type in the Changes tree's filter and confirm the counts and rows follow; select another commit and back, and the summaries show at once. Repeat with two commits selected and with a merge commit under "Show changes to parents". |
| GitHub pull request changes | Open the pull request in the Pull Requests tool window: the summaries, expanding the rows, opening a row (the pull request's diff opens with the declaration selected) and the filter. |
| GitLab merge request changes | The same in the Merge Requests tool window. |

## 2026-11-16: moved lines in unsupported files

[engines/04](specs/engines/04-moved-lines.md) compares two-sided diffs of files no engine supports by lines. `LineEngineTest`, the golden fixtures in `src/test/testData/lines/` and `OutlineControllerLineTest` cover the behaviour automatically. **Manual check: outstanding.** Open a plain-text diff with a moved paragraph in IntelliJ IDEA Community 2025.1: confirm the outline lists the paragraph as `lines A–B → C–D`, that selecting it frames both sides and puts moved-code markers in both editors, that the summary ends with `· lines`, and that turning *Show moved lines in files without an engine* off and applying the settings hides the outline again on the next diff. Confirm a language that has an engine still uses that engine.

## 2026-11-16: moved-code markers manual check

[outline/13](specs/outline/13-moved-code-markers.md) adds a gutter icon and a thin scrollbar mark for each moved declaration on both sides. `MovedCodeMarkersTest`, the outline/13 rows of `OutlineIntegrationTest` and the settings-page row of `SmartDiffSettingsTest` cover the behaviour automatically. **Manual check: outstanding.** Open a reordered Java file and a reordered Kotlin file in IntelliJ IDEA Community 2025.1 and the latest release: confirm the icons sit in the gutter on both sides in light and dark themes, the scrollbar marks are visible beside the diff's own change marks, the tooltip reads `<declaration>: Moved from line N` on the new side and `<declaration>: Moved to line N` on the old side with N counted from 1, and a click selects the declaration's row and frames both positions. Repeat with the outline minimized, with moved changes hidden by the change type filter and by the relationship kind filter, and with *Mark moved code in the editors* off.

## 2026-11-16: Kotlin and Scala formatting-only line breaks

[declarations/07](specs/declarations/07-kotlin-scala-formatting.md) was measured with the full relationship corpus,
before and after the change, with `./gradlew test --tests '*RelationshipBenchmarkTest*'
-Psmartdiff.relationships.corpus=src/test/testData/relationships-corpus-full.txt
-Psmartdiff.relationships.baseline=src/test/testData/relationships-baseline/report.json`. The corpus lists and local
clone revisions were the same in both runs.

**Formatting-only accuracy** (labelled formatting-only cases reported as formatting-only) was **1.000 in every
language — Java, Kotlin, Scala 2, Scala 3 and Python — both before and after**. No case labelled formatting-only fell
to changed, and no language's recall fell: overall recall 0.9329 → 0.9335, with Kotlin 0.9516 → 0.9524, Scala 2
0.9545 → 0.9552, Scala 3 1.000 → 1.000, Java 0.9136 → 0.9136 and Python 0.8475 → 0.8475.

**CHANGED-labelled cases becoming FORMATTING_ONLY (R12):** one, the Kotlin real-commit case
`Exposed-a9e6456-DateColumnType/formatterForDateTimeString`. Its only edit wraps a single argument across lines of a
call (`f(arg)` → `f(\n    arg\n)`), which R1 to R3 now classify as formatting-only; the remaining changes in that file
are still changed. Its label was updated to `FORMATTING_ONLY` with that reason recorded in the label. After that
update the benchmark has no CHANGED-labelled case reported as formatting-only.

The `no-new-wrong-pairs` gate against the checked-in 2026-11-02 baseline fails identically before and after this
change (the same nine pairs, from matcher changes made since the baseline), so no new wrong pair is introduced here.
The full report is in `build/reports/smartdiff-relationships/` of the after run.

## 2026-11-15: Rust R2 merge fixtures, benchmark cases and corpus validation

[Rust](specs/languages/05-rust.md) R15 to R17 are implemented: extraction detection, inlining detection, rename
candidates and kind changes work for Rust; merge fixtures and relationship benchmark cases with `corpus: rust` are added;
and `CorpusValidationTest` and the benchmark's real-commit lines accept `.rs` files (the corpus validation run below used
`RustCorpusValidationTest` in the `:rust` test task, where the Rust plugin is present). The engine is
`smartdiff.declarations` 16 (unchanged).

**Relationship benchmark.** Six Rust relationship cases were added (`extraction`, `inlining`, `rename-candidate`,
`kind-change`, `move-in-file`, `impl-trait-change`) in `src/test/testData/rust/relationships/`, listed in
`src/test/testData/relationships-corpus-rust.txt` and run by `RustRelationshipBenchmarkTest` in the `:rust` test task,
giving the benchmark a `rust` row from a run where the Rust plugin is present. Rust has benchmark cases but is not held
to the case matrix or the real-commit minimum. `RustRelationshipBenchmarkTest` passed with the `no-new-wrong-pairs` gate:
6 cases, tp=6, fp=0, fn=0, precision=1.000, recall=1.000.

**Corpus validation.** `RustCorpusValidationTest` ran on 30 recent non-merge commits touching `.rs` files in each of two
open-source Rust projects of different styles, cloned shallowly outside the repository: `ripgrep` and `serde`. The run
covered 119 modified `.rs` files from 58 commits (not every listed commit modified `.rs` files in that range). 114 files
were `ANALYZED`, 5 were `PARTIAL`, 0 fell back, and 0 had `hidden` or `empty` flags. The 5 `PARTIAL` files were in
`serde` (`serde_derive` bound and attribute internals) and were flagged as status-only. No machine-specific paths were
recorded.

## 2026-11-13: extraction sources with scattered kept tokens

[Extraction detection](specs/declarations/05-extraction-detection.md) R17 is implemented: an old token that the source
alignment keeps counts as kept only in a run of at least `MIN_TILE` tokens aligned to consecutive new tokens, so the call
that replaces extracted code no longer keeps a source from linking ([EXTRACTION-DETECTION.md §4.3](EXTRACTION-DETECTION.md#43-removed-code-of-a-source)).
Inlining detection is unchanged. The engine is `smartdiff.declarations` 11.

**Benchmark.** `RelationshipBenchmarkTest` ran the full 448-case corpus (328 checked-in cases and 120 real commits) with
the `no-new-wrong-pairs` gate against the checked-in baseline, on IDE `251.26927.53` with Scala plugin `2025.1.32`,
corpus revision `31c1fadeafa2`. Engine 10 was run first on the same corpus for comparison.

| Run | Precision | Recall | Tuning recall | Held-out recall | Found of 269 |
| --- | --- | --- | --- | --- | --- |
| Engine 10 | 1.000 | 0.888 | 0.945 | 0.821 | 239 |
| Engine 11 | 1.000 | 0.952 | 1.000 | 0.894 | 256 |

The gate **passed**, with no wrong, forced or unlabelled pair, and no case is newly missed. The 17 new pairs are all
labelled extractions: `first → doubled` in `extraction-many-sources-1` to `-3` in all four corpora (12), commons-lang
`4161d60` `CharSetUtils.isEmpty` from `containsAny`, `count`, `delete` and `squeeze` (4), and commons-lang `e8bafeb`
`FastDateParser.checkLength` from `parse` (1). Extraction recall is now 0.824 in Java, 0.938 in Kotlin and 1.000 in
Scala 2 and Scala 3. Usage precision and recall are unchanged (66 matched, 1 missed).

The 13 relationships still missed, all held-out real commits:

- **Extractions of small predicates (7):** commons-lang `e66ad3d` `CharRange.isStartMin` and `isEndMax` (6 links) and
  Exposed `deb65b9` `H2.isH2Oracle`.
- **Renames (3):** moshi `5a46cd6` `skipTo → skipToEndOfBlockComment`, okhttp `7ef4fb4`
  `httpWithExcessiveHeaders → httpWithExcessiveStatusLine` (the old name is matched with itself), Exposed `865749f`
  `LOW_RAITING_THRESHOLD → LOW_RATING_THRESHOLD` (also the one missed usage).
- **Moves (3):** cats `9bd7dce` `parReplicateA`, cats `e74b301` `ApplyOps` and `IfApplyOps`; they are matched, but the
  move is not reported.

**Two-sided corpus.** `CorpusValidationTest` ran the [2026-11-04 two-sided list](#2026-11-04-two-sided-corpus-rerun),
rebuilt with every clone at its recorded pin, on engine 10 and engine 11. Both have 1970 files from 386 commits, 1968
`ANALYZED` and 2 `PARTIAL`, no fallback, and no `hidden` or `empty` flag. Engine 11 flags 127 files against 126; every
other flag count is the same. Two files gain a link, both right:

- **okhttp `bab5c3b2e2` `ConnectPlan.kt`: right.** `nextCompatibleConnectionSpec(List<ConnectionSpec>,SSLSocket)` is
  linked to `nextConnectionSpec`: the old body's loop over the connection specs is the new private helper, and
  `nextConnectionSpec` was rewritten to recover from an `SSLException`.
- **zio `da2aab5c5c` `Annotations.scala`: right.** The former near miss `make ← live` (covered 0.85, removed 0.64) is
  now linked: `live` built `Test(Ref.unsafe.make(TestAnnotationMap.empty))` inline, and the new `unsafe.make()` holds
  that code while `live` calls it.

The near misses keep their links unchanged; the removed share of five near misses rises to 1.00 (Exposed
`EntityCache.kt`, guava `Maps.java` in both copies, moshi `-MoshiKotlinTypesExtensions.kt`, zio `test/package.scala`),
and moshi `bf16751535` `AdapterGenerator.kt` gains the near miss `generateToJson ← generateToJsonFun` (covered 0.57),
below `MIN_SHARE`.

**Checks.** `./gradlew clean buildPlugin check` passes (784 tests). `./gradlew verifyPlugin` is compatible on
`IC-251.26927.53` and `IU-263.7307.200`, with the same four experimental API usages as before and no internal or
deprecated usage.

## 2026-11-09: Changes tree manual checks on IC 2025.1.3 and IU 2026.3 (#108, #110, #111)

This run checked #108, #110 and #111 in running IDEs on `origin/main` at `fa9016e`, plugin version 0.2.0. It
confirms #108 with a physical double-click and leaves #110 and #111 open for the rows listed below.

**Builds and setup.** IntelliJ IDEA Community 2025.1.3 (`IC-251.26927.53`) ran through `./gradlew runIde` with the
sandbox plugin. IntelliJ IDEA Ultimate 2026.3 (`IU-263.7307.200`) ran from the cached `idea-2026.3-aarch64`
distribution as a copied `.app` with isolated `idea.config.path`, `idea.system.path`, `idea.plugins.path` and
`idea.log.path`; the plugin was copied from the IC sandbox. The Git fixture had a modified `Cart.java` (changed class
header, changed `total()` and added `isEmpty()`), a changed `Filter.java` (changed `parse()`, added `count()`), a staged
`Order.java`, an intent-to-add `Added.java`, a deleted `Old.java`, a modified plain `notes.txt`, a `Large.java` over the
1 MiB analysis limit, and a 1200-method `Slow.java`.

**Input.** macOS Accessibility was granted to a small CGEvent helper for this run. Every click, double-click, Enter and
arrow key recorded below is real OS input. A temporary startup probe in the built plugin, removed before this change
was committed, only read the live tree, opened files or set the preview/filter settings, and rendered the screenshots;
it did not perform the tested double-clicks, Enter presses or caret moves. The IDE was brought to the front and the
tree had focus (`STATE frame active=true focus=LocalChangesListView`) where a check needs focus.

### #108: physical declaration double-click on 2026.3

On IU-263.7307.200 in **Local Changes** (the Commit tool window with its commit UI off; the screenshot has no commit
message field), with `Cart.java` expanded, a physical double-click on the `method total()` row opened the file's `Diff`
tab. The outline selected `method total()  changed`, as the screenshot shows, and `idea.log` has no
`Cannot call the platform's Changes diff action` warning, so the platform `ShowDiffAction` path ran rather than the
fallback. The 2025.1 control produced the same outline selection. The probe was not used for the double-click and its
request line is not cited here. Screenshot:
[docs/screenshots/changes-tree-manual-2026-11-09/108-iu-2026.3-local-declaration-diff.png](screenshots/changes-tree-manual-2026-11-09/108-iu-2026.3-local-declaration-diff.png).
**#108 is verified** and can close.

### #111: summarized and plain file rows

The summarized `Cart.java` row and the plain `notes.txt` row were compared in the Commit tool window and in Local
Changes, with the preview setting on and off. All actions were physical.

| Check | Result |
| --- | --- |
| B1 / R17, double-click, preview on | Summarized and plain rows both opened `TabPreviewDiffVirtualFile` in Local Changes and in Commit. Pass. |
| B1 / R17, double-click, preview off | Summarized and plain rows both opened a plain source editor (`Cart.java`, `notes.txt`). Pass. |
| B2 / R18, Enter, preview on | Summarized and plain rows both opened `TabPreviewDiffVirtualFile`. Pass. |
| B2 / R18, Enter, preview off | Summarized and plain rows both opened their source editor. Pass. |
| B4 / R20, Right and Left | A physical Right expanded the summarized row and Left collapsed it. Pass. |
| B5, declaration rows | Partial. A physical double-click and a physical Enter on `method total()` each opened the `Diff` tab with that outline row selected (R9 and R14). The R16 fallback was not triggered, and directory and changelist rows were not re-driven. |
| B3 / R19, single click | **Inconclusive, not a SMART Diff regression.** With the window active, the tree focused and `ChangesView.SingleClickPreview` selected, a physical single click opened no preview for `notes.txt` or `Cart.java`; the plain row fails too. Both `show.diff.preview.as.editor.tab.with.single.click=true` and `LOCAL_CHANGES_DETAILS_PREVIEW_SHOWN=true`, the splitter/editor-tab distinction, and a SMART Diff-off control were not tested. Screenshot: [docs/screenshots/changes-tree-manual-2026-11-09/111-ic-2025.1-single-click-no-preview.png](screenshots/changes-tree-manual-2026-11-09/111-ic-2025.1-single-click-no-preview.png). |

B3/R19 is a preview-setting/platform behavior question, not a SMART Diff failure. **#111 stays open** for R16 (the
fallback when the declaration diff cannot open) and the directory/changelist rows; R9 (Enter) and R14 (double-click)
passed. The preview leg is listed as inconclusive.

### #110: caret follow

The fixture and the physical caret moves below covered the rows that could be reached without a merge window or a
Local Changes splitter preview. The tree used Local Changes on IC-2025.1.3.

| Requirement | Result |
| --- | --- |
| R1 | Pass. A physical arrow in `total()`, in the changed class header and in added `isEmpty()` expanded `Cart.java` and selected the innermost changed row; a plain editor and a two-sided diff were both used. |
| R2 | Pass. A caret in `package demo;`, outside every changed declaration, selected the file row. A caret in unchanged `subtotal()` correctly selects the changed class row because the class declaration contains it. |
| R3 | Partial. Physical clicks in the new and old editors of the two-sided `Cart.java` diff selected `method total()` for their own side. The preview leg (editor tab and Local Changes splitter) was not verified; the B3 single-click result is inconclusive. Three-sided diffs and merge windows are out of scope: the mapping returns without touching the tree. |
| R4 | Pass. With the follow setting off a physical arrow left the tree unchanged; with it on the next arrow followed. Toggling did not clear the summaries or rebuild away the rows. |
| R5 | Partial. After following, the focus owner stayed `EditorComponentImpl`; commit inclusion was not measured in this run. |
| R6 | Partial. 30 physical Right keys produced 2 follow runs, not 30, so typing is debounced. A click race was repeated 6 times and the clicked row stayed selected after the last one; each run was not measured separately. |
| R7 | Not verified. No reliable stale/intermediate pending window was captured by the physical edit-and-move sequence. |
| R8 | Partial. Added `Added.java`, deleted `Old.java`, unsupported `notes.txt` and too-large `Large.java` each selected only the file row. The 500-file limit was not run. |
| R9 | Pass by verifier: `verifyPlugin` is compatible on both builds. The local Scala-resolving run reports the 4 existing experimental usages; the CI artifact reports 3. No deprecated usage. |
| R10 | Pass. With `CHANGED` hidden and the caret in `parse()`, the tree selected the shown `class Filter` container; with Declarations off it selected the file row. |
| R11 | Not verified. The pending-summary retry path was not driven with a caret event from the Local Changes splitter or from an unfocused editor; `ChangesCaretFollowTest` covers both automatically. |

**#110 stays open** for R3's preview leg (editor tab and Local Changes splitter), R5 commit inclusion, R6 per-run
timing and click-race measurement, R7's stale/pending summary row, R8's 500-file limit and R11. R12 is covered
automatically by `ChangesCaretFollowTest` and is not a manual row.

### Verification

- `./gradlew clean buildPlugin check` — passed.
- `./gradlew verifyPlugin` — Compatible on both `IC-251.26927.53` and `IU-263.7307.200`. The local run with the
  Scala plugin resolved reports 4 experimental API usages; the CI verifier artifact reports 3, and there is no
  deprecated usage in either.
- The temporary probe and its descriptor changes were removed before the final build; no product code changed in this
  run.
## 2026-11-10: 0.3.0 #112 M7 and M9 on IU 2026.3 (`f912d8c`)

Physical Changes-tree checks on IntelliJ IDEA Ultimate 2026.3 with the release build, `.manual/fixture-multilang` and
the same `.manual/iu-isolated.properties` paths.

- **M7, pass.** All five types in the tree's View Options → Hide Change Types were set to hidden. `OnlyChanged.java` stayed
  in the tree with 16 rows, had no expandable rows (Right moved to the next row and left the row count at 16), and its
  summary read **`1 changed · all hidden`**. Space changed its suffix from `not checked` to **`checked`**, so it stayed
  included. Structural Summary had been off from the M8 run; it was turned on to make the summary visible.
- **M9, pass.** `Cart.java` and its `class Cart` row were expanded; `method total()  changed` was visible and the tree
  had 21 rows. With the tree focused, typing `method total` put that text in the speed-search field and selected
  **`method total()  changed`**. Hiding Changed reduced the tree to 18 rows and removed the row; typing `method total`
  again left the nearest shown row **`method label → name()  rename candidate`** selected, not the hidden declaration.

No product code was changed.

## 2026-11-10: 0.3.0 section B merge rows on IU 2026.3 (`f912d8c`)

Physical merge-window checks on IU 2026.3 with the unresolved `.manual/fixture-multilang` merge (Java `Merge.java`,
Scala 2 `Merge2.scala`, Scala 3 `Merge3.scala`).

- **Java panes and groups, pass.** The merge window showed `Changes from main`, `Result` and `Changes from side`. The
  grouped outline had `Changed on both sides` with `method value()` and
  `method both()  merged without conflict`, and `Changed in side only` with `method gone()  side: removed` and
  `method moveMe()  side: added`. The container-tree toggle switched to the class tree and back.
- **Java filter, pass.** With all types shown the outline had 6 rows. Hiding Changed left 3 rows (the side-only group
  only); after restoring Changed, hiding Removed left 5 rows; hiding Added as well left 4 rows. Restoring all returned
  6 rows.
- **Java three-pane navigation, partial.** Selecting `value()` put the result caret at offset 36 and Enter moved it to
  40; selecting `both()` put it at 137 and Enter moved it to 141. Clicking the left pane focused its editor (caret 128)
  and clicking the right pane moved focus there (caret 119), so all three panes are reachable. The left and right frames
  are painted state and are not exposed to the accessibility tree, so "frames on both sides" is not claimed.
- **Java result-edit following, partial.** Deleting the `value()` block from the editable result kept the 6 outline rows
  (the outline itself is computed once) and refreshed the note; selecting `value()` then showed exactly `not tracked`.
  Inserting a blank line before `both()` and selecting that row again moved its mapped result caret from 92 to 97, so the
  anchor follows the edit. The painted frame itself is not observable.
- **`not tracked`, pass.** In the Java result, deleting `value()` and selecting its row showed exactly `not tracked`.
  The same deletion in the Scala 2 `Merge2.scala` result also showed exactly `not tracked`. Deleting `gone()` instead
  showed `not tracked; Not present in the right pane`, because the side lacks `gone()` as well.
- **Scala 2 merge window, pass for the panes/groups.** `Merge2.scala` showed the same `Changes from main`/`Result`/
  `Changes from side` titles. The grouped outline had `Changed on both sides` (`function value()`, `function both()`;
  no merged tag because both sides changed the same declaration) and `Changed in side only` (`function gone()  side:
  removed`, `class MergeTarget2  side: changed`, `function moveMe()  side: added`). The container-tree layout showed
  `class Merge2` and `class MergeTarget2`.
- **Scala 3 merge window, pass for the panes/groups.** `Merge3.scala` showed the same three titles, with `Changed on
  both sides` (`value`, `both`; no merged tag) and `Changed in side only` (`gone` removed, `moveMe` added). The
  container-tree/grouped choice carried over from the Scala 2 window.
- **Moved declaration, inconclusive.** The fixture has no real base move: the only `moveMe()` row is `side: added`, and
  the base `moveMe()` stays in place. There is no moved declaration to select for frame alignment.

No product code was changed.

## 2026-11-10: 0.3.0 Scala 2/3 section A on IU 2026.3 (`f912d8c`)

**Plugin installation.** IU 2026.3's isolated plugin path had no Scala plugin. The Marketplace Scala build
**2026.3.26** (`scala-intellij-bin-2026.3.26.zip`, `since-build=263.6800`, `until-build=263.*`) was downloaded and
extracted as `.manual/0.3.0-iu-plugins/Scala`. After a restart with the same `.manual/iu-isolated.properties`, the log
records `Loaded custom plugins: ... Scala (org.intellij.scala, 2026.3.26)` and no current `smartdiff-scala.xml`
exclusion. `Cart2.scala` and `Cart3.scala` then opened with a structural outline.

- **Scala 2 outline, partial.** `Cart2.scala` showed 9 rows: `class Cart2`, `function total()  changed`,
  `function add(String)  changed`, `function label → name()  rename candidate`, `function price()  changed`,
  `function legacy()  removed`, `function isEmpty()  added`, `class CartHelper2  changed`, and
  `function compute(Int,Int)  moved, formatting-only`. `price()` is labelled changed rather than formatting-only, so the
  formatting-only recall remains partial.
- **Scala 2 filter, partial.** Hiding Changed left 6 rows (total, add and price disappeared); hiding Added left 8 rows
  (isEmpty disappeared); hiding Removed left 8 rows (legacy disappeared). Hiding Moved alone left 9 rows and hiding
  Formatting-only alone left 9 rows, because `compute` carries both types; hiding both left 8 rows and removed
  `compute` with its empty container. The rename candidate stayed in every case. The single-type Moved and
  Formatting-only cases are inconclusive, not passes.
- **Scala 2 selection/Enter, partial.** Selecting `function total()  changed` put both carets at offset 58; Enter moved
  the focused right caret to 60. The frame overlay could not be observed (screen capture is blocked), so framing is
  inconclusive.
- **Scala 2 Hide/Minimize, pass.** Hide left both editors at 478 px; the shortcut restored the outline at 540 px.
  Minimize left the 24x775 strip `Structural outline, minimised: 4 changed · 1 added · 1 removed · 1 moved · 1
  formatting-only · 1 rename candidate. ...` and both editors at 466 px.
- **Scala 3 outline, partial.** `Cart3.scala` showed 9 rows: `class Cart3`, `function total()  changed`,
  `function add(String)  changed`, `function label → name()  rename candidate`, `function price()  changed`,
  `function legacy()  removed`, `function isEmpty()  added`, `class CartHelper3`, and `function compute(Int,Int)
  moved`. There is no formatting-only row, consistent with the earlier Scala 3 record.
- **Scala 3 filter, pass for the provided rows.** Hiding Changed left 6 rows; Added left 8; Removed left 8; Moved left
  7 and removed `compute` plus its empty container; Formatting-only left 9 because there is no formatting-only row.
  The rename candidate stayed in every case.
- **Scala 3 selection/Enter, partial.** Selecting `function total()  changed` put both carets at offset 170; Enter
  moved the focused right caret to 172. Framing again could not be observed.
- **Scala 3 Hide/Minimize, pass.** Hide left both editors at 478 px; the shortcut restored the outline at 424 px.
  Minimize left the same 24x775 strip with the Scala 3 summary; opening `Cart2.scala` afterwards kept the 24 px strip
  and 466 px panes, and opening `Cart3.scala` again did the same. The minimized state and width are remembered.

No product code was changed.

## 2026-11-10: 0.3.0 section A outline rows (`f912d8c`)

Physical checks on IntelliJ IDEA Ultimate 2026.3 (`IU-263.7307.200`) with the release build and
`.manual/fixture-multilang`, using the diff editor's Structural Outline panel and its own Hide Change Types menu (not the
Changes tree View Options).

- **Java change-type filter, partial.** `Cart.java` opened with 9 outline rows. Hiding Changed left 7 rows;
  `method total()  changed` and `method add(String)  changed` disappeared, while `method compute(int,int)  moved,
  changed` and `method label → name()  rename candidate` stayed. Hiding Added left 8 rows and removed
  `method isEmpty()  added`; hiding Removed left 8 rows and removed `method legacy()  removed`; hiding
  Formatting-only left 8 rows and removed `Formatting-only (1)`. The rename candidate stayed in every case. Hiding Moved
  left 9 rows: the fixture has no moved-only Java row and `compute` is moved and changed, so it stayed while Changed
  was shown. The Moved disappearance is therefore **inconclusive**, not a pass. All types were restored afterwards.
- **Moved-declaration frame alignment, partial/inconclusive.** Selecting `method compute(int,int)  moved, changed` put
  both editor carets on the declaration (left 187, right 414). Scrolling five lines in the left pane moved both vertical
  scrollbars (left 38→229, right 91→141) and kept the outline row selected. The frame overlay itself could not be
  observed: macOS screen capture is blocked on this machine (it returns the desktop wallpaper) and the painted range is
  not exposed in the accessibility tree. Synchronized scrolling and selection passed; "frames stay aligned" is not
  claimed as a pass.
- **Kotlin selection/Enter, partial.** In `Cart.kt`, selecting `function total()  changed` moved both carets to offset
  60; Enter moved the focused right caret to 64. Selecting `function price()  changed` moved the left caret to 297 and
  the right to 237; Enter moved the right caret to 241. The declaration is navigated on both sides and the focused
  caret jumps; the frame overlay was not observable, so the framing half is inconclusive.
- **Scala 2 before the plugin install, inconclusive.** `Cart2.scala` showed no structural outline and the IU 2026.3
  log recorded `plugin org.intellij.scala is not resolved` and excluded `smartdiff-scala.xml`. Scala 2
  selection/Enter and Hide/Minimize were not run in that step; the later 2026-11-10 Scala 2/3 record installs Scala
  2026.3.26 and covers them.
- **Kotlin Hide/Minimize and remembered state, pass.** Hide removed the outline and left both editors at 478 px each.
  The `⌥⇧⌘O` shortcut restored it at 540 px. Minimize left the 24 px strip
  `Structural outline, minimised: 1 changed. Click or press Enter to restore.` and both editors at 466 px. Opening a new
  `OnlyChanged.java` diff showed the same 24 px minimized strip without a new comparison, so the minimized state and
  its width were remembered. A manual width resize was not driven; only the default 540/24 widths were observed.
- **Structural Outline toolbar/shortcut, partial.** Find Action listed `Structural Outline ⌥⇧⌘O`, and the physical
  shortcut hid and showed the panel on `Cart.java`. The action is registered first in `Diff.ViewerToolbar`
  (`plugin.xml` anchor `first`), but IU 2026.3's Commit diff exposed no diff-toolbar button in the accessibility tree and
  no overflow entry; only Find Action and the minimized strip were reachable. The runtime "first in the toolbar"
  placement is **inconclusive**, not a pass.

No product code was changed.

## 2026-11-09: 0.3.0 section A two-sided outline (`f912d8c`)

Physical two-sided outline check on IC 2025.1.3 (`IC-251.26927.53`) with SMART Diff 0.3.0 and the
`.manual/fixture-multilang` repository. The repository is in a real merge conflict; `notes.txt` is plain text.

| Language | Result |
| --- | --- |
| Java `Cart.java` | Outline opened with summary `2 changed · 1 added · 1 removed · 1 moved · 2 formatting-only · 1 rename candidate`. Rows: `class Cart`, `method total() changed`, `method add(String) changed`, `method label → name() rename candidate`, `method legacy() removed`, `method isEmpty() added`, `Formatting-only (1)`, `class CartHelper`, `method compute(int,int) moved, formatting-only`. No signature-changed, uncertain or unanalyzed row is provided by the fixture. Selecting a row and Enter moved the sniffed carets in both diff editors (old offset 142, new 84 for `method total()`). Hide removed the outline and left both editors; Minimize left the strip `Structural outline, minimised: 2 changed …`; clicking the strip restored the outline. Minimizing Cart and then opening Cart.kt showed the new diff already minimized, so the minimized state is remembered; the width was not measured. Opening the Hide Change Types menu showed Changed/Added/Removed/Moved/Formatting-only, but toggling them did not change the outline rows in this run; the filter row is **inconclusive**, not a pass. The moved-alignment row was not driven. The toolbar action is present but AX reports it in overflow, not visibly first; the `⌥⇧⌘O` shortcut did not toggle it in this run, so toolbar/shortcut is **inconclusive**. |
| Kotlin `Cart.kt` | Outline opened with summary `4 changed · 1 added · 1 removed · 1 moved · 1 formatting-only · 1 rename candidate`. Rows include `function total() changed`, `add(String) changed`, `label → name() rename candidate`, `price() changed`, `legacy() removed`, `isEmpty() added`, `compute(Int,Int) moved, formatting-only`. The intended formatting-only change to `price()` was labelled **changed**, not formatting-only, so the row is partial. The benchmark's formatting-only recall is below 1, so this is not claimed as a pass. No signature/uncertain/unanalyzed rows. Framing, filter and toolbar rows were not driven. |
| Scala 2 `Cart2.scala` | Same shape and labels as Kotlin: summary `4 changed · 1 added · 1 removed · 1 moved · 1 formatting-only · 1 rename candidate`; `price()` is changed rather than formatting-only, so partial. The benchmark's formatting-only recall is below 1. The file parses without a parse-error row. |
| Scala 3 `Cart3.scala` | The Scala 3 enum/`given`/indentation file parsed without a parse-error row. Summary `3 changed · 1 added · 1 removed · 1 moved · 1 rename candidate`; `price()` is changed and `compute` is moved without the formatting-only tag, so the Scala 3 row is **partial**; no formatting-only row is present. |
| `notes.txt` | Double-click opened the native diff and no structural outline. No engine-reason strip was shown; plain text is left alone by the plugin's design, so this row is partial rather than a pass for the "reason" part. |

**Not run / inconclusive for section A (2026-11-09; superseded for Java/Kotlin by the 2026-11-10 record):** per-language selection framing/Enter on Kotlin/Scala, moved-frame alignment, the change-type filter, Hide/Minimize on Kotlin/Scala, the width persistence, and the shortcut/toolbar-order check. Section B was not run. No product code was changed.

## 2026-11-09: 0.3.0 section B merge outline (`f912d8c`)

Physical merge-window check on IC 2025.1.3 with the extended `.manual/fixture-multilang` merge: `main` and `side`
conflict in Java, Kotlin, Scala 2 and Scala 3 merge files; `Merge.java` also has `both()` changed on both sides without
a conflict, `gone()` removed on the side, and `moveMe()` moved to `MergeTarget` on the side.

- **Java `Merge.java`:** the merge window title was `Merge Revisions for …/Merge.java`; the pane titles were
  `Changes from main`, `Result` and `Changes from side`. The outline groups were `Changed on both sides` and
  `Changed in side only`. `method both()` carried `main: changed side: changed merged without conflict`; `value()`
  carried the conflict. Selecting `method gone()  side: removed` showed the result-pane note **`Not present in the right pane`**, not
  `not tracked`; the requested label is **partial/failed** on this evidence. The row label stayed `side: removed`. `moveMe()` was
  `side: added`, not a moved row, so the moved-frame check is **inconclusive** and scrolling was not meaningful.
  Selecting `both()` left the row label `merged without conflict` and an empty result-pane note. Three-pane navigation,
  the change-type filter and result-edit following were not driven. **Partial.**
- **Kotlin `Merge.kt`:** the same three pane titles and side groups; `both()` was changed on both sides but without the
  `merged without conflict` tag, because the conflict hunk covered it. `gone()` was side removed, `MergeTargetK` side
  changed and `moveMe()` side added. **Partial.**
- **Scala 2 and Scala 3:** merge windows were not opened in this run. The files are in the conflict state for a later
  check. **Not run.**

**Section B remaining after the 2026-11-10 record:** result-frame following, three-pane frame navigation and the moved
declaration/frame alignment; `not tracked`, the filter, the container-tree toggle, the Java/Scala 2/Scala 3 pane titles
and groups, and the Scala 2/3 merge windows are covered there. No product code was changed.

## 2026-11-10: 0.3.0 M8 and IU #111 (`f912d8c`)

Physical checks on IntelliJ IDEA Ultimate 2026.3 (`IU-263.7307.200`) with the release build, `.manual/fixture-multilang`
and the isolated paths in `.manual/iu-isolated.properties`.

- **M8, pass on IU 2026.3; the IC 2025.1 restart/settings comparison remains partial.** In the Commit tool window,
  Structural Summary was turned **off**, Declarations **on**, and Changed hidden
  in the tree's Hide Change Types submenu. Opening the `Cart.java` diff still showed `method total()  changed` and
  `method add(String)  changed` in the structural outline (9 rows), and Moved was then hidden in the outline's own Hide
  Change Types submenu. The tree rebuilt with 22 rows and still hid the changed declarations. Settings | Tools |
  SMART Diff showed Show structural summary **0**, Show declarations **1**, Hide from the outline Moved **1** and Hide
  from the Changes tree Changed **1**.
- **M8 restart.** IU was quit with the isolated paths and restarted with the same `IDEA_PROPERTIES` and project. The tree
  reopened with 16 rows; `Cart.java` and `class Cart` expanded to 22 rows and the changed declarations were still
  absent. View Options showed Structural Summary **not checked**, Declarations **checked** and Changed **checked**.
  Settings still showed the same four values. The `Cart.java` outline reopened with the same 9 rows, the changed rows
  visible, and Moved still checked. The tree filter did not change the outline filter, and hiding Moved in the outline
  did not change the tree rows.
- **#111 declaration rows, pass.** With Changed shown, `method total()  changed` was selected in the tree. Enter opened
  the `Cart.java` diff and selected `method total()  changed` in the structural outline. With all editor tabs closed, a
  physical double-click on the same row opened the diff the same way and selected the same row. Both were driven with
  the real key and mouse paths.
- **#111 changelist and directory rows, pass.** The `Changes` changelist row collapsed from 24 to 2 rows with Left and
  expanded from 2 to 12 rows with Right. With Directory grouping on, the `src/main  7 files` directory row expanded
  from 7 to 10 rows with Right and collapsed back to 7 with Left.

No product code was changed.

## 2026-11-09: 0.3.0 #112 M7, M8, M9 (`f912d8c`)

Physical tree checks on IC 2025.1.3 with `.manual/fixture-multilang`.

- **M7, pass for the all-hidden file.** The tree View Options menu's Hide Change Types submenu was opened and Changed,
  Added, Removed, Moved and Formatting-only were hidden one by one. `OnlyChanged.java` stayed in the tree, had no
  declaration rows, and its summary ended **`· all hidden`** (`1 changed · all hidden`). The row was then checked
  (Space) while still all hidden, and it reported **`checked`**, so it stayed included in the commit list.
  `Cart.java` cannot become all hidden because its rename-candidate row is never hidden; that is the correct exception.
- **M8, inconclusive.** The tree filter and both toggles were not set on IU 2026.3 with real input, and the IU restart
  with the isolated paths was not run in this step. The IC settings were changed, but only the IC session was observed.
- **M9, pass with the declaration visibly expanded.** `Cart.java` and its `class Cart` row were explicitly expanded;
  the tree showed 32 rows and `method total()  changed` was visible. With the tree focused, typing `method total` moved
  the selection from `Cart.java` to `method total()  changed`. After hiding the Changed type, `method total()` was
  absent and the tree had 30 rows; typing `method total` again left the selection on the nearest shown row
  (`method label → name()  rename candidate`) and did not select the hidden row. The earlier failures were with the
  class row collapsed, so the declaration row was not on screen.

No product code was changed.

## 2026-11-09: 0.3.0 #112 M6 and M8 (`f912d8c`)

Physical checks on IC 2025.1.3 with `.manual/fixture-multilang`.

- **M6, partial.** `Cart.java` was extended in the working tree with a moved-and-changed `compute` method and a
  `total()` return-type change. With the Changed type hidden, `method compute(int,int)  moved, changed` stayed and the
  changed rows disappeared. The return-type change was labelled `changed`, not `signature changed`, so the
  signature-change case is **inconclusive** (the fixture did not produce that label). Hiding Moved at the same time did
  not remove `compute` in this run; the menu toggle did not visibly apply, so the "hide both" case is **inconclusive**.
  The uncertain/unanalyzed never-hidden case and the hidden-container-with-shown-children case were not produced.
- **M8, inconclusive.** IU 2026.3 was not driven with non-default tree filter/toggles and restarted with the same
  isolated paths, and the Settings | Tools | SMART Diff comparison was not done.

No product code was changed.

## 2026-11-09: 0.3.0 release-head manual check (`f912d8c`)

This was the physical check on the exact release head `f912d8c` (`pluginVersion=0.3.0`, including #137 and #142). R7
passes after correcting the caret placement in the test; the remaining rows are listed below and still block the tag.
No tag or publication was made.

**Build and setup.** `./gradlew clean buildPlugin check` passed; `./gradlew verifyPlugin` is Compatible on
`IC-251.26927.53` and `IU-263.7307.200` (4 experimental usages in the local Scala-resolving run, 3 in the CI artifact,
no deprecated usage). IC 2025.1.3 ran through `./gradlew runIde` with SMART Diff 0.3.0 and Scala 2025.1.32. The physical
input used the macOS Accessibility `clickhelper`; a temporary external AX reader reported the live tree selection,
row labels and inclusion states, because Screen Recording is not granted on this machine. IU 2026.3 was not used for the
R7/R1/R2/R4/R6/R10 part; it was used for the R8 500-file limit and the splitter attempt.

### R7: passes on the release head

Starting from `Cart.java` with `method total()` selected, the caret was put in `total()`, the method was edited and
saved, then the caret was moved with **Go to Line 27** into `return items.isEmpty();` (offset **540**). An AX watcher
recorded:

```text
0.000  method total()  changed
~0.67  (no selection, tree rebuilding)
0.886  Cart.java  src/main/java/demo          (plain pending file row)
1.091  (no selection, tree rebuilding)
1.293  then the new summary: method isEmpty() added
```

The instrumented retry showed the summary ranges `method total() new=[365,506)` and `method isEmpty() new=[512,576)`.
At offset 540 `innermost` returned `class Cart / method isEmpty()`, `findDeclaration` found that row, and the final
selection was `method isEmpty()  added`. The same check on the 1200-method `Slow.java` at offset 153 selected
`method m2()  changed`.

The first attempt moved the caret with four Down presses and ended at offset **577**, one character past
`isEmpty()`'s range `[512,576)`. Selecting `class Cart` there was correct; it was a test-placement error, not an R7
failure. The retry sequence was: `Stale` kept the old row, the model rebuild selected the plain pending file row, the
timer restarted after the model property change, and the new summary selected the method under the caret.

### Other physical rows

| Row | Result |
| --- | --- |
| R1 | Pass. Caret in `total()`, the class header and added `isEmpty()` selected the innermost changed row and expanded the file. |
| R2 | Pass. A caret in `package demo;` selected the file row. |
| R3, two-sided | Pass. Physical clicks on the old and new editors selected `method total()` for their own side. |
| R3, editor-tab preview | Pass. A caret moved in the `Commit: Cart.java` preview kept `Cart.java` selected and the preview open. |
| R3, splitter preview | **Inconclusive.** Retried on IC 2025.1 with `show.diff.preview.as.editor.tab.with.single.click=false`, `LOCAL_CHANGES_DETAILS_PREVIEW_SHOWN=true` and a restart. The Commit tool window still showed its commit message; the `Show Local Changes` action did not switch the content, a single click produced no preview, and no splitter appeared inside the tool window. The IU retry with this combination was not run. |
| R4 | Pass. Follow off left the tree unchanged; follow on followed the next caret move. |
| R5 | **Partial.** With the editor-tab preview off, a caret move to the file row opened no preview and the editor kept focus. With it on, the platform's `Commit: Cart.java` preview followed the file row and focus moved to that preview tab. Every file row stayed `not checked`, and the header stayed `7 files`. This UI has no commit-count label, so the commit contents/count were not fully measured; preview-off inclusion was not separately re-driven. |
| R6 | Pass. 30 physical Right keys produced 2 selection updates, the last 1.041 s after the burst, not 30 follows. The click race was repeated 6 times and the clicked `notes.txt` row stayed selected each time. |
| R7 | Pass with the corrected caret offset (above). |
| R8 | Pass. Added `Added.java`, unsupported `notes.txt`, too-large `Large.java` and the old side of deleted `Old.java` all selected only their file row. In a 505-file project, `File0053.java` (one of the rows after the 500 summarised files) selected only its file row; `File0505.java` was still inside the first 500 and keeps its summary. |
| R10 | Pass. Hiding `CHANGED` selected the shown `class Filter`; Declarations off selected the file row. |
| R11 | **Inconclusive.** The splitter preview could not be produced with the editor-tab-off/Local-Changes-on combination, and no stale-summary window was captured with the editor-tab preview. |

### #111 and #112 residuals

- **#111 double-click/Enter:** on IC 0.3.0 a physical double-click and Enter on `Cart.java` opened `Commit: Cart.java`, and on `notes.txt` opened `Commit: notes.txt`; the summarized and plain rows matched with the editor-tab preview on. On IU 2026.3 the same pairs matched with the editor-tab preview on (`Commit: Cart.java` / `Commit: notes.txt`) and off (plain `Cart.java` / `notes.txt`), and with Declarations off the open behavior still matched for both rows. The "no expand arrow with Declarations off" check was not confirmed: a Right press still changed the row count.
- **#144 / B3-R19, editor tab:** with `show.diff.preview.as.editor.tab.with.single.click=true` and
  `LOCAL_CHANGES_DETAILS_PREVIEW_SHOWN=true`, a physical single click opened `Commit: notes.txt` for a plain row and
  `Commit: Cart.java` for a summarized row. This is the editor-tab surface. The corrected editor-tab-off/Local-Changes-on
  combination did not produce a splitter, and a SMART Diff-off control was not run; the splitter half remains
  inconclusive.
- **Directory rows:** with directory grouping on, a physical Right expanded `fixture-main` and a physical double-click
  collapsed it on IC 2025.1; the `Changes` changelist row expanded and collapsed the same way. On IU 2026.3 the
  `Changes` changelist row and the `src/main` directory row both expanded and collapsed with physical Right/Left, and
  declaration-row Enter and double-click both opened the diff with `method total()  changed` selected; see the
  2026-11-10 record.
- **R16:** not driven; no real failing diff was set up.
- **#108:** not re-run on 0.3.0; the 2026-11-09 0.2.0 record remains the last physical result. The declaration action
  is unchanged by #137/#142, so the result is accepted for 0.3.0 rather than re-run on `f912d8c`.
- **#112 residual:** M7 and M9 pass on IC 2025.1 and IU 2026.3. M8 passes on IU 2026.3; the IC 2025.1
  restart/settings comparison is partial.
  M3's open behavior passed on IU with Declarations off, but the no-expand-arrow detail is partial; M6 is partial.
- **Release plan A/B:** partially run on the multi-language fixture. Java two-sided labels/filters/selection pass
  except the moved-only filter case; Kotlin/Scala 2/Scala 3 labels/filters/selection are partial; Java/Scala 2/Scala 3
  merge panes/groups pass. The
  frame-paint, toolbar, width and Kotlin merge-container-toggle rows are recorded as inconclusive in the 2026-11-10
  section.

**Tag blockers:** R3 splitter preview, R5 commit count/inclusion, R11 and #111 R16, #144 splitter and SMART-off
control, the remaining section A outline rows (moved-frame alignment, Kotlin/Scala framing, Scala 2's single moved and
formatting-only filter cases, toolbar placement, Kotlin/Scala 2/Scala 3 formatting-only labels, the `notes.txt` reason
strip, the Java moved-only filter case, a custom resized width, and the Kotlin/Scala strip-click/Enter restore) and
the B result-frame/navigation rows, the
moved-merge fixture and the Kotlin merge container toggle, and #112 M3's no-expand-arrow detail, M6, the IC 2025.1 M8
comparison remains. Three-sided diffs and merge windows are out of scope for #110's R3 (the mapping returns without
touching the tree); the separate merge-outline A/B check is a release gate. IU 2026.3 was used for the 500-file limit;
its Local Changes view could not be populated for the splitter check. No product code was changed.

## 2026-11-09: 0.3.0 backport of the two EDT fixes (#138, #140)

The 0.3.0 branch now carries the read-action fix from #138 (`3c7f961..aa56b03`) and the outline file-index fix from #140
(`e9060ce`, `a89437c`). The cherry-picks kept this branch's 0.3.0 CHANGELOG and validation record; the two fixes are in
the 0.3.0 Fixed list.

**Automated evidence.** `./gradlew clean buildPlugin check` and `./gradlew verifyPlugin` pass; `smart-diff-0.3.0` is
Compatible on IC-251.26927.53 and IU-263.7307.200. The CI verifier artifact records 3 experimental API usages, all
existing `ChangesViewNodeAction` overrides or reference in `DeclarationNodeAction`; a local run that resolves the Scala
plugin also lists its existing `PsiNamedElementWithCustomPresentation` reference (4 locally). There is no deprecated or
internal usage.

**Release-artifact log check: probe-assisted, 2026-11-09.** The built `smart-diff-0.3.0.zip` ran on IC 2025.1.3 and IU
2026.3 with the same scenario as the two PR records: Java, Kotlin and Scala diffs from the Local Changes splitter preview
and the Commit tool window, native two-sided and unified viewers, a plain editor, one-sided added/deleted diffs, and a
file outside the content roots. On IC 2025.1.3 the combined build logged 0 `Read access is allowed from inside
read-action only` and 0 `Slow operations are prohibited on EDT` entries against SMART Diff; the `origin/main` control
logged 8 and 4. On IU 2026.3 both were 0, as was the control. Physical input remains untested because macOS Assistive
access is not granted here, so the click path stays a manual check.

## 2026-11-08: outline finish reads no project file index on the EDT (#139)

`OutlineController.finish` read `ProjectFileIndex.isInContent` through `ReferencePass.isApplicable` on the EDT. The
first read makes the workspace index data up to date, so opening a diff logged `Slow operations are prohibited on EDT`.
The pass now splits R3: the EDT calls `ReferencePass.canRun`, which checks only the project, the file and the result;
`ReferencePass.run` performs the file index check on its pooled thread. A file outside the project returns the engine
result with status `NOT_GROUPED`, so `finishPass` replaces the engine result and clears the `Resolving usages…` note. R2
is unchanged: the engine result is still shown before the pass starts.

**Automated evidence.** `./gradlew clean buildPlugin check` passes. Two new `OutlineIntegrationTest` tests name R3:

- `test relationships 04 R3 opening a diff reads the project file index off the EDT` opens a real diff with a local file,
  records every `ProjectFileIndex.isInContent` call through the pass's test seam, and asserts at least one call and none
  on the EDT. On `origin/main` the same call happens in `finish`, on the EDT.
- `test relationships 04 R3 a file outside the project keeps the engine result and no note` opens a diff whose
  `highlightFile` is outside the content roots and asserts the engine summary stays and the `Resolving usages…` note is
  gone.

`ReferencePassTest` passes unchanged, including `test R3 no file or a file outside the project keeps the engine result`.
The seam is internal and set only by the test; production reads the project file index.

**Running-IDE check: probe-assisted, 2026-11-09.** The built plugin ran on IC 2025.1.3 (`IC-251.26927.53`) and IU
2026.3 (`IU-263.7307.200`) with a Git project containing Java, Kotlin and Scala changes. A temporary startup probe opened
Java, Kotlin and Scala diffs from the Local Changes splitter preview (`PreviewDiffSplitterComponent` with
`UnifiedLocalChangeListDiffViewer`) and the Commit tool window, from native two-sided `SimpleDiffViewer` and native
`UnifiedDiffViewer` requests, and from a request whose file is outside the content roots. The `origin/main` control build
(`3c7f961`) logged 4 `Slow operations are prohibited on EDT` entries against SMART Diff on IC 2025.1.3, all through
`ReferencePass.isApplicable` from `OutlineController.finish`; this build logged 0 while the same diffs opened. On IU
2026.3 the control build also logged 0, so that IDE neither reproduces nor contradicts the warning. The check is
probe-assisted, not a physical click path: macOS Assistive access is not granted here, so the real mouse and keyboard
gestures were not delivered.

**Verifier.** `./gradlew verifyPlugin` is Compatible on IC-251.26927.53 and IU-263.7307.200. The CI verifier artifact
records 3 experimental API usages, all `ChangesViewNodeAction` overrides or reference in `DeclarationNodeAction`, the
same 3 as `origin/main`; a local run that resolves the Scala plugin also lists its existing
`PsiNamedElementWithCustomPresentation` reference. There is no deprecated usage, and this change adds no internal,
experimental or deprecated API usage.

## 2026-11-09: refactorings view manual check

[The refactorings view](specs/relationships/06-refactorings-view.md) is implemented and its automated checks pass, but
the **manual IDE check is outstanding**: the interaction has not been exercised in a running IDE by a reviewer, so this
section records **inconclusive**, not a pass. The remaining check covers the Java, Kotlin and Scala cases with rename
plus usages, extraction, inlining and move, in the light and dark themes, with the change type filter, the relationship
kind filter and both views, at real diff sizes and with the real keymap.

The images under [docs/screenshots/refactorings-view](screenshots/refactorings-view/) are **automated evidence only**:
they are rendered from the real diff viewer and outline by `RefactoringsScreenshotTest`, without an interactive display.
They show that the views and colours render, but they do not replace the manual check.

```shell
SMARTDIFF_SCREENSHOTS=1 ./gradlew test --tests 'io.github.agadek.smartdiff.ui.RefactoringsScreenshotTest'
```

The automated results for this change are `./gradlew clean buildPlugin check` and `./gradlew verifyPlugin`; the manual
check stays open until a reviewer runs the plugin in the IDE.

## 2026-11-08: inlining detection

[Inlining detection](specs/relationships/05-inlining-detection.md) is implemented. A removed method or function whose
body was moved into a changed declaration is an `INLINE` relationship; the removed row is labelled `inlined into
<target>`, the target `code inlined from <declaration>`, and the summary counts it as `inlined` instead of `removed`.
The engine is `smartdiff.declarations` 10, because the result now carries the `INLINE` relationships; the reference pass
is 2.

**Benchmark.** `RelationshipBenchmarkTest` ran the full 448-case corpus: 328 checked-in cases (the 320 of the
[2026-11-07 usage gate](#2026-11-07-rename-grouping-usage-gate) plus eight inlining fixtures) and 120 real commits.

```shell
./gradlew test --tests '*RelationshipBenchmarkTest*' \
  -Psmartdiff.relationships.corpus=src/test/testData/relationships-corpus-full.txt \
  -Psmartdiff.relationships.gate=no-new-wrong-pairs \
  -Psmartdiff.relationships.baseline=src/test/testData/relationships-baseline/report.json
```

**Result:** engine 10 on IDE `251.26927.53` with Scala plugin `2025.1.32`; corpus revision `7ad6f58cfe8f`; gate
`no-new-wrong-pairs` **passed**, with no wrong or forced pair. The run has no shortfall and is not a smoke run.
Precision is 1.000 on both splits; recall is 0.945 on the tuning split and 0.821 on the held-out split. Inlining is
reported in every corpus at precision 1.000 and recall 1.000: six links in Java, Kotlin, Scala 2 and Scala 3, 24 in all,
with no wrong or missed link. The rename, move, kind-change and extraction counts and scores are those of the
2026-11-07 usage gate: 105 of the 108 labelled renames reported, and the same extraction recall per corpus. No existing
relationship changed.

**Limits.** `LimitsBenchmarkTest` ran the same six large real files as the previous limits runs, two per language
(`LocalCacheTest.java`, `FuturesTest.java`, `CallTest.kt`, `CacheTest.kt`, `ZIO.scala`, `ZManaged.scala`), with both the
extraction and the inlining pass on:

```shell
./gradlew test --tests '*LimitsBenchmarkTest*' -Psmartdiff.limits.corpus=<file listing paths>
```

The median comparison time is 46–177 ms per file and variant, and the slowest is 177 ms, against the 5000 ms analysis
limit. The reference pass is 0–4 ms and no pass timed out.

**Two-sided corpus.** `CorpusValidationTest` ran the [2026-11-04 two-sided list](#2026-11-04-two-sided-corpus-rerun)
with every clone's commit pinned:

```shell
./gradlew test --tests '*CorpusValidationTest*' -Psmartdiff.validation.corpus=<list>
```

**Result:** 1970 files from 386 commits: 1968 `ANALYZED` and 2 `PARTIAL`, no fallback, and no `hidden` or `empty`
flag. 126 files are flagged. The new `inlining` flag finds one file, and `inlining-near-miss` one:

- **okhttp `c4acb20e98` `android-test/src/androidTest/java/okhttp/android/test/EchTest.kt`: right.** The removed
  `OkHttpClient.get(String)` helper's call/execute/use/body logic is pasted into `cloudflareUsesEch()` and
  `policyDisabledHostDoesNotUseEch()`, with the call split into a local and assertions added. Both targets are changed
  and the link is the reverse of an extraction; the reviewer reaches the moved code from either row.
- **okhttp `d1e57f3520` `okhttp-testing-support/src/main/kotlin/okhttp3/sockets/FakeSocket.kt`: right to leave
  unlinked.** `connectedSocket()` is removed and its expression is rewritten into `getInputStream()` and
  `getOutputStream()` with a different terminal call (`bufferedSocket` → `inputStream`/`outputStream`). The tiles cover
  0.95 of the removed body but only 0.72 of the tiled tokens are new in each target, below `MIN_REMOVED` 0.75, so the
  run keeps it as a near miss. Linking it would claim a straight inlining for a changed rewrite.

The Java and Kotlin half has 1289 files and the one inlining file; the Scala half has 681 files and none. The other
flags are the recorded kinds and are listed in `build/reports/smartdiff-validation/report.md`; this run adds no
`hidden`, `empty` or new wrong inlining. The full report is in `build/reports/smartdiff-validation/`.

**Verifier.** `./gradlew verifyPlugin` is Compatible on IC-251.26927.53 and IU-263.7307.200 with the existing 4
experimental API usages and no deprecated usage; the inlining change adds no internal, experimental or deprecated API
usage.

**Manual runIde check: outstanding.** The labels, summary, framing on selection and hiding removed changes have to be
checked in a running IDE on 2025.1 and 2026.3, as the feature's details ask. This environment has no interactive desktop
for the click path, so the check has not been run and is not claimed as passed. The automated evidence is
`OutlineModelTest` (labels, `inlined` count, the removed filter and the new-side range), `OutlineIntegrationTest` (the
real outline selection frames and highlights the new side) and `InliningDetectionTest`; the
manual steps remain: open a Java, Kotlin and Scala diff with an inlined helper on both target IDEs, confirm
`inlined into …` and `code inlined from …`, the `inlined` summary count, the frame on the new side, and that hiding
removed changes hides the removed row.
## 2026-11-08: 0.3.0 release checks

The release checks for 0.3.0 from the release branch head on `chore/release-0.3.0`, with `DeclarationEngine.VERSION` 9,
`ReferencePass.VERSION` 1 and Scala plugin 2025.1.32. **Publishing is blocked:** the automated checks below pass, but the
[#110 R1–R10 manual check](#2026-11-08-changes-tree-caret-follow-110-r7-and-r8-failed) was run and **R7 and R8 failed**;
the fix is in PR #137, and the R7/R8 re-check is outstanding. Do not merge `main`, which carries #132
(relationships/04 step 2) as 0.4.0 work. The remaining #111 and #108 hand checks also stay open. The [manual runIde
checklist](releases/0.3.0-manual-check.md) records the failed run and the re-check.

### Corpus and pins

- Two-sided: `two-sided-2026-11-04.txt` from the clone set, with every clone's HEAD at the list's pin. The report is in
  `build/reports/smartdiff-validation/`.
- Merge: `merges-2026-11-02.txt`, the recorded 2026-11-01 list with the same pinned HEADs. The report is in
  `build/reports/smartdiff-validation/merge/`.
- Pinned HEADs: okhttp `2b6399483639405e9277d33a3a1d355d5fabda1c`, guava
  `b157643c41f9ee6a38732b4fa1a590ba187912d9`, commons-lang `b9b30efb01e861a16503232bb96b684107e73199`, Exposed
  `09f814c61c22851b76840ccb65c1ac2c4db97452`, moshi `889013ec2edb8d8034902662a1dc8c4f3b3f8111`,
  spring-petclinic `500158f732419217507c7656904b8e6aa1bcc0d6`, cats `e28985fe2a0d7123a8fb84cbb70c72b5e3d935ca`,
  zio `df4c5b29ddaa1df8a7ffe122cd5b5d783b60c706`, scala3 `3e003afbf3854d9b3189a51a47258d0b9e31e792`.

### Two-sided corpus

`./gradlew test --tests '*CorpusValidationTest*' -Psmartdiff.validation.corpus=<two-sided-2026-11-04.txt>`:
**1970 files from 386 commits**, 1968 `ANALYZED` and 2 `PARTIAL`, no fallback, and no `hidden` or `empty` flag. 125 files
are flagged: 15 extraction, 8 extraction-near-miss, 23 noisy, 26 rename, 61 rename-candidate, 2 same-name, 2 status
and 1 uncertain.

Every flagged file was reviewed by comparing the full report with the recorded 2026-11-04 run: `summary.tsv` has the
same 1970 rows with the same status, hunks, reported and formatting-only counts, flags and dialect, with only the
milliseconds changed, and `report.md` is identical after removing the timings. So the flagged set and every diagnostic
are the ones already reviewed in [2026-11-04: relationship matching](#2026-11-04-relationship-matching); no new flag
or changed file needs a new review. The 3 rows that differ from the earlier [2026-11-04 two-sided
rerun](#2026-11-04-two-sided-corpus-rerun) are the same 3 reviewed there:

| File | Commit | Change | Review |
| --- | --- | --- | --- |
| guava `AbstractBiMapTest.java`, both copies | `67b6ad17db` | the two renamed tests are rename candidates; reported 15 → 13 | right: both tests were renamed and their bodies changed from `IdentityHashMap` to the new `InvalidatingEntryMap` |
| spring-petclinic `PetControllerTests.java` | `37c7f98bf1` | `testProcessCreationFormWithBlankName` → `processCreationFormWithBlankName` is a rename candidate; reported 11 → 10 | right: the method was renamed by dropping the `test` prefix and its body is unchanged |

The 2 `PARTIAL` files are scala3 `tests/neg/i7746.scala` and `library/src/scala/collection/immutable/LazyListIterable.scala`;
both are parse-limited Scala sources, as in the recorded run, and the rest of each file is analyzed. Time: overall median
7 ms, p95 72 ms and slowest 579 ms (zio `ZIO.scala`); Java/Kotlin median 4 ms, p95 25 ms and slowest 147 ms; Scala 2
median 23 ms, p95 145 ms and slowest 579 ms; Scala 3 median 15.5 ms, p95 175 ms and slowest 371 ms. All 1970 files take
41.7 s. No file is over the 5 s analysis limit.

### Merge validation result

`./gradlew test --tests '*CorpusValidationTest*' -Psmartdiff.validation.merges=<merges-2026-11-02.txt>`: **275 files from
121 merge commits**, with 2 files missing from a parent or the base and no skipped merge commit. Flags: 49
`both-sides-clean`, 12 `conflict-one-side` and 6 `status`; 66 rows are flagged (60 behavior flags and 6 status rows).
Coverage is Java 50, Kotlin 67, Scala 2 117 and Scala 3 41 files. There is no join mismatch and no thrown comparison;
the merge median is 27 ms and the one-base-side comparison median 22 ms.

As for the two-sided corpus, `summary.tsv` has the same 275 rows with the same language, dialect, conflicts and flags,
and `report.md` is identical after removing the timings, to the [2026-11-04 relationship matching
run](#2026-11-04-relationship-matching) and its merge validation. Every flagged file is therefore the reviewed set from
that run; the 6 `status` files are the
known Scala 3 parse-limited sources listed in its fallbacks, and the 49 `both-sides-clean` and 12 `conflict-one-side`
files are the recorded diagnostics. The report says `ready=false` only because it requires those files to be reviewed;
no join mismatch exists.

### Relationship benchmark

`./gradlew test --tests '*RelationshipBenchmarkTest*'` with
`-Psmartdiff.relationships.corpus=src/test/testData/relationships-corpus-full.txt`,
`-Psmartdiff.relationships.gate=no-new-wrong-pairs` and
`-Psmartdiff.relationships.baseline=src/test/testData/relationships-baseline/report.json`: **428 cases** (308 checked-in,
including the four Java usage-grouping fixtures, and 120 real commits), precision **1.000**, recall **0.829**, 203
reported pairs of 245 labelled. There is no wrong or forced pair, no hidden file and no unlabelled file; the 6 fallbacks
are the known Scala 3 parse-limited cases. The `no-new-wrong-pairs` gate **passed** against the checked-in baseline, with
`newGatePairs=[]`, and the report is byte-identical apart from timings to the [2026-11-07 rename grouping step 1
run](#2026-11-07-rename-grouping-step-1-benchmark). The 93 renames are 73 high, 20 medium and 0 low; reference evidence
found 19 usages, all matched, with `GROUPED=5`, `NOT_GROUPED=417` and `NONE=6`, and a slowest reference pass of 352 ms of
the 1000 ms budget.

The report says `Status: smoke run` because usage grouping is still step 1 for Java only; it is not the 440-case usage
gate and is not a release gate until [relationships/07](specs/relationships/07-relationship-validation.md) is accepted.
The known classification-mismatch list is unchanged from the 2026-11-07 run, and no pair or classification moved.

### Build and Plugin Verifier

- `./gradlew clean buildPlugin check` passed; `build/distributions/smart-diff-0.3.0.zip` has SHA-256
  `49fd127437c74b03a88fd9ed78be024da6a5f98c7ff956d0b34773fac571c13d`.
- `./gradlew verifyPlugin` is **compatible** on `IC-251.26927.53` and `IU-263.7307.200`, with **4 experimental API
  usages** on each (the 4 in the 0.2.0 report below), **no internal API usage** and **no deprecated API usage**.
- The 0.2.0 verifier report in the 0.2.0 release worktree records the same 4 experimental usages on `IC-251.26927.53` and
  `IU-262.11879.100`, with no internal or deprecated usage. No usage is new in 0.3.0.

The four uses, identical in 0.2.0 and 0.3.0:

1. Experimental interface `com.intellij.psi.PsiNamedElementWithCustomPresentation`, referenced in the Scala plugin's
   `org.jetbrains.plugins.scala.lang.psi.api.toplevel.ScNamedElement` (the Scala provider's PSI use).
2. Experimental method `ChangesViewNodeAction.createNodeHoverIcon(ChangesBrowserNode)`, overridden in
   `io.github.agadek.smartdiff.ui.changes.DeclarationNodeAction`.
3. Experimental method `ChangesViewNodeAction.handleDoubleClick(ChangesBrowserNode)`, overridden in
   `io.github.agadek.smartdiff.ui.changes.DeclarationNodeAction`.
4. Experimental interface `ChangesViewNodeAction`, referenced in
   `io.github.agadek.smartdiff.ui.changes.DeclarationNodeAction`.

### Manual checks and blockers

The automated release record above is complete. Publishing is blocked by the caret-follow manual check: it ran and
**R7 and R8 failed**; the fix is in PR #137, and the re-check on the release artifact is outstanding. Do not merge `main`,
which carries #132 (relationships/04 step 2) as 0.4.0 work. The remaining #111 and #108 physical-click and single-click
hand checks also stay open. The [manual runIde checklist](releases/0.3.0-manual-check.md) records the failed run and the
re-check. 0.3.0 is prepared, not published.

## 2026-11-08: Changes tree caret follow read access (issue #136)

Issue #136: on IC 2025.1.3 the follower's diff viewer lookup built the editor's data context on every key from the
debounce timer. Building the context snapshots the diff viewer's component, and `OnesideTextDiffViewer` /
`UnifiedDiffViewer.getNavigatable` needs read access, so the platform logged `Read access is allowed from inside
read-action only` against the plugin, about four times during a Local Changes run. The lookup now builds one data
context for both `DIFF_VIEWER` and `MERGE_VIEWER` inside one application read action on the EDT. Behavior, the side
mapping and the public API are unchanged
([changes-tree/05](specs/changes-tree/05-changes-tree-caret-follow.md) R12).

**Automated evidence.** `./gradlew buildPlugin check` passes, including all 36 `ChangesCaretFollowTest` tests. The new
regression `test the splitter unified viewer lookup reads one data context and reports no read-access error` forces the
Local Changes splitter's real `UnifiedDiffViewer`, runs one follow through the production lookup, and asserts that it
reads one data context and logs no error.

Headless tests run inside the platform's write-intent read action, which already allows read access on the test thread,
so they cannot reproduce the warning itself. The test guards the single-context lookup and the absent logged error; the
running-IDE check below covers the real read-access path.

**Running-IDE check: probe-assisted, 2026-11-09.** The built plugin ran on IC 2025.1.3 (`IC-251.26927.53`) and IU
2026.3 (`IU-263.7307.200`) with a Git project containing Java, Kotlin and Scala changes. A temporary startup probe opened
the Local Changes splitter preview (`PreviewDiffSplitterComponent` with `UnifiedLocalChangeListDiffViewer`) and the
Commit tool window's `FilteringDiffViewer`, moved the caret in a plain editor, in a native two-sided `SimpleDiffViewer`
on both sides, in a native `UnifiedDiffViewer`, and in added and deleted one-sided diffs. The `origin/main` control build
(`3c7f961`) logged 8 `Read access is allowed from inside read-action only` entries against SMART Diff on IC 2025.1.3,
all through `viewerFromContext` / `mergeViewerFromContext` at `ChangesCaretFollow.kt:607` and `:611`; this build logged
0. The check is probe-assisted, not a physical click path: macOS Assistive access is not granted here, so the real
mouse and keyboard gestures were not delivered. On IU 2026.3 the control build also logged 0, so that IDE neither
reproduces nor contradicts the warning.

**Verifier.** `./gradlew verifyPlugin` is compatible on IC 2025.1.3 (`IC-251.26927.53`) and the latest release
(`IU-263.7307.200`, 2026.3). The CI verifier artifact records 3 experimental API usages, all existing
`ChangesViewNodeAction` overrides or reference in `DeclarationNodeAction`; a local run that resolves the Scala plugin
also lists its existing `PsiNamedElementWithCustomPresentation` reference (4 locally). There is no deprecated or
internal usage, and this change adds no experimental usage.

## 2026-11-08: Changes tree caret follow fixes: R8 one-sided diff and R7 pending follow

This run fixes the two failures recorded in the PR #131 manual check: a deleted or added file shown in a one-sided
diff did not select its row (R8), and a preview caret event replaced a follow that was waiting for a summary (R7/R11).
The feature remains `implemented` and the full R1–R11 manual check is still outstanding.

**Automated evidence.** `./gradlew clean buildPlugin check` passes, including all 35 `ChangesCaretFollowTest` tests.
Five new regressions name the requirements:

- R8: `test an added file in a one-sided diff selects only its file row` and `test a deleted file in a one-sided diff
  selects only its file row`, using a real `SimpleOnesideDiffViewer` whose content has a null `highlightFile` as the
  platform's `ContextReferentDocumentContent` does, and, for the deleted file, a plain editor without a `DIFF_VIEWER`.
- R3: `test a plain editor prefers the change whose new revision is the file over a rename's old path`.
- R7/R11: `test a preview caret event does not replace a pending summary follow` and `test an unfocused editor's caret
  event does not replace a pending summary follow`.

All pass on this head. The three one-sided and rename regressions fail when the caret fix is reverted; the two R7/R11 regressions fail when the earlier pending-follow fix is reverted.

**Running-IDE probe, IC 2025.1.3 (`IC-251.26927.53`, `runIde` sandbox).** A temporary probe, removed before this
change was committed, opened a Git project with a changed `Cart.java` (a changed class header, two changed methods and
an added method), `Added.java`, a deleted `Old.java`, a modified `notes.txt` and an over-limit `Large.java`. It drove
caret moves with `moveToOffset` and the follower, opened real two- and three-sided diffs, and selected the Commit tree
in the Commit tool window.

- Passed: R1 (the innermost changed method and the changed class), R3 (the new and old sides of a real two-sided diff,
  a three-sided diff that left the tree alone, and the platform editor-tab preview kept the file row and stayed open),
  R4 off, R5 (focus owner and included changes unchanged), and R6 click-during-follow.
- The probe found the real `SimpleOnesideDiffViewer` for both the added and the deleted file, which is the class the
  fix handles. Its caret moved to the file row instead of a declaration. The follow-up found that the platform's
  deleted-file content has a null `highlightFile`; the fallback to the editor's own file and the null-highlight test
  above cover it.
- The probe harness could not keep the IDE window's focus owner non-null, so several later checks (R2, R4 on, R6
  debounce, R7, R10, the unsupported and too-large rows) are not reliable results and are not claimed as passes. The
  full R1–R11 table in all four setups, including the IC Local Changes splitter R7 race repeated at least 6 times,
  was not completed in this run.

**Verifier.** `./gradlew verifyPlugin` is compatible on IC 2025.1.3 and the latest release, with no new internal,
experimental or deprecated usage from the follower. The existing experimental usages remain unchanged.

**Outstanding.** The full R1–R11 manual table in the Commit tool window and Local Changes, on IntelliJ IDEA 2025.1 and
the latest release, is still required before the feature is claimed as manually verified. The new R11 step is in the
manual check of [changes-tree/05 details](specs/changes-tree/05-changes-tree-caret-follow-details.md#manual-check-partial-2026-11-09).

## 2026-11-08: Changes tree caret follow (#110): R7 and R8 failed

PR #131 adds the caret follow in [changes-tree/05](specs/changes-tree/05-changes-tree-caret-follow.md) R1–R10. The
automated checks pass, and the preview blocker has a running-IDE check. The R1–R10 manual run was executed on
2026-11-08; **R7 and R8 failed**, and the fix is in PR #137 for `release/0.3.0`; the re-check is outstanding.

**Automated evidence.** `./gradlew clean buildPlugin check` passes, including all 30 `ChangesCaretFollowTest` tests. They
cover the R7 stale and pending summaries through an installed intermediate pending model, R10's hidden-row fallback with
the filter and with Declarations off, the real viewer and merge-viewer data-context lookup, the live tree lookup in the
Version Control tool window, the old-path fallback rule, commit inclusion, a real focus owner, background-thread
marshalling, a fresh summary with no rows, the editor-tab preview, the Local Changes splitter, and failure logging.

**Verifier.** The CI verifier report records 3 experimental API usages, all existing `ChangesViewNodeAction` overrides or
reference in `DeclarationNodeAction`, and no new internal, experimental or deprecated usage from the follower. A local run
that resolves the Scala plugin also lists its existing `PsiNamedElementWithCustomPresentation` reference.

**Preview runtime check.** A temporary startup probe, removed before this change was committed, used a Git project with a
modified `Cart.java`, the built plugin, and the single-click preview setting on
(`show.diff.preview.as.editor.tab.with.single.click=true`, `LOCAL_CHANGES_DETAILS_PREVIEW_SHOWN=true`).

- **IC 2025.1.3 (`IC-251.26927.53`, `runIde`).** Selecting the summarized file row opened
  `TabPreviewDiffVirtualFile` by the single-click path. Moving the caret in its editor kept the file row selected and the
  preview open (`runs 0 -> 1`, request `LocalChangeListDiffRequest` with the `Cart.java` title). Selecting
  `method total()  changed` directly then selected the declaration row, closed the preview (`previewOpen=false`) and
  left `NoDiffRequest`.
- **IU 2026.3 (`IU-263.7307.200`, extracted distribution).** The same settings were on. The tool window layout kept the
  splitter preview for the single-click path, so the probe opened the same platform editor preview through
  `DiffDataKeys.EDITOR_TAB_DIFF_PREVIEW`. Moving the caret in the preview kept the file row selected and the preview open
  (`runs 0 -> 1`). Selecting `method total()  changed` directly kept the file open but rebuilt it to `NoDiffRequest` with
  no title, the 2026.3 empty-preview symptom.
- **Local Changes splitter, IC 2025.1.3.** The probe found `PreviewDiffSplitterComponent` as an ancestor of the tree,
  selected the summarized file row and moved the caret in the splitter editor. The file row stayed selected, the splitter
  stayed open, and its request kept the `Cart.java` title (`runs 0 -> 1`). Selecting `method total()  changed` directly
  selected the declaration row and cleared the splitter request (`request=null`).
- **Local Changes splitter, IU 2026.3.** The same check found the splitter component and passed: the caret kept the file
  row and the splitter request, while selecting the declaration directly selected the helper row and cleared the request.

The probe selected the declaration directly only to reproduce the platform symptom. In the fixed build, moving the caret
in either preview maps to the file row, so the follower never selects the declaration there; normal editors and diff
sides still map declarations in `ChangesCaretFollowTest`. The R3 preview behavior is therefore checked on both target
releases in both preview forms. The separate R1–R10 manual run then failed R7 and R8; those are the release blockers.

**Running-IDE check: run; R7 and R8 failed.** The R1–R10 manual run was executed on IntelliJ IDEA 2025.1 and the latest
release, in Local Changes and in the Commit tool window. R7 (the stale summary and the intermediate pending rebuild) and
R8 (files without a summary) failed; the other steps are not claimed as passed here. The fix is in PR #137 for `release/0.3.0`; do not merge `main`, which carries #132 (relationships/04 step 2) as 0.4.0 work. The
[manual checklist](releases/0.3.0-manual-check.md) records the failed run and the re-check.

## 2026-11-07: Changes tree row parity (issues #111 and #108)

[changes-tree/02](specs/changes-tree/02-changes-tree-declarations.md) R17 to R20 and issue #111: a summarized file row must open the same preview, diff or source as a plain row under the same settings, on double-click and Enter. This run replaced the plugin's own Commit preview with the platform's handlers, and installed the tree setup in every Local Changes and Commit tree.

**Build.** `./gradlew buildPlugin` produced `build/distributions/smart-diff-0.2.0.zip`, installed in isolated `idea.plugins.path` directories. The IDEs were IntelliJ IDEA Community 2025.1.3 (`IC-251.26927.53`) through the extracted distribution and IntelliJ IDEA Ultimate 2026.3 (`IU-263.7307.200`) from the cached `idea-2026.3-aarch64.dmg`. Both loaded SMART Diff 0.2.0.

**Probe.** A temporary startup probe and a `DiffExtension`, both removed before this change was committed, found the real Local Changes and Commit trees and drove `SyntheticClickEvent` double-clicks, Enter through the tree's key listeners, and single clicks on the EDT. It recorded the open-editor class names, the diff request class, the outline state and the selected row. The logs are `evidence/row-parity-2025.1.log` and `evidence/row-parity-2026.3.log` in this validation run's temporary directory; the relevant lines are quoted by class name below.

### #111: summarized and plain file rows

| IDE | Tool window and setting | Row | Double-click | Enter |
| --- | --- | --- | --- | --- |
| 2025.1 | Commit, preview on | summarized | `TabPreviewDiffVirtualFile` | `TabPreviewDiffVirtualFile` |
| 2025.1 | Commit, preview on | plain | `TabPreviewDiffVirtualFile` | `TabPreviewDiffVirtualFile` |
| 2025.1 | Commit, preview off | summarized | `VirtualFileImpl[Cart.java]` | `VirtualFileImpl[Cart.java]` |
| 2025.1 | Commit, preview off | plain | `VirtualFileImpl[notes.txt]` | `VirtualFileImpl[notes.txt]` |
| 2025.1 | Local, `SHOW_EDITOR_PREVIEW_ON_DOUBLE_CLICK` on while Commit was shown | summarized | not driven (no Local row bounds in this launch) | `TabPreviewDiffVirtualFile` |
| 2025.1 | Local, `SHOW_EDITOR_PREVIEW_ON_DOUBLE_CLICK` on while Commit was shown | plain | not driven (no Local row bounds in this launch) | `TabPreviewDiffVirtualFile` |
| 2026.3 | Commit, preview on | summarized | `TabPreviewDiffVirtualFile` | no preview in this launch |
| 2026.3 | Commit, preview on | plain | `TabPreviewDiffVirtualFile` | no preview in this launch |
| 2026.3 | Commit, preview off | summarized | `VirtualFileImpl[Cart.java]` | no preview in this launch |
| 2026.3 | Commit, preview off | plain | `VirtualFileImpl[notes.txt]` | no preview in this launch |
| 2026.3 | Local | summarized | `VirtualFileImpl[Cart.java]` | no preview in this launch |
| 2026.3 | Local | plain | `VirtualFileImpl[notes.txt]` | no preview in this launch |

The summarized row and the plain row produced the same surface in every pair that was driven. No `Changes[PreviewDiffFile]` tab and no `Cannot call the platform's Changes diff action` warning appeared. The Local double-click rows could not be driven because the probe's Local tree had no visible row bounds in these launches; `ChangesTreeInteractionTest` covers double-click in both tool windows and settings with the platform handler recorded, and the Commit double-clicks above show the real platform surface. Single click opened no preview for either row on either IDE, as in the 2026-11-06 record, so B3/R19 remains unverified by hand; the unit test drives the platform selection listener for both rows. **#111 stays open** for the missing 2025.1 Local double-click hand check and the B3 single-click hand check; this change references it rather than closing it.

### #108: declaration double-click on 2026.3

A temporary `DiffExtension` recorded the request when the real tree handler opened a declaration. The synthetic double-click was a `SyntheticClickEvent` dispatched to the tree with `tree.processMouseEvent`, so it went through the tree's double-click handler and the plugin's `ChangesDoubleClickHandler`; it was not a direct call to `DeclarationNodeAction`. The 2026.3 double-click on `method total()  changed` opened a `LocalChangeListDiffRequest`, not the fallback `SimpleDiffRequest`; the outline reported `state=Shown selected=method total()  changed visible=true` at 500 ms, 2 s and 5 s, and the log has no `Cannot call the platform's Changes diff action` warning. The same tree-level probe opened `ChainDiffVirtualFile[Diff]` on 2025.1.

The physical click was not delivered: `java.awt.Robot` reported `moved=false` on 2025.1, and the 2026.3 attempt failed with `Destination component not connected to component tree hierarchy` because the tool window was not showing in the probe launch. The platform `ShowDiffAction` path with the declaration selected is verified through the real tree handler, but a physical mouse double-click is not. **#108 stays open for the physical click-through.**

### Verification

- `./gradlew test --tests '*ChangesTreeInteractionTest*'` — passed, including the R17/R18 comparison tests for both tool windows and settings, the first-rebuild order test, the two-tree false-schedule test, and the second-press consumption test.
- `./gradlew clean buildPlugin check` — passed.
- `./gradlew verifyPlugin` — compatible on both `IC-251.26927.53` and `IU-263.7307.200`, with the same 4 experimental API usages as before (the existing Scala `PsiNamedElementWithCustomPresentation` reference and `ChangesViewNodeAction`) and no deprecated API usage.

## 2026-11-07: Commit preview of a summarized row off the EDT (2025.1 and 2026.3)

Superseded by the row parity record above: the plugin no longer creates its own Commit preview, so the preview is the platform's `TabPreviewDiffVirtualFile` and reads revisions through the platform. The preview-specific tests named below were replaced by the platform-handler comparisons in `ChangesTreeInteractionTest`.

[changes-tree/02](specs/changes-tree/02-changes-tree-declarations.md) R19 and issue #126: opening the Commit tool window's preview of a summarized row must not read a committed revision on the UI thread. PR #127 moves the reads into the preview provider's `loadRequest` and replaces the deprecated `FileEditorManager.openFile` source fallback with `OpenFileDescriptor.navigate`.

**Test evidence.** `ChangesTreeInteractionTest` and `ChangesSummaryTest` pass (20 and 19 tests). The new `test opening the Commit preview reads the revisions off the EDT and switches changes` fails on `origin/main` at the first double-click with `AssertionError: revision content is read on the EDT` from `CheckedRevision.getContent` → `ChangesDiff.content` → `ChangesDiff.request` → `PreviewSession.show`. On the branch it passes: both revisions are read on the background load, and switching the preview to a second change reads that change's revisions there too. `test reopening the Commit preview after its tab closed loads it again` covers a viewer disposed by closing the preview tab.

**Manual run.** The IDE was started from the local IC-251.26927.53 and IU-263.7307.200 distributions with the built plugin and a Git project containing a summarized `Cart.java` change, a staged `Order.java` change and a plain `notes.txt` change. A temporary startup probe activated the Commit tool window, waited for the summary, and drove the tree's real double-click handler and Enter listener on the EDT. It logged the handler time and the time until the preview request had a title. The probe was removed before this change was committed.

| Action | IC 2025.1.3, handler / preview | IU 2026.3, handler / preview |
| --- | --- | --- |
| Summarized row, double-click | 388 ms / 495 ms | 772 ms / 1091 ms |
| Plain row, double-click | 140 ms / 207 ms | 65 ms / 203 ms |
| Summarized row, Enter | 129 ms / 193 ms | 288 ms / 426 ms |
| Plain row, Enter | 66 ms / 113 ms | 10 ms / 62 ms |

The summarized preview is slower than the plain one because it opens the plugin's editor tab and loads through its provider; the first 2026.3 preview includes class loading and editor creation. The 2026-11-06 record's about 14 s delay did not reproduce. No `UI was frozen` or slow-operation warning followed the clicks; the post-startup activity logged `EDT responsiveness: ok` on both IDEs. The only severe log entry in the first 2025.1 run was the disposed-viewer failure below.

**Found and fixed while checking Enter.** Closing the preview tab disposes its `DiffRequestProcessor`, so the next preview reused a disposed viewer and failed with `IncorrectOperationException: parent ... SingleRequestProcessor ... has already been disposed` (2025.1). `PreviewSession` now creates a new processor and diff file after disposal. Enter on the summarized row after closing its preview opened the preview again in 193 ms on 2025.1.

**Verifier.** `./gradlew verifyPlugin` is compatible on IC-251.26927.53 and IU-263.7307.200 with 4 experimental API usages (the existing Scala `PsiNamedElementWithCustomPresentation` reference and `ChangesViewNodeAction`) and **no deprecated API usage**; removing `FileEditorManager.openFile` removed the last deprecated usage.

## 2026-11-07: rename grouping step 1 benchmark

Java-only step 1 of [relationships/04](specs/relationships/04-rename-grouping.md). `ReferencePass.VERSION` is 1, separate
from `DeclarationEngine.VERSION` 9. `RelationshipBenchmarkTest` ran the existing corpus plus the four Java usage-grouping
fixtures:

```shell
./gradlew test --tests '*RelationshipBenchmarkTest*' \
  -Psmartdiff.relationships.corpus=src/test/testData/relationships-corpus-full.txt \
  -Psmartdiff.relationships.gate=no-new-wrong-pairs \
  -Psmartdiff.relationships.baseline=src/test/testData/relationships-baseline/report.json
```

**Result:** 428 cases (308 checked-in cases, including the four Java usage-grouping fixtures, and 120 real commits),
precision 1.000 and recall 0.829, with no wrong or forced pair; the `no-new-wrong-pairs` gate passed and the report
records `referencePassVersion` 1. The report says `Status: smoke run` and lists a `usageGate` note, so it is not
mistaken for the 440-case baseline. The 93 rename relationships are Java 23 high and 5 medium, Kotlin 18 and 3, Scala 2 17 and 6,
Scala 3 15 and 6: 73 high, 20 medium and 0 low. Reference evidence gave 19 usages, all matched: 15 from the four Java
fixtures and four on the `SystemUtils` real-commit field rename; no usage was wrongly grouped, missed or unlabelled.
Java usage precision and recall are 1.000; the other corpora show `n/a` because their resolvers are step 2. The engine
result is unchanged: the pass only adds reference evidence, and no existing label or classification moved.

This is a **step-1 smoke run** for the [relationships/04](specs/relationships/04-rename-grouping.md) R18 usage gate, not
the gate itself. Kotlin K2 and Scala add their resolvers, the other twelve usage-grouping fixtures (16 in total), and
usage labels on their renames in step 2; the gate remains the 440-case corpus with 105 renames (85 high, 20 medium and 0
low). The report records `GROUPED=5`, `NOT_GROUPED=417` and `NONE=6`, with a pass median of 0 ms, p95 of 0 ms and
slowest of 325 ms of the 1000 ms budget. The report is in `build/reports/smartdiff-relationships/`.

**Manual runIde check:** `./gradlew runIde` started IntelliJ IDEA Community 2025.1.3 (`IC-251.26927.53`), and the
`IU-263.7307.200` build ran with the same built plugin. A temporary `AppLifecycleListener`, removed before the change
was committed, ran the reference pass and the outline model once at startup; both logged:

```text
VALIDATION_PROBE status=GROUPED references=1 summary=1 rename candidate · 1 usages renamed
labels=[class Order, method total → sum()  rename candidate, 1 usage, method twice()  usages renamed]
details=[RangePair(old=[13, 18), new=[13, 18)), RangePair(old=[69, 74), new=[67, 70)),
  RangePair(old=[43, 48), new=[41, 46)), RangePair(old=[69, 74), new=[67, 70))]
clipboard=NOT_GROUPED
```

So both IDEs show the rename with `1 usage`, the declaration with `usages renamed`, the grouped usage ranges for
framing, and no grouping for a clipboard diff. `OutlineIntegrationTest` drives the controller for the grey
`Resolving usages…` note, timeout and dumb-mode notes, the replacement keeping the selection, an edit during the pass,
the filter and selecting the rename to frame the usages.


## 2026-11-07: rename grouping usage gate

Step 2 of [relationships/04](specs/relationships/04-rename-grouping.md): Kotlin K2, Scala 2 and Scala 3 join the Java
resolver. `ReferencePass.VERSION` is 2, separate from `DeclarationEngine.VERSION` 9. `RelationshipBenchmarkTest` ran the
full corpus:

```shell
./gradlew test --tests '*RelationshipBenchmarkTest*' \
  -Psmartdiff.relationships.corpus=src/test/testData/relationships-corpus-full.txt \
  -Psmartdiff.relationships.gate=no-new-wrong-pairs \
  -Psmartdiff.relationships.baseline=src/test/testData/relationships-baseline/report.json
```

**Result:** 440 cases (320 checked-in cases, including the 16 usage-grouping fixtures, and 120 real commits), precision
1.000 and recall 0.837, with no wrong or forced pair; the `no-new-wrong-pairs` gate passed and the report records
`referencePassVersion` 2. The report has no shortfall and is not a smoke run. The engine reports 105 of the 108 labelled
rename relationships: Java 23 high and 5 medium, Kotlin 22 and 3, Scala 2 21 and 6, Scala 3 19 and 6, which is 85 high,
20 medium and 0 low; the three misses are listed in the report. Reference evidence
gave 67 labelled usages; 66 were reported and matched and one was missed, with no usage wrongly grouped and no
`usage-unlabelled` rename. Usage precision is 1.000 and recall 0.985. Java has 19 of 19 usages, Kotlin 15 of 16, Scala 2
17 of 17 and Scala 3 15 of 15. The missed usage is the `LOW_RAITING_THRESHOLD` use in the Exposed real commit, whose
rename the engine does not pair; its correct usage list stays in the label, so the miss is reported rather than hidden.
The engine result is unchanged: the pass only adds reference evidence, and no existing label or classification moved.

The report records `GROUPED=18`, `NOT_GROUPED=416` and `NONE=6`, with no `TIMED_OUT`. The pass median is 0 ms, p95 5 ms
and slowest 70 ms of the 1000 ms budget (R17). The report is in `build/reports/smartdiff-relationships/`. A rerun on
2026-11-08 after rebasing onto `main` (`c99af73`, which merges the step-1 and caret-follow branches) has the same counts
and gate result, with p95 5 ms and slowest 78 ms.

**Usage review.** The Kotlin and Scala rename labels were generated from the pass, then reviewed against both sides:
all 79 Kotlin and Scala labels that carry a rename relationship (67 existing, including the real commits, and 12 new
fixture labels) now have a `usages` list. The pass references were kept as reported; one true usage was added by hand for
the Exposed real commit whose rename the engine misses. Java's 29 rename labels were already reviewed in step 1. No
reported usage was removed or corrected, so the first usage baseline is usage precision 1.000 and recall 0.985. This run
is that first usage baseline; the [2026-11-02 baseline](#2026-11-02-relationship-benchmark-baseline) is not replaced.

**Verifier.** `./gradlew verifyPlugin` is Compatible on IC-251.26927.53 and IU-263.7307.200 with the existing 4
experimental API usages and no deprecated usage. The verifier installed `org.intellij.scala:2025.1.32` on IC 2025.1.3
and `org.intellij.scala:2026.3.26` on IU 2026.3, so the Scala resolver is in both reports. The Kotlin resolver calls no
Analysis API (`KaSession` / `KaExperimentalApi`); the Scala PSI usages are the reviewed internal plugin API of
relationships/04 R15.

## 2026-11-06: Changes tree manual check on 2025.1 and 2026.3

This run checked #108, #111 and #112 (PR #124) in running IDEs. `./gradlew buildPlugin` produced
`build/distributions/smart-diff-0.2.0.zip`, installed in isolated `idea.plugins.path` directories. The IDEs were
IntelliJ IDEA Community 2025.1.3 (`IC-251.26927.53`) through `runIde`, and IntelliJ IDEA Ultimate 2026.3
(`IU-263.7307.200`) from the `idea-2026.3-aarch64.dmg` in the Gradle cache. The test project was a real Git repository
with an unstaged `Cart.java` change (`class Cart` changed, `method total()` changed, `method isEmpty()` added), a staged
`Order.java` change and an unstaged plain `notes.txt`. The Commit and Local Changes trees showed the summarized rows.

The check used a temporary startup probe and a `DiffExtension` in the built plugin; both were removed before this change
was committed. The probe used `java.awt.Robot` when macOS allowed it (`ROBOT ... moved=true`) and otherwise dispatched
the same Swing mouse and key events to the tree. The desktop was unlocked, but macOS accessibility was inconsistent:
Robot moved the pointer in some launches and not others, and `osascript`/`CGEventPost` from the shell were not permitted.
A Robot click that produced no visible result is recorded as inconclusive, not as a pass.

### #108: declaration double-click path on 2026.3

The programmatic probe invoked the same declaration handler that a double-click reaches. On 2026.3 it took the platform
`ShowDiffAction` path: the temporary `DiffExtension` recorded `request=LocalChangeListDiffRequest outlinePath=class Cart`,
and the outline reported `state=Shown selected=class Cart`. The log had no
`Cannot call the platform's Changes diff action` warning, so the fallback did not run. The same path was seen on 2025.1,
with the same declaration context and no warning.

The physical Robot route is separate. In a 2026.3 launch where Robot moved the pointer, the physical double-click on the
declaration row produced no visible diff. The `pressed count=2 consumed=true` diagnostic and the `open=none` open-files
check came from different launches, so they are not combined as a physical failure. The physical double-click is still
unverified; #108 stays open for a same-launch click-through with the log checked.

### #111: summarized file rows

- **B1, B2 (double-click and Enter): partial.** On 2025.1, the summarized double-click opened
  `Changes[PreviewDiffFile]`, while the plain double-click opened `TabPreviewDiffVirtualFile`: different preview
  surfaces. The 2025.1 summarized Enter opened nothing, while the plain Enter opened its preview. On 2026.3, the
  physical summarized double-click opened an editor preview (a `SimpleDiffRequest`) and the plain row opened its own
  preview; the summarized preview appeared about 14 seconds after the click, after the first 4-second check missed it.
  The 2026.3 preview-off/diff-on Enter runs opened `Cart.java` for both. B1 and B2 are therefore partial, not a
  summary/plain match.
- **B3 (single-click preview).** Not verified. With
  `show.diff.preview.as.editor.tab.with.single.click=true`, a single click opened no preview for the summarized row
  or for the plain row on either IDE. This may be a tool-window mode or focus issue rather than a product difference,
  but the probe cannot tell.
- **B4 (arrow expansion).** Right expanded and Left collapsed the summarized row on both IDEs
  (`right expanded=true`, `left expanded=false`).
- **B5 (declaration rows): inconclusive.** The `DIFF` log lines predate the B5 dispatch and no new diff followed it, so
  they do not show that B5 opened a diff. Retest with every diff closed before the declaration action.
- **Directory and changelist rows.** The default tree grouped by changelist only, so there were no directory rows.
  Enabling directory grouping in the probe caused a tree-UI assertion, and a physical double-click on the changelist
  row left it collapsed (`expanded=false`); neither is a confirmed pass.

B1/B2 are partial, B3, B5 and the directory/changelist rows are unverified, and B4 passes. #111 stays open.

### #112 / PR #124: tree hide and filter

PR #124 was built from its branch (commit `27c6dff`) in the same worktree and checked with a second temporary probe; it
was not merged. The probe used a `Parser.java` change with `method parse() changed` and `method count() added`.

- **M1 (View Options placement): pass.** On 2025.1 and on IU-263.7307.200, `ChangesView.ViewOptions` existed and the
  `SmartDiff.ChangesTree` group was placed in it (`inViewOptions=true`, `inToolbar=false` on both). PR #124's updated
  description now says both IDEs expose View Options and the toolbar fallback is defensive only; this probe agrees.
- **Additional probe observations.** `analysisRevision` stayed `0` while `showChangesSummary` and
  `showChangesDeclarations` were toggled, so the display toggles do not invalidate analysis. The probe's tree dumps did
  not change after the toggles and explicit rebuild calls, so the visible rebuild for M2–M4 was not confirmed. With
  `hiddenChangesTreeChangeTypes={ADDED}`, the `Parser` summary stayed `1 changed · 1 added` with both rows
  (`class Parser`, `method parse() changed`, `method count() added`), so M6/M7 filter and hidden-count behavior were not
  confirmed.
- **Remaining #112 manual checks.** M2–M9 in PR #124's manual-check list remain: toggles rebuild without a comparison,
  Declarations off, Structural Summary off, the Settings page mirror, filter rules, hidden counts/all hidden, separate
  filters and persistence, and speed search.

M1 passes; M2–M9 remain manual. #112 and PR #124 stay open; PR #124 is not merged.

### Manual steps still needed

1. Start 2025.1 with `./gradlew runIde --args=<project>` and 2026.3 with the built zip installed; open the Git project.
2. **#108:** close every diff, expand the summarized Java file in Local Changes and double-click `class Cart` in the
   same launch. Expect the Changes diff with that outline row selected. Check `idea.log` for
   `Cannot call the platform's Changes diff action`.
3. **#111:** repeat with the preview setting on and off, on the summarized row and a plain row: double-click, Enter,
   single click, Right/Left, and the declaration rows with no diff open. Also check a directory row and a changelist row.
4. **#112:** M1's action placement is covered by the probe and PR #124's updated description; the visual eye-icon
   check is still outstanding. On both 2025.1 and 2026.3 click the eye icon and confirm Structural Summary, Declarations
   and Hide Change Types appear below the platform options. Then run M2–M9 from PR #124's manual-check list, including
   the `Parser` summary `1 changed · 1 added · 1 hidden` with `class Parser` still shown and `method count() added` hidden.
## 2026-11-07: Changes tree hide and filter, M2-M9

This run checked PR #124 at head `7a773ad` in both target IDEs with the real Changes tree and a real Git project. The
plugin was built with `./gradlew buildPlugin` and installed in isolated `idea.plugins.path` directories. The IDEs were
IntelliJ IDEA Community 2025.1.3 (`IC-251.26927.53`, `runIde`) and IntelliJ IDEA Ultimate 2026.3 (`IU-263.7307.200`,
installed from the cached `idea-2026.3-aarch64.dmg`).

The fixture had a changed and an added method under `Parser`, a signature change, a method moved between classes and
changed, a removed method, an added method, a formatting-only change, and a plain text file. A temporary startup probe
opened the eye icon and selected the real View Options actions; it was removed before this change was committed. The
Settings-page check used the real `SmartDiffConfigurable` component. The desktop was unlocked. The eye menu itself was
opened and its actions were selected through the popup's `ListPopupStep`; the "Hide Change Types" submenu could not be
opened by the probe, so its child actions were invoked from the same registered action group. No product code changed.

### Why the earlier probe saw no change

The earlier probe set the settings directly and then called `tree.rebuildTree()` immediately after
`notifyChangesTreeSettingsChanged()`. This trace shows that setting the value and publishing `SmartDiffSettings.CHANGED`
alone rebuilds the real tree within about 0.5 s: `SummaryChangeNode.summary` became empty while the node and its rows
stayed. The explicit `tree.rebuildTree()` is the difference in the earlier probe; it re-rendered the model built before
the setting changed and masked the event-driven refresh. The working path is `SmartDiffSettings.CHANGED` ->
`ChangesSummarySettingsListener` -> `refreshChangesView` -> `ChangesViewModifier.TOPIC`.

### M1: View Options

On both IDEs the eye button's action was `ChangesView.ViewOptions`, and the popup contained, in order:

```text
Directory
Module
Ignored Files
Structural Summary
Declarations
Hide Change Types
```

The three SMART Diff entries were below the platform's own options on both IDEs. M1 passes.

### M2 and M4: toggles

Selecting **Structural Summary** turned the grey text off while the declaration rows stayed
(`SummaryChangeNode summary= children=1`); selecting it again restored the text. Selecting **Declarations** removed the
rows (`children=0`) while the summary text stayed; selecting it again restored the rows. The model root changed on each
action and the analysis stamp stayed `0`; the rebuild was immediate and no comparison progress appeared. M2 and M4 pass.

### M3: Declarations off

With Declarations off every summarized file was a leaf (`children=0`) with its summary text still shown; turning it on
restored the rows. The double-click and Enter behavior on the now-leaf row was not re-driven here; it depends on the
open #111 checks. M3 is partial.

### M5: Settings page

`SmartDiffConfigurable` exposed the two checkboxes and the separate "Hide from the Changes tree" group. Clicking
"Show structural summary in the Changes tree" changed `showChangesSummary` (`summaryOff=false`, `summaryOn=true` after
the second click), and the second "Changed" checkbox set `hiddenChangesTreeChangeTypes=[CHANGED]` while
`hiddenChangeTypes` stayed empty. M5 passes at the component level; the Settings dialog itself was not opened.

### M6: filter rules

- **Added:** `Parser` showed `1 changed · 1 added · 1 hidden`, kept `class Parser` and `method parse() changed`, and
  hid `method count() added`; `MovedTarget` showed `1 added · all hidden` with no rows.
- **Changed:** `Signature` showed `1 changed · all hidden` (the signature change is hidden with changed); `Parser`
  kept the shown added child under the label-less `class Parser` container; the `AddRemove` row
  `rename candidate, changed` stayed, as a rename candidate is never hidden; `MovedTwo` stayed because its
  `moved, changed` row still has moved shown.
- **Removed:** `MovedSource` showed `1 removed · all hidden`.
- **Moved:** `MovedTwo` stayed because its `moved, changed` row still has changed shown; this covers "stays while
  either type is shown". Hiding both moved and changed at once was not run.
- **Formatting-only:** `Formatting` showed `2 formatting-only · all hidden`.

The uncertain and unanalyzed never-hidden rows were not produced by this fixture; only the rename-candidate case was
observed. M6 passes for changed, added, removed, moved and formatting-only, with those two cases still manual.

### M7: hidden counts and all hidden

The `Parser` summary was `1 changed · 1 added · 1 hidden` with its full counts. `MovedTarget` and `Formatting` kept
their file rows, had no declaration rows, and ended with `· all hidden`. Commit inclusion of an all-hidden file was not
checked. M7 is partial.

### M8: separate filters and persistence

On 2025.1, hiding `Added` in the tree left `hiddenChangeTypes` empty and persisted across a restart:
`KEEP summary=true declarations=true hidden=[ADDED] outlineHidden=[] revision=0`, with the `Parser` row still
`1 changed · 1 added · 1 hidden`. The 2026.3 restart and the visual outline comparison were not run. M8 is partial.

### M9: speed search

Not driven. Dispatching the search text to the tree selected no row in either the baseline or the filtered/declarations
off states, so this run cannot tell whether the speed search works. M9 remains manual.

### Remaining manual checks

- M3 the no-expand-arrow detail with Declarations off; the open behavior passes.
- M6 uncertain/unanalyzed rows and hiding moved and changed together.
- M7 commit inclusion of an all-hidden file (now passed 2026-11-10).
- M8 the 2026.3 restart and the outline visual comparison.
- M9 speed search (now passed 2026-11-10).

## 2026-11-05: engine 9 relationship benchmark

`DeclarationEngine.VERSION` 9 includes the assignment and container fixes, so the engine-8 confidence counts are not
assumed to carry over. `RelationshipBenchmarkTest` was run over the existing corpus on this branch:

```shell
./gradlew test --tests '*RelationshipBenchmarkTest*' \
  -Psmartdiff.relationships.corpus=src/test/testData/relationships-corpus-full.txt \
  -Psmartdiff.relationships.gate=no-new-wrong-pairs \
  -Psmartdiff.relationships.baseline=src/test/testData/relationships-baseline/report.json
```

**Result:** 424 cases (304 checked-in cases and 120 real commits), precision 1.000 and recall 0.826, with no wrong or
forced pair; the gate passed. The 89 rename relationships are 69 high (77.5%), 20 medium and 0 low: Java 19 high and 5
medium, Kotlin 18 and 3, Scala 2 17 and 6, Scala 3 15 and 6. The engine-9 counts therefore equal the engine-8 record on
this corpus.

This run is **not** the [relationships/04](specs/relationships/04-rename-grouping.md) R18 first gate: the list has no
usage-grouping cases, so by R9/R18 it is a smoke run for the usage gate. The current harness does not count that category
yet, which is why its own report says complete; the first gate is the 440-case corpus with the 16 usage-grouping
fixtures (320 checked-in cases and 120 real commits), and each fixture adds one high rename, so that gate has 105
renames: 85 high, 20 medium and 0 low. The report is in `build/reports/smartdiff-relationships/`.

## 2026-11-05: Lazy fallback diff and the 2026.3 declaration path

[changes-tree/02](specs/changes-tree/02-changes-tree-declarations.md) R16 now opens a lazy `DiffRequestProducer`, so the fallback reads revision content off the UI thread. The test `test the fallback loads revision content off the EDT` in `ChangesSummaryTest` uses a revision stub that fails if content is read on the EDT. Run it with:

```shell
./gradlew test --tests '*ChangesSummaryTest*'
```

**2026.3 sandbox:** the installed `idea-2026.3-aarch64.dmg` from the Gradle cache is IntelliJ IDEA Ultimate `IU-263.7307.200`. `./gradlew buildPlugin` produced `build/distributions/smart-diff-0.2.0.zip`; it was unpacked into an isolated `idea.plugins.path` and started with isolated `idea.config.path`, `idea.system.path` and `idea.log.path`. The log records the plugin:

```text
INFO - #c.i.p.i.b.AppStarter - Loaded custom plugins: SMART Diff (io.github.agadek.smartdiff, 0.2.0)
```

A temporary `com.intellij.postStartupActivity` (removed before the commit) ran on the EDT, built a `SummaryChangeNode` with a `DeclarationNode` for a synthetic change, and called `DeclarationNodeAction.handleDoubleClick`, the same handler a double-click and Enter reach. The log records:

```text
INFO - #io.github.agadek.smartdiff.ui.changes.ValidationProbe - VALIDATION_PROBE declaration double-click shown=true rootChildren=1
INFO - #c.j.p.c.BeforeFileOpenLoggerListener - beforeFileOpened Diff
INFO - #c.j.p.c.BeforeFileOpenLoggerListener - fileOpened Diff
```

There is no `Cannot call the platform's Changes diff action` warning, so the platform `ShowDiffAction` path ran rather than the R16 fallback, and the diff opened. This is a programmatic call of the same handler, not a mouse double-click: UI automation is not permitted in this environment, so a click-through of the tree on a local project is still a manual check. Issue #108 stays open for that check.

## 2026-11-05: Changes tree file rows

[changes-tree/02](specs/changes-tree/02-changes-tree-declarations.md) R17 to R20 make a summarized file row open like a
file without a summary. The desktop session was locked, so the check was a temporary startup probe in the real IDE
rather than a physical mouse click; the probe drove the same mouse and key events the platform receives and was removed
before the change was committed.

**2025.1:** `./gradlew runIde` started IntelliJ IDEA Community 2025.1.3 (IC-251.26927.53) with the built plugin. The
probe found the real Changes tree with the plugin's tree setup installed and the platform's
`ChangesViewToolWindowPanel` handler wrapped. Enter on the summarized file row opened the editor diff preview
(`TabPreviewDiffVirtualFile`), and Enter on a declaration row opened the Changes diff.

**2025.1 double-click note:** `ChangesViewToolWindowPanel` calls
`EditSourceOnDoubleClickHandler.isToggleEvent` before its diff handler. On a non-leaf summarized row that returns
true, because `ChangesListView.getToggleClickCount()` is 2, so the platform handler cannot open the diff even when
the tree's own toggle is suppressed. The plugin now opens a summarized row through the platform setting (Changes
diff, editor preview or source) and a declaration row through `DeclarationNodeAction`; the physical double-click on
2025.1 remains for the unlocked-desktop click-through. The probe recorded:

```text
PROBE ready handler=ChangesTreeSetup$ChangesDoubleClickHandler platform=ChangesViewManager$ChangesViewToolWindowPanel$$Lambda
PROBE result events=[STEP file-enter, handler-enter, viewer title=null, viewer title=Cart.java ... [Changes],
  ... STEP declaration-enter, file TabPreviewDiffVirtualFile, viewer ... [Changes], file Diff ChainDiffVirtualFile]
```

**2026.3:** the installed IU-263.7307.200 IDE loaded the same plugin. The probe found the tree with the platform's
`ChangesViewInputHandler` wrapped. Double-click reached that handler for both a summarized file row and a plain file
row, and Enter on a declaration row opened the Changes diff. The locked session created no diff window for either file
row; the plain row behaved the same, so the summarized row uses the same platform path.

## 2026-11-05: Scala plugin version in the engine version

[relationships/02](specs/relationships/02-relationship-model.md) R24 adds the Scala plugin's version to the declaration
engine version, so a Scala plugin update changes the version. The version test used to accept `Scala unknown`, which
passes even when the lookup never finds the Scala plugin's descriptor. The lookup now reads every
`META-INF/plugin.xml` resource on the Scala language's classloader and takes the version of the descriptor whose id is
`org.intellij.scala`, because a test's shared classloader answers the single-resource lookup with another plugin's
descriptor.

**Unit test:** `DeclarationEngineTest` has a descriptor test over a sample Scala `plugin.xml`, a descriptor with another
plugin's id and one without a version, and its live version test now compares the engine version with
`PluginManagerCore.getPlugin(PluginId.getId("org.intellij.scala"))?.version` and fails when the Scala part reads
`unknown`. Before the fix, the shared test classloader gave `8 (251.26927.53; Scala unknown)`; after it, the same test
gives `8 (251.26927.53; Scala 2025.1.32)`. Run with:

```shell
./gradlew test --tests '*DeclarationEngineTest*'
```

**Sandbox check:** `./gradlew runIde` started IntelliJ IDEA Community 2025.1.3 with the built plugin and the pinned
Scala plugin 2025.1.32. A temporary application lifecycle listener logged `DeclarationEngine(null).version` once at
startup and was removed before the change was committed; `idea.log` recorded:

```text
SCALA_VERSION_PROBE 8 (251.26927.53; Scala 2025.1.32)
```

The log is at `.intellijPlatform/sandbox/smart-diff/IC-2025.1.3/log/idea.log`. So the live version is not `unknown`,
and a Scala plugin update changes the engine version.

## 2026-11-04: relationship model migration

[relationships/02](specs/relationships/02-relationship-model.md) moves the facts the declaration engine already reports
into `ComparisonResult.relationships`; the `ChangeNode` rename, move, kind change and extraction fields are computed
from that list. This run proves the move changes nothing the plugin shows and no pair the engine finds.
`DeclarationEngine.VERSION` is 7, and the engine names the Scala plugin's version too, for example
`7 (251.26927.53; Scala 2025.1.32)`.

**Corpus validation:** `CorpusValidationTest` over `corpus.txt` in the clone set (okhttp, guava, commons-lang, Exposed,
moshi, spring-petclinic), the same list as the earlier runs. 1279 files from 6 clones, 97 flagged. The `summary.tsv`
lists the same files, flags and hunk counts as a run of `main`'s code on the same machine, including the 4 extraction
near misses and the 55 rename candidates. `report.md` diagnoses the same files, with one diagnostic line whose
extraction sources follow the outline's order, largest covered share first, rather than the relationship order, and
with the per-file timings. Reports in `build/reports/smartdiff-validation/`.

**Merge validation:** `CorpusValidationTest` over `merges-2026-11-02.txt`: 275 files from 121 merge commits, 2 files
missing from a parent or the base. Flags: 49 `both-sides-clean`, 12 `conflict-one-side`, 6 `status`; coverage Java 50,
Kotlin 67, Scala 2 117 and Scala 3 41 files. The `summary.tsv` lists the same files, flags and hunk counts as a run of
`main`'s code, and `report.md` diagnoses the same files, apart from the timings. The
[2026-11-02 rerun](#2026-11-02-merge-validation-rerun) records 50 `both-sides-clean`: the
one-file difference comes from the later merge-validation commits that judge moved sides and unchanged children, not
from this change, and `main`'s code gives 49 on the same list too. Reports in
`build/reports/smartdiff-validation/merge/`.

**Relationship benchmark, both gates:** the run is the full list,
`src/test/testData/relationships-corpus-full.txt`, against the unchanged
[2026-11-02 baseline](#2026-11-02-relationship-benchmark-baseline), 424 cases (304 checked-in cases and 120 real
commits). Both gates pass:

- `no-new-wrong-pairs`: no new wrong or forced pair; there is no wrong or forced pair at all.
- `tolerance=0`: no lower precision or recall for any corpus and kind than the baseline.

Precision is 1.000 and recall 0.826 overall, and every `(corpus, kind)` pair has the same true positives, false
positives, false negatives, precision and recall as the baseline; the 42 missed relationships are the same list. So no
benchmark difference needed an explanation: no MOVE or KIND_CHANGE pair in the corpus has old and new signatures that
differ, and no extraction source changed its name or signature either. The corpus revision is `87588c7829c5`, the
baseline's, because no label or clone changed. The policy is the default, high `0.85` and medium `0.7`.

### Reported relationships by confidence

The benchmark now reads `ComparisonResult.relationships` and counts the reported relationships of each kind by
confidence (relationships/02 R33). The scale comes from the rename similarity; a move, a kind change and an extraction
are high by rule.

| Corpus | Kind | HIGH | MEDIUM | LOW |
| --- | --- | --- | --- | --- |
| Java | RENAME | 18 | 6 | 0 |
| Java | MOVE | 9 | 0 | 0 |
| Java | KIND_CHANGE | 3 | 0 | 0 |
| Java | EXTRACT | 20 | 0 | 0 |
| Java | INLINE | 0 | 0 | 0 |
| Kotlin | RENAME | 18 | 3 | 0 |
| Kotlin | MOVE | 10 | 0 | 0 |
| Kotlin | KIND_CHANGE | 3 | 0 | 0 |
| Kotlin | EXTRACT | 12 | 0 | 0 |
| Kotlin | INLINE | 0 | 0 | 0 |
| Scala 2 | RENAME | 17 | 6 | 0 |
| Scala 2 | MOVE | 11 | 0 | 0 |
| Scala 2 | KIND_CHANGE | 4 | 0 | 0 |
| Scala 2 | EXTRACT | 12 | 0 | 0 |
| Scala 2 | INLINE | 0 | 0 | 0 |
| Scala 3 | RENAME | 15 | 6 | 0 |
| Scala 3 | MOVE | 10 | 0 | 0 |
| Scala 3 | KIND_CHANGE | 4 | 0 | 0 |
| Scala 3 | EXTRACT | 12 | 0 | 0 |
| Scala 3 | INLINE | 0 | 0 | 0 |

**What stays the same:** the golden fixtures, the merge fixtures, `OutlineModelTest` and the Changes tree tests pass with
no fixture change. The `extracted from …` note keeps the source as the matched node shows it, so the note names the same
name and signature as before. The baseline report is not replaced; [relationships/03](specs/relationships/03-relationship-matching.md)
compares against the [2026-11-02 baseline](#2026-11-02-relationship-benchmark-baseline).

The report is in `build/reports/smartdiff-relationships/summary.tsv`, `report.md` and `report.json`.

## 2026-11-04: relationship matching

[relationships/03](specs/relationships/03-relationship-matching.md) replaces the greedy rename pass with a scored,
whole-file assignment (R1 to R13). `DeclarationEngine.VERSION` is 8. The rename weights are
`content 0.83, name 0.03, parameter types 0.05, context 0.03, order 0.06`, and the default confidence policy is
`high = 0.82, medium = 0.7`. The 2026-11-05 retune restores the original rename-plus-reorder fixture (`total` reordered,
body changed with content 0.75); the earlier weights left it below the floor, so they were rejected.

### Tuning run

The tuning run scores the tuning split only; all 120 real-commit labels are held-out, so the run has 202 tuning cases.
The 2026-11-02 baseline has 138 labelled pairs on the same split, and this run has the same 138, so the split is the
baseline's. The full 0.70 to 1.00 table is in the pull request; the rows that decide the value are:

| High threshold | High pairs | Correct high | High precision | Coverage |
| --- | --- | --- | --- | --- |
| 0.70 | 57 | 57 | 1.000 | 1.000 |
| 0.71 | 55 | 55 | 1.000 | 0.965 |
| 0.72 | 53 | 53 | 1.000 | 0.930 |
| 0.73 | 51 | 51 | 1.000 | 0.895 |
| 0.74 | 49 | 49 | 1.000 | 0.860 |
| 0.79 | 45 | 45 | 1.000 | 0.789 |
| 0.81 | 45 | 45 | 1.000 | 0.789 |
| **0.82** | **43** | **43** | **1.000** | **0.754** |
| 0.83 | 41 | 41 | 1.000 | 0.719 |
| 0.91 | 33 | 33 | 1.000 | 0.579 |
| 0.97 to 1.00 | 0 | 0 | 1.000 | 0.000 |

`0.82` is the highest value that keeps precision at least 95% and three quarters of the 57 correct tuning renames high;
`0.83` is below three quarters. The value replaces the starting `0.85`.

The weight runs are tuning-only too. The first column is content, name, parameter types, context and order:

| Weights | Tuning RENAME TP/FN | Result |
| --- | --- | --- |
| 0.50, 0.15, 0.15, 0.10, 0.10 | 41/16 | rejected: loses 16 correct renames; the starting table does not pair the signature-change cases |
| 0.80, 0.05, 0.05, 0.05, 0.05 | 49/8 | rejected: 8 rename-with-signature-change cases are below the floor |
| 0.85, 0.05, 0.05, 0.025, 0.025 | 53/4 | rejected: one signature-change case stays below the floor |
| 0.75, 0.05, 0.05, 0.05, 0.10 | 53/4 | rejected: Kotlin and Scala 3 signature-change cases stay below the floor |
| 0.80, 0.04, 0.04, 0.04, 0.08 | 55/2 | rejected: the Kotlin signature-change cases stay below the floor |
| 0.82, 0.03, 0.03, 0.04, 0.08 | 57/0 | rejected: keeps the tuning renames but the original content-0.75 fixture stays below the floor |
| 0.82, 0.04, 0.04, 0.03, 0.07 | 57/0 | rejected: the original content-0.75 fixture stays below the floor |
| 0.90, 0.02, 0.02, 0.02, 0.04 | 57/0 | rejected: pairs an unrelated removed and added property in the corpus validation |
| **0.83, 0.03, 0.05, 0.03, 0.06** | **57/0** | **chosen**: every tuning rename, the original content-0.75 fixture, and no changed corpus pair outside the intended two files |

### Relationship benchmark, both gates

The run is the full list, `src/test/testData/relationships-corpus-full.txt`, against the unchanged
[2026-11-02 baseline](#2026-11-02-relationship-benchmark-baseline), 424 cases (304 checked-in cases and 120 real
commits). Both gates pass:

- `no-new-wrong-pairs`: no wrong or forced pair; there is no wrong or forced pair at all.
- `tolerance=0`: no lower precision or recall for any corpus and kind than the baseline.

Precision is 1.000 and recall 0.826 overall. Every `(corpus, kind)` row has the same true positives, false positives,
false negatives, precision and recall as the baseline; the 42 missed relationships are the same list. So the assignment
adds no new correct pair and loses none on this corpus. A low-confidence relationship is not scored: the run has none
on this corpus, and the benchmark test checks that a low relationship is counted only in the confidence table.

| Corpus | Kind | TP | FP | FN | Precision | Recall |
| --- | --- | --- | --- | --- | --- | --- |
| Java | RENAME | 24 | 0 | 1 | 1.000 | 0.960 |
| Java | MOVE | 9 | 0 | 0 | 1.000 | 1.000 |
| Java | KIND_CHANGE | 3 | 0 | 0 | 1.000 | 1.000 |
| Java | EXTRACT | 20 | 0 | 14 | 1.000 | 0.588 |
| Java | INLINE | 0 | 0 | 3 | n/a | 0.000 |
| Kotlin | RENAME | 21 | 0 | 2 | 1.000 | 0.913 |
| Kotlin | MOVE | 10 | 0 | 0 | 1.000 | 1.000 |
| Kotlin | KIND_CHANGE | 3 | 0 | 0 | 1.000 | 1.000 |
| Kotlin | EXTRACT | 12 | 0 | 4 | 1.000 | 0.750 |
| Kotlin | INLINE | 0 | 0 | 3 | n/a | 0.000 |
| Scala 2 | RENAME | 23 | 0 | 0 | 1.000 | 1.000 |
| Scala 2 | MOVE | 11 | 0 | 3 | 1.000 | 0.786 |
| Scala 2 | KIND_CHANGE | 4 | 0 | 0 | 1.000 | 1.000 |
| Scala 2 | EXTRACT | 12 | 0 | 3 | 1.000 | 0.800 |
| Scala 2 | INLINE | 0 | 0 | 3 | n/a | 0.000 |
| Scala 3 | RENAME | 21 | 0 | 0 | 1.000 | 1.000 |
| Scala 3 | MOVE | 10 | 0 | 0 | 1.000 | 1.000 |
| Scala 3 | KIND_CHANGE | 4 | 0 | 0 | 1.000 | 1.000 |
| Scala 3 | EXTRACT | 12 | 0 | 3 | 1.000 | 0.800 |
| Scala 3 | INLINE | 0 | 0 | 3 | n/a | 0.000 |

The confidence counts move one Java rename from medium to high because of the lower high threshold; every other row is
the same as the [2026-11-04 relationship model run](#reported-relationships-by-confidence). The report is in
`build/reports/smartdiff-relationships/summary.tsv`, `report.md` and `report.json`.

### Corpus validation

`CorpusValidationTest` over `two-sided-2026-11-04.txt`: 1970 files from 386 commits, 1968 `ANALYZED` and 2 `PARTIAL`,
no fallback, no `hidden` or `empty` flag. 125 files are flagged, with the same counts as the
[2026-11-04 two-sided rerun](#2026-11-04-two-sided-corpus-rerun) except `rename` 26 (was 29) and `rename-candidate`
61 (was 59). Comparing every `summary.tsv` row with that run, six fields changed in three rows, on two files:

| File | Commit | Change | Review |
| --- | --- | --- | --- |
| guava `android/guava-tests/test/com/google/common/collect/AbstractBiMapTest.java` | `67b6ad17db` | `testIdentityKeySetIteratorRemove` → `testEntryNotAccessedAfterKeySetIteratorRemove` and `testIdentityEntrySetIteratorRemove` → `testEntryNotAccessedAfterEntrySetIteratorRemove` are now rename candidates instead of removed and added; reported 15 → 13; flag `rename` → `rename-candidate` | right: the same two tests were renamed and their bodies changed from `IdentityHashMap` to the new `InvalidatingEntryMap` |
| guava `guava-tests/test/com/google/common/collect/AbstractBiMapTest.java` | `67b6ad17db` | the same change in the second copy | right |
| spring-petclinic `src/test/java/org/springframework/samples/petclinic/owner/PetControllerTests.java` | `37c7f98bf1` | `testProcessCreationFormWithBlankName` → `processCreationFormWithBlankName` is now a rename candidate instead of removed and added; reported 11 → 10; flags `rename,rename-candidate` → `rename-candidate` | right: the method was renamed by dropping the `test` prefix and its body is unchanged |

No other row changed its status, hunks, reported count, formatting-only count, flags or dialect. The rename notes on
the remaining rows are the recorded ones; no wrong row or pair was found.

**Time:** the overall median is 7 ms and the 95th percentile 74 ms, against 7 ms and 80 ms recorded. The slowest file
takes 572 ms (zio `ZIO.scala`), against 599 ms. All 1970 files take 41.0 s, against 43.0 s. By dialect, the median is
4 ms for Java and Kotlin, 23 ms for Scala 2 and 16 ms for Scala 3; the slowest file in every group is below the 5 s
analysis limit (140 ms, 572 ms and 352 ms).

### Merge validation

`CorpusValidationTest` over `merges-2026-11-02.txt`: 275 files from 121 merge commits, 2 files missing from a parent
or the base. Flags: 49 `both-sides-clean`, 12 `conflict-one-side`, 6 `status`; coverage Java 50, Kotlin 67, Scala 2
117 and Scala 3 41 files. The `summary.tsv` matches the
[2026-11-04 relationship model run](#2026-11-04-relationship-model-migration): the same files, flags, hunk counts and
diagnostics, apart from the timings (merge median 29 ms, the same as the recorded 29 ms). The one-file difference from the
[2026-11-02 rerun](#2026-11-02-merge-validation-rerun), `commons-lang` `StringEscapeUtilsTest.java` not being
`both-sides-clean`, is the one that section already explains: later merge-validation commits judge moved sides and
unchanged children, and the fix is not part of the matcher. Reports in `build/reports/smartdiff-validation/merge/`.

**Golden fixtures:** `GoldenFixturesTest`, `MergeFixturesTest`, `OutlineModelTest` and the Changes tree tests pass with
no fixture change, so no golden row changed (R17). The high-confidence rename keeps the rename-candidate mark, as
decided, so the outline does not change.

The corpus reports are in `build/reports/smartdiff-validation/summary.tsv` and `report.md`; the relationship benchmark
reports are in `build/reports/smartdiff-relationships/summary.tsv`, `report.md` and `report.json`.

## 2026-11-04: two-sided corpus rerun

This is the full two-sided run the 0.2.0 release gate in [RELEASING.md](RELEASING.md) step 3 asks for. It supersedes the
[partial rerun](#2026-11-04-two-sided-corpus-partial-rerun) below: it adds zio, which that run lacked, and records every
clone's commit.

**Corpus:** the [Java and Kotlin list](#2026-10-22-before-010) and the [Scala list](#2026-10-22-scala), with every clone's
HEAD pinned so the run can be replayed. `CorpusValidationTest` appends `-- *.java *.kt *.scala` to each line, so the lines
carry no pathspec; that is also why the Scala lines take the last 40 or 80 commits touching one of the three languages and
then compare their modified files (145 of the recorded 160 had one). `/src/...` stands for the clone location on the
machine running the validation:

```text
/src/okhttp --no-merges --max-count=40 2b6399483639405e9277d33a3a1d355d5fabda1c
/src/guava --no-merges --max-count=40 b157643c41f9ee6a38732b4fa1a590ba187912d9
/src/commons-lang --no-merges --max-count=40 b9b30efb01e861a16503232bb96b684107e73199
/src/Exposed --no-merges --max-count=40 09f814c61c22851b76840ccb65c1ac2c4db97452
/src/moshi --no-merges --max-count=40 889013ec2edb8d8034902662a1dc8c4f3b3f8111
/src/spring-petclinic --no-merges --max-count=40 500158f732419217507c7656904b8e6aa1bcc0d6
/src/cats --no-merges --max-count=40 e28985fe2a0d7123a8fb84cbb70c72b5e3d935ca
/src/zio --no-merges --max-count=80 df4c5b29ddaa1df8a7ffe122cd5b5d783b60c706
/src/scala3 --no-merges --max-count=40 3e003afbf3854d9b3189a51a47258d0b9e31e792
```

| Clone | HEAD | Selected commits | With a modified file | Files |
| --- | --- | --- | --- | --- |
| okhttp | `2b6399483639405e9277d33a3a1d355d5fabda1c` | 40 | 37 | 159 |
| guava | `b157643c41f9ee6a38732b4fa1a590ba187912d9` | 40 | 40 | 297 |
| commons-lang | `b9b30efb01e861a16503232bb96b684107e73199` | 40 | 39 | 75 |
| Exposed | `09f814c61c22851b76840ccb65c1ac2c4db97452` | 40 | 39 | 273 |
| moshi | `889013ec2edb8d8034902662a1dc8c4f3b3f8111` | 40 | 40 | 301 |
| spring-petclinic | `500158f732419217507c7656904b8e6aa1bcc0d6` | 40 | 39 | 174 |
| cats | `e28985fe2a0d7123a8fb84cbb70c72b5e3d935ca` | 40 | 40 | 307 |
| zio | `df4c5b29ddaa1df8a7ffe122cd5b5d783b60c706` | 80 | 72 | 127 |
| scala3 | `3e003afbf3854d9b3189a51a47258d0b9e31e792` | 40 | 40 | 257 |

The six Java and Kotlin clones are at the commits the [2026-11-02 baseline](#2026-11-02-relationship-benchmark-baseline)
records and give the [2026-10-23 run's](#2026-10-23-extraction-detection) 234 commits and 1279 files. cats is at its
recorded head and gives 307 files. zio and scala3 take a different window than the one recorded on 2026-10-22, whose heads
were not recorded: zio gives 80 selected commits, 72 with a modified file and 127 files, against 118 files recorded;
scala3 at the commit the [2026-11-02 baseline](#2026-11-02-relationship-benchmark-baseline) pins gives 257 files, against
171. The zio clone is shallow at depth 1000 (`git rev-list --count HEAD` is 1000), and all 80 selected commits have their
parent in that history, so no commit was skipped for a missing parent. The 8 selected commits without a modified file
contribute no rows because the harness compares modified files only. So the Java and Kotlin half is the recorded set and
the Scala half is not; the comparison below says which counts can be compared.

**Versions:** engine `smartdiff.declarations` 7, named `7 (251.26927.53; Scala 2025.1.32)`; IDE 2025.1.3, build
`251.26927.53`; Scala plugin 2025.1.32; JVM 21.0.9; macOS 15.7.7 on arm64.

**Result:** 1970 files from 386 commits: 1279 Java and Kotlin (97 flagged), 307 cats (2), 127 zio (13) and 257 scala3
(13). 1968 are `ANALYZED` and 2 `PARTIAL`; none fell back to the native diff. No file has `hidden` or `empty`: every
difference lies inside a reported change, and every changed text has one. 125 files are flagged:

| Flag | Java and Kotlin | Scala | All |
| --- | --- | --- | --- |
| `extraction` | 10 | 5 | 15 |
| `extraction-near-miss` | 4 | 4 | 8 |
| `noisy` | 12 | 11 | 23 |
| `rename` | 21 | 8 | 29 |
| `rename-candidate` | 55 | 4 | 59 |
| `same-name` | 1 | 1 | 2 |
| `status` (`PARTIAL`) | 0 | 2 | 2 |
| `uncertain` | 1 | 0 | 1 |
| **Flagged files** | **97** | **28** | **125** |

The 15 extraction files link 19 added declarations: 14 in the Java and Kotlin half and 5 in zio. The 8 near-miss files are
the recorded rows with unchanged shares: guava `Maps.java` (both copies) `lastEntry` ← `descendingEntryIterator` 0.56/0.90,
Exposed `EntityCache.kt` `trimToFirst` ← `maxEntitiesToStore` 0.54/0.89, moshi `-MoshiKotlinTypesExtensions.kt`
`subtypeOf`/`supertypeOf` 0.55/0.94, and zio `package.scala` `make` ← `live` 0.58/0.98, `ZTestLogger.scala` `apply` ← `make`
0.63/1.00, `Annotations.scala` `make` ← `live` 0.85/0.64 and `TestRandom.scala` `make` ← `make` 0.82/0.67.

**Comparison with the 2026-10-23 run:** the Java and Kotlin half reproduces it exactly. It has the same 1279 files and 97
flagged files, and the same count for every flag: `extraction` 10, `extraction-near-miss` 4, `noisy` 12, `rename` 21,
`rename-candidate` 55, `same-name` 1 and `uncertain` 1. The 10 extraction files and 4 near-miss files are the recorded
ones, and the recorded review of those flags still applies. The Scala half cannot be compared file by file, because the
zio and scala3 windows still differ (zio has 127 files against 118, scala3 257 against 171); its 691 files include 28
flagged files, all in the recorded kinds:

| Scala flag | 2026-10-23 (596 files) | 2026-11-04 (691 files) |
| --- | --- | --- |
| `status` | 1 | 2 |
| `noisy` | 5 | 11 |
| `rename` | 9 | 8 |
| `rename-candidate` | 4 | 4 |
| `same-name` | 0 | 1 |
| `extraction` | 8 | 5 |
| `extraction-near-miss` | 4 | 4 |
| **Flagged files** | **29** | **28** |

No flag kind is new. The 28 Scala files were each reviewed:

| File | Commit | Flags | Review |
| --- | --- | --- | --- |
| cats `core/src/main/scala/cats/FlatMap.scala` | `3a2a2304` | `rename-candidate` | right: `FoldableFlatMap` → `AbstractFoldableFlatMap`; recorded |
| cats `core/src/main/scala/cats/NonEmptyReducible.scala` | `503d4887` | `noisy` | right: the class split into a trait and its members moved; recorded |
| zio `test/shared/src/main/scala/zio/test/TestAspect.scala` | `948a3d50` | `noisy` | right: five GraalVM aspects added |
| zio `core/shared/src/main/scala/zio/FiberRefs.scala` | `fda16f73` | `rename` | right prompt: `needsTransformWhenForked` → `needTransformWhenForked`, rewritten; recorded judgement call |
| zio `test/shared/src/main/scala/zio/test/package.scala` | `b1bd5e47` | `extraction-near-miss` | recorded: `make` ← `live` 0.58/0.98 |
| zio `core/shared/src/main/scala/zio/Supervisor.scala` | `76820f7f` | `extraction` | right: `fibersIn` extracted; recorded |
| zio `test/shared/src/main/scala/zio/test/ZTestLogger.scala` | `76820f7f` | `extraction-near-miss` | recorded: `apply` ← `make` 0.63/1.00 |
| zio `test/shared/src/main/scala/zio/test/Annotations.scala` | `da2aab5c` | `extraction-near-miss` | recorded: `make` ← `live` 0.85/0.64 |
| zio `test/shared/src/main/scala/zio/test/TestClock.scala` | `da2aab5c` | `extraction` | right: `make` extracted from `live` |
| zio `test/shared/src/main/scala/zio/test/TestConsole.scala` | `da2aab5c` | `extraction` | right: `make` extracted from `make` |
| zio `test/shared/src/main/scala/zio/test/TestRandom.scala` | `da2aab5c` | `extraction-near-miss` | recorded: `make` ← `make` 0.82/0.67 |
| zio `specs/snippet-check/showcase.scala` | `b7d39ee9` | `rename`, `rename-candidate`, `noisy` | right: rewritten; recorded |
| zio `core/shared/src/main/scala/zio/Queue.scala` | `efd715d7` | `extraction` | right: `offerToTaker` extracted from `tryOffer` |
| zio `core/jvm-native/src/main/scala/zio/internal/OneShot.scala` | `0ed7e33d` | `extraction` | right: `tryGet(Long)` extracted from `get(Long)`, which now delegates to it |
| zio `concurrent/src/main/scala/zio/concurrent/CyclicBarrier.scala` | `01ec1b45` | `rename` | prompt only: rewritten on promises and a semaphore, no rename; recorded as right: rewritten |
| scala3 `compiler/src/dotty/tools/dotc/config/ScalaSettings.scala` | `a3a50265` | `noisy` | explained limit: the abstract class became a type alias and is not paired, so its members show as removed |
| scala3 `compiler/src/dotty/tools/dotc/config/Settings.scala` | `a3a50265` | `rename` | prompt only: dead code removed and helpers added; no rename is shown |
| scala3 `tests/neg/i7746.scala` | `878f4dba` | `status` | `PARTIAL`: an intentionally invalid negative test |
| scala3 `compiler/src/dotty/tools/dotc/classpath/ClassPathFactory.scala` | `32e78d4f` | `same-name` | explained limit: the class became an object and is not paired; `sourcesInPath` and `classesInPath` gained parameters |
| scala3 `library/src/scala/collection/immutable/LazyListIterable.scala` | `d708ca17` | `status` | `PARTIAL`: capture-set syntax `Function0[_]^{this}` |
| scala3 `compiler/src/dotty/tools/dotc/core/Definitions.scala` | `82f931c0` | `rename`, `noisy` | right: `NullMarkedAnnots` → `NullMarkedAnnot`, `NullUnmarkedAnnots` → `NullUnmarkedAnnot`, `KotlinMetadataAnnot` added |
| scala3 `compiler/src/dotty/tools/dotc/core/ImplicitNullInterop.scala` | `82f931c0` | `rename` | right: `ownerNullMarking` replaced by `nullMarking`, with helpers added |
| scala3 `compiler/src/dotty/tools/dotc/core/classfile/ClassfileConstants.scala` | `82f931c0` | `noisy` | right: 14 constants added |
| scala3 `tests/explicit-nulls/neg/nullmarked/J.java` | `82f931c0` | `rename`, `rename-candidate`, `noisy` | right: the test was rewritten; `innerGet` → `get` is a rename candidate |
| scala3 `tests/explicit-nulls/neg/nullmarked/S.scala` | `82f931c0` | `rename`, `rename-candidate`, `noisy` | right: the test was rewritten; `a`/`b`/`c` → `j5`/`j6`/`j7` are rename candidates |
| scala3 `tests/explicit-nulls/neg/nullmarked-separate/S_3.scala` | `477509b0` | `noisy` | right: five test functions added |
| scala3 `tests/explicit-nulls/neg/nullmarked/S.scala` | `477509b0` | `noisy` | right: five test functions added |
| scala3 `compiler/src/dotty/tools/dotc/util/MutableSet.scala` | `0033a28d` | `noisy` | right: six implementations added |

Two `rename` prompts do not correspond to a rename: `Settings.scala` (dead code removed and helpers added) and
`CyclicBarrier.scala` (rewritten). The `rename` flag is the coarse removed-plus-added prompt, not a claim in the outline,
and neither file shows a rename pair; the recorded Java and Kotlin review describes most of its 21 `rename` files the same
way. The other `rename` flags name real replacements, and the shown rename candidates were checked. No wrong row or pair
was found in the reviewed files.

**Time:** the median is 4 ms for Java and Kotlin, the recorded value, and 20 ms for Scala, against 22.5 ms with extraction
detection in the recorded run. The overall median is 7 ms and the 95th percentile 81 ms. The slowest file takes 599 ms
(zio `ZIO.scala`), against 545 ms recorded. All 1279 Java and Kotlin files take 10.7 s, against 10.1 s, and all 1970 files
take 43.0 s; the recorded Scala half alone, on a different window, took 27.8 s.

**Gate:** all files were analyzed, or `PARTIAL` in 2 cases for a Scala plugin parse gap; none fell back, none broke the
nothing-hidden rule, and no changed text was left unreported. Every flagged file was reviewed: no wrong row or pair was
found, and the two `rename` prompts that do not name a rename are the coarse heuristic described above. Both 0.2.0 gates
in [RELEASING.md](RELEASING.md) step 3 are therefore met: this section records the corpus validation, and the
[2026-11-04 relationship model run](#2026-11-04-relationship-model-migration) records the relationship benchmark with both
of its gates passing. 0.2.0 was released on 2026-11-05; the tag and GitHub release are published with the signed plugin attached.
Marketplace publishing remains off.

The report is in `build/reports/smartdiff-validation/summary.tsv` and `report.md`.

## 2026-11-04: two-sided corpus partial rerun

**Corpus:** the six Java and Kotlin clones from the [2026-10-23 extraction run](#2026-10-23-extraction-detection) at the
same commits, plus cats and scala3 at their current heads. The zio clone is not available on this machine, so this is
only a partial rerun: the Java and Kotlin half is the recorded set, the Scala half is not (scala3 has moved since the
recorded run, and zio's 118 files are missing).

**Java and Kotlin:** 1279 files, all `ANALYZED`, the same count as the recorded run. 10 files have links, matching the
recorded count, and the 4 non-zio near misses are the recorded guava, Exposed and moshi rows. The other flags have the
same counts as the [0.1.0 noise pass](#2026-10-22-010-noise-pass): `rename` 21, `rename-candidate` 55, `noisy` 12,
`same-name` 1 and `uncertain` 1. The median is 5 ms against the recorded 4 ms, the slowest file takes 168 ms and all
1279 files take 10.7 s, close to the recorded 9.9 to 10.1 s.

**Scala:** cats has 307 files, the recorded count; scala3 has 257 against 171 recorded, because its head moved after the
2026-10-23 run. 562 of the 564 files are `ANALYZED` and 2 `PARTIAL`. No extraction is flagged on these heads; the 8
recorded Scala links include zio and scala3 commits outside the current list, so this subset cannot be compared with the
recorded result and says nothing about the missing zio files.

**Result:** the Java and Kotlin half reproduces the recorded run; the Scala half is not comparable, and the full corpus,
zio included, is still required. This partial run does not close the 0.2.0 release gate.

## 2026-11-02: relationship benchmark baseline

This is the R29 baseline: the first run with no shortfall. It covers the full case matrix and 30 labelled real
commits per corpus, so it is a complete run, not the [2026-11-01 smoke run](#2026-11-01-relationship-benchmark)
below.

This baseline was re-recorded after the #68 adapter fix (#79): the `replicateA_` move is no longer wrong, and Scala 2
MOVE went from 10/1/4 to 11/0/3.

**Corpus:** `src/test/testData/relationships-corpus-full.txt` lists all 304 checked-in cases and the real commits.
The cases are 25 categories with 3 cases for each of Java, Kotlin, Scala 2 and Scala 3, plus the four starter cases
(300 + 4); Scala 2 and Scala 3 stay separate rows. The real-commit lines name the clones by relative path, so the list
contains no user name; on another machine the `/src/...` prefix stands for the clone location, as in the older
validations:

```text
/src/commons-lang --no-walk <17 commit hashes>
/src/guava --no-walk <3 commit hashes>
/src/moshi --no-walk <8 commit hashes>
/src/okhttp --no-walk <5 commit hashes>
/src/spring-petclinic --no-walk <9 commit hashes>
/src/Exposed --no-walk <18 commit hashes>
/src/cats --no-walk <30 commit hashes>
/src/scala3 --no-walk <30 commit hashes>
```

The hashes are pinned with `--no-walk`, so the run does not depend on each clone's current branch tip. Every selected
commit changes one Java, Kotlin or Scala file, and every one of its files has a reviewed label. The clones were at:

| Clone | HEAD |
| --- | --- |
| commons-lang | `b9b30efb01e861a16503232bb96b684107e73199` |
| guava | `b157643c41f9ee6a38732b4fa1a590ba187912d9` |
| moshi | `889013ec2edb8d8034902662a1dc8c4f3b3f8111` |
| okhttp | `2b6399483639405e9277d33a3a1d355d5fabda1c` |
| spring-petclinic | `500158f732419217507c7656904b8e6aa1bcc0d6` |
| Exposed | `09f814c61c22851b76840ccb65c1ac2c4db97452` |
| cats | `e28985fe2a0d7123a8fb84cbb70c72b5e3d935ca` |
| scala3 | `3e003afbf3854d9b3189a51a47258d0b9e31e792` |

**Versions:** engine `smartdiff.declarations` 6; IDE 2025.1.3, build `251.26927.53`; Scala plugin 2025.1.32; JVM
21.0.9; macOS 15.7.7 on arm64. Corpus revision `87588c7829c5`; gate `no-new-wrong-pairs`, with no earlier baseline
because this is the first complete run. The gate passed. The corpus revision hashes the list and every case, label and
clone HEAD it reaches, so it changes when a label changes.

**Result:** 424 cases (304 checked-in cases and 120 real commits); 30 labelled commits per corpus. No case was
unlabelled or skipped, none broke the nothing-hidden rule, 6 fell back to the native diff (the malformed pairs), and
no pair was wrong or forced. Precision is 1.000 and recall 0.826 overall. The 42 missed relationships are listed in
`report.md`; they are the known limitations below, not a shortfall.

### Per corpus

| Corpus | Cases | Precision | Recall | Wrong share | Presence | Content | Moved | Signature | Kind | Median | p95 | Slowest |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Java | 106 | 1.000 | 0.757 | 0.000 | 0.995 | 0.995 | 1.000 | 1.000 | 1.000 | 1 ms | 34 ms | 122 ms |
| Kotlin | 106 | 1.000 | 0.836 | 0.000 | 0.986 | 0.986 | 1.000 | 1.000 | 1.000 | 0 ms | 29 ms | 85 ms |
| Scala 2 | 106 | 1.000 | 0.847 | 0.000 | 1.000 | 0.986 | 0.824 | 1.000 | 1.000 | 0 ms | 55 ms | 209 ms |
| Scala 3 | 106 | 1.000 | 0.887 | 0.000 | 1.000 | 0.970 | 1.000 | 1.000 | 1.000 | 0 ms | 146 ms | 273 ms |
| tuning | 202 | 1.000 | 0.884 | 0.000 | 1.000 | 0.990 | 1.000 | 1.000 | 1.000 | 0 ms | 1 ms | 70 ms |
| held-out | 222 | 1.000 | 0.748 | 0.000 | 0.991 | 0.980 | 0.864 | 1.000 | 1.000 | 2 ms | 91 ms | 273 ms |

The case counts in the original table were recorded as 153 tuning and 271 held-out; that was wrong. The labels mark 202
checked-in cases tuning and 222 held-out (102 checked-in plus the 120 real-commit labels). The labelled-pair counts
(138 tuning and 103 held-out) and every metric above are unchanged. No held-out case was used for tuning.

### Per kind

A precision or recall with nothing to divide is `n/a`, not `1.000`; it means the engine reported no pair of that kind,
not a measured perfect score.

| Corpus | Kind | TP | FP | FN | Reported | Precision | Recall |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Java | RENAME | 24 | 0 | 1 | 24 | 1.000 | 0.960 |
| Java | MOVE | 9 | 0 | 0 | 9 | 1.000 | 1.000 |
| Java | KIND_CHANGE | 3 | 0 | 0 | 3 | 1.000 | 1.000 |
| Java | EXTRACT | 20 | 0 | 14 | 20 | 1.000 | 0.588 |
| Java | INLINE | 0 | 0 | 3 | 0 | n/a | 0.000 |
| Kotlin | RENAME | 21 | 0 | 2 | 21 | 1.000 | 0.913 |
| Kotlin | MOVE | 10 | 0 | 0 | 10 | 1.000 | 1.000 |
| Kotlin | KIND_CHANGE | 3 | 0 | 0 | 3 | 1.000 | 1.000 |
| Kotlin | EXTRACT | 12 | 0 | 4 | 12 | 1.000 | 0.750 |
| Kotlin | INLINE | 0 | 0 | 3 | 0 | n/a | 0.000 |
| Scala 2 | RENAME | 23 | 0 | 0 | 23 | 1.000 | 1.000 |
| Scala 2 | MOVE | 11 | 0 | 3 | 11 | 1.000 | 0.786 |
| Scala 2 | KIND_CHANGE | 4 | 0 | 0 | 4 | 1.000 | 1.000 |
| Scala 2 | EXTRACT | 12 | 0 | 3 | 12 | 1.000 | 0.800 |
| Scala 2 | INLINE | 0 | 0 | 3 | 0 | n/a | 0.000 |
| Scala 3 | RENAME | 21 | 0 | 0 | 21 | 1.000 | 1.000 |
| Scala 3 | MOVE | 10 | 0 | 0 | 10 | 1.000 | 1.000 |
| Scala 3 | KIND_CHANGE | 4 | 0 | 0 | 4 | 1.000 | 1.000 |
| Scala 3 | EXTRACT | 12 | 0 | 3 | 12 | 1.000 | 0.800 |
| Scala 3 | INLINE | 0 | 0 | 3 | 0 | n/a | 0.000 |

**Wrong and forced pairs:** none. The adapter now names a move's old container from the old side's declaration tree,
so the Scala 2 `cats-0a776c7-applicative` move of `replicateA_` matches its label and the former cross-container move
limitation is fixed.

**Known limitations:** inlining detection was not implemented in that run, so every INLINE label was missed and its
recall started at zero (relationships/05); it is implemented in the [2026-11-08 run](#2026-11-08-inlining-detection). Extraction to several sources links only one source in the synthetic case (24 misses over
four corpora), and the Scala parser marks the two capture-checking real-commit files and the incomplete Scala
parse-error cases differently from the hand labels (UNANALYZED versus CHANGED); those are listed in `report.md`, not
counted as shortfalls.

**Baseline report:** `src/test/testData/relationships-baseline/report.json` is this run's `report.json`, checked in so
later gates compare against a file (relationships/01 R21, R29, R40). Its corpus revision is `87588c7829c5`.

**Report:** `build/reports/smartdiff-relationships/summary.tsv`, `report.md` and `report.json`. Run it with:

```shell
./gradlew test --tests '*RelationshipBenchmarkTest*' \
  -Psmartdiff.relationships.corpus=src/test/testData/relationships-corpus-full.txt \
  -Psmartdiff.relationships.baseline=src/test/testData/relationships-baseline/report.json
```

The [2026-11-01 smoke run](#2026-11-01-relationship-benchmark) below is kept as the harness check; it is not this
baseline.

## 2026-11-01: relationship benchmark

**Corpus:** the four starter cases in `src/test/testData/{java,kotlin,scala2,scala3}/relationships/`:
Java method rename, Kotlin method move, Scala 2 formatting-only and Scala 3 kind change. This is a **smoke run** of
the harness, not the full labelled matrix or real-commit baseline that relationships/03 needs.

The run reports `"smoke": true` because it is below the R30 minimums (3 cases per category and corpus, 30 labelled
commits per corpus). It is therefore not the R29 baseline: a later run refuses it with `baseline is a smoke run`, and
the baseline is the first run with no shortfall.

**Result:** precision 1.000 and recall 1.000 over the three relationship kinds; declaration classification
7 of 7; no forced pair, no nothing-hidden violation and no fallback. Median 23 ms, p95 and slowest 72 ms.
The gate was `no-new-wrong-pairs`; this is the first recorded run because no earlier report exists.

The report is written to `build/reports/smartdiff-relationships/`. The checked-in corpus still needed the full
category matrix and real-commit labels at the time of this run; the [2026-11-02 baseline](#2026-11-02-relationship-benchmark-baseline)
above adds them and is the R29 baseline, so relationships/01 is implemented from that run.

## 2026-11-01: merge validation

**Corpus:** merge commits from the Java and Kotlin clones and from the Scala clones added for this run, selected with
`git rev-list` arguments. The `/src/...` paths stand for the local clone location; use the clone paths on the machine
running the validation.

```text
/src/commons-lang --max-count=240 HEAD -- *.java
/src/moshi --max-count=80 HEAD -- *.java *.kt
/src/spring-petclinic --max-count=85 HEAD -- *.java
/src/guava --max-count=1 HEAD -- *.java
/src/Exposed --max-count=15 HEAD -- *.kt
/src/cats --max-count=100 HEAD -- *.scala
/src/scala3 --max-count=100 HEAD -- *.scala
```

**Result:** 275 files from 121 merge commits; 2 files were skipped because they were missing from the base or a parent,
and no merge commit had more than two parents or lacked a merge base. No file had a `join-mismatch`. The flags were
50 `both-sides-clean`, 17 `conflict-one-side` and 6 `status`; the report lists the conflicts and outline of every
flagged file.

| Language | Files | Minimum |
| --- | --- | --- |
| Java | 50 | 30 |
| Kotlin | 67 | 30 |
| Scala 2 | 117 | 30 |
| Scala 3 | 41 | 30 |

**Time:** the median was 33 ms for both comparisons together and 23 ms for one base-side comparison, so the merge
outline is within the twice-the-side limit. The two merge comparisons run in parallel, so "both comparisons together"
is wall time, not their sum.

**Ready to ship:** no `join-mismatch` and the time ratio pass. The 67 `both-sides-clean`/`conflict-one-side` files still
need review or an explanation ([review issue #54](https://github.com/agadek/smart-diff/issues/54)), so the merge outline
is not ready to ship from this run yet. The [2026-11-02 rerun](#2026-11-02-merge-validation-rerun) reviews these flags
and records the verdicts.

## 2026-11-02: merge validation rerun

The [2026-11-01 run](#2026-11-01-merge-validation) left 67 files to review. This run replays the same merge commits on the engine that will ship in 0.2.0, gives each flagged file one verdict, and records the validation fixes the review needed.

**Corpus:** the 2026-11-01 list with each clone's `HEAD` replaced by the commit below. The 2026-11-01 run did not record its clone commits, so the commit lists of the two runs cannot be compared; the file and merge commit counts match exactly. The `/src/...` paths stand for the local clones; use the clone paths on the machine running the validation.

```text
/src/commons-lang --max-count=240 b9b30efb01e861a16503232bb96b684107e73199 -- *.java
/src/moshi --max-count=80 889013ec2edb8d8034902662a1dc8c4f3b3f8111 -- *.java *.kt
/src/spring-petclinic --max-count=85 500158f732419217507c7656904b8e6aa1bcc0d6 -- *.java
/src/guava --max-count=1 b157643c41f9ee6a38732b4fa1a590ba187912d9 -- *.java
/src/Exposed --max-count=15 09f814c61c22851b76840ccb65c1ac2c4db97452 -- *.kt
/src/cats --max-count=100 e28985fe2a0d7123a8fb84cbb70c72b5e3d935ca -- *.scala
/src/scala3 --max-count=100 3e003afbf3854d9b3189a51a47258d0b9e31e792 -- *.scala
```

| Clone | Commit on 2026-11-02 |
| --- | --- |
| commons-lang | `b9b30efb01e861a16503232bb96b684107e73199` |
| moshi | `889013ec2edb8d8034902662a1dc8c4f3b3f8111` |
| spring-petclinic | `500158f732419217507c7656904b8e6aa1bcc0d6` |
| guava | `b157643c41f9ee6a38732b4fa1a590ba187912d9` |
| Exposed | `09f814c61c22851b76840ccb65c1ac2c4db97452` |
| cats | `e28985fe2a0d7123a8fb84cbb70c72b5e3d935ca` |
| scala3 | `3e003afbf3854d9b3189a51a47258d0b9e31e792` |

**Result:** 275 files from 121 merge commits, as in the first run; no merge commit had more than two parents or lacked a merge base, and 2 files were skipped for a missing side. No file had `join-mismatch` or `hidden`.

| Flag | 2026-11-01 | 2026-11-02 | Change |
| --- | --- | --- | --- |
| `both-sides-clean` | 50 | 49 | −1, the R8 fix below |
| `conflict-one-side` | 17 | 12 | −5, the R29 fixes below |
| `status` | 6 | 6 | none |
| `join-mismatch` | 0 | 0 | none |

The 2026-11-01 run predates the #50 fix (#58). Replaying the same commits with it changed none of these counts, so none of the flagged files was that pattern.

**R29 fix, `conflict-one-side`:** the first 2026-11-02 run had 17 `conflict-one-side` flags. Five of them came from a container whose own source changed for a real reason while the conflicting declaration under it was changed on both sides; the flag judged the container and not the declaration that holds the conflict. Each of the five containers had changed its own non-whitespace source, so declarations/02 R8 held: `class StrLookup` gained a `//----` separator comment, `class StringUtils` lost the javadoc's `@version` line, `class SpringTransactionManager` changed its constructor to `private val _dataSource`, `class Entity` changed its type parameter bound to `Comparable<ID>`, and `trait SetInstances` gained `import SetInstances._`. The check now judges the part of the conflict in the declaration's own source outside its children, so a hunk that only starts in the blank line above a child belongs to the child, and a hunk that covers a container's own header is the container's (#69). `MergeValidationTest` has a case for each. The rerun after the fixes still has 12: the five are no longer flagged, and the #69 case is already inside a file flagged for another declaration.

**R29 fix, `both-sides-clean`:** `StringEscapeUtilsTest` was flagged with a formatting-only left side. R8 counts a declaration changed beyond formatting, so the check now ignores a side that is only formatting-only. The file is no longer flagged (50 → 49), and `MergeValidationTest` has a case for it (#67).

**Time:** the median was 29 ms for both comparisons together and 23 ms for one base-side comparison, a ratio of 1.26, against 33 ms and 23 ms in the first run. Within the twice-the-side limit (R17).

**Flagged files:** 60 files, 61 flag rows. Every `both-sides-clean` and `conflict-one-side` file gets one row, and a file with both flags gets one row per flag (`DMLTests.kt`).

### Expected

| File | Merge commit | Flag | Verdict | Reason |
| --- | --- | --- | --- | --- |
| `commons-lang` `src/main/java/org/apache/commons/lang3/ClassUtils.java` | `bd7956949e` | `both-sides-clean` | expected | left renamed a caught exception, right added the method's `@throws` javadoc |
| `commons-lang` `src/main/java/org/apache/commons/lang3/reflect/MethodUtils.java` | `494dfc9e6b` | `both-sides-clean` | expected | left replaced `Validate.notNull`, right added the method's `@throws` javadoc |
| `commons-lang` `src/main/java/org/apache/commons/lang3/text/WordUtils.java` | `9604c85306` | `both-sides-clean` | expected | left removed the class javadoc's `@version` line, right added `containsAllWords` with its javadoc |
| `moshi` `moshi/src/main/java/com/squareup/moshi/ClassJsonAdapter.java` | `afb82cb3e8` | `both-sides-clean` | expected | both sides changed the `FACTORY` adapter body in different places |
| `moshi` `kotlin/codegen/src/main/java/com/squareup/moshi/kotlin/codegen/TypeRenderer.kt` | `a8102bccd2` | `both-sides-clean` | expected | both sides changed `render(TypeName)` in different places |
| `moshi` `adapters/src/main/java/com/squareup/moshi/adapters/RuntimeJsonAdapterFactory.java` | `1896e0f118` | `both-sides-clean` | expected | left rewrote the class javadoc, right made the class public |
| `moshi` `kotlin/src/main/java/com/squareup/moshi/kotlin/KotlinJsonAdapter.kt` | `98c4358615` | `both-sides-clean` | expected | left changed the name handling, right moved the null check |
| `moshi` `moshi/src/main/java/com/squareup/moshi/JsonWriter.java` | `707f33226c` | `both-sides-clean` | expected | both sides changed `name(String)` in different places |
| `Exposed` `src/main/kotlin/org/jetbrains/exposed/sql/vendors/SQLiteDialect.kt` | `b71568b295` | `both-sides-clean` | expected | left moved the function, right changed its signature |
| `Exposed` `src/main/kotlin/org/jetbrains/exposed/dao/Entity.kt` | `e179d32bf1` | `both-sides-clean` | expected | both sides changed the two `setValue` overrides and `flushInserts` |
| `Exposed` `src/main/kotlin/org/jetbrains/exposed/sql/Queries.kt` | `e179d32bf1` | `both-sides-clean` | expected | both sides changed `insertAndGetId` in different places |
| `Exposed` `src/main/kotlin/org/jetbrains/exposed/sql/Table.kt` | `e179d32bf1` | `both-sides-clean` | expected | both sides changed `nullable()` in different places |
| `Exposed` `src/test/kotlin/org/jetbrains/exposed/sql/tests/shared/DMLTests.kt` | `e179d32bf1` | `both-sides-clean` | expected | both sides changed `testGroupBy03`, `testGroupBy06` and `testInsert03` |
| `cats` `core/src/main/scala/cats/data/Ior.scala` | `bc21eb0484` | `both-sides-clean` | expected | left added the `as`, `tuple`, `fproduct` and `unzip` overrides, right changed the mixin list |
| `cats` `core/src/main/scala/cats/data/Validated.scala` | `bc21eb0484` | `both-sides-clean` | expected | left added the `as`, `tuple`, `fproduct` and `unzip` overrides, right changed the mixin list |
| `cats` `core/src/main/scala/cats/instances/either.scala` | `bc21eb0484` | `both-sides-clean` | expected | left added the `as`, `tuple`, `fproduct` and `unzip` overrides, right changed the mixin list |
| `cats` `core/src/main/scala/cats/instances/list.scala` | `bc21eb0484` | `both-sides-clean` | expected | left added the `as`, `tuple`, `fproduct` and `unzip` overrides, right changed the mixin list |
| `cats` `core/src/main/scala/cats/instances/map.scala` | `bc21eb0484` | `both-sides-clean` | expected | left added the `as`, `tuple`, `fproduct` and `unzip` overrides, right changed the mixin list |
| `cats` `core/src/main/scala/cats/instances/option.scala` | `bc21eb0484` | `both-sides-clean` | expected | left added the `as`, `tuple`, `fproduct` and `unzip` overrides, right changed the mixin list |
| `cats` `core/src/main/scala/cats/instances/queue.scala` | `bc21eb0484` | `both-sides-clean` | expected | left added the `as`, `tuple`, `fproduct` and `unzip` overrides, right changed the mixin list |
| `cats` `core/src/main/scala/cats/instances/seq.scala` | `bc21eb0484` | `both-sides-clean` | expected | left added the `as`, `tuple`, `fproduct` and `unzip` overrides, right changed the mixin list |
| `cats` `core/src/main/scala/cats/instances/sortedMap.scala` | `bc21eb0484` | `both-sides-clean` | expected | left added the `as`, `tuple`, `fproduct` and `unzip` overrides, right changed the mixin list |
| `cats` `core/src/main/scala/cats/instances/try.scala` | `bc21eb0484` | `both-sides-clean` | expected | left added the `as`, `tuple`, `fproduct` and `unzip` overrides, right changed the mixin list |
| `cats` `core/src/main/scala/cats/instances/vector.scala` | `bc21eb0484` | `both-sides-clean` | expected | left added the `as`, `tuple`, `fproduct` and `unzip` overrides, right changed the mixin list |
| `cats` `core/src/main/scala/cats/package.scala` | `bc21eb0484` | `both-sides-clean` | expected | left added the `as`, `tuple`, `fproduct` and `unzip` overrides, right changed the mixin list |
| `cats` `free/src/test/scala/cats/free/FreeSuite.scala` | `e4086ed60e` | `both-sides-clean` | expected | left changed the class-level imports to `*`, right changed code in the class body |
| `cats` `kernel-laws/shared/src/test/scala/cats/kernel/laws/LawTests.scala` | `e4086ed60e` | `both-sides-clean` | expected | left changed the class-level imports to `*`, right changed code in the class body |
| `cats` `tests/shared/src/test/scala/cats/tests/EitherSuite.scala` | `e4086ed60e` | `both-sides-clean` | expected | left changed the class-level imports to `*`, right changed code in the class body |
| `cats` `tests/shared/src/test/scala/cats/tests/FunctionSuite.scala` | `e4086ed60e` | `both-sides-clean` | expected | left changed the class-level imports to `*`, right changed code in the class body |
| `cats` `tests/shared/src/test/scala/cats/tests/IndexedReaderWriterStateTSuite.scala` | `e4086ed60e` | `both-sides-clean` | expected | left changed the class-level imports to `*`, right changed code in the class body |
| `cats` `tests/shared/src/test/scala/cats/tests/IndexedStateTSuite.scala` | `e4086ed60e` | `both-sides-clean` | expected | left changed the class-level imports to `*`, right changed code in the class body |
| `cats` `tests/shared/src/test/scala/cats/tests/NestedSuite.scala` | `e4086ed60e` | `both-sides-clean` | expected | left changed the class-level imports to `*`, right changed code in the class body |
| `cats` `tests/shared/src/test/scala/cats/tests/AsSuite.scala` | `6bf8d456b0` | `both-sides-clean` | expected | left changed the class-level imports to `*`, right changed code in the class body |
| `cats` `tests/shared/src/test/scala/cats/tests/IndexedStateTSuite.scala` | `6bf8d456b0` | `both-sides-clean` | expected | left changed the class-level imports to `*`, right changed code in the class body |
| `cats` `tests/shared/src/test/scala/cats/tests/NestedSuite.scala` | `6bf8d456b0` | `both-sides-clean` | expected | left changed the class-level imports to `*`, right changed code in the class body |
| `cats` `core/src/main/scala-2.13+/cats/instances/arraySeq.scala` | `bfda65b225` | `both-sides-clean` | expected | left changed `with` to `&` in the mixin lists, right renamed `traverse_` to `traverseVoid` |
| `cats` `core/src/main/scala/cats/data/Chain.scala` | `bfda65b225` | `both-sides-clean` | expected | left changed `with` to `&` in the mixin lists, right renamed `traverse_` to `traverseVoid` |
| `cats` `core/src/main/scala/cats/instances/list.scala` | `bfda65b225` | `both-sides-clean` | expected | left changed `with` to `&` in the mixin lists, right renamed `traverse_` to `traverseVoid` |
| `cats` `core/src/main/scala/cats/instances/queue.scala` | `bfda65b225` | `both-sides-clean` | expected | left changed `with` to `&` in the mixin lists, right renamed `traverse_` to `traverseVoid` |
| `cats` `core/src/main/scala/cats/instances/seq.scala` | `bfda65b225` | `both-sides-clean` | expected | left changed `with` to `&` in the mixin lists, right renamed `traverse_` to `traverseVoid` |
| `cats` `core/src/main/scala/cats/instances/vector.scala` | `bfda65b225` | `both-sides-clean` | expected | left changed `with` to `&` in the mixin lists, right renamed `traverse_` to `traverseVoid` |
| `cats` `tests/shared/src/test/scala/cats/tests/ApplicativeSuite.scala` | `a7c5ee9afe` | `both-sides-clean` | expected | left added the `replicateA_` test, right added the by-name ops test |
| `scala3` `compiler/src/dotty/tools/dotc/typer/Typer.scala` | `b873e5a76c` | `both-sides-clean` | expected | both sides changed the same methods in different places |
| `scala3` `compiler/src/dotty/tools/dotc/transform/PostTyper.scala` | `b6a95b255f` | `both-sides-clean` | expected | left changed the GADT constraint handling, right added the inline-trait and specialized checks |
| `scala3` `compiler/src/dotty/tools/dotc/typer/Typer.scala` | `980d135836` | `both-sides-clean` | expected | both sides changed the same methods in different places |
| `scala3` `tests/run-tasty-inspector/stdlibExperimentalDefinitions.scala` | `9521ae1b0b` | `both-sides-clean` | expected | each side added and removed different list entries |
| `scala3` `tests/run-tasty-inspector/stdlibExperimentalDefinitions.scala` | `1adb568dbb` | `both-sides-clean` | expected | each side added and removed different list entries |
| `scala3` `compiler/src/dotty/tools/dotc/core/SymDenotations.scala` | `0de561343f` | `both-sides-clean` | expected | left rewrote the exception handling, right added the `BadSymbolicReference` handling |
| `scala3` `compiler/src/dotty/tools/dotc/cc/Setup.scala` | `54bf0412cb` | `both-sides-clean` | expected | left added `initialVariance` and `addVar`, right added `copyAnnots` |
| `commons-lang` `src/test/java/org/apache/commons/lang3/StreamsTest.java` | `ee87df8472` | `conflict-one-side` | expected | left added `testToArray` above `asIntConsumer`, right changed its signature; the hunk starts at the method's first line |
| `Exposed` `exposed/src/main/kotlin/org/jetbrains/exposed/sql/Database.kt` | `a93cb8443c` | `conflict-one-side` | expected | right added `useNestedTransactions` above `metadata`, left changed its signature |
| `Exposed` `exposed/src/main/kotlin/org/jetbrains/exposed/sql/transactions/ThreadLocalTransactionManager.kt` | `7ca1c6bf39` | `conflict-one-side` | expected | left removed the two logging-exception functions, right reformatted them |
| `Exposed` `src/main/kotlin/org/jetbrains/exposed/sql/statements/DeleteStatement.kt` | `b71568b295` | `conflict-one-side` | expected | left removed the blank line above `where`, right changed its signature |
| `Exposed` `src/main/kotlin/org/jetbrains/exposed/sql/vendors/Default.kt` | `b71568b295` | `conflict-one-side` | expected | left removed `insert` and `replace`, right changed `delete` next to them; the hunk covers the three adjacent declarations |
| `Exposed` `src/main/kotlin/org/jetbrains/exposed/sql/vendors/Mysql.kt` | `b71568b295` | `conflict-one-side` | expected | left moved `replace`, `insert` and `delete` to `MysqlFunctionProvider`, right changed `delete` in place |
| `Exposed` `src/main/kotlin/org/jetbrains/exposed/sql/Op.kt` | `e179d32bf1` | `conflict-one-side` | expected | left reformatted the declarations, right changed them |
| `Exposed` `src/test/kotlin/org/jetbrains/exposed/sql/tests/shared/DMLTests.kt` | `e179d32bf1` | `conflict-one-side` | expected | left changed `testInsert03`, right reformatted it |
| `cats` `core/src/main/scala/cats/syntax/apply.scala` | `1889e48805` | `conflict-one-side` | expected | left changed the trait's supertype, right changed its first member |
| `cats` `project/TupleBifunctorInstancesBoiler.scala` | `531b51a386` | `conflict-one-side` | expected | left rewrote the `content` template, right re-indented the same lines |
| `cats` `project/TupleBitraverseInstancesBoiler.scala` | `531b51a386` | `conflict-one-side` | expected | left rewrote the `content` template, right re-indented the same lines |
| `cats` `project/TupleMonadInstancesBoiler.scala` | `531b51a386` | `conflict-one-side` | expected | left rewrote the `content` template, right re-indented the same lines |

### Wrong flag

These six files were reviewed on the first 2026-11-02 run, before the R29 fixes. In the final rerun none of the five `conflict-one-side` flags is raised; `Entity.kt` keeps only `both-sides-clean`. No issue was opened: a wrong flag is fixed in the validation (R29), not explained as a known limit.

| File | Merge commit | Flag | Verdict | Reason |
| --- | --- | --- | --- | --- |
| `commons-lang` `src/main/java/org/apache/commons/lang3/text/StrLookup.java` | `80644cdab9` | `conflict-one-side` | wrong flag | the conflict is in `systemPropertiesLookup`, changed on both sides; the flag came from `class StrLookup`, which gained a `//----` separator comment on the left (R6) |
| `commons-lang` `src/main/java/org/apache/commons/lang3/StringUtils.java` | `9604c85306` | `conflict-one-side` | wrong flag | the conflict is in `containsAny(CharSequence, CharSequence...)`, changed on both sides; the flag came from `class StringUtils`, whose javadoc lost the `@version $Id$` line on the left (R6) |
| `Exposed` `spring-transaction/src/main/kotlin/org/jetbrains/exposed/spring/SpringTransactionManager.kt` | `7ca1c6bf39` | `conflict-one-side` | wrong flag | the conflicts are in `newTransaction` and `initTransaction`, changed on both sides; the flag came from `class SpringTransactionManager`, whose own header changed the constructor from `dataSource: DataSource` to `private val _dataSource: DataSource` on the left |
| `Exposed` `src/main/kotlin/org/jetbrains/exposed/dao/Entity.kt` | `e179d32bf1` | `conflict-one-side` | wrong flag | the conflicts are in the two `setValue` overrides, changed on both sides; the flag came from `class Entity`, whose own header changed the type parameter bound from `Entity<ID:Any>` to `Entity<ID:Comparable<ID>>` on the right |
| `cats` `alleycats-core/src/main/scala/alleycats/std/set.scala` | `78af8a7d66` | `conflict-one-side` | wrong flag | the conflict is in `alleyCatsStdSetMonad`, changed on both sides; the flag came from `trait SetInstances`, which gained `import SetInstances._` on the left |
| `commons-lang` `src/test/java/org/apache/commons/lang3/StringEscapeUtilsTest.java` | `1a256d3e74` | `both-sides-clean` | wrong flag | the left only removed blank lines, so the outline's `formatting-only` is right; the flag counted that side as changed (R8). The check now ignores it and the file is no longer flagged (#67) |

### Fixed and known limit

No file has the verdict `fixed`: the review found no wrong outline. No file has the verdict `known limit`, and no issue is open for this run.

### Fallbacks

The six `status` files are all `PARTIAL`: some source in a Scala 3 file could not be parsed and was left unanalyzed, which is the specified fallback. No comparison threw, so the report says only `not ready` for the review and not `not ready: comparison threw in <file>` (R32).

| File | Merge commit | Side | Status | Reason |
| --- | --- | --- | --- | --- |
| `scala3` `compiler/src/dotty/tools/dotc/cc/Capability.scala` | `7744b8720d` | right | partial | some source could not be parsed and was not analyzed |
| `scala3` `library/src/scala/collection/mutable/LongMap.scala` | `14f423944c` | right | partial | some source could not be parsed and was not analyzed |
| `scala3` `library/src/scala/caps/package.scala` | `9521ae1b0b` | left | partial | some source could not be parsed and was not analyzed |
| `scala3` `library/src/scala/collection/Iterator.scala` | `9521ae1b0b` | left | partial | some source could not be parsed and was not analyzed |
| `scala3` `library/src/scala/collection/Iterator.scala` | `9521ae1b0b` | right | partial | some source could not be parsed and was not analyzed |
| `scala3` `library/src/scala/NamedTuple.scala` | `955de873ba` | right | partial | some source could not be parsed and was not analyzed |
| `scala3` `compiler/src/dotty/tools/dotc/typer/Implicits.scala` | `7c845272aa` | left | partial | some source could not be parsed and was not analyzed |

### Ready to ship

| Check | Result |
| --- | --- |
| R15: no file has `join-mismatch` | yes |
| R16: every `both-sides-clean` and `conflict-one-side` file is reviewed and fixed or explained | yes |
| R17: the median is at most twice the side comparison | yes, 29 ms against 23 ms |
| R32: no `status` file fell back because a comparison threw | yes |

## 2026-10-23: extraction detection

**Corpus:** the same Java and Kotlin list as the [0.1.0 noise pass](#2026-10-22-010-noise-pass) (1279 files from 234
commits) and the same [Scala](#2026-10-22-scala) list (596 files from 145 commits). The report gains two flags,
`extraction` for a file with a link and `extraction-near-miss` for a link that a covered or removed share from 0.5 up to
the threshold would make ([extraction detection](EXTRACTION-DETECTION.md) §8).

**First run, with the specified values:** 8 Java and Kotlin files had links, all right, but moshi `AdapterGenerator`
was missed. Its `generateFromJsonFun` body of about 375 lines moved whole into `generateFromJsonRegular`, and tiling
that compared every token pair of the two needed more than `MAX_WORK` on its own, so detection was skipped for the
file. Tiling now indexes the source's runs of `MIN_TILE` tokens (§4.6). A comparison of both on random token
sequences found the old tiling also took runs of 4 tokens, one short of `MIN_TILE`, when no longer run was left;
the indexed tiling takes the same tiles otherwise, so the covered shares below are slightly lower than in the first
run. The near misses showed real extractions below `MIN_SHARE`: commons-lang `containsTypeVariables(Type)` into
`containsTypeVariables(Type, Set<Type>)` and okhttp `EchOnFakeNetworkTest`, a third test sharing
`handshakerWithUpdatedEchConfigList`. Of the near misses under 0.65 only the moshi pairs below are real, and reaching them at 0.55 would also link the wrong guava and Exposed pairs. `MIN_SHARE` is therefore
0.65; the other values stay as specified.

**Thresholds:** `MIN_TOKENS` 10, `MIN_TILE` 5, `MIN_SHARE` 0.65, `MIN_REMOVED` 0.75, `MAX_WORK` 2 × 10^7 token
comparisons.

**Result:** 10 Java and Kotlin files and 8 Scala files have links, 24 added declarations in all, moshi
`generateFromJsonRegular` among them; the two extractions of the `noisy-change` fixture are linked too. Each link was checked against its
outline: the target's name and body size, the source and the old range the code came from. None is wrong. Typical
cases are test setup moved into helpers (okhttp `EchOnFakeNetworkTest`, `FakeNetworkOkHttpTest`, spring-petclinic
`ValidatorTests`), one helper taken from several sources (okhttp `handshakerWithUpdatedEchConfigList` from three
tests, commons-lang `getPackageName` from both `toFullyQualified` methods), an overload that takes over the body
(commons-lang `isAssignable`, zio `Supervisor.fibersIn`), and small predicates pulled out of a large method (scala3
`RefChecks.checkAllOverrides`, `TryCatchPatterns.isCatchCase`).

8 near misses remain (7 rows, because the guava row covers both copies of `Maps.java`):

| File | Near miss | Covered | Removed |
| --- | --- | --- | --- |
| guava `Maps.java` (both copies) | `lastEntry` ← `descendingEntryIterator` | 0.56 | 0.90 |
| Exposed `EntityCache.kt` | `trimToFirst` ← `maxEntitiesToStore` | 0.54 | 0.89 |
| moshi `-MoshiKotlinTypesExtensions.kt` | `subtypeOf` ← `subtypeOf`, `supertypeOf` ← `supertypeOf` | 0.55 | 0.94 |
| zio `test/package.scala` | `make` ← `live` | 0.58 | 0.98 |
| zio `ZTestLogger.scala` | `apply` ← `make` | 0.63 | 1.00 |
| zio `Annotations.scala` | `make` ← `live` | 0.85 | 0.64 |
| zio `TestRandom.scala` | `make` ← `make` | 0.82 | 0.67 |

The moshi pairs are the one real extraction left out: the no-argument `subtypeOf()` and `supertypeOf()` now call new
`KType` overloads, but most of each overload's body is new code. The crossed pairs in the first run, `subtypeOf` from
`supertypeOf`, show why a lower threshold would link the wrong source. The zio `make` ← `live` cases in `Annotations`
and `TestRandom` kept the code in place, so the removed share stops them as intended.

**Time:** the median stays at 4 ms for Java and Kotlin, against 4 ms in the noise pass run. The slowest file takes
145 ms (guava `Maps.java`, 155 ms before), and no file among the ten slowest is more than 20% slower in both of two
runs. All 1279 files together take 10.1 s and 9.9 s in two runs, against 9.4 s before, about 5 to 7% more, with 2%
between the two runs alone. The quadratic tiling of the first run had pushed the slowest file to 272 ms (guava
`LocalCache.java`), which now takes 54 ms. For Scala, main without extraction detection, run twice on the same base, took a median
of 24 and 23 ms, a slowest file of 578 and 605 ms (zio `ZIO.scala`) and 29.1 and 28.4 s in all; with it, 22.5 ms,
545 ms and 27.8 s. The difference is within the noise between runs. The 19 ms of the Scala run below predates two
Scala fixes on main.

## 2026-10-22: Scala

**Corpus:** the last non-merge commits touching Scala in three projects, with the Scala plugin 2025.1.32:
typelevel/cats (Scala 2 syntax, 40 commits), zio/zio (cross-built for Scala 2 and 3, 80 commits) and scala/scala3
(the compiler, written in Scala 3 with indentation syntax, and its tests, 40 commits). 145 of the 160 commits modified
a Scala file: 596 files (cats 307, zio 118, scala3 171). The summary now records the dialect each file was parsed in.

**Overall:** 536 files were `ANALYZED` and 60 `PARTIAL`; none fell back to the native diff. The median analysis time
was 19 ms, against 4 ms for Java and Kotlin, since the dialect is chosen by parsing both sides first; the slowest file
took 542 ms (zio `ZStream.scala`, 6300 lines). No file broke the nothing-hidden rule and none had a difference with
nothing reported. Every file, cats and zio included, took the Scala 3 dialect: the Scala 3 parser accepts their Scala 2
syntax, and no file used a construct Scala 3 dropped.

79 files were flagged for review:

| Flag | Files |
| --- | --- |
| `status` (`PARTIAL`) | 60 |
| `noisy` | 15, 8 of them `PARTIAL` |
| `rename` | 10 |
| `rename-candidate` | 4 |
| `same-name` | 1 |

### Wrong: Scaladoc markup counted as a parse error

50 of the 60 `PARTIAL` files (cats 18, zio 2, scala3 30) parse without a single error in code. Their errors are the
Scaladoc parser's: wiki links that close before they open (`[[F[A]]]` in prose, `` `[[Ior.Left Left]][A]` ``), links
that cross tags, and an unbalanced `{{{ … }}}` code block. The provider counts every `PsiErrorElement`, so each declaration whose doc
comment has one is `UNANALYZED`, changed or not: cats `Alternative.scala` shows the untouched `separateFoldable` as
unanalyzed, and the 177-line `package object cats` is unanalyzed for a two-line change to one of its properties. The
same errors are counted for both dialects, so they never changed the dialect.

### Wrong: valid Scala 3 the Scala plugin cannot parse

The other 10 `PARTIAL` files are scala3 compiler sources that compile, but where the Scala plugin's parser reports
errors: `this.match` used as a selector, a leading infix operator (`|| sym.owner == …`) continuing a condition on the
next line, `for (orig, forwarded) <- …` with a tuple pattern, `then""` without a space, `.tpe: @unchecked match`, a
trailing comma after a definition, and an interpolated string ending in `}$debugInfo"`. The provider cannot do better
than the PSI, but each such error makes its whole declaration unanalyzed: `Scanners.scala` shows the 1445-line class
`Scanner` as unanalyzed for a one-line change elsewhere.

Across all 60 files, 163 declaration rows are unanalyzed, many of them unchanged on both sides.

### Noisy: a trait turned into a class

cats "Reduce jar size by using abstract classes" changes `private trait RepresentableMonad` into `abstract private
class RepresentableMonad`, and the same in `Func.scala` and `IndexedReaderWriterStateT.scala`. A kind change is a
removed and an added declaration (§6.8), so each one-line change shows the container removed, the new one added and
every member as moved; in `IndexedReaderWriterStateT.scala` the unchanged `implicit def F` even shows as removed and
added, since other containers in the file have members named `F` too.

### Checked against `git show`

22 flagged files across all three repositories:

| File | Outline | Verdict |
| --- | --- | --- |
| cats `Alternative.scala` | unchanged `separateFoldable` unanalyzed | wrong: Scaladoc |
| cats `package.scala` | `package object cats` unanalyzed | wrong: Scaladoc |
| zio `ZStream.scala` | unchanged declarations unanalyzed | wrong: Scaladoc |
| scala3 `Parsers.scala` | `object trim` and its members unanalyzed | wrong: Scaladoc |
| scala3 `SymDenotations.scala` | class `ClassDenotation` unanalyzed | wrong: parser (leading `\|\|`) |
| scala3 `Namer.scala` | declarations unanalyzed | wrong: parser (`for (a, b) <-`) |
| cats `Representable.scala` | traits removed, classes added, members moved | noisy: kind change |
| cats `Func.scala` | `AppFuncApplicative` removed and added | noisy: kind change |
| cats `IndexedReaderWriterStateT.scala` | `IRWSTFunctor` removed and added, `F` removed and added | noisy: kind change |
| cats `FlatMap.scala` | `AbstractFoldableFlatMap` rename candidate from `FoldableFlatMap` | right (besides one Scaladoc row) |
| cats `NonEmptyReducible.scala` | members moved into the new `NonEmptyReducibleTrait` | right |
| cats `NonEmptyList.scala` | a doc example's spacing shows as changed | right: comment text |
| zio `FiberRefs.scala` | `needsTransformWhenForked` removed, `needTransformWhenForked` added | judgement call: renamed and rewritten |
| zio `CyclicBarrier.scala` | most members removed and added | right: rewritten |
| zio `showcase.scala` | declarations removed and added | right: rewritten |
| scala3 `AggregateClassPath.scala` | `searchLocations` rename candidate from `asURLs` | judgement call: one method replaced another |
| scala3 `ClassPath.scala` and four siblings | `asURLs` removed, `searchLocations` added | right |
| scala3 `FileWriters.scala` | `openOptions` rename candidate from `fastOpenOptions` | right |
| scala3 `ScaladocConfigs0.scala` | `def dottyExternalMapping` removed, `val dottyExternalMapping` added | judgement call: kind change |
| scala3 `ScaladocGeneration.scala` | 219 lines of declarations removed | right |
| scala3 `api.scala` | new enum, class and object added | right |
| scala3 `CustomReflectSelectableTestScala3.scala` | tests added | right |

### Whitespace

34 files had whitespace-only changes. 31 came out formatting-only, all in one cats reformatting commit; the other 3
changed whitespace inside comments, which is a comment change, as for Java and Kotlin. Since every file took Scala 3,
Scala 2 code also runs under `INDENTATION_SIGNIFICANT`, so re-indenting it would be a content change; no commit in the
corpus did that.

### What to fix

1. Ignore parse errors inside Scaladoc comments, both for `hasParseError` and in the dialect choice; Scaladoc markup
   is not code. This removes 50 of the 60 `PARTIAL` results.
2. Treat a declaration whose own tokens are identical on both sides as `UNCHANGED` even when it has a parse error,
   so a parser gap only marks code that changed (§6.7). This removes the unanalyzed rows for unchanged declarations.
3. Pair a trait and a class (and a `def` and a `val`) with the same name in the same container as a kind change of
   one declaration, rather than a removed and an added one, so their members match in place.
4. Consider choosing Scala 2 for code that parses in both dialects but has no Scala 3 syntax, so re-indenting Scala 2
   code stays formatting-only.
5. Recheck the 10 parser-gap files with newer Scala plugin releases; report the constructs to the Scala plugin if
   they still fail.

Items 1, 2, 3 and 4 shipped in 0.1.1; item 5 remains a check for later Scala plugin releases. The text above and below
records the run before those fixes.

**After fixes 1, 2 and 4** (Scaladoc errors ignored, identical declarations unchanged despite parse errors, Scala 2 for
code without Scala 3 syntax), on the same corpus: 595 files `ANALYZED` and 1 `PARTIAL` (scala3 `Implicits.scala`,
where the changed declaration itself has a parser gap), against 536 and 60; 1 unanalyzed row, against 163. All 307
cats files now take Scala 2, zio 109 of 118 (the other 9 are in `scala-3/` source directories or use top-level
definitions) and scala3 17 of 171, 433 in all. 21 files are flagged, against 79: `rename` 10, `noisy` 7,
`rename-candidate` 4, `same-name` 1, `status` 1; the trait-to-class files remain. The median time was 23 ms and the
slowest file took 619 ms (zio `ZStream.scala`), since files without Scala 3 syntax are now parsed in both dialects.

**After the kind-change fix** (fix 3, rule M4b), on the same corpus and with extraction detection in both runs: 29 files
are flagged, against 33 with the rule turned off: `rename` 9 (10), `noisy` 5 (7), `same-name` 0 (1), the extraction
flags unchanged (8 and 4), `rename-candidate` 4 and `status` 1. The three cats trait-to-class files are clean:
`Representable.scala` shows `trait → class RepresentableMonad` and `RepresentableBimonad` and nothing else (11
reported rows before, 2 now), `Func.scala` shows `trait → class AppFuncApplicative` with its members in place (9 to 4),
and in `IndexedReaderWriterStateT.scala` `class → trait IRWSTFunctor` keeps its unchanged `implicit def F` unreported,
while the `F` really added to `RWSTAlternative` stays added (9 to 5). scala3 `ScaladocConfigs0.scala` shows its two
`def` → `val` changes as `function → property dottyExternalMapping` and `javaExternalMapping` (15 to 13 rows); the
rest of that file is a real rewrite. Every file is still `ANALYZED` but scala3 `Implicits.scala`; the median time was
22 ms.

## 2026-10-22: 0.1.0 noise pass

**Corpus:** the same 234 commits and 1279 files as before 0.1.0, from the same clones.

**Overall:** every file was `ANALYZED`. The median analysis time was 4 ms and the slowest file took 158 ms (okhttp
`CallTest.kt`). The nothing-hidden check is now exact and about linear for local changes, so it ran on all 1279 files
(865 before): none broke the rule and none had a difference with nothing reported.

84 files were flagged for review, against 100 before 0.1.0:

| Flag | Before the noise pass | After the noise pass (0.1.0) |
| --- | --- | --- |
| `rename` (removed + added that look like a rename) | 70 | 21 |
| `uncertain` | 7 overload sets, plus the M4 cases fixed for 0.1.0 | 1 |
| `rename-candidate` (new) | | 55 |
| `noisy` | 16 | 12 |
| `same-name` | 1 | 1 |

### Rename candidates

55 files have rename candidates. Of the 15 checked against `git show` across all six repositories, 14 were right and
one was a judgement call: moshi `AdapterGenerator` split `generateToJsonFun` into `generateToJson` and
`generateToJsonRegular`, and the candidate follows the bulk of the body to `generateToJsonRegular`. The guava
`entryIterator` → `internalEntryIterator` commit and the spring-petclinic `testFoo()` → `foo()` commit now read as
renames. Sibling tests with the same body are told apart by their names; one petclinic test,
`testProcessCreationFormWithBlankName`, still is not, because its siblings' names are about as close.

The 21 files still flagged `rename` are mostly real rewrites (okhttp `EchTest.kt`, commons-lang
`LockingVisitorsTest`), declarations too small to compare by content (guava `abstract int distinctElements();`, the
empty `reset()` → `clear()` of the fixtures), renames with heavily changed bodies (guava `TempFileCreator`
`createTempFile` overrides) and one-to-two splits the margin leaves alone (Exposed
`minimumPluginConfigurationsForDatabaseApplied` → `…Applied01` and `…Applied02`).

### Overloads

The commons-lang `TypeUtils`, moshi `JsonAdapter` and Exposed `Queries.kt` overload sets now pair as signature
changes. The one file still uncertain is moshi `JvmDescriptors.kt`, where one extension property,
`Executable.jvmMethodSignature`, became two, `Constructor<*>.jvmMethodSignature` and `Method.jvmMethodSignature`: a
real ambiguity.

### Labels

Labels keep a space between words (`Class<out Annotation>`, `vararg Class<out Annotation>`) and show a Kotlin receiver
before the name (`Cart.isFull()`).

## 2026-10-22: before 0.1.0

**Corpus:** the last 40 non-merge commits touching Java or Kotlin in square/okhttp, google/guava, apache/commons-lang,
JetBrains/Exposed, square/moshi and spring-projects/spring-petclinic: 234 commits, 1279 modified files.

**Overall:** every file was `ANALYZED`; no file fell back to the native diff. The median analysis time was 5 ms and the
slowest file took 179 ms (okhttp `CallTest.kt`), far inside the 5 s timeout. No checked file broke the nothing-hidden
rule and none had a difference with nothing reported. The nothing-hidden check aligns the texts character by
character, so it ran only on files where the product of the two lengths is at most 4 × 10^8: 865 of the 1279 files.
The 414 larger files were analyzed but not checked.

100 files were flagged for review. Grouped by cause:

### Wrong: unchanged declarations reported as uncertain

Rule M4 makes every declaration whose (kind, path, name) key occurs more than once on a side uncertain, even when
the declarations are identical on both sides. The outline then shows untouched code as uncertain, often with a dozen
candidates each.

| Case | Example |
| --- | --- |
| Several unnamed declarations of one kind in a container | commons-lang `ClassUtils`: four unchanged static initializers, uncertain in both commits that touched the file |
| Equal signature keys for different declarations | guava `ImmutableSortedMultiset`: twelve `of(…)` overloads appear twice (the deprecated copies have the same parameter types), 24 uncertain nodes for a change that only adds a `serialVersionUID` field |
| Kotlin `vararg` dropped from the signature (§6.6) | moshi `Moshi.kt`: `adapter(Type, Class<out Annotation>)` and `adapter(Type, vararg Class<out Annotation>)` share the key `Type,Class<outAnnotation>`, so they are uncertain in all 7 commits that touched the file, including one that only changed imports |
| Same-signature members in one container | Exposed `References.kt`: two unchanged `orderBy(Pair<Expression<*>,SortOrder>)` |

Proposed fix, before the release: pair same-key declarations whose text is identical, then pair the rest of a
same-key group in source order when both sides have the same number of them; keep `...` for a Kotlin `vararg`
parameter, as for Java.

### Noisy: overload sets whose signatures all changed

When every overload of a name changes signature at once, rule M3 cannot pair them, so all of them are uncertain
with each other as candidates. Examples: commons-lang `TypeUtils` (each `isAssignable(…, Map)` gained a `boolean`
parameter), moshi `JsonAdapter` (`T?` → `T` on three `toJson` overloads), Exposed `Queries.kt` (`batchInsert` gained
a parameter). This is the conservative behaviour ADR 0003 asks for, but a pairing by parameter-list similarity and
position would resolve most of them.

### Noisy: renames reported literally

70 files: a renamed method, field or class is reported as removed + added, as the first release intends (Q2). Most are
at the same lines with the same or nearly the same body, for example a guava commit renaming `entryIterator` and
`distinctElements` across 13 files and a spring-petclinic commit renaming test methods `testFoo()` to `foo()` in 10
files. This is the strongest case for [rename candidates](ROADMAP.md#rename-candidates).

### Noisy: extractions

moshi `AdapterGenerator`: the body of `generateFromJsonFun` moved into a new `generateFromJsonRegular`, shown as a
changed shell plus an added method, as [extraction detection](ROADMAP.md#extraction-detection) describes. Linked since
[extraction detection](#2026-10-23-extraction-detection).

### Labels hard to read

Removing all whitespace from signatures (§6.6) also removes it from the labels: `Class<outAnnotation>`,
`Multiset<?extendsE>`. A Kotlin extension function without parameters reads `formatIsoDate(Date.)`. Proposed fix:
collapse whitespace to one space where it separates words, and show the receiver before the name
(`Date.formatIsoDate()`).

### Not a problem

- `noisy` (16 files): every case was a large addition of new tests or classes, correctly reported as added.
- `same-name` (1 file): okhttp `FakeSocket.kt`, where `close()` was removed from two classes and added to a new one;
  correct.


## 2026-11-15: Python P2 real-commit labels and benchmark (flask, attrs)

- Projects: `pallets/flask` (HEAD `49943b5a94413a530761350f04e896f76e8d620e`) and `python-attrs/attrs` (HEAD `2a1fb86d44816afcc60e86d57956ce3604820326`) cloned under `../smartdiff-corpus/` (not committed). Corpus validation: `./gradlew :test --tests '*CorpusValidationTest*' -Psmartdiff.validation.corpus=<list>` with list lines:
  - `../smartdiff-corpus/flask --no-merges --max-count=25 HEAD`
  - `../smartdiff-corpus/attrs --no-merges --max-count=25 HEAD`
  
  (the test appends rev-list path filters). **First error from earlier attempt (verbatim):** `java.lang.IllegalStateException: git rev-list --no-merges --max-count=25 -- *.java *.kt *.scala *.json *.py failed in ../smartdiff-corpus/flask with exit code 129`; cause was the list missing a revision (fixed by appending `HEAD`). **Outcome (re-run):** **130 files from 48 commits**, **3 flagged** (1 extraction-near-miss, 1 noisy, 1 rename-candidate), all **ANALYZED** (no PARTIAL/FAILED reported); per-file timings in `build/reports/smartdiff-validation/` (examples 6–32 ms).
- Real-commit labels: 30 commits (15 flask, 15 attrs) under `src/test/testData/python/relationships/commits/{flask,attrs}`, drafted via the relationship benchmark draft tool then reviewed. Per-declaration diff cross-check (reviewer script over 1704 function/class entries): 14 flagged; 3 corrected (`attrs 3bb6382 typing_tests/pyrefly.py` class `D`, `attrs 3bb6382`/`attrs c1dc5dc typing_tests/baseline.py` class `NGClass2` → `MATCHED/UNCHANGED` after checking `git show`). 11 explained by nested/class-level changes in touched hunks. Open engine issue: in `attrs 3bb6382 typing_tests/pyrefly.py` class `D` is reported `CHANGED` though the commit inserted lines above its decorator (cause not found).
- Python-only relationship benchmark (fresh run, corpus listing only Python case folders plus the two Python commit lines, 84 entries; output `build/reports/smartdiff-relationships-py`): **Status smoke run**, **Gate Passed** (no-new-wrong-pairs context per report header), **Cases 132**, scored 132/0 hidden/unlabelled/drafts/skipped, **Usages 5 reported / 5 matched / 0 wrong / 0 missed**, reference statuses NOT_GROUPED=128/GROUPED=4. **Per corpus (python):** precision 0.943, recall 0.847, wrong share 0.057, presence 0.993, content 0.988, moved 1.000, signature 0.500, kind 1.000, usage precision 1.000, usage recall 1.000 (median 2 ms, p95 35 ms, slowest 102 ms). **Per kind (python):** RENAME TP21 FP1 FN4 (P0.955, R0.840); MOVE TP9 FP0 FN0 (1.000, 1.000); KIND_CHANGE TP4 FP0 FN0 (1.000, 1.000); EXTRACT TP13 FP2 FN2 (0.867, 0.867); INLINE TP3 FP0 FN3 (1.000, 0.500). **Unlabelled files: none**. Notes: the earlier run showed stale unlabelled entries from a drafts report; this fresh run shows no unlabelled files.
