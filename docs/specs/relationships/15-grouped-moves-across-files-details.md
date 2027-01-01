# Grouped moves across files: details

Status: implemented, 2027-01-02

**Feature:** [Grouped moves across files](15-grouped-moves-across-files.md)

## Design

An extracted group is found after the pairs and extractions of [relationships/09](09-moves-across-files-details.md), [10](10-extractions-across-files-details.md) and [14](14-pull-up-and-push-down-details.md), from the same summaries, and is shown the same way: as notes and links on rows, never as a `Relationship` of a `ComparisonResult` (R18, [ADR 0003](../../adr/0003-conservative-classification.md)).

### Types (R16)

`CrossFileMoves.scan`, in the same walk as the candidates, gives each file a second list, `FileSummary.types`: one `CrossFileType` for every type row (a class, interface, trait, object, enum or record) of the file's container tree, whatever its presence, with its subject, its presence, its range on each side, its `OutlinePath`, its supertypes on each side (relationships/14 R1), and, on each side, the subjects and ranges of the methods and functions directly inside it, read from the node's children. An added type that is a candidate keeps the index of its candidate, so R4 can check it. A type whose supertypes are null, because its provider does not record them, is never a target or a source (R16).

### Matching (R1 to R4)

`CrossFileMoves.matchGroups(files, types, pairs)` runs after the extractions:

1. **Extracted superclass:** for each added type of kind `CLASS`, the `PULL_UP` pairs whose added end's owner is that class. With at least one, it is an `EXTRACTED_SUPERCLASS`, and its sources are the distinct classes and objects that own the removed ends. An added interface or trait that receives pull ups, such as Java default methods or a Kotlin interface body, makes no group; its members keep their pull up links (R1).
2. **Extracted class:** for each other added type of kind `CLASS` or `OBJECT`, the `MOVE` pairs whose added end's owner is that class and whose removed end's owner is a type that is matched, not removed. With at least two, it is an `EXTRACTED_CLASS`, and its sources are those owners (R2). One moved member into a new class stays a plain move: the new class may have been written for it.
3. **Extracted interface:** for each added interface or trait `I`, every matched type of kind `CLASS`, `OBJECT`, `ENUM` or `RECORD` in another file whose new supertypes name `I` and whose old ones do not. It is a source when, for every method `I` declares, the type has a method of that name and signature on both sides. `I` must declare at least one method, so a marker interface is never a group. As for relationships/14 R14, when type rows of two or more files of the change set have `I`'s name, a supertype of that name does not say which type it is, and `I` is no group. With at least one source it is an `EXTRACTED_INTERFACE` (R3).
4. An added type that is an end of a pair, or inside one, is skipped, whatever its kind (R4).

**File order** is the order of the files' paths from the project directory, compared as strings. Source names in notes (R5, R6) follow it, and so do the copies of one pulled up member on the left side of the popup (R11).

A group is `CrossFileMoves.Group(kind, targetFile, targetIndex, sources, members)`, where `members` are the pairs that gave it members, in the order of their added ends in the new type and, for pairs that share an added end, in file order of their removed ends; an interface has no members.

### Notes and links (R5 to R9, R15)

`CrossFileLink` gets the group kinds `EXTRACTED_CLASS`, `EXTRACTED_SUPERCLASS` and `EXTRACTED_INTERFACE`, and for a group the list of its sources and members.

- The target's row gets one link, with the note `extracted superclass from UserService, UserAudit`: source names in file order (see Matching), at most 3 and then `+N more` (R5, R6).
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
| R1 | `CrossFileGroupsTest`: a new class that receives pull ups from two classes is one extracted superclass with both sources; one pull up from one class is a group too; a pull up into a new interface or trait is none, and its members keep their notes; a member pulled up from a trait is no member of a class's group |
| R2 | `CrossFileGroupsTest`: a new class, and a new Kotlin object, that receive two moves from one class are extracted classes; one move is not, nor one member that two pairs share; moves from a class that was deleted are not |
| R3 | `CrossFileGroupsTest`: a new interface that two classes now implement, with methods they already had, is an extracted interface; one whose method a class adds in the same change, or that a class already named, is not; an interface that now extends it is no source; a new interface that declares no method is none; an interface whose name another file declares too is none |
| R4 | `CrossFileGroupsTest`: a class moved from another file, and a class inside it, are no group; a moved object is none |
| R5 to R9 | `CrossFileGroupsTest`: the notes of a target with one, two and four sources, of each source, and the member notes kept |
| R10, R13 | `CrossFileGroupsTest`: the Go to texts and choices, and the members a source's popup takes, also when two sources share a file |
| R11, R12, R14 | `CrossFileGroupsTest`: the stacked left text and the titles for a superclass and an interface; the two copies of a member pulled up from two classes in file order |
| R15 | `CrossFileGroupsTest`: the marker rows of a target and a source; the trees match a set whose implementers have no candidates |
| R16 | `CrossFileGroupsTest`: types without supertypes give no group, and a move from one does not count toward an extracted class |
| R17 | `CrossFileBenchmarkTest` with the re-recorded baseline; VALIDATION.md gives the new numbers |
| R18, R19 | `CrossFileGroupsTest`: labels and rows without links unchanged; `SmartDiffSettingsTest` as relationships/09 |
| R10, R11, R15 | Manual check: in a project with a commit that adds `UserBase.java` with two methods pulled up from `UserService.java` and `UserAudit.java`, open the commit in the Git log, open only `UserBase.java`, and check the notes, both actions from the target and a source, and the marker list |
