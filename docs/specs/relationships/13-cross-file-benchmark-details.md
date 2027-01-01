# Cross-file benchmark: details

Status: implemented, 2027-01-01

**Feature:** [Cross-file benchmark](13-cross-file-benchmark.md)

## Design

### Where it plugs in

`CrossFileBenchmark` in the test fixtures runs the cases, and `CrossFileBenchmarkTest` runs it over the checked-in cases in every `./gradlew check` (R1). There is no opt-in property: 120 cases of two to four small files each take a few seconds, and the gate only guards anything if it runs on every change.

A case runs as the trees do for a change set ([relationships/09](09-moves-across-files-details.md)):

1. Every file of `old` and `new` is compared with `compareSafely` and the declaration engine, with `detectCodeMoves = false`, as `ChangesSummaryService` compares a file of the Changes tree. A missing side is an empty text (R3).
2. An analyzed or partly analyzed result gives its outline rows with `OutlineModel.build` and its candidates with `CrossFileMoves.candidates`. Any other result takes no part, as in the IDE.
3. `CrossFileMoves.match` and `CrossFileMoves.matchExtractions` find the links of the whole set, and `CrossFileMoves.chainLinks` gives one link for each, from its removed end (R4).

The files are named by their path inside `old` or `new`, so two files with the same name in different folders are told apart as the notes tell them apart (relationships/09 R12).

### Label format

One `label.yaml` per case, beside `old` and `new`:

```yaml
case: extract-class-1
corpus: java                 # java, kotlin, scala2 or scala3
category: extract-class
split: tuning                # or held-out
expected:
  links:
    - kinds: [MOVE]
      old: { file: "OrderService.java", path: "class OrderService", kind: METHOD, name: "findByCustomer" }
      new: { file: "OrderFormatter.java", path: "class OrderFormatter", kind: METHOD, name: "findByCustomer" }
  groups:
    - kind: EXTRACTED_CLASS
      new: { file: "OrderFormatter.java", path: "", kind: CLASS, name: "OrderFormatter" }
      old:
        - { file: "OrderService.java", path: "", kind: CLASS, name: "OrderService" }
notes: "A new class OrderFormatter takes findByCustomer and totalOf from OrderService."
```

- `file` is the path inside `old` or `new`; `path` is the container path as the outline shows it, such as `class OrderService`, and empty for a top-level declaration (R7).
- `signature` is optional. The cases have no overloads, so they leave it out and a label does not depend on how each language prints its parameter types.
- A link lists every kind that is true of it: a method pulled up is `[MOVE, PULL_UP]`, because its code moved and it moved into the superclass (R8). A many-to-one refactoring lists one link per source, such as two subclasses that each lose the method their new superclass gains.
- A group names the new container and each old container the members came from (R6, R9). An extracted interface has a group and no link, because no code moves.
- There is no `ambiguous` list: the labels are closed (R10), so a case where no link is correct lists none, and any link reported for it is wrong.
- The label's `case` must be its folder's name and its `corpus` the folder above `relationships`; a mismatch fails the run with the label's path.

### Cases

The cases come from RefactoringMiner's list of refactoring types, narrowed to those that move code between files (R11). Each category has three cases per corpus, in three domains (orders, invoices and users), so that one body is not scored three times (R12). One case of each category and corpus is `tuning`, the other two `held-out` (R13). It is the first case, except in `pull-up-method`, `push-down-method`, `extract-superclass` and `extract-interface`, where it is the third, the one with two sources or two targets, so that grouping can be tuned without reading held-out cases.

| Category | What the commit does | Expected |
| --- | --- | --- |
| `move-class` | a second top-level class, a nested class, or a class into a file in another package, moves to its own file | one `MOVE` of the class |
| `move-method` | a method moves to an existing class in another file, or to a new one | one `MOVE` |
| `move-and-rename-method` | the same, with a new name | one `MOVE` between two names |
| `extract-and-move-method` | the code of a method goes into a new method of another class, which it now calls | one `EXTRACT` |
| `pull-up-method` | a method moves from one or two subclasses into their existing superclass | one `[MOVE, PULL_UP]` per subclass |
| `push-down-method` | a method moves from a superclass into one or two subclasses | one `[MOVE, PUSH_DOWN]` per subclass |
| `extract-superclass` | a new superclass takes one or two methods from one or two classes that now extend it | `[MOVE, PULL_UP]` per method and class, one `EXTRACTED_SUPERCLASS` |
| `extract-interface` | a new interface declares what one or two classes already have, and they implement it | one `EXTRACTED_INTERFACE`, no link |
| `extract-class` | a new class takes two methods from a class | one `MOVE` per method, one `EXTRACTED_CLASS` |
| `same-name-elsewhere` | a method is removed and another one with the same name and parameters but other code is added elsewhere; a method is copied into two new classes; a class is deleted and an unrelated one with a same-named method is added | nothing |

A method removed and copied into two classes is a push down when the two classes are subclasses of the class it left, with one link per subclass, and no link when they are unrelated classes.

The Kotlin classes that implement an extracted interface add `override`, as Kotlin needs it; the Java and Scala ones stay as they were.

