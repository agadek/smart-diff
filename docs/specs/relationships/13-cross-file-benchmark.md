# Cross-file benchmark

Status: implemented, 2027-01-01

**Description:** Measures how well [cross-file moves](../../GLOSSARY.md#cross-file-move) and [cross-file extractions](../../GLOSSARY.md#cross-file-extraction) are found, against labelled change sets of several files, so that a change to how they are found or grouped is accepted or rejected by its numbers. This is the "benchmark first" step of [code moved or extracted to another file](../../ROADMAP.md#code-moved-or-extracted-to-another-file).

**Use case:** Before grouping moved methods into one `extracted class` row, a developer runs the benchmark and records how often today's notes are right, missing or wrong for each refactoring on RefactoringMiner's list. After the change they run it again, and the run fails if any link or label is wrong that was not wrong before.

## Requirements

- **R1** `CrossFileBenchmarkTest` runs every checked-in cross-file case as part of the ordinary test run.
- **R2** A case is a folder `src/test/testData/<corpus>/relationships/cross-file/<case>/` with an `old` folder, a `new` folder and a `label.yaml`.
- **R3** Every file in either folder is one file of the case's [change set](../../GLOSSARY.md#change-set): a file only in `new` is added and a file only in `old` is deleted.
- **R4** Each file is compared as its diff compares it, and links are found among all the files as a change set of the Changes tree finds them.
- **R5** A label lists the expected links, each with its kinds, its old end and its new end.
- **R6** A label lists the expected groups, each with its kind, its new container and its old containers. Both lists are always written, `[]` when empty, and a label that leaves one out fails.
- **R7** An end names its file, its container path, its [kind](../../GLOSSARY.md#kind) and its name, and its [signature](../../GLOSSARY.md#signature) only when the label gives one.
- **R8** A link kind is `MOVE`, `EXTRACT`, `PULL_UP` or `PUSH_DOWN`.
- **R9** A group kind is `EXTRACTED_CLASS`, `EXTRACTED_SUPERCLASS` or `EXTRACTED_INTERFACE`.
- **R10** The labels are closed: a reported link or group that no label lists is wrong.
- **R11** The cases cover move class, move method, move and rename method, extract and move method, pull up method, push down method, extract superclass, extract interface, extract class, and a same name elsewhere category that has no correct link.
- **R12** Each category has at least 3 cases for each of Java, Kotlin, Scala 2 and Scala 3.
- **R13** The cases are split into a tuning set and a held-out set, and the report gives the held-out results separately. Where a category has cases with two sources or two targets, one of them is a tuning case.
- **R14** A reported link whose ends match a labelled link is a true positive for each kind both list, a wrong kind for each kind only the report lists, and a missed kind for each kind only the label lists.
- **R15** A reported link whose ends match no labelled link is a wrong link, and a labelled link that no reported link matches is a missed link.
- **R16** A reported group matches a labelled group when the kind, the new container and the set of old containers are the same.
- **R17** For each link kind and group kind, the report gives true positives, false positives, false negatives, precision and recall, per corpus, per category, per split and overall, with `n/a` for a precision or recall with nothing to divide.
- **R18** The report lists every wrong link, wrong kind, wrong group, missed link and missed group, each with its case.
- **R19** The report goes to `build/reports/smartdiff-cross-file/` as `report.md` and `report.json`, with the engine version and the corpus revision.
- **R20** The corpus revision changes when any case file or label changes.
- **R21** The run fails when it has a wrong link, wrong kind or wrong group that the checked-in baseline does not have.
- **R22** The run fails when a comparison throws, breaks the nothing-hidden rule or takes longer than the 5 s [analysis limit](../../GLOSSARY.md#analysis-limits).
- **R23** The run fails when a category has fewer cases than R12 asks for, or a label names a category or corpus that R11 and R12 do not list.
- **R24** A baseline of today's matching is checked in at `src/test/testData/cross-file-baseline/report.json` and recorded in VALIDATION.md.
- **R25** Two runs on the same cases give the same report apart from times.

## Out of scope

- Real commits, which need every file of a commit labelled.
- The Tree-sitter languages, Python and the other PSI languages.
- Moves inside one file, which the [relationship benchmark](01-relationship-benchmark.md) covers.

## References

- [Details: design and tests](13-cross-file-benchmark-details.md)
- [Relationship benchmark](01-relationship-benchmark.md), [moves across files](09-moves-across-files.md), [extractions across files](10-extractions-across-files.md)
- [RefactoringMiner](https://github.com/tsantalis/RefactoringMiner), whose list of refactoring types the categories follow
