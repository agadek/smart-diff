# Rename grouping

Status: implemented, 2026-11-28; R25 implemented 2026-12-22

**Description:** Groups a renamed declaration with the [usages](../../GLOSSARY.md#usage) in the same file that changed only to follow the rename, so the reviewer reads the rename once.

**Use case:** A reviewer opens a diff where a method was renamed and twelve calls to it were updated. The outline shows `rename total → sum  renamed, 12 usages` once, and selecting it frames every call, instead of twelve separate changes to read.

## Requirements

- **R1** A reference pass runs after the [comparison engine](../../GLOSSARY.md#comparison-engine) and adds each grouped usage to its rename [relationship](../../GLOSSARY.md#relationship) as [evidence](../../GLOSSARY.md#evidence).
- **R2** The engine's result is shown first, and the pass updates it when it finishes.
- **R3** The pass runs only when the diff's file belongs to the open project, and otherwise the result stays the engine's.
- **R4** Usages are grouped only for a rename that the request's [confidence](../../GLOSSARY.md#confidence) policy marks high.
- **R5** A usage is grouped only when it resolves to the renamed declaration on both sides.
- **R6** A usage that does not resolve, or resolves to another declaration, stays an ordinary change.
- **R7** A usage is grouped only when the rename is its only change.
- **R8** A grouped usage stays part of a counted change, and grouping never hides it.
- **R9** The rename's [label](../../GLOSSARY.md#label) gives the number of grouped usages after the `renamed` label of R25: `rename total → sum  renamed, 12 usages`.
- **R10** A declaration whose only changes are grouped usages is labelled `usages renamed`.
- **R11** Selecting the rename frames every grouped usage on both sides.
- **R12** Each grouped usage adds the symbol it resolves to and both its ranges as reference evidence; it adds no endpoint.
- **R13** Only usages in the compared file are grouped.
- **R14** The pass covers Java, Kotlin in K2 mode and Scala, with one resolver per language.
- **R15** The Kotlin and Scala resolvers are reviewed in the Plugin Verifier report for both target IDEs; the verifier resolves the optional Scala dependency and installs a compatible Scala plugin for each target IDE.
- **R16** The pass stops promptly when the comparison is cancelled.
- **R17** The pass adds at most 1 s per file, and past that the result has no grouped usages.
- **R18** Every rename in the 440-case benchmark corpus, including all 120 real commits and the 16 usage-grouping cases, is usage-reviewed, and the pass adds no wrongly grouped usage against the baseline.
- **R19** The pass runs in the two-sided diff outline, and in the Changes tree and the review trees for a file whose result has a high-confidence rename; the merge outline and three-sided diffs show the engine's result.
- **R20** The pass also covers Go, Rust, PHP, SQL, and JavaScript and TypeScript, with one resolver per language.
- **R21** In Go and Rust, a method call on a value stays an ordinary change.
- **R22** In PHP, JavaScript and TypeScript, a member usage is grouped only on `this`, `$this` or a class name.
- **R23** In SQL, a usage is grouped only when it is written like the declaration's name, without quotes and in the same letter case.
- **R24** The Go, Rust, PHP and SQL relationship benchmarks each have a usage-grouping case, and the pass adds no wrongly grouped usage there.
- **R25** A [rename candidate](../../GLOSSARY.md#rename-candidate) with at least one grouped usage is labelled [`renamed`](../../GLOSSARY.md#renamed) instead of `rename candidate`, in its row and in the summary line's count; one without grouped usages keeps `rename candidate`.

## Out of scope

- Renames of local variables and parameters.
- Usages in other files.
- Method calls in Go and Rust, which their plugins resolve only with the language's SDK or standard library.
- PHP member usages on `self` or `static`, which the PHP plugin does not resolve in a file built from text.
- Usage-grouping cases for JavaScript and TypeScript, which have no relationship benchmark yet.
- A colour per rename in the editors, which comes with the [refactorings view](06-refactorings-view.md).

## References

- [Details: design and tests](04-rename-grouping-details.md)
- [Structural relationships plan §7](../../STRUCTURAL-RELATIONSHIPS.md#7-reference-aware-rename-grouping)
- [Relationship model](02-relationship-model.md)
- [ADR 0008](../../adr/0008-relationships-are-the-source-of-truth-for-pairing.md)
- [ADR 0002](../../adr/0002-parser-neutral-model-with-psi-first.md)
- [Validation, 2026-11-04](../../VALIDATION.md#2026-11-04-relationship-matching)
- [Usage gate, 2026-11-07](../../VALIDATION.md#2026-11-07-rename-grouping-usage-gate)
