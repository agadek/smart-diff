# Grouped moves across files

Status: implemented, 2027-01-02

**Description:** A class added to a [change set](../../GLOSSARY.md#change-set) that took members from classes in other files, or that those classes now implement, is shown as one [extracted group](../../GLOSSARY.md#extracted-group): an `extracted class`, an `extracted superclass` or an `extracted interface`. Its row and its sources' rows say so, lead to each other, and "Compare with Original" shows the members' old code from every source stacked beside the new class. This is the grouping step of [code moved or extracted to another file](../../ROADMAP.md#code-moved-or-extracted-to-another-file); it builds on [moves across files](09-moves-across-files.md) and [pull up and push down](14-pull-up-and-push-down.md).

**Use case:** A reviewer reads a commit that adds `UserBase.java` and pulls `activeNames` and `initials` up into it from `UserService.java` and `UserAudit.java`. Today four member rows carry notes, and nothing says that the new class is a superclass made from the two old ones. With this feature the `UserBase` row says `extracted superclass from UserService, UserAudit`, each old class's row says `superclass extracted to UserBase in UserBase.java`, and one "Compare with Original" shows the old code of all four members beside the new class.

## Requirements

- **R1** An added class is an `extracted superclass` when it receives at least one [pull up](../../GLOSSARY.md#pull-up); its sources are the classes and objects the pulled up members came from. An added interface or trait that receives pull ups is no extracted group, and its members keep their pull up notes.
- **R2** An added class or object that is no extracted superclass is an `extracted class` when it receives at least two [cross-file moves](../../GLOSSARY.md#cross-file-move) that are neither pull ups nor [push downs](../../GLOSSARY.md#push-down) from classes, interfaces, traits, objects, enums or records that still exist on the new side; its sources are those declarations.
- **R3** An added interface or trait that declares at least one method, and whose name the type rows of only one file of the change set have, as [pull up and push down](14-pull-up-and-push-down.md) R14 requires, is an `extracted interface` when at least one class, object, enum or record of another file names it as a [supertype](../../GLOSSARY.md#supertype) on the new side only and, on both sides, has a method with the name and [signature](../../GLOSSARY.md#signature) of each method the interface declares; its sources are those declarations.
- **R4** A class, interface, trait or object that is an end of a cross-file move, or inside one, is never an extracted group.
- **R5** The added declaration keeps its `added` [label](../../GLOSSARY.md#label) and gets the note `extracted class from <sources>`, `extracted superclass from <sources>` or `extracted interface from <sources>`.
- **R6** The note names at most 3 sources by their names, in the order of their files' paths, then `+N more`.
- **R7** Each source keeps its labels and gets the note `class extracted to <declaration> in <file>`, `superclass extracted to <declaration> in <file>` or `interface extracted to <declaration> in <file>`.
- **R8** The note names the file as relationships/09 R12 does.
- **R9** The members' own notes stay as relationships/09, 11 and 14 give them.
- **R10** "Go to Extracted Declaration" on a source, and "Go to Original Declaration" on the added declaration, open the other file's diff with the other declaration selected, listing the sources to choose from when there are several.
- **R11** "Compare with Original" on the added declaration opens a popup with the old code of every member it received from every source, stacked in the order of the members in the new declaration, with the copies of one pulled up member in the order of their files' paths, on the left, and the new declaration on the right.
- **R12** For an extracted interface, the left side stacks the methods of each source that the interface declares.
- **R13** "Compare with Original" on a source shows only the members that source gave.
- **R14** The left side of the popup is titled with the file names of its sources, and the right side with its file name and lines.
- **R15** The Changes tree's and the review trees' declaration rows and the [relationship marker](../../GLOSSARY.md#relationship-marker) list show the same notes and offer the same actions.
- **R16** A language whose provider records no supertypes gets no extracted groups.
- **R17** On the [cross-file benchmark](13-cross-file-benchmark.md), every `extract-class`, `extract-superclass` and `extract-interface` group is found with its kind and sources, and no case gets a wrong group.
- **R18** Extracted groups never change a file's comparison result, its relationships, its summary line or its [reviewed marks](../../GLOSSARY.md#reviewed-mark).
- **R19** "Link code moved or extracted to another file" turns them on and off with cross-file moves.

## Out of scope

- Groups inside one file.
- An extracted subclass, and members pushed down into a new class.
- A class made from code extracted out of methods ([relationships/10](10-extractions-across-files.md)) rather than from whole moved members.
- The Refactorings view ([relationships/06](06-refactorings-view.md)) and the [change set overview](../changes-tree/17-change-set-overview.md), which do not list groups.
- Python and the other PSI languages and the [Tree-sitter languages](../../GLOSSARY.md#tree-sitter-language).

## References

- [Details: design and tests](15-grouped-moves-across-files-details.md)
- [Moves across files](09-moves-across-files.md), [extractions across files](10-extractions-across-files.md), [pull up and push down](14-pull-up-and-push-down.md), [cross-file benchmark](13-cross-file-benchmark.md)
- [ADR 0003](../../adr/0003-conservative-classification.md)
