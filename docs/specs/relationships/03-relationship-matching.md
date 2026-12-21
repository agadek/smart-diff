# Relationship matching

Status: implemented, 2026-11-04; R21 implemented, 2026-11-23; R22 and R23 implemented, 2026-12-21

**Description:** Improves how the declaration engine pairs renamed, reordered and kind-changed declarations, by scoring every option over the whole candidate graph and keeping ambiguous cases unpaired.

**Use case:** A reviewer opens a diff where several methods were renamed and reordered at once. More of them show as one row with their old and new names, and none of them is paired with the wrong declaration.

## Requirements

- **R1** The matcher keeps rules M1, M2, M4, M4b and the unique-key part of M3 as the first source of [candidates](../../GLOSSARY.md#candidate).
- **R2** A rename candidate is scored by content, name, parameter types, nearest matched siblings and order.
- **R3** Source position adds to a score but never pairs two declarations on its own.
- **R4** Pairs are chosen over the whole candidate graph of the file at once, so one pair never takes a better option from another, within the 20 000-node search cap; a group at the cap uses the best feasible assignment found.
- **R5** A pair is taken only when its score reaches the pairing floor and beats every rival by a margin, unless the names clearly decide between close options.
- **R6** When no rename option clearly wins, the declarations stay [added](../../GLOSSARY.md#added) and [removed](../../GLOSSARY.md#removed), and each tied option is a low-[confidence](../../GLOSSARY.md#confidence) [relationship](../../GLOSSARY.md#relationship).
- **R7** Declarations with the same body in one container are never paired by content alone.
- **R8** Overloads that differ in signature or content are paired by their parameter types and content, before any rename candidate is considered.
- **R9** A declaration that is renamed and reordered, or changed in kind and reordered, gives one relationship with all its kinds.
- **R10** A paired rename's confidence follows the thresholds of the request, and a tied option is low.
- **R11** Ties in the score go to the order on the [old side](../../GLOSSARY.md#old-side), then on the [new side](../../GLOSSARY.md#new-side).
- **R12** A group with more possible pairs than the pair limit, or more assignment work than the work limit, is left unpaired.
- **R13** Matching stops promptly when the comparison is cancelled.
- **R14** The median and slowest time per language stay within the [analysis limits](../../GLOSSARY.md#analysis-limits).
- **R15** The change passes the [benchmark](01-relationship-benchmark.md) gate `no-new-wrong-pairs` against the recorded baseline.
- **R16** Held-out precision is at least the baseline for every relationship kind and language.
- **R17** The golden fixtures keep their rows, or each changed row is reviewed and listed in the pull request.
- **R18** The engine version changes.
- **R19** Changing a confidence threshold never changes which declarations are paired.
- **R20** The default high threshold is chosen on the tuning split only, and a failed held-out check does not change it.
- **R21** A field, property, variable or constant too short for the content score still pairs by content when it has an initializer and is otherwise the same on both sides.
- **R22** A declaration whose name a new declaration took is paired with the added declaration that has its old code, when that rename scores clearly better than the same-name pair and has no close rival.
- **R23** A removed and an added declaration pair as a medium-confidence rename when every use of the old name in the matched declarations became a use of the new name, and of no other.

## Out of scope

- Grouping a rename with its usages; R23 reads uses only as the evidence for a pair.
- A declaration that took a removed declaration's name while the old declaration of that name was renamed the other way round, the mirror of R22.
- Inlining.
- Changes to the outline.
- A label for a high-confidence rename other than rename candidate.
- Relationships across files.
- Rename candidates across unmatched containers.

## References

- [Details: design and tests](03-relationship-matching-details.md)
- [Structural relationships plan §6](../../STRUCTURAL-RELATIONSHIPS.md#6-matching)
- [Rename candidates](../declarations/03-rename-candidates.md)
- [Relationship model](02-relationship-model.md)
- [Relationship benchmark](01-relationship-benchmark.md)
- [ADR 0003](../../adr/0003-conservative-classification.md)
- [ADR 0008](../../adr/0008-relationships-are-the-source-of-truth-for-pairing.md)
- [Validation, 2026-11-04](../../VALIDATION.md#2026-11-04-relationship-matching)
