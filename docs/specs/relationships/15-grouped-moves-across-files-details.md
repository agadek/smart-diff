# Grouped moves across files: details

Status: proposed, 2027-01-01

**Feature:** [Grouped moves across files](15-grouped-moves-across-files.md)

## Design

An extracted group is found after the pairs and extractions of [relationships/09](09-moves-across-files-details.md), [10](10-extractions-across-files-details.md) and [14](14-pull-up-and-push-down-details.md), from the same summaries, and is shown the same way: as notes and links on rows, never as a `Relationship` of a `ComparisonResult` (R18, [ADR 0003](../../adr/0003-conservative-classification.md)).

### Types (R16)

`CrossFileMoves.candidates` gives each file a second list, `FileSummary.types`: one `CrossFileType` for every class, interface, trait or object row of the file's container tree, whatever its presence, with its subject, its presence, its range on each side, its `OutlinePath`, its supertypes on each side (relationships/14 R1), and, on each side, the subjects of the methods and functions directly inside it, read from the node's children. An added type that is a candidate keeps the index of its candidate, so R4 can check it. A type whose supertypes are null, because its provider does not record them, is never a target or a source (R16).

### Matching (R1 to R4)

`CrossFileMoves.matchGroups(files, types, pairs)` runs after the extractions:

1. **Extracted superclass:** for each added type, the `PULL_UP` pairs whose added end's owner is that type. With at least one, it is an `EXTRACTED_SUPERCLASS`, and its sources are the distinct types that own the removed ends (R1).
2. **Extracted class:** for each other added class, the `MOVE` pairs whose added end's owner is that class and whose removed end's owner is a type that is matched, not removed. With at least two, it is an `EXTRACTED_CLASS`, and its sources are those owners (R2). One moved member into a new class stays a plain move: the new class may have been written for it.
3. **Extracted interface:** for each added interface or trait `I`, every matched type in another file whose new supertypes name `I` and whose old ones do not. It is a source when, for every method `I` declares, the type has a method of that name and signature on both sides. With at least one source, and `I` declaring at least one method, it is an `EXTRACTED_INTERFACE` (R3).
4. An added type that is an end of a pair, or inside one, is skipped (R4).

A group is `CrossFileMoves.Group(kind, targetFile, targetIndex, sources, members)`, where `members` are the pairs that gave it members, in the order of their added ends in the new type; an interface has no members.

### Notes and links (R5 to R9, R15)

`CrossFileLink` gets the group kinds `EXTRACTED_CLASS`, `EXTRACTED_SUPERCLASS` and `EXTRACTED_INTERFACE`, and for a group the list of its sources and members.

- The target's row gets one link, with the note `extracted superclass from UserService, UserAudit`: source names in file order, at most 3 and then `+N more` (R5, R6).
- Each source's row, a matched type whose `End` is its old range as for an extraction source, gets one link with the note `superclass extracted to UserBase in UserBase.java`, the file named by `nameOf` (R7, R8).
- The notes are added after the row's other notes. Member rows keep theirs (R9).
- `CrossFileMoves.targets` adds a marker row for each group link with the kind `MOVE`, and `CrossFileMoveService.annotate` passes the links to the trees (R15).

### Actions (R10 to R14)

- Go to reads "Go to Original Declaration" on a target and "Go to Extracted Declaration" on a source, as relationships/10 R12 does. On a target with several sources, it lists the sources by their notes' names and files before it opens one (R10).
- Compare with Original builds the left side from the old text of each source file: the old code of each member, from the start of its first line, in `members` order, joined by one blank line (R11). For an interface, it takes from each source the methods whose subjects the interface declares, in the interface's order (R12). From a source, only that source's members are taken (R13). The right side is the target's new code. The left title lists the source files, `UserService.java, UserAudit.java`; the right is titled as relationships/09 R16 does (R14).
- The texts are read on a pooled thread, as relationships/09 does. When a source file cannot be read, the popup is not shown and "Cannot read <file>" shows in a balloon.

### Benchmark (R17)

`CrossFileBenchmark.runCase` maps each group to a benchmark `Group`: its kind, its target's end, and one end per source. The baseline is re-recorded in the same pull request, with VALIDATION.md, and the gate shows no new wrong group.

### Failure behaviour

As relationships/09. A group whose target or source file loses its summary is not shown until matching runs again.

## Tests

| Requirement | Check |
| --- | --- |
| R1 | `CrossFileGroupsTest`: a new class that receives pull ups from two classes is one extracted superclass with both sources; one pull up from one class is a group too |
| R2 | `CrossFileGroupsTest`: a new class that receives two moves from one class is an extracted class; one move is not; moves from a class that was deleted are not |
| R3 | `CrossFileGroupsTest`: a new interface that two classes now implement, with methods they already had, is an extracted interface; one whose method a class adds in the same change, or that a class already named, is not |
| R4 | `CrossFileGroupsTest`: a class moved from another file is no group |
| R5 to R9 | `CrossFileGroupsTest`: the notes of a target with one, two and four sources, of each source, and the member notes kept |
| R10, R13 | `CrossFileGroupsTest`: the Go to texts and choices, and the members a source's popup takes |
| R11, R12, R14 | `CrossFileGroupsTest`: the stacked left text and the titles for a superclass and an interface |
| R15 | `CrossFileGroupsTest`: the marker rows of a target and a source |
| R16 | `CrossFileGroupsTest`: types without supertypes give no group |
| R17 | `CrossFileBenchmarkTest` with the re-recorded baseline; VALIDATION.md gives the new numbers |
| R18, R19 | `CrossFileGroupsTest`: labels and rows without links unchanged; `SmartDiffSettingsTest` as relationships/09 |
| R10, R11, R15 | Manual check: in a project with a commit that adds `UserBase.java` with two methods pulled up from `UserService.java` and `UserAudit.java`, open the commit in the Git log, open only `UserBase.java`, and check the notes, both actions from the target and a source, and the marker list |
