# Extraction Detection Specification

Status: implemented, 2026-10-22; the validation results are in [VALIDATION.md](VALIDATION.md). Third item after the first release, following the [Changes tree summary](ROADMAP.md#multi-file-summary-in-the-changes-tree) and [Scala](ROADMAP.md#scala). It expands the roadmap's [extraction detection](ROADMAP.md#extraction-detection) entry. Section numbers (§) refer to the [technical specification](TECHNICAL-SPECIFICATION.md), and terms follow the [glossary](GLOSSARY.md). The links stay `ChangeNode` fields until the [relationship model](specs/relationships/02-relationship-model.md) replaces them; that model is not a prerequisite for this item.

## 1. Problem

Extract Method is one of the most common refactorings, and the declaration engine reports it as two unrelated changes: the declaration the code came from is *changed*, and the new method is *added*. A reviewer has to find the extracted code in both places and compare it by eye to see that it was carried over unchanged. The `noisy-change` Java fixture has two such cases:

| Old side | New side | Outline today |
| --- | --- | --- |
| The item loop inside `summary(Order)` | `describeItems(Order,StringBuilder)` | `summary` changed, `describeItems` added |
| The whole body of `shippingCost(Order)` | `costFor(Order)` in a new class `ShippingRates` | `shippingCost` changed, `ShippingRates` and its members added |

The validation on real commits found the same pattern in square/moshi, where the body of `AdapterGenerator.generateFromJsonFun` moved into a new `generateFromJsonRegular` ([VALIDATION.md](VALIDATION.md#noisy-extractions)).

## 2. Goals and non-goals

Goals:

- Link an added method or function to the code it was extracted from, when that code was removed from a changed declaration in the same file.
- Let the reviewer see both ends of an extraction at once: selecting the added declaration frames the original code on the old side, and the source declaration shows where its code went.
- Stay conservative ([ADR 0003](adr/0003-conservative-classification.md)): a link is extra information on an added declaration, never a match. It does not change any classification, hide any change, or replace the native diff.
- Work the same way for every language the declaration engine supports, from information every provider can give.

Non-goals for this item:

- Extraction across files (a helper moved to another file). The engine compares one file at a time (§1); this needs the multi-file view first.
- Extracting into a local function, a lambda, or a variable. They are not declarations, so the change stays inside the changed declaration.
- Inline Method, the reverse refactoring. It shipped separately as [inlining detection](specs/relationships/05-inlining-detection.md), using the same detector with the sides swapped.
- Proving that the extracted code behaves the same. "Extracted" means the tokens match, as "formatting-only" does.

## 3. Behaviour

An **extraction** is an added declaration whose body is, for the most part, code that a changed declaration on the old side had and its new version no longer has. That changed declaration is the extraction's **source**.

For the `noisy-change` fixture the outline then reads:

```text
class OrderService  formatting-only
  method summary(Order)  changed, code extracted to describeItems(Order,StringBuilder)
  method describeItems(Order,StringBuilder)  added, extracted from summary(Order)
  method shippingCost(Order)  changed, code extracted to ShippingRates.costFor(Order)
class ShippingRates  added
  constructor ShippingRates()  added
  method costFor(Order)  added, extracted from OrderService.shippingCost(Order)
```

- **Added declaration:** stays *added* and gets the note `extracted from <source>`. Selecting it frames the declaration on the new side, as today, and the extracted code on the old side (instead of "not present"), so both ends of the extraction are visible at once.
- **Source:** stays *changed* and gets the note `code extracted to <declaration>`. Selecting it frames it on both sides as today, and also highlights the extracted code on the old side, so the reviewer can tell the extracted lines from the lines that really changed.
- **Names in notes** use the outline's labels (§10), qualified by the container only when it differs from the other end's container.
- **Several links:** an added declaration with code from two sources (duplicated code merged into one helper) lists both: `extracted from a(), b()`. A source with code extracted to several declarations lists them all. After three names the note ends with `+N more`.
- **Summary line and Changes tree:** an extraction counts as *extracted* instead of *added*: `2 changed · 1 extracted · 1 added`. `extracted` is a presentation and count category; the declaration's presence is still `ADDED`, and detection never changes matching or classification. The change type filter treats it as *added*, so hiding added changes hides it too.
- **SMART Diff viewer:** no change. The source's extracted code is part of the source's change, so it fades only when the filter hides changed declarations.

## 4. Detection

Detection runs inside the declaration engine, after matching (§7) and classification (§8), as a separate step `ExtractionDetector` in `engine.declarations.analysis`. It never changes what matching and classification decided.

### 4.1 Candidates

- **Targets:** added declarations of kind `METHOD` or `FUNCTION` that have a body (§5.1) of at least `MIN_TOKENS` significant tokens, or of at least `MIN_TILE` tokens under the rule for short helpers (§4.4a). Members of an added class are targets too, which covers extracting into a new class. Constructors are not targets. Added fields and properties without children are targets only under the rule for short helpers (§4.4a), by the code after their name, whatever its length ([declarations/05](specs/declarations/05-extraction-detection.md) R19).
- **Sources:** matched declarations whose content is `CHANGED`, of any kind that owns code: methods, functions, constructors, initializers, fields and properties (an initializer or getter can lose code too), including rename candidates and signature changes. Declarations with content `UNANALYZED` (a parse error) are not sources.
- Declarations that are not added (matched, rename candidates, uncertain) are never targets. If rule M5 has already paired an extracted method with a removed one as a rename candidate, the rename candidate stands.

### 4.2 Significant tokens

Code is compared as sequences of significant tokens: `(type, text)` pairs of the declaration's own tokens, without whitespace and comments, whatever the language's whitespace policy. Reformatting the extracted code, which the `noisy-change` fixture does, does not stop detection; renaming a variable inside it breaks the match at that token.

### 4.3 Removed code of a source

For each source, align its old and new significant tokens (Myers' diff on the token keys) and mark the old tokens the alignment deletes. These are the source's **removed tokens**. Code that the new version still has is therefore never a candidate, so copying code into a helper while keeping it in place is not an extraction, and nor is code taken from an unchanged declaration.

An alignment also keeps old tokens that happen to match a few scattered new tokens. The call that replaces extracted code often repeats some of its tokens, for example `return doubled(x) + 1;` in place of a block that declared `doubled` and returned `doubled + 1`, so the alignment keeps `doubled`, `x`, `+`, `1` and `;` and the removed share falls under `MIN_REMOVED`. Only kept code is meant to block a link, and kept code survives as runs. So after the alignment, a kept old token stays kept only when it lies in a run of at least `MIN_TILE` consecutive old tokens aligned to consecutive new tokens; the tokens of shorter kept runs count as removed too ([declarations/05](specs/declarations/05-extraction-detection.md) R17). `MIN_TILE` is the shortest tile, so code the new version still has as a tile-sized run is never counted as removed. The rule applies to extraction sources only; inlining keeps its added tokens as the alignment gives them.

### 4.4 Matching a target to a source

For each target and each source:

1. Tile the target's body tokens with the source's old tokens by greedy string tiling: repeatedly take the longest common run of tokens not yet tiled on either side, down to `MIN_TILE` tokens. The common runs are found through an index of the source's runs of `MIN_TILE` tokens, not by comparing every pair of tokens (§4.6). Tiling, rather than one longest run as in the prototype, lets the match survive a few changed tokens, such as `order.items()` becoming a parameter `items`.
2. The **covered share** is the share of the target's body tokens inside tiles. It must be at least `MIN_SHARE`.
3. The **removed share** is the share of tiled source tokens that are removed tokens (§4.3). It must be at least `MIN_REMOVED`.
4. The tiles on the source side must lie in one stretch of code: the span from the first to the last tile holds at most twice as many tokens as the tiles. The **origin** is the old-side range of that span.

A target links to every source that passes, ordered by covered share, then by old-side source order. Different targets may link to the same source code; that is code copied into two helpers and both are shown.

### 4.4a Short helpers that replace their code

A helper that names one condition or expression, such as `isEndMax()` for `end == Character.MAX_VALUE`, has a body under `MIN_TOKENS`, so §4.4 never links it. The call that replaced the code is the evidence a short body lacks ([declarations/05](specs/declarations/05-extraction-detection.md) R18). An added `METHOD` or `FUNCTION` whose body has at least `MIN_TILE` and fewer than `MIN_TOKENS` significant tokens links to a source when:

1. A run of consecutive target body tokens, at least `MIN_TILE` long, equals a run of consecutive source old tokens that are all removed tokens (§4.3). The longest such run is taken, the first in the source when two are as long.
2. The source's new version holds the target's name as a token in the gap the run left: after the new token aligned to the last kept old token before the run, and before the new token aligned to the first kept old token after it, by the plain alignment of §4.3 (without the run rule of R17).

A run of `MIN_TILE` tokens is always more than half of a body under `MIN_TOKENS`, so the run covers most of the helper and the rest is its wrapper, such as `{ return … ; }`; no share threshold is needed.

The **origin** is the run's old-side range, the covered share is the run's share of the body, and the removed share is 1. A target links to every source that passes, so a helper that replaced the same expression in three methods has three sources. A getter, a constant or a one-call wrapper that was not called where the code went stays added, because its name is not in the gap.

**Fields and properties (R19).** An added `FIELD` or `PROPERTY` without children takes the same two steps, with the significant tokens after the first own token that writes its name as its body: the type, the initializer and any getter, such as `: Boolean get() = h2Mode == H2Dialect.H2CompatibilityMode.Oracle` for Kotlin's `val DatabaseDialect.isH2Oracle`. A field or property with at least `MIN_TILE` such tokens is a target whatever its length, and it links only this way, never by the tiling of §4.4: a value has no call that a share of its tokens could stand for, and a common initializer such as `new HashMap<>()` matches by chance. Step 2 finds the name as a use, so `!transaction.db.dialect.isH2Oracle` in place of the removed comparison links `isH2Oracle` to `update`. The run need not be half of a long initializer; the use in the gap is the evidence. This was found on the relationship benchmark's held-out Exposed `deb65b9` case ([VALIDATION.md](VALIDATION.md#2026-12-21-the-last-three-relationship-recall-misses)).

### 4.5 Thresholds

| Constant | Value | Why |
| --- | --- | --- |
| `MIN_TOKENS` | 10 | Shorter bodies, such as a single call or a getter, match by chance |
| `MIN_TILE` | 5 | A run shorter than a simple statement matches common idioms by chance |
| `MIN_SHARE` | 0.65 | Most of the helper must be the extracted code, a little may be new. The prototype's 0.75 missed real extractions whose helper adds a parameter or a return (tuned on the corpus, [VALIDATION.md](VALIDATION.md)) |
| `MIN_REMOVED` | 0.75 | The source must have lost the code, not kept it |
| `MAX_WORK` | 2 × 10^7 token comparisons | Keeps detection within a small part of the 5 s limit (§9.3) |

The values were tuned on the validation corpus (§8). The rule for short helpers (§4.4a) adds no threshold; it was found on the relationship benchmark's held-out commons-lang `CharRange` case ([VALIDATION.md](VALIDATION.md#2026-11-28-short-extraction-helpers-and-label-fixes)). They are constants, not settings.

### 4.6 Cost

Comparing every token of a target with every token of a source costs the product of their token counts, which for a method of a few hundred lines moved whole into a helper is already more than `MAX_WORK`. Tiling therefore indexes the source's runs of `MIN_TILE` tokens and extends only the runs the target shares, keeping at most 64 places per run against repetitive code; its work grows with the token counts and the shared runs. Before tiling, a pair is skipped when the bags of adjacent token pairs of the target body and the source's removed tokens share less than half of the target's pairs (the Dice measure the matcher already uses, §7). If the work for a file, counted as token comparisons in the alignments and the tiling, exceeds `MAX_WORK`, detection is skipped for the file and the result is as today; this is not a failure and is not reported. Detection checks cancellation between pairs. The skip is an accepted false negative with no status: detection only adds information and never hides a change, and the [relationship benchmark](RELATIONSHIP-BENCHMARK.md) reports such files as false negatives alongside source coverage.

## 5. Model and result

### 5.1 Declaration model

`Declaration` gains two fields, filled by every provider that supports detection:

- `ownTokenStarts: List<Int>`: the start offset of each own token, so a run of tokens maps back to a source range. Empty means the provider has no offsets and its declarations are neither targets nor sources.
- `body: TextRange?`: for a method, function or constructor, the code of its body without the braces of a block body; for an expression body (`fun f() = …`, Scala `def f = …`), the expression. Null without a body (abstract and interface methods).

Both are optional, so a provider without them simply gets no extraction links.

### 5.2 Result

`ChangeNode` gains two fields; adding fields is allowed by §5 and existing engines leave them empty:

```kotlin
data class ChangeNode(
    // …existing fields…
    val extractedFrom: List<Origin> = emptyList(),   // only for ADDED: where its code came from
    val extractedTo: List<Subject> = emptyList(),    // only for MATCHED: where code removed from it went
)

/** Code on the old side that an added subject was extracted from. */
data class Origin(
    val subject: Subject,
    val declarationRange: TextRange,   // old-side range of the source declaration, which identifies its node
    val range: TextRange,              // old-side range of the extracted code, inside declarationRange
)
```

The source node also lists each extracted code range in its `details` as `RangePair(old = range, new = null)`, so selecting it highlights that code (§10). `declarationRange` is needed because a subject is not unique in a file (two classes can each have a `total()`).

### 5.3 Contract

The engine contract (§3.1) gains no new rule. The contract suite checks that every `Origin.range` and `declarationRange` is on the old side and within bounds, that `range` lies inside `declarationRange`, and that `declarationRange` is the old range of a reported `MATCHED` node. Nothing-hidden (rule 6) is unaffected: links only add ranges.

## 6. Languages

The detector is language-neutral. A provider supports it by filling `ownTokenStarts` and `body` (§5.1); the shared `PsiDeclarationProvider` computes token offsets for every PSI provider, so each language only reports where its bodies are.

### 6.1 Java

- `body`: the inside of `PsiMethod.body`'s braces, for methods and constructors.
- Typical cases: Extract Method in the same class, into a new class (static utility or collaborator), and into a nested or inner class. All three are covered, because the target is an added method wherever it is in the file.
- Extracted code often gains a qualifier (`this.repository` → `repository`) or a parameter replaces a field access. Tiling (§4.4) absorbs a few such tokens.

### 6.2 Kotlin

- `body`: the inside of a block body's braces, or a whole expression body, for named functions and secondary constructors.
- Kotlin's line-break whitespace policy does not apply to detection (§4.2), so code moved from a block into an expression body still matches.
- Extracting into an **extension function** turns `order.items` into `items` on the receiver. Each receiver access is a broken token, so a helper that uses the receiver on most lines can fall below `MIN_SHARE`; the validation (§8) measures how often.
- Extracting into a **local function** is not detected (§2). Extracting into a **property** with a getter or initializer is open question X2.
- Top-level functions, functions in objects and companion objects are targets like any other function.

### 6.3 Scala

Scala 2 and Scala 3 are supported, when the Scala plugin is installed ([languages/03](specs/languages/03-scala.md)); nothing in the detector is language-specific.

- `body`: for `def`, the inside of a block body's braces or the whole expression body. In Scala 3 an indented body without braces is the region after `=` up to the end of the definition.
- Targets are `def`s, including those in objects, traits, givens and `extension` blocks. Like Kotlin extensions, an `extension` method loses its receiver qualifier.
- Code extracted into an anonymous `given` has a synthesized name; the note uses whatever name the provider gives it (technical spec Q7).
- The Scala fixtures (§7) add one extraction case per dialect, including a Scala 3 braceless body.

## 7. Outline and Changes tree

- `OutlineItem` gains a `note` shown after the change labels in grey, as in the prototype. For an extraction it is `extracted from …`; for a source, `code extracted to …`. The note is part of the row's label and accessible name (§10).
- Selecting an extraction scrolls the old side to the first `Origin.range` and frames it, instead of showing "not present". Enter still moves the caret into the new side.
- Selecting a source highlights its extracted code through `details`, as it already does for any detail.
- The summary line counts extractions as `extracted` between `changed` and `added`, in the outline root and in the Changes tree summary (§9.4).
- Golden fixtures (§12) render the link after the labels, with the origin's lines:

  ```text
  method describeItems(Order,StringBuilder)  added  extracted from summary(Order) old 39-41  new 65-71
  ```

## 8. Validation

The feature shipped after `CorpusValidationTest` (§12) ran on the same corpus as [VALIDATION.md](VALIDATION.md) with two extra flags. The gate is kept here as the acceptance evidence; the results are in [VALIDATION.md](VALIDATION.md#2026-10-23-extraction-detection):

- `extraction`: every file with a link, for review. Each link is checked by hand as right or wrong.
- `extraction-near-miss`: a changed declaration and an added method in the same file whose covered share is from 0.5 up to `MIN_SHARE`, or whose removed share falls short, for tuning the thresholds.

The acceptance criteria were:

- Both `noisy-change` extractions and the moshi `AdapterGenerator` case are linked.
- No reviewed link is wrong. A wrong link is worse than none, since the reviewer would trust it.
- The median analysis time is unchanged and the slowest file takes at most 20% longer than without detection.

The results and the chosen thresholds are in VALIDATION.md.

## 9. Tests

- **Analysis unit tests** (no IDE, trees built by hand as in `Trees.kt`): an extraction from a changed method; reformatted extracted code; a few changed tokens inside the extracted code (tiling); code copied while kept in the source is not linked; code from an unchanged declaration is not linked; a short body is not linked; a body only partly made of removed code is not linked; tiles scattered across the source are not linked; two sources for one target; one source for two targets; an extraction into a member of an added class; a rename candidate is not turned into an extraction; detection skipped above `MAX_WORK`; cancellation.
- **`ShortExtractionTest`** (platform test on the Java and Kotlin providers' real tokens, §4.4a, declarations/05 R5 and R18): a short helper linked from three methods whose code a call to it replaced; one not linked when it is not called where the code went; one not linked when it is called there but its removed run is under `MIN_TILE`; a getter shorter than a tile; and a Kotlin expression-bodied helper. For R19: a Kotlin extension property whose getter replaced a condition, a Java constant that replaced a call, and a property whose code was removed but whose name is not used in that place, which stays added.
- **Provider tests:** `body` and `ownTokenStarts` for Java methods and constructors, Kotlin block and expression bodies, secondary constructors, declarations without a body, and Scala 2 and 3 definitions.
- **Golden fixtures:** `noisy-change` (Java) shows both links. New fixtures `extract-method` for Java and Kotlin cover extraction into the same class, a new class, and (Kotlin) an extension function and an expression body.
- **Contract suite:** the origin checks in §5.3.
- **`OutlineModelTest`:** notes, the `extracted` count, and the old-side range of a selected extraction.

## 10. Open questions

- **X1 Thresholds (resolved 2026-10-23).** The values in §4.5 were tuned on the validation corpus (§8); the results are in [VALIDATION.md](VALIDATION.md#2026-10-23-extraction-detection).
- **X2 Property and field targets (resolved 2026-12-21).** Extracting an expression into a Kotlin property or a Java field initializer is common, but the extracted code is usually short. Fields and properties are targets under the rule for short helpers only, where the use that replaced the code is the evidence (§4.4a, [declarations/05](specs/declarations/05-extraction-detection.md) R19).
- **X3 Order with rename candidates (resolved 2026-10-23).** Detection runs after rule M5 (§4.1); the validation found no case where M5 paired an extracted method with an unrelated removed one.

## 11. Later

- **Cross-file extraction,** once the multi-file view can compare more than one file at a time.
- **Extract and modify:** showing the remaining token differences between the origin and the extracted body, through `details`, once fine-grained differencing exists ([roadmap](ROADMAP.md#fine-grained-differencing)).

## 12. Historical implementation plan

This is the plan the feature was built from; all six steps shipped in 0.1.1. The prototype (kept outside the repository, never compiled) had the model fields, a single-run detector, the outline note and eight analysis tests. It predates the 0.1.0 noise pass and was rebased onto rename candidates, `displaySignature` and `receiver`.

1. Model and providers: `ownTokenStarts` and `body` (§5.1) for Java and Kotlin, with provider tests.
2. Detector: removed tokens, tiling and the thresholds (§4), with the analysis unit tests.
3. Result and contract: `extractedFrom`, `extractedTo`, `Origin` and the source `details` (§5.2, §5.3).
4. Outline and Changes tree: notes, selection, the `extracted` count, golden fixtures (§7).
5. Validation: run the corpus, tune the thresholds, record the results (§8).
6. Scala: `body` for the Scala provider and its fixtures (§6.3), after the provider was merged.