The cases are written by a script kept outside the repository; the checked-in files are the source of truth, and a label is edited by hand like any other.

### Scoring (R14 to R16)

- Ends are compared by file, path, kind, name and, when the label gives one, signature. `null`, `""` and `()` are one signature.
- Each reported link claims the first unclaimed labelled link whose old and new ends both match it. It then scores each kind on its own: a kind both list is a true positive, a kind only the report lists is a wrong kind and a false positive, a kind only the label lists is a missed kind and a false negative.
- A reported link that claims nothing is a wrong link, and each of its kinds is a false positive. A labelled link that nothing claimed is a missed link, and each of its kinds is a false negative.
- A reported group claims the first unclaimed labelled group of the same kind whose new container matches and whose old containers match one to one, in any order. Otherwise it is a wrong group; an unclaimed labelled group is a missed group.

A wrong kind is what the roadmap calls a wrong label, such as `pulled up` on a plain move: the gate treats it like a wrong link.

### Report (R17 to R20)

`report.md` and `report.json` in `build/reports/smartdiff-cross-file/`:

- the engine version, the corpus revision, the number of cases and the median and slowest case time;
- true positives, false positives, false negatives, precision and recall for every link kind and group kind, overall, per corpus, per split and per category. Every kind is listed, with `n/a` where nothing divides, so two reports line up;
- the lists of wrong links, wrong kinds, wrong groups, missed links, missed kinds and missed groups, each line naming its case as `<corpus>/<case>`;
- `wrong`, the sorted gate keys of every wrong link, wrong kind and wrong group; `shortfalls`; and `failures`.

The corpus revision is a SHA-256 over the path and bytes of every file of every case run, in path order, cut to 12 hexadecimal digits (R20).

### Gate (R21 to R23)

The run fails when:

- `wrong` has a key that the baseline's `wrong` does not have (R21). A key the baseline has and the run does not is an improvement, not a failure. A missing baseline file fails with `baseline not found: <path>`;
- a comparison throws, a result breaks `NothingHidden`, or one comparison takes longer than 5000 ms (R22);
- a category has fewer than 3 cases in a corpus, or a label names an unknown category, corpus, kind or split (R23).

Only `no-new-wrong-pairs` is offered. Precision on 120 small cases swings by whole points with one link, so a precision gate would fail on noise, as [relationships/01](01-relationship-benchmark-details.md#thresholds-and-reasons) found for the file benchmark.

A change that should fix a wrong link or add a kind updates the baseline in the same pull request, and its description lists what moved between the two reports.

### Baseline (R24)

The first baseline is today's matching: relationships/09 and 10 with no groups and no pull up or push down. Its `report.json` is checked in at `src/test/testData/cross-file-baseline/report.json`, and VALIDATION.md records its corpus revision and its numbers. Its recall of `PULL_UP`, `PUSH_DOWN` and every group kind is zero, as nothing reports them yet.

### Later features

The next step of [code moved or extracted to another file](../../ROADMAP.md#code-moved-or-extracted-to-another-file) adds groups and the pull up and push down kinds. The benchmark then maps them from the links and groups the matcher returns, in `CrossFileBenchmark.runCase`, and the labels stay as they are.

## Tests

| Requirement | Check |
| --- | --- |
| R1, R13, R17 to R19, R21 to R23 | `CrossFileBenchmarkTest`: the checked-in cases run, pass the gate against the checked-in baseline, and their report has every section, kind, corpus, split and category |
| R2 to R4 | `CrossFileBenchmarkTest`: a case with a method moved into an added file in a subfolder and a deleted file finds one `MOVE` with both ends named by their paths |
| R5 to R9, R23 | `CrossFileBenchmarkTest`: a label with a link and a group parses; an unknown kind, group kind, category or corpus, a missing list of groups and kinds that are not a list fail with the label's path |
| R7 | `CrossFileBenchmarkTest`: an end without a signature matches any, one with a signature matches only that one, and another file or container is another end |
| R10, R14, R15 | `CrossFileBenchmarkTest`: a matched link with an extra and a missing kind, an unlisted link and an unreported link give the expected counts and lists |
| R13 | `CrossFileBenchmarkTest`: each corpus and category with a case of two sources or two targets has such a tuning case |
| R11 | `CrossFileBenchmarkTest`: the category list, and no link or group in any `same-name-elsewhere` label |
| R12, R23 | `CrossFileBenchmarkTest`: one case short of a category is a shortfall, and a corpus with no cases has one for each category |
| R16 | `CrossFileBenchmarkTest`: a group matches with its sources in another order, and not with fewer sources or another kind |
| R17 | `CrossFileBenchmarkTest`: `n/a` with nothing to divide |
| R20 | `CrossFileBenchmarkTest`: editing a label changes the corpus revision |
| R21 | `CrossFileBenchmarkTest`: a wrong key the baseline has passes, a new one fails, a missing baseline fails |
| R24 | `CrossFileBenchmarkTest`: the baseline is checked in with no shortfall, and VALIDATION.md records its revision and path |
| R25 | `CrossFileBenchmarkTest`: two runs of the Java cases give the same `report.json` apart from times |
