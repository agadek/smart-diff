# Old and new signature: details

Status: implemented, 2026-12-08

**Feature:** [Old and new signature](22-old-and-new-signature.md)

## Design

### The old signature (R2, R6)

`ChangeNode.oldSignature` is new. The declaration engine sets it on a matched node whose `signatureChanged` is set and whose old subject's signature differs from the new one, from the same display signature the subject shows. Other engines leave it null, and their rows keep their title (R6).

### The shown title (R2 to R7, R10)

`SignatureTitles.signatureTitle(item)` builds the text from the row's node: the title of the subject without its signature, then `SignatureTitles.diff(old, new)` in parentheses. It returns null for any row other than a changed matched declaration's own `CHANGE` row, and for a rename candidate or a kind change, whose titles already show `old → new` (R7).

`OutlineItem.title` is not changed. It names the row in `OutlinePath`, in the reviewed marks' keys and in review navigation, so those work the same whether the setting is on or off (R10). The text is used only where a row is drawn, found or copied: `appendItem` and the quiet row renderer in `OutlinePanel`, which the outline and the Changes tree and review trees share, `OutlineFind.Query.matches`, and `SummaryMarkdown` (R8). `SignatureTitles.shown(item)` returns it while the setting is on, else the title (R11).

### The diff (R3 to R5)

`SignatureTitles.parameters` splits a signature at commas outside `()`, `[]`, `{}` and `<>`, so `Map<String, Int>` stays one parameter, and a Kotlin function type's `->` closes no bracket. `diff` aligns the two parameter lists by their longest common subsequence, keeps common parameters as they are, pairs the removed and added parameters between two common ones in order as `old → new`, and marks the rest `−old` or `+new`. Parameters are joined with `, `.

### Settings (R1, R9)

`SettingsState.showOldSignature = true`, "Show old and new signature", the last checkbox of the "Interface" group (settings/01 R39). It is part of the outline's display snapshot, so open outlines are drawn again from their kept results, and of the tree signature, so the trees are drawn again; neither compares a file (R9).

## Tests

| Requirement | Check |
| --- | --- |
| R1, R9 | `SmartDiffSettingsTest` `test outline 22 R1 old and new signature is on by default`; `SettingHelpTest` covers the new checkbox's help |
| R2 | `DeclarationAnalysisTest`: the old signature of a signature change, and none without one |
| R2, R3, R10 | `SignatureTitlesTest`: a changed parameter type; the row's own title unchanged |
| R4, R5 | `SignatureTitlesTest`: added, removed, reordered and mixed parameters |
| R3 | `SignatureTitlesTest`: parameters split outside brackets |
| R6, R7 | `SignatureTitlesTest`: no old signature; a rename candidate |
| R8, R11 | Manual check: a Java method whose parameter changes from `double` to `BigDecimal`, in the outline, Local Changes, find in the outline and "Copy Structural Summary", with the setting on and off |
