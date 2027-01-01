# Pull up and push down: details

Status: implemented, 2027-01-01

**Feature:** [Pull up and push down](14-pull-up-and-push-down.md)

## Design

Pull up and push down are kinds of the cross-file moves of [relationships/09](09-moves-across-files-details.md), found by the same `CrossFileMoves.match` from the same candidates and shown the same way: as notes and links on rows, never as a `Relationship` of a `ComparisonResult` (R12, [ADR 0003](../../adr/0003-conservative-classification.md)).

### Supertypes (R1, R10)

- `Declaration.supertypes: List<String>?` holds the names a class, interface, trait or object declares as its supertypes, in source order, and is null when the provider does not record supertypes. Each name is written without its package, its type arguments and its constructor arguments: `com.acme.Base<T>()` is `Base`.
- The Java provider reads them from `PsiClass.extendsList` and `implementsList`, the Kotlin provider from `KtClassOrObject.superTypeListEntries`, and the Scala provider from the template parents of a class, trait or object. All three are in packages that already have their rows in [PLATFORM-API.md](../../PLATFORM-API.md) (Kotlin and Scala PSI) or are public (Java PSI), so no new row is needed; a new use of an unstable API would need one.
- The declaration engine copies them onto `ChangeNode.oldSupertypes` and `newSupertypes`, both null by default. Every other provider and engine leaves them null, so its moves stay `MOVE` (R10).

### Candidates

`CrossFileMoves.candidates` gives each removed or added candidate its owner: the name of the nearest type row above it (a class, interface, trait, object, enum or record), `MoveCandidate.owner`, and that row's supertypes, `ownerSupertypes`: both sides' for a removed candidate (its class may have gained the supertype in the same change), the new side's for an added one. A candidate with no such row, or whose row's supertypes are null, has no owner and is never a pull up or a push down.

### Kinds of a pair (R2, R3)

`CrossFileMoves.Pair` gets `kind`: `MOVE`, `PULL_UP` or `PUSH_DOWN`. After R6 to R9 of relationships/09 pair a removed and an added candidate:

1. `PULL_UP` when the removed candidate's `ownerSupertypes` holds the added candidate's `owner` (R2).
2. Else `PUSH_DOWN` when the added candidate's `ownerSupertypes` holds the removed candidate's `owner` (R3).
3. Else `MOVE`.

A name is compared as written, case included. An owner is named by its name on its candidate's side: the old name for a removed candidate, the new name for an added one, so a class renamed in the same change is compared by the name its row shows on that side. When type rows of two or more files of the change set have the compared name, on either side, the kind stays `MOVE`: the name does not say which class the supertype is, and [ADR 0003](../../adr/0003-conservative-classification.md) leaves an unsure pair at the weaker kind (R14). `CrossFileMoves.scan` collects the type names of each analyzed file in the same walk as its candidates, whether or not it has any, and `CrossFileMoves.match` counts them across the change set for this check.

### Several copies (R4 to R6)

Step 2 of relationships/09 Matching leaves a subject with more than one removed or added candidate unlinked. It now first tries:

- **Pull up:** exactly one added candidate and two or more removed ones. Each removed candidate must be in another file than the added one, have an owner whose supertypes hold the added candidate's owner, have at least `MIN_TOKENS` tokens, and share at least `MIN_SHARED` of its tokens with the added one. Then each becomes a `PULL_UP` pair with the same added candidate (R4).
- **Push down:** exactly one removed candidate and two or more added ones, each in another file, with an owner whose supertypes hold the removed candidate's owner, and the same token limits. Then each becomes a `PUSH_DOWN` pair with the same removed candidate (R5).
- When any candidate of the subject fails its check, or an owner's name is ambiguous as above, the subject stays unlinked, as before (R6, R14). So a method removed from one class and copied into two unrelated ones is still never guessed.

These options are taken with the others, shallowest first, and skipped when a container of either end is paired (relationships/09 R9).

### Notes and actions (R7 to R9)

`CrossFileLink` gets the pair's kind. `CrossFileLink.note` says `pulled up` or `pushed down` in place of `moved`, with the edit count of relationships/11: `pulled up unchanged to UserBase.java`, `pushed down with 2 edits from InvoiceBase.java` (R7). An end with several links already joins their notes with commas and lists them before Go to and Compare with Original run, as relationships/10 R15 does for a source with several targets (R8). The trees and markers read the same links (R9).

### Benchmark (R11)

`CrossFileBenchmark.runCase` reports `[MOVE, PULL_UP]` or `[MOVE, PUSH_DOWN]` for a pair of that kind and `[MOVE]` for the others. The baseline is re-recorded in the same pull request, with VALIDATION.md. The `pull-up-method` and `push-down-method` rows then have a recall of 1.000 for their kind, and the gate shows no new wrong link or kind.

### Failure behaviour

As relationships/09: a file without a summary takes no part until it has one, and a failure while matching is logged and leaves the rows without notes. A provider that cannot read a supertype leaves it out, so that class's moves stay `MOVE`.

## Tests

| Requirement | Check |
| --- | --- |
| R1 | `JavaDeclarationProviderTest`, `KotlinDeclarationProviderTest`, `ScalaDeclarationProviderTest`: a class that extends a qualified generic class and implements an interface records both simple names; a Kotlin class with a constructor call and a Scala class with `with` do too |
| R2, R3 | `CrossFileMovesTest`: a method moved into the superclass of its class is a pull up, into a subclass a push down, into an unrelated class a move; a class that gains the superclass in the same change is a pull up |
| R4 to R6 | `CrossFileMovesTest`: a method removed from two subclasses and added once to their superclass gives two pull ups; one added to two subclasses gives two push downs; when one of the two removed classes does not extend the target, or one copy differs too much, nothing is linked; copies into two unrelated classes are not linked |
| R7, R8 | `CrossFileMovesTest`: the notes of both ends with and without edits; an end with two links has two notes and two choices |
| R9 | `CrossFileMovesTest`: the marker rows of a pull up |
| R10 | `CrossFileMovesTest`: candidates without supertypes keep `MOVE` and leave two removed copies unlinked |
| R11 | `CrossFileBenchmarkTest` with the re-recorded baseline; VALIDATION.md gives the new numbers |
| R12, R13 | `CrossFileMovesTest`: labels and rows without links unchanged; `SmartDiffSettingsTest` as relationships/09 |
| R14 | `CrossFileMovesTest`: a move into a superclass whose name a class in a third file also has stays `MOVE`, and two copies pulled up into it stay unlinked; a class renamed in the change is compared by the name of its side |
| R7 to R9 | Manual check: in a project with a commit that pulls `activeNames` up from two subclasses, open the commit in the Git log, open only `UserService.java`, and check the notes, both actions from all three ends, and the marker list |
