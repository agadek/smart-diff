# Fine-grained differencing

Status: implemented, 2026-11-23 (the validation against Difftastic and GumTree, R21 and R22, on 2026-11-23; the rest on 2026-11-17); R24 and R25 2026-11-30; R26 to R32 2026-12-23 (the validation of R32 in [VALIDATION.md](../../VALIDATION.md#2026-12-23-highlighted-runs-against-difftastic-and-gumtree)); R33 2026-12-25; R34 2026-12-28

**Description:** The [declaration engine](../../GLOSSARY.md#declaration-engine) compares the tokens of each [changed](../../GLOSSARY.md#changed) [declaration](../../GLOSSARY.md#declaration) and reports its [changed runs](../../GLOSSARY.md#changed-run): the tokens that differ once whitespace is compared as for [formatting-only](../../GLOSSARY.md#formatting-only) changes. The [SMART Diff viewer](../../GLOSSARY.md#smart-diff-viewer) highlights those runs inside changed lines instead of the [native diff](../../GLOSSARY.md#native-diff)'s word highlights, so reformatted code inside a changed declaration is not highlighted.

**Use case:** A reviewer reads a method that a teammate reformatted and in which they changed one condition. The native diff highlights every re-wrapped argument and re-indented line, so the reviewer reads all of them to find the edit. In the SMART Diff viewer only `>=` and the new `limit` argument are highlighted, and the lines that were only re-wrapped keep their line colour without word highlights.

## Requirements

- **R1** "Highlight changed tokens in the SMART Diff viewer" is on by default, and with it off the SMART Diff viewer is the same as without this feature.
- **R2** For each changed or formatting-only declaration matched on both sides, and for a changed or formatting-only [file region](../../GLOSSARY.md#file-region), the declaration engine compares its tokens and reports its changed runs; a formatting-only one has none.
- **R3** The engine compares a declaration's own source token by token, by token type and text, leaving out the source of its child declarations.
- **R4** Whitespace takes part in the comparison only as far as the language's formatting rules make it significant.
- **R5** A comment is compared by its exact text, and a changed comment is a changed run.
- **R6** Changed tokens that are next to each other, or separated only by whitespace, form one changed run.
- **R7** Tokens that keep their text but change their order give at least one changed run on each side.
- **R8** Every token the comparison finds different lies in a changed run.
- **R9** A declaration with a [parse error](../../GLOSSARY.md#parse-error) on either side, or [unanalyzed](../../GLOSSARY.md#unanalyzed) content, has no changed runs.
- **R10** A declaration with more than 20 000 own tokens on either side, or an edit distance of more than 2 000 removed and added tokens together, is not compared by tokens and has no changed runs.
- **R11** In the SMART Diff viewer, a native change whose lines on both sides lie inside declarations or the file region compared by tokens highlights only those runs within its lines, in place of the native word highlights.
- **R12** Such a native change whose lines hold no changed run, including a change with lines on one side only, keeps its line colour and shows no word highlights.
- **R13** A native change with a line outside every declaration and file region compared by tokens keeps the native word highlights.
- **R14** The SMART Diff viewer keeps the native changes' lines, their order, next and previous change, and their gutter actions.
- **R15** With the viewer's highlighting set to anything other than words or characters, the SMART Diff viewer highlights as the native viewer does.
- **R16** Nothing is highlighted from changed runs while an edit is compared again, or while the outline is off; the native word highlights show then.
- **R17** Selecting a changed declaration's row in the [structural outline](../../GLOSSARY.md#structural-outline) highlights its changed runs on both sides.
- **R18** Changing the setting applies to open SMART Diff viewers without comparing the file again.
- **R19** The outline's rows, [labels](../../GLOSSARY.md#label) and [summary line](../../GLOSSARY.md#summary-line), the [Changes tree](../../GLOSSARY.md#changes-tree), the merge outline and the classification of every declaration are the same as without this feature.
- **R20** The native side-by-side viewer and the unified viewer are the same as without this feature.
- **R21** The validation compares the changed runs with Difftastic and GumTree on the validation corpus and records the results in the validation record.
- **R22** The validation passes when no reviewed declaration has a real edit outside its changed runs.
- **R23** Changed runs never say that two versions behave the same, and the native diff keeps showing every changed line.
- **R24** The [Tree-sitter engine](../engines/05-tree-sitter.md) reports changed runs for Swift, C#, C and C++ under R2 to R10 and R23, as the declaration engine does for the languages the IDE parses.
- **R25** A C or C++ declaration or file region whose source that [macro recovery](../../GLOSSARY.md#macro-recovery) read as blank space differs between the two sides has no changed runs.

### Word-level highlights inside long tokens

The SMART Diff viewer and the outline's selection highlight a declaration's *highlighted runs*: its changed runs, compared word by word inside comments and strings (R26 to R29) and without whitespace at their edges (R30). Everything else that reads changed runs keeps reading them unchanged (R31).

- **R26** A changed run whose old and new side are each exactly one word-compared token of the same type, a comment, a string literal or the text part of one, a text block or a docstring, is compared word by word, and only the words that differ are highlighted.
- **R27** A word is a maximal stretch of letters, marks, digits and `_`, a maximal stretch of whitespace, or any other single character, where letters, marks, digits and whitespace are Unicode ones and a character is one code point. Identifiers, keywords, numbers and operators stay whole tokens.
- **R28** Words that differ next to each other, or separated only by whitespace, form one highlighted run. Inside a comment any stretch of whitespace equals any other, whitespace added or removed next to a character that is neither a letter, a mark, a digit nor `_` matches no whitespace, so `a,b` to `a, b` has no highlighted run while `ab` to `a b` has one, and a `*` that is the first character of a comment line after its indentation, unless it begins the closing `*/`, counts as part of the whitespace before it, so a comment that is only re-wrapped, a Javadoc or KDoc comment included, has no highlighted run. A Python docstring compares its whitespace as a comment does, because it is documentation. Inside any other string or text block whitespace is compared exactly, because it is part of the value.
- **R29** A word-compared token longer than 10 000 characters on either side, or a word comparison with more than 500 removed and added words together, is highlighted whole, as before.
- **R30** A highlighted run does not start or end with whitespace, unless that side of the run holds only whitespace. In a language whose indentation is significant (Python, Scala 3), a run of whole tokens keeps the indentation after a line break at its edge, because it can be the edit; its line breaks and other whitespace are left out as elsewhere.
- **R31** Every word the word comparison finds different lies in a highlighted run, apart from whitespace left out at a run's edge under R30, so a declaration's own text outside its highlighted runs, whitespace and comment-line `*` leaders left out, is the same on both sides; the changed runs, which classification, code moves and cross-file moves read, are the same as without R26 to R30, and R19 still holds.
- **R32** The validation of R21 and R22 is run again with the highlighted runs, and the validation record gives each language's median highlighted share before and after them.
- **R33** Selecting a row in the structural outline does not highlight a side of a highlighted run or detail that holds only whitespace across a line break, so no band of the highlight color runs over blank lines and the diff's own colors; the viewer's inner fragments are unchanged.
- **R34** A highlighted run or detail that crosses a line break is highlighted line by line: inside the run, no line break, no indentation at the start of a line and no whitespace at the end of a line is highlighted, so the highlight covers code and never paints a whole line to the editor's edge. The run's own start and end are kept, so indentation that is the edit under R30 stays highlighted. The kind word highlights of [outline/41](../outline/41-colors-by-kind-of-change.md) R10 are drawn the same way.

## Out of scope

- Matching syntax-tree nodes inside a declaration, as GumTree does, and showing an expression as moved.
- Code moved inside or between declarations, which [moves inside declarations](../../ROADMAP.md#moves-inside-declarations) covers.
- The unified viewer, [three-sided diffs](../../GLOSSARY.md#three-sided-diff), the merge window and the [line comparison](../../GLOSSARY.md#line-comparison).
- Joining highlighted runs that only one punctuation token separates, which the SMART Diff viewer does for every word highlight ([outline/62](../outline/62-joined-word-highlights.md)).
- Leaving rewrites out of the changed runs when an [equivalence rule](../../GLOSSARY.md#equivalence-rule) names them; a rewritten literal stays a changed run.
- Shipping Difftastic or GumTree with the plugin.
- The validation of R21 and R22 for the Tree-sitter languages, whose changed runs the [Tree-sitter corpus validation](../../VALIDATION.md) reviews instead.

## References

- [Details: design and tests](10-fine-grained-differencing-details.md)
- [ADR 0014](../../adr/0014-changed-runs-come-from-the-declaration-engine.md)
- [Tree-sitter engine](../engines/05-tree-sitter.md) R32
- [C and C++ macro recovery](../engines/06-c-cpp-macro-recovery.md)
- [ADR 0001](../../adr/0001-declaration-level-first-release.md)
- [ADR 0003](../../adr/0003-conservative-classification.md)
- [Change classification](02-change-classification.md)
- [SMART Diff viewer](../outline/04-smart-diff-viewer.md)
- [Settings page](../settings/01-settings-page.md) R23
- [Roadmap: Fine-grained differencing](../../ROADMAP.md#fine-grained-differencing)
