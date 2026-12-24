# Changed since review

Status: implemented, 2026-12-23; R4 and R5 amended 2026-12-24

**Description:** When a change with a [reviewed mark](../../GLOSSARY.md#reviewed-mark) gets new text, the [structural outline](../../GLOSSARY.md#structural-outline), the [Changes tree](../../GLOSSARY.md#changes-tree) and the [review trees](../../GLOSSARY.md#review-tree) say that it is [changed since review](../../GLOSSARY.md#changed-since-review), instead of showing it as if it had never been read.

**Use case:** A reviewer marks most of a pull request as reviewed and asks for two fixes. The author pushes them. The reviewer opens the pull request again and sees `2 changed since review` in the summary line and on the file rows, chooses "Changed Since Review Only", and reads just the two methods the fix touched.

## Requirements

- **R1** When the outline compares a file and shows a change whose reviewed mark has other text, and the mark was made in the review of that diff ([outline/12](12-reviewed-marks.md) R18), the change becomes changed since review; a review-later flag on other text is still only dropped ([outline/12](12-reviewed-marks.md) R8, [outline/26](26-review-buttons.md) R23).
- **R2** A change that is changed since review is not reviewed and not flagged for later; marking it reviewed, or clearing the file's marks, ends the state, and new text keeps it.
- **R3** Its row ends with the [label](../../GLOSSARY.md#label) `changed since review`, after its other labels and drawn as [outline/51](51-one-color-per-kind.md) R7 says, and the [label legend](../../GLOSSARY.md#label-legend) explains it.
- **R4** While at least one change of the file is changed since review, the [summary line](../../GLOSSARY.md#summary-line) and the status line of [outline/16](16-review-navigation.md) R12 show `C changed since review` after `N/M reviewed` and `K to review later`, or in their place.
- **R5** "Changed Since Review Only" in the [change type filter](../../GLOSSARY.md#change-type-filter) menu, one of the choices of [outline/52](52-clear-outline-filters.md) R5, is off by default, and with it on the outline leaves out every other change, as it does a hidden [change type](../../GLOSSARY.md#change-type).
- **R6** The Changes tree and the review trees show the label and the summary part `C changed since review` by the rules of R1 to R4, also before an outline has compared the file; a file row shows that part before its counts ([changes-tree/09](../changes-tree/09-review-progress.md) R22).
- **R7** "Mark Reviewed and Next" and [review across files](21-review-across-files.md) stop at a change that is changed since review, as they stop at an unreviewed one.
- **R8** With no change of the file reviewed before its text changed, the outline, the trees, the summary line and the status line are the same as without this feature.

## Out of scope

- Showing what changed since the review, such as a diff against the reviewed text; the reviewed text is not stored, only its fingerprint.
- "Show Only Changed Since Review" in the trees' "Hide Change Types" menu.
- Ordering the outline or the navigation so that changes changed since review come first.

## References

- [Details: design and tests](39-changed-since-review-details.md)
- [Reviewed marks](12-reviewed-marks.md) R8
- [Review buttons](26-review-buttons.md) R17, R23
- [Review progress in the Changes tree](../changes-tree/09-review-progress.md) R13
