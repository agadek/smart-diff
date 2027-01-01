# Pull up and push down

Status: implemented, 2027-01-01

**Description:** A [cross-file move](../../GLOSSARY.md#cross-file-move) of a member into a [supertype](../../GLOSSARY.md#supertype) of its class is shown as a [pull up](../../GLOSSARY.md#pull-up), and one into a subclass as a [push down](../../GLOSSARY.md#push-down). A method pulled up from two subclasses, or pushed down into two, is linked once for each subclass, where [moves across files](09-moves-across-files.md) links none. This is the pull up and push down step of [code moved or extracted to another file](../../ROADMAP.md#code-moved-or-extracted-to-another-file).

**Use case:** A reviewer reads a commit that moves `activeNames` from `UserService.java` and `UserAudit.java` up into their superclass in `UserBase.java`. Today both removed rows and the added row show no note, because the same method was removed twice. With this feature both removed rows say `pulled up unchanged to UserBase.java`, the added row says `pulled up unchanged from UserService.java, pulled up unchanged from UserAudit.java`, and "Compare with Original" compares each copy with the new one.

## Requirements

- **R1** The Java, Kotlin and Scala providers record the supertypes that each class, interface, trait and object names in its declaration, on each side.
- **R2** A cross-file move is a pull up when the supertypes of the removed declaration's class, on either side, name the added declaration's class.
- **R3** A cross-file move is a push down when the new side's supertypes of the added declaration's class name the removed declaration's class.
- **R4** Where [relationships/09](09-moves-across-files.md) R7 finds one added and several removed declarations of the same subject, each removed declaration is linked to the added one as a pull up when each is a pull up by R2 and passes relationships/09 R6 and R8.
- **R5** Where relationships/09 R7 finds one removed and several added declarations of the same subject, each added declaration is linked to the removed one as a push down when each is a push down by R3 and passes relationships/09 R6 and R8.
- **R6** When one of those declarations fails R4 or R5, none of them is linked.
- **R7** The notes of a pull up say `pulled up` and those of a push down `pushed down` where relationships/09 R10 and R11 and [relationships/11](11-edits-in-moved-code.md) say `moved`.
- **R8** A declaration with several links shows one note per link, joined by commas, and offers each link to choose from before "Go to Moved Declaration" and "Compare with Original" run.
- **R9** The Changes tree's and the review trees' declaration rows and the [relationship marker](../../GLOSSARY.md#relationship-marker) list show the same notes as the outline.
- **R10** A language whose provider records no supertypes shows its cross-file moves as relationships/09 and 11 do.
- **R11** On the [cross-file benchmark](13-cross-file-benchmark.md), every `pull-up-method` and `push-down-method` link is found with its kind, and no case gets a wrong link or a wrong kind.
- **R12** Pull up and push down never change a file's comparison result, its relationships, its summary line or its [reviewed marks](../../GLOSSARY.md#reviewed-mark).
- **R13** "Link code moved or extracted to another file" turns them on and off with cross-file moves.
- **R14** A cross-file move stays a move, and several copies stay unlinked, when two files of the change set declare a class, interface, trait, object, enum or record with the name that R2 or R3 compares.

## Out of scope

- Pull up and push down inside one file.
- Supertypes found by resolving names: a supertype is matched by its name as written, without its package and type arguments.
- Python and the other PSI languages and the [Tree-sitter languages](../../GLOSSARY.md#tree-sitter-language).
- A new class that receives the pulled up members, which [grouped moves across files](15-grouped-moves-across-files.md) shows as one extracted superclass.

## References

- [Details: design and tests](14-pull-up-and-push-down-details.md)
- [Moves across files](09-moves-across-files.md), [edits in moved code](11-edits-in-moved-code.md), [cross-file benchmark](13-cross-file-benchmark.md)
- [ADR 0003](../../adr/0003-conservative-classification.md)
