# Relationship matching: details

Status: implemented, 2026-11-04; R21 implemented, 2026-11-23; R22 and R23 implemented, 2026-12-21

Feature: [Relationship matching](03-relationship-matching.md)

## Design

### Where it plugs in

`DeclarationMatcher` keeps rules M1, M2, M4 and M4b, and the unique-key part of M3, as they are. They pair by key, and their pairs stay high confidence. The change is to M3's repeated overload groups and to rule M5 (rename candidates): their greedy pass `Similarity.pairs` becomes a global assignment over the candidate graph, and rule M5's rename score gains the features of the [structural relationships plan](../../STRUCTURAL-RELATIONSHIPS.md#6-matching). The extraction detector is unchanged.

The building blocks that exist today and stay:

| Name | Value | Role |
| --- | --- | --- |
| `RENAME_THRESHOLD` | 0.7 | Rule M5's pairing floor. It stays a constant of the matcher, not a request threshold. |
| `OVERLOAD_THRESHOLD` | 0.5 | Rule M3's pairing floor. It stays. |
| `MARGIN` | 0.1 | How far ahead of every rival a pair must be. |
| `TIEBREAK_MIN` | 0.5 | The name similarity a close pair needs to be taken. |
| `TIEBREAK_MARGIN` | 0.2 | How much better the pair's names must be than every close rival's. |
| `MAX_SIMILARITY_PAIRS` | 10 000 | The largest number of possible pairs in a group the matcher compares; a larger group is not compared. |
| `MAX_ASSIGNMENT_WORK` | 10 000 000 | Work units one group may spend on the assignment: one per repair round, cost-matrix cell, Hungarian cell and search bound check. A group that spends more is left unpaired (R12). |

### Candidate groups

- **Rule M5:** one group for each pair of matched containers and for the top level, split by exact `DeclarationKind`. It is not split by kind family: a declaration that changed kind is found by M4b before M5 runs, and M5 never pairs across kinds.
- **Rule M3:** one group for each path and name that occurs more than once on a side.
- M1, M2 and the first unique-key pairing of M3 run as they do today. M3's repeated groups are then solved by the assignment, the remaining unique-key M3 declarations pair by key, and M4 marks what is left of a shared path and name as uncertain. M4b runs next, and M5 last. M4's uncertain declarations are excluded from M5, so M5 only sees declarations that are still unmatched and not uncertain.
- The groups are disjoint at the moment they are solved, because a declaration paired by an earlier group is no longer unmatched when a later group is built. Rule M3's groups are solved first, then M5's. Together they are the whole candidate graph of the file, so one group's choice never takes an option from another.

Rule M5 only pairs inside a pair of matched containers or at the top level. A rename that also moved to another container is therefore not a candidate of this feature; such a change is found by M2 or M4b only when the name is unchanged, which is not a rename. Rename candidates across unmatched containers are out of scope, as the feature file says.

### Score for rename candidates (M5)

Each edge gets a score from 0 to 1:

| Feature | Weight | Source |
| --- | --- | --- |
| Content | 0.83 | Dice coefficient of adjacent token pairs, without names, as today |
| Name | 0.03 | Character-pair similarity of the names, ignoring case, as today |
| Parameter types | 0.05 | Dice coefficient of the parameter types as bags, split at top-level commas, as today |
| Context | 0.03 | 1 when the nearest sibling before or after is matched on both sides to the same pair, 0 otherwise |
| Order | 0.06 | 1 minus the normalised distance between the two positions among siblings |

- **Order:** `1 - min(1, |oldPosition - newPosition| / max(oldSiblingCount, newSiblingCount))`, where a position is the index among the declaration's siblings, or the top-level index.
- **Context:** a sibling counts only when an earlier rule matched it: M1, M2, M3 or M4b. A sibling paired by M5, including by the same assignment, does not count, so the feature never depends on its own output. Within one group the container path is the same on both sides, so the container itself is not a score term.
- **Order alone** is 0.06 and context plus order 0.09, both below every floor, so neither can pair two declarations by itself (R3).
- **Weights** are tuned on the benchmark's tuning split only, never on the held-out split (R20). The 2026-11-05 tuning kept the content weight high: the 0.7 floor was calibrated to content, and the original rename-plus-reorder fixture pairs at content 0.75 with only parameter types and order to add. With `0.5, 0.15, 0.15, 0.1, 0.1` the tuning split loses 16 correct renames; with `0.83, 0.03, 0.05, 0.03, 0.06` it keeps all 57 correct renames and the original fixture pairs. Lower content weights lose between 2 and 28 of the tuning renames, and the higher content weights pair an unrelated removed and added property in the corpus validation. The tuning table is in the pull request and in [VALIDATION.md](../../VALIDATION.md#2026-11-04-relationship-matching).

**Short initialized values (R21).** The content feature is 0 when either side has fewer than `MIN_CONTENT` (6) tokens, names masked, so an empty method cannot pair by its braces. That floor also hides short fields: Python's `max_size = 7` has two tokens, `=` and `7`, and Kotlin's `const val LIMIT = 3` has four, so a renamed class variable or constant shows as removed and added, while Java's `static final int LIMIT = 3;` has six and pairs. For a declaration of kind `FIELD`, `PROPERTY`, `VARIABLE` or `CONSTANT` on both sides, under the floor, content is 1 when the two bigram bags are equal and contain a pair that starts with `=` (an initializer with a value), and 0 otherwise. A partly similar short value never counts, and a field without an initializer, such as `private int count;` or Python's `name: str`, stays unpaired by content, because a field replaced by another of the same type is common. Same-body groups (R7) still apply: when two removed or two added fields in a group share the value, content is not used for them.

**Same-body groups (R7).** When a declaration in a group has at least one other declaration on its own side with the same bigram bag — the same multiset of adjacent token pairs, names masked, that the content feature uses — content cannot tell the candidates apart. A single old and a single new declaration with the same body is not a duplicate: content does identify that one pair. For an edge that touches such a declaration the content weight becomes 0 and the other weights are renormalised to sum to 1: name 0.18, parameter types 0.29, context 0.18, order 0.35. Edges that touch no duplicated body keep the normal weights. Without the renormalisation the remaining evidence could reach only 0.17 and a duplicate body could never be paired, which contradicts today's behaviour and R7's "not by content alone". With it, a duplicate body pairs only when name, signature or position is clear.

**A reused name (R22).** M1 pairs two declarations of one key whatever their bodies, so a test renamed to `httpWithExcessiveStatusLine` while a new test takes its old name `httpWithExcessiveHeaders` pairs the two `httpWithExcessiveHeaders` and leaves the renamed test added (okhttp `7ef4fb4`). After M4b and before M5, in each pair of matched containers and at the top level, every M1 pair `(o, n)` of declarations without children whose content differs is scored as a rename edge, with the weights above, against each added declaration of the same kind in the new container that is unmatched and not uncertain. The best of them, `t`, takes `o` as a rename candidate when:

1. its score reaches the floor `RENAME_THRESHOLD` (0.7);
2. it beats the score of the same-name pair `(o, n)`, scored as a rename edge, name 1 included, by `MARGIN` (0.1);
3. it beats every other added option of `o` by `MARGIN`, and every removed declaration of the same kind in the old container scores no closer than `MARGIN` to `t`;
4. no other added option has `t`'s bigram bag, and no removed declaration has `o`'s (R7);
5. `t`'s name is not `o`'s, and no own token of `n` writes `t`'s name. A new `n` that calls `t` is an extraction or a delegation, such as `render` calling an extracted `renderLines` or an overload forwarding to its replacement; extraction detection links those, and pairing `o` with `t` would be a wrong rename.

`n` is then added and goes into M5's pool with the other added declarations, so it can still pair with a removed one. The pair's confidence comes from its score, as for any rename. The context feature reads the M1 to M4b pairs as they stood before this step, and M5's context reads them without the reused-name pairs, so neither step depends on its own output. Only containers' leaves are re-paired: a class that took another's name keeps its members' pairs. The mirror case, a renamed declaration taking a removed declaration's name, is not handled; it was not seen in the corpus.

**A rename known from its uses (R23).** A method renamed and rewritten, such as moshi's `skipTo(String)` becoming `skipToEndOfBlockComment()` (`5a46cd6`), shares too little content to pair. Its one call site does link the two: `!skipTo("*/")` became `!skipToEndOfBlockComment()`. After M5, the matcher pairs a removed declaration `r` with an added declaration `a` when:

1. neither has children, both have the same kind, and their containers are matched to each other (or both are top level);
2. `r`'s name is the name of no other old declaration and of no new declaration; `a`'s name is the name of no other new declaration and of no old declaration;
3. at least one own token of a matched declaration's old version writes `r`'s name, and for every such token the plain alignment of extraction detection §4.3, on the texts of the tokens that are neither whitespace, comments nor separators, deletes it and the gap it leaves in the new version (after the new token aligned to the last kept old token before it, and before the one aligned to the first kept old token after it) holds `a`'s name and no other qualifying added name;
4. `a` is claimed by no other removed declaration.

The pair's score is `RENAME_THRESHOLD` (0.7), with `Name` and `Score` evidence, so the default policy calls it medium: the content score that would make it high does not exist, and the reference pass, which groups only high renames, adds no usages (relationships/04). Raising `medium` makes it low, shown as removed and added, without changing which declarations pair (R19). A low-confidence tie of either declaration from M5 is dropped once they pair. The alignment shares one work budget per file, `MAX_WORK` of extraction detection (§4.5); when it runs out, no rename is found this way. Uses in removed or uncertain declarations are not read.

### Score for overloads (M3)

Overloads keep today's score, `(parameter-type Dice + content Dice) / 2`, and today's floor `OVERLOAD_THRESHOLD` (0.5). The rename weights do not apply: a group shares its name, so name similarity is constant, and the weighted score with the 0.7 floor would drop pairs that pair today (R8, R17). There is no name tie-break, because the names are equal; equal totals go to the old side's order, then the new side's (R11).

An overload pair has the same name and path; it differs in its signature or its content, and it is not a relationship (relationships/02, `Today's relationships`), so the confidence policy does not classify it and no low-confidence relationship is made for an overload group. A group the assignment leaves unpaired goes to M4 and stays uncertain with candidates, not with relationships (relationships/02 R29).

### Pairing floor and confidence policy

- The rename floor is `RENAME_THRESHOLD` (0.7), a constant of the matcher. The assignment can only choose edges at or above it. It is **not** the policy's `medium` threshold: the policy classifies the pairs the matcher forms and never decides which pairs those are (relationships/02 R9, R13, R25; R19).
- With the default policy `medium` is 0.7, the floor itself, so a default rename is high or medium, never low.
- Raising `medium` makes a pair between 0.7 and `medium` low. The assignment has already taken it, so it still occupies both endpoints and its rivals stay unpaired; only the pair's confidence and computed fields change, and its members now move because the low pair counts as an unmatched container for them. The same pairs are found as with the default policy (R19).
- Lowering `medium` below 0.7 forms no new pairs, because the floor stays at 0.7.
- The policy is applied after the assignment. No threshold can change the candidate graph.

**A low pair as a container.** A low rename that is a container is itself shown added and removed (relationships/02 R13), but for `containersMatch` it counts as unmatched. Its members keep the pairs the matcher found and are placed under the matched new container with `MOVE` relationships, so they do not appear unchanged under an added container. This changes only the pair's own fields and presence, and its members' move flag; it never changes which declarations are paired (R19).

### Assignment

For each candidate group:

1. Build an edge for every old and new declaration in the group. Only edges at or above the group's floor can be chosen.
2. A **rival** of a chosen edge is an edge from either of its endpoints to a declaration that the assignment leaves unpaired. A rival's score is its raw score, even when it is below the floor. The chosen edge **passes the margin** when every rival scores no more than the chosen score minus `MARGIN` (0.1).
3. In a rename group, an edge that fails the margin still passes when the name tie-break below decides for it.
4. Take the assignment with the largest total score among the assignments whose chosen edges all pass; each declaration appears at most once. The unrestricted maximum-weight matching is the upper bound; when it passes it is the answer, and otherwise the search branches over the rows, forbidding the violations, and keeps the best feasible assignment. The search is capped at 20 000 nodes, and the whole solve is capped at `MAX_ASSIGNMENT_WORK` work units spent across the upper bound, the repair rounds, the Hungarian cells and the search bound checks. At the node cap the search returns the best feasible assignment found; when the work runs out the group is left unpaired (R12). The empty assignment is always feasible. These are the two cases where the result is not proved largest; when neither `MAX_SEARCH_NODES` nor the work limit is reached, the result is exact.
5. Of assignments with equal total score, compare their pairs as `(old index, new index)` lists sorted by old index and then new index, lexicographically; if one list is a prefix of the other, the longer list wins. This gives the old side's source order, then the new side's (R11) as one deterministic order, and it never makes a pair the margin refuses (ADR 0008).
6. A group with more possible pairs than `MAX_SIMILARITY_PAIRS` is not compared; its declarations stay unpaired by this group. An M3 group's declarations then go through the second unique-key M3 pass and M4, and an M5 group's declarations stay added and removed (R12).
7. The matcher checks for cancellation every row (R13); a cancelled comparison stops there, as Failure behaviour says. The work budget checks cancellation before each spend, so cancellation still stops the comparison and is never reported as an unpaired group.

**Name tie-break (kept).** An edge that fails the score margin still passes when its name similarity is at least `TIEBREAK_MIN` (0.5) and every rival's name similarity is at least `TIEBREAK_MARGIN` (0.2) lower. This is today's rule with today's constants. It is applied to a chosen edge after the assignment, as part of the pass test; it is not a search key or a score. It is kept rather than replaced, because it is what lets today's near-ties with a clear name pair, and replacing it would lose pairs the golden fixtures and the benchmark show as correct. The name feature (0.03) also contributes to the score; the tie-break only resolves a near-tie the score cannot. The review notes of the [structural relationships plan](../../STRUCTURAL-RELATIONSHIPS.md#review-comments) ask for this choice to be explicit.

**Ties and low-confidence relationships (R6).** A declaration that the assignment leaves unpaired may still have a close option. For every such declaration, let `best` be its highest-scoring edge to another unpaired declaration, below the floor included. Every edge at or above the floor to another unpaired declaration whose score is within `MARGIN` of `best` is reported once, as a low-confidence relationship with the `RENAME` kind. The relationship carries `Name` and `Score` evidence; it claims no move, kind change or position, because nothing was paired. Its confidence is `LOW` whatever its score, even when the score is at or above `high`; the score stays in `Score` evidence (relationships/02 R6). The declarations keep no computed fields and stay added and removed (relationships/02 R13).

This is rule M5 only. M4's uncertainty is different and stays as it is: its declarations keep `candidates` and produce no relationship (relationships/02 R29). M4 runs before M5, so the two never describe the same declaration.

### How a low-confidence tie shows

- Both declarations stay added and removed: the outline and the Changes tree show one removed row and one added row, each on its side, with no rename candidate row and no `renamedFrom` note. The user sees two separate changes, exactly as without this feature.
- The relationship is only in `ComparisonResult.relationships` until the [refactorings view](06-refactorings-view.md) displays it. It does not hide a change (relationships/02 R20).
- A low-confidence tie is not a [rename candidate](../../GLOSSARY.md#rename-candidate). In the container tree a medium or high rename is, as relationships/02 R28 says; the refactorings view has its own marks in relationships/06 R8.

### Combined changes

A pair gets every kind that applies: rename when the matcher paired it as a rename candidate, move when the containers or order differ, kind change when the kinds differ, and the change's content and signature fields are set as today (R9).

- **Rename and move:** rule M5 pairs only inside matched containers, so a rename with a container change is not produced by this feature. A rename whose order among siblings changed is, and it carries `RENAME` and `MOVE`.
- **Kind change and move:** rule M4b pairs a declaration that changed kind and also changed order among its siblings; it carries `KIND_CHANGE` and `MOVE`. M4b does not pair a declaration that moved to another container.
- **Confidence:** a relationship with several kinds takes the lowest of its kinds' confidence (relationships/02 R26). A move and a kind change are high, so a renamed and reordered declaration takes the rename's.

**How a high-confidence rename is shown.** Decided 2026-11-04: a high-confidence rename keeps the rename candidate mark, exactly like a medium one (relationships/02 R28), and the outline does not change. No other label exists in this feature. [relationships/07](07-relationship-validation.md) is amended to match: high confidence is about the relationship's confidence, not about losing the candidate mark.

### Thresholds and reasons

- **Rename floor 0.7** (`RENAME_THRESHOLD`): today's value, and [declarations/03](../declarations/03-rename-candidates.md) R2 now delegates the score to this feature. The [2026-11-02 baseline](../../VALIDATION.md#2026-11-02-relationship-benchmark-baseline) has no wrong rename pair at it. It stays fixed so a policy change cannot change which declarations pair (R19; relationships/02 R9, R13).
- **Overload floor 0.5** (`OVERLOAD_THRESHOLD`): today's value for a group whose names are equal. The rename weights and the 0.7 floor would drop pairs that the 2026-11-02 baseline labels correct (R8, R17).
- **Margin 0.1** (`MARGIN`): today's value, which the validation found to prevent wrong pairs between near duplicates.
- **Name tie-break 0.5 and 0.2**: today's values. Keeping them preserves the near-ties the earlier greedy pass accepts; the [review notes](../../STRUCTURAL-RELATIONSHIPS.md#review-comments) require this to be a stated choice.
- **Same-body renormalisation**: without it the remaining evidence could reach only 0.17, below the floor, so no duplicate body could pair at all. The renormalisation lets name, signature and position decide (R7).
- **High threshold, tuned (R20):** relationships/02's `high = 0.85` is a starting value and is replaced by `0.82`. The tuning run uses the tuning split as the labels define it; in the 2026-11-04 corpus that is 202 checked-in cases, while all 120 real-commit labels are held-out, so 202 tuning cases and 222 held-out cases are not mixed. Its held-out split is not read. For each value from 0.70 to 1.00, it classifies every rename the matcher pairs on the tuning split; high-confidence precision is the share of high-confidence pairs that the labels mark correct, with every high pair in the denominator, wrong ones included. It takes the highest value that keeps that precision at least 95% (the target of [relationships/07](07-relationship-validation.md) R2) and keeps at least three quarters of the tuning split's correctly paired renames high; the three-quarter coverage floor is a-priori, chosen so high remains the majority band. At `0.82` the tuning split has precision 1.000 and coverage 0.754; at `0.83` coverage falls to 0.719, below three quarters. If no value meets both, `high` stays the default `0.82` and the pull request records the table and the failure; precision is never traded for coverage. Once chosen the value is fixed: a failed held-out check in 07 does not re-tune it, and the failure is reported as a release-gate failure. The value replaces `ConfidencePolicy.DEFAULT.high` and the registry default `0.82,0.7`, and the pull request records the table.
- **Assignment over greedy:** greedy can take a pair that leaves another declaration without its only option, where the global choice pairs both. The benchmark's `no-new-wrong-pairs` gate and held-out precision decide whether it ships (R15, R16). The 2026-11-04 run finds the same correct pairs, no wrong and no forced pair as the baseline, so the assignment adds and loses no scored pair on this corpus. The maintainer decided on 2026-11-05 that the whole-file assignment ships anyway because it is the rule the feature specifies; the earlier no-gain fallback to the greedy pass is removed. The scoring and the assignment are measured by the same gates.
- **Assignment work limit 10 000 000:** a dense near-tied group inside the pair limit can make the repair rerun the Hungarian matching many times without finding a feasible pair; a 100 by 99 group took about 20 s in the reproduction, past the 5 s [analysis limit](../engines/03-analysis-limits.md). At 10 000 000 the same group returns in about 1.1 s and is left unpaired (R12). Ordinary groups that need several million units, such as a moderate near-tied group that needs about 3.6 million, keep their pairs. The limit counts the repair rounds as well as the Hungarian and search cells, so a cheap round cannot loop without end. When neither `MAX_SEARCH_NODES` nor the work limit is reached, the result is exact.

### Benchmark treatment of low confidence

Only high and medium relationships are scored as reported relationships. A low-confidence relationship never pairs its declarations: it is either a tie the matcher left unpaired or a pair that a raised `medium` threshold moved below medium. It is counted in the report's confidence table (relationships/02 R33) and is never a true positive, false positive or [forced pair](../../GLOSSARY.md#forced-pair). Without this rule a tie in an ambiguous case would count as a forced pair, and a tie in any other case as a false positive, although nothing was paired. relationships/02's Benchmark section states the same exclusion; this section records how it applies to the low level that relationships/03 adds.

### Failure behaviour

The host's cancellation stops the match at the next cancellation check, so a comparison that reaches its time limit or is cancelled shows the host's timed-out or cancelled result (R13); the matcher does not return a partial greedy result, because the cancellation interface does not tell a time limit from a user cancellation. A group with more possible pairs than `MAX_SIMILARITY_PAIRS`, or with more assignment work than `MAX_ASSIGNMENT_WORK`, is not paired (R12). The work limit is not a time limit: the budget checks cancellation first, so a cancelled comparison still stops instead of returning an unpaired group.

### Engine version

`DeclarationEngine.VERSION` goes from 8 to 9, because the assignment's work limit and a low container pair's members change the result (R18). R21 raises it from 24 to 25. R22 and R23, with extraction detection's R19, raise it from 28 to 29.

## Tests

| Requirement | Check |
| --- | --- |
| R1 | `RelationshipMatchingTest` and `DeclarationMatcherTest`: every M1, M2, M4 and M4b fixture, and every unique-key M3 fixture, still pairs the same way |
| R2, R3 | `RelationshipMatchingTest`: changing content, name, parameter types, context or order one at a time changes the score; an order-only and a context-plus-order pair stay unpaired |
| R4, R5 | `RelationshipMatchingTest`: a fixture where greedy and global assignment differ; the 3 by 4 exact-search counterexample; a group at the search cap keeps a feasible deterministic result; a near-tie with unclear names stays unpaired; a near-tie with clear names pairs; a below-floor rival leaves the pair unpaired |
| R6 | `RelationshipMatchingTest`: the near-tie fixture has a low-confidence relationship for each tied option, none sets `renamedFrom`, and both declarations stay added and removed; a tie whose score is above `high` is still low |
| R7 | `RelationshipMatchingTest` and the duplicate-body fixtures in Java, Kotlin, Scala 2 and Scala 3: content weight 0, renormalised weights, a pair only when name or signature is clear |
| R8 | `RelationshipMatchingTest` and the overload fixtures in the four languages: the 0.5 floor and the parameter-types-plus-content score are unchanged; an overload tie stays uncertain with candidates and has no relationship |
| R9 | `RelationshipMatchingTest`: a rename with an order change, and a kind change with an order change |
| R10 | `RelationshipMatchingTest`: a policy test that moves a rename from high to medium, and one from medium to low |
| R11 | `RelationshipMatchingTest`: a tie fixture where only the old and new order decides; the margin still wins over order |
| R12 | `RelationshipMatchingTest`: a generated group with more than 10 000 possible pairs; no pair from that group; M3 declarations follow the unique-key pass and M4, M5 declarations stay added and removed; a generated 100 by 99 near-tied group returns within the time bound and stays unpaired; a moderate group that needs about 3.6 million work units keeps its pair under the default budget; a group over a small work limit is left unpaired while the same group below it keeps its exact result when neither cap is reached |
| R13 | `RelationshipMatchingTest`: a cancellation test during the assignment; the work budget checks cancellation before it spends |
| R14 | `LimitsBenchmarkTest` |
| R15, R16 | `RelationshipBenchmarkTest` with the recorded baseline, run in the pull request; a low-confidence relationship does not count as a pair |
| R17 | `GoldenFixturesTest`; changed rows listed in the pull request |
| R18 | `DeclarationEngineTest`: the engine version is 9 |
| R19 | `RelationshipMatchingTest`: the same pair set under a raised and a lowered `medium`, and under a raised `high`; a low container pair's members keep their pairs and get `MOVE` |
| R20 | `RelationshipTuningTest`: the tuning run over the tuning split only; the held-out run uses the fixed value; a failed held-out check leaves the value unchanged |
| R21 | `RelationshipMatchingTest` `R21 a field whose short value is the same on both sides pairs as a rename` and `R21 a short value that differs, or a short method body, does not pair`; `PythonRecallTest` `R21 a renamed class variable with a short value is a rename`; the Python `field-rename-*` benchmark cases and the Kotlin `Exposed-865749f-ReplaceExamples` commit |
| R22 | `RecallMissesTest` `R22 a renamed test whose old name a new test took is a rename` and `R22 a same-name pair stays when no added declaration is clearly closer` and `R22 a method that calls the added one is an extraction, not a reused name`; the Kotlin `okhttp-7ef4fb4-CallTest` commit |
| R23 | `RecallMissesTest` `R23 a method renamed and rewritten pairs by its replaced call`, `R23 a removed name still used, or used beside another new name, does not pair` and `R23 a raised medium threshold makes a call-site rename low`; the Java `moshi-5a46cd6-JsonUtf8Reader` commit |
