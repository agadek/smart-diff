# Settings page

Status: implemented, 2026-10-22; the outline view and relationship kind settings (R16 and R17) arrive with the [refactorings view](../relationships/06-refactorings-view.md), 2026-11-09; the structure-view fallback setting (R18) arrives with the [structure-view fallback](../languages/06-structure-view-fallback.md), 2026-11-13; the comment-only setting (R19) is implemented with [comment-only changes](../outline/11-comment-only-changes.md), 2026-11-16; the moved-code marker setting (R20) is implemented with [moved-code markers](../outline/13-moved-code-markers.md), 2026-11-16; the rewrite-only setting (R22) is implemented with [opt-in equivalence rules](../declarations/08-equivalence-rules.md), 2026-11-17; the changed-token setting (R23) is implemented with [fine-grained differencing](../declarations/10-fine-grained-differencing.md), 2026-11-17; the code move setting (R24) is implemented with [moves inside declarations](../relationships/08-moves-inside-declarations.md), 2026-11-23; one change type filter for the outline and the Changes tree (R11 retired, R26), implemented 2026-11-25; the generated file settings (R27, R28) are implemented with [generated files](../changes-tree/08-generated-files.md), 2026-11-30; the "Interface" settings (R29 to R35) are accepted with outline/15 to outline/20, 2026-11-30, and each is implemented with its feature; the compact header setting (R29) is implemented with the [compact outline header](../outline/15-compact-outline-header.md), 2026-11-30; the quieter rows setting (R31) is implemented with [quieter outline rows](../outline/17-quieter-outline-rows.md), 2026-11-30; the review navigation setting (R30) is implemented with [review navigation](../outline/16-review-navigation.md), 2026-11-30; the find setting (R32) is implemented with [find in the outline](../outline/18-find-in-outline.md), 2026-11-30; the hidden changes setting (R36) is implemented with [review navigation](../outline/16-review-navigation.md) R21, 2026-12-01; the label legend setting (R34) is implemented with the [label legend](../outline/20-label-legend.md), 2026-12-01; the relationship marker setting (R33) is implemented with the [relationship gutter marker](../outline/19-relationship-gutter-marker.md), 2026-12-01; the next file setting (R37) is implemented with [review across files](../outline/21-review-across-files.md), 2026-12-03; the cross-file move setting (R38) is implemented with [moves across files](../relationships/09-moves-across-files.md), 2026-12-04, and covers [extractions across files](../relationships/10-extractions-across-files.md) from 2026-12-09; the behaviour-changes-first setting (R40) is implemented with [riskiest changes first](../outline/23-riskiest-changes-first.md), 2026-12-09; the signature setting (R39) is implemented with [old and new signature](../outline/22-old-and-new-signature.md), 2026-12-09; the code label setting (R41) is implemented with [labels in the code](../outline/24-labels-in-the-code.md), 2026-12-13; the folding setting (R42) is implemented with [fold quiet declarations](../outline/25-fold-quiet-declarations.md), 2026-12-13; the review button setting (R43) is implemented with [review buttons](../outline/26-review-buttons.md) on outline rows, 2026-12-14; the review comment setting (R44) is implemented with [comment marks in the outline](../outline/28-comment-marks.md), 2026-12-14; the refactoring-only commit setting (R45) is implemented with [refactoring-only commits](../changes-tree/12-refactoring-only-commits.md), 2026-12-15; the review thread details setting (R46) is implemented with [review thread details in the outline](../outline/29-review-thread-details.md), 2026-12-21; the single-key setting (R48) is implemented with [review keys in the outline](../outline/31-outline-review-keys.md), 2026-12-22; the settings move to child pages with [settings pages](04-settings-pages.md), 2026-12-22; the reviewed code setting (R51) is implemented with [reviewed code fades](../outline/37-reviewed-code-fades.md), 2026-12-23; the narrow window setting (R52) is implemented with [minimized outline in narrow windows](../outline/38-minimised-outline-in-narrow-windows.md), 2026-12-23; the follow moved code setting (R57) is implemented with [follow moved code](../outline/42-follow-moved-code.md), 2026-12-23; the apply arrows setting (R58) is implemented with [a calmer divider](../outline/44-calmer-divider.md), 2026-12-23; the toolbar count setting (R60) is implemented with [one count in the toolbar](../outline/46-toolbar-count.md), 2026-12-23; the side title setting (R61) is implemented with [say which side is which](../outline/47-side-titles.md), 2026-12-23; the end-of-review setting (R53) is implemented with [end of review](../outline/40-end-of-review.md), 2026-12-23; R19 and R22 amended with [clear outline filters](../outline/52-clear-outline-filters.md), 2026-12-24; R29 retired and R34 and R35 amended with [a roomier outline](../outline/53-roomier-outline.md), 2026-12-24; R36 and R46 retired and the places of the settings set by [calmer settings](05-calmer-settings.md), 2026-12-24; the outline position setting (R64) is implemented with [outline position](../outline/65-outline-position.md), 2027-01-02.

**Description:** A settings page under Settings | Tools | SMART Diff holds the plugin's options, for all projects. From [settings/04](04-settings-pages.md) the options are on that page and its child pages; a requirement here that names the "Interface" group or a place on the page is read as settings/04 R4 says, with the places [settings/05](05-calmer-settings.md) gives.

**Use case:** A developer prefers to open the [structural outline](../../GLOSSARY.md#structural-outline) only when they need it. They turn off "Show structural outline automatically" once, and every diff starts with the plain [native diff](../../GLOSSARY.md#native-diff).

## Requirements

- **R1** The settings apply to the whole IDE, not to one project.
- **R2** "Show structural outline automatically" is on by default.
- **R3** When it is off, every diff starts with the outline hidden, and the [outline toggle](../../GLOSSARY.md#outline-toggle) still shows it.
- **R4** "Show structural summary in the Changes tree" is on by default and is the tree's "Structural Summary" toggle.
- **R5** "Formatting-only changes" chooses between a collapsed group, the default, and inline rows.
- **R6** "Hide from the outline" has one checkbox per [change type](../../GLOSSARY.md#change-type), all off by default, and matches the outline's [change type filter](../../GLOSSARY.md#change-type-filter).
- **R7** "Default Comparison Engine" has one row per language with an engine, with a choice of the engines that support it.
- **R8** A language without a chosen engine uses the first registered one.
- **R9** The [analysis limits](../../GLOSSARY.md#analysis-limits) can be changed: largest file, most declarations per side and analysis time.
- **R10** "Show declarations in the Changes tree" is off by default and is the tree's "Declarations" toggle.
- **R11** *(retired 2026-11-25, replaced by R26)* "Hide from the Changes tree" has one checkbox per change type, all off by default, and matches the tree's own change type filter.
- **R12** The Changes tree's three toggles and its filter are remembered and are the same settings as in its View Options menu.
- **R13** "Follow the caret in the Changes tree" is off by default and is the tree's "Follow Caret" toggle ([changes-tree/05](../changes-tree/05-changes-tree-caret-follow.md) R14).
- **R14** Changing it does not clear summaries or rebuild the tree.
- **R15** When it is off, moving the caret does not change the Changes tree selection.
- **R16** "Outline view" chooses between the container tree, the default, and the refactorings view, and the outline toggle keeps the choice.
- **R17** "Hide from the refactorings view" has one checkbox per relationship kind, all off by default, and matches the refactorings view's menu.
- **R18** "Use the IDE's structure view for other languages" is on by default.
- **R19** "Mark comment-only changes" is off by default and adds a comment-only checkbox to "Hide from the outline" while it is on.
- **R20** "Mark moved code in the editors" is on by default.
- **R21** "Show moved lines in files without an engine" is on by default.
- **R22** "Mark rewrite-only changes" is off by default, lists each language's equivalence rules with one checkbox each, all on by default and enabled only while it is on, and adds a rewrite-only checkbox to "Hide from the outline" while it is on.
- **R23** "Highlight changed tokens in the SMART Diff viewer" is on by default.
- **R24** "Detect code moved inside declarations" is on by default.
- **R25** "Compare languages the IDE cannot parse with Tree-sitter" is on by default.
- **R26** "Hide from the outline and the Changes tree" is the one group of change type checkboxes, and matches both the outline's filter and the tree's "SMART Diff Filter" menu.
- **R27** "Mark generated files" is on by default.
- **R28** "Summarize generated files in the Changes tree" is off by default, and is enabled only while "Mark generated files" is on.
- **R29** *(retired)* "Compact outline header" is gone ([outline/53](../outline/53-roomier-outline.md) R1).
- **R30** "Review navigation in the outline" is on by default ([outline/16](../outline/16-review-navigation.md)).
- **R31** "Quieter outline rows" is on by default ([outline/17](../outline/17-quieter-outline-rows.md)).
- **R32** "Find in the outline" is on by default ([outline/18](../outline/18-find-in-outline.md)).
- **R33** "Group relationship markers in the editor gutter" is on by default and is enabled only while "Mark moved code in the editors" is on ([outline/19](../outline/19-relationship-gutter-marker.md)).
- **R34** "Show label legend and first-run hint" is on by default ([outline/20](../outline/20-label-legend.md)).
- **R35** Turning off any setting of R30 to R34 restores that part of the interface exactly as it was before the feature.
- **R36** *(retired)* "Mention hidden unreviewed changes when all shown ones are reviewed" is gone ([settings/05](05-calmer-settings.md) R10).
- **R37** "Continue review navigation in the next file", indented under "Review navigation in the outline", is on by default and is enabled only while that setting is on ([outline/21](../outline/21-review-across-files.md)).
- **R38** "Link code moved or extracted to another file", in the "Interface" group, is on by default ([relationships/09](../relationships/09-moves-across-files.md), [relationships/10](../relationships/10-extractions-across-files.md)).
- **R39** "Show old and new signature", after "Link code moved or extracted to another file" in the "Interface" group, is on by default ([outline/22](../outline/22-old-and-new-signature.md)).
- **R40** "List behavior changes first", in the "Interface" group after "Show label legend and first-run hint", is off by default ([outline/23](../outline/23-riskiest-changes-first.md)).
- **R41** "Show change labels in the editors", in the "Interface" group after "List behavior changes first", is on by default ([outline/24](../outline/24-labels-in-the-code.md)).
- **R42** "Fold minor declarations in the editors", in the "Interface" group after "Show change labels in the editors", is off by default; it gives the starting value of each diff window's "Fold Minor Declarations in Editors" ([outline/25](../outline/25-fold-quiet-declarations.md)).
- **R43** "Show review buttons on changes", in the "Interface" group after "Fold minor declarations in the editors", is on by default ([outline/26](../outline/26-review-buttons.md)).
- **R44** "Show review comments in the outline", in the "Interface" group after "Show review buttons on changes" (R43), or after "Fold minor declarations in the editors" while that setting does not exist yet, is on by default ([outline/28](../outline/28-comment-marks.md)).
- **R45** "Mark refactoring-only commits in the Git log", in the "Interface" group after "Show review thread details in the outline" (R46), or after "Show review comments in the outline" (R44) while R46 does not exist yet, is on by default ([changes-tree/12](../changes-tree/12-refactoring-only-commits.md)).
- **R46** *(retired)* "Show review thread details in the outline" is gone ([settings/05](05-calmer-settings.md) R10).
- **R47** "Show changes inside minor declarations", right after "Show old and new signature" (R39) in the "Interface" group, is on by default ([outline/30](../outline/30-changes-inside-quiet-declarations.md)).
- **R48** "Single-key review shortcuts in the outline", on the "Review" page right after "Continue review navigation in the next file" (R37) and not indented, is on by default ([outline/31](../outline/31-outline-review-keys.md)).
- **R49** "Show key hints at the bottom of the outline", on the "Review" page right after "Single-key review shortcuts in the outline" (R48), is on by default and can be changed only while "Review navigation in the outline" is on ([outline/35](../outline/35-key-hints-toggle.md)).
- **R50** *(retired)* "Show quiet changes in grey" ([outline/36](../outline/36-quiet-changes-in-code.md)) is replaced by "Color changes by kind" (R54).
- **R51** "Fade reviewed code in the editors", on the "In the Code" page after "Color changes by kind" and the rows indented under it (R54 to R56), is on by default ([outline/37](../outline/37-reviewed-code-fades.md)).
- **R52** "Minimize the outline in narrow diff windows", first on the "Outline" page, is on by default ([outline/38](../outline/38-minimised-outline-in-narrow-windows.md)).
- **R53** "Show what is left at the end of a review", indented under "Review navigation in the outline" between "Mention hidden unreviewed changes when all shown ones are reviewed" (R36) and "Continue review navigation in the next file" (R37), is on by default and is enabled only while review navigation is on ([outline/40](../outline/40-end-of-review.md)).
- **R54** "Color changes by kind", on the "In the Code" page right after "Fold minor declarations in the editors" (R42), is on by default and keeps the stored value of "Show quiet changes in grey", which it replaces ([outline/41](../outline/41-colors-by-kind-of-change.md)).
- **R55** "Word highlight contrast", indented under "Color changes by kind" and enabled only while it is on, is a number from 0 to 40, 10 by default ([outline/41](../outline/41-colors-by-kind-of-change.md)).
- **R56** Under "Word highlight contrast", the link "Change colors…" opens Settings | Editor | Color Scheme | SMART Diff ([outline/41](../outline/41-colors-by-kind-of-change.md)).
- **R57** "Follow moved code in the editors", on the "In the Code" page right after "Group relationship markers in the editor gutter" (R33), is on by default ([outline/42](../outline/42-follow-moved-code.md)).
- **R58** "Show apply arrows only where you point", last on the "In the Code" page, after "Highlight changed tokens in the SMART Diff viewer" (R23), is on by default ([outline/44](../outline/44-calmer-divider.md)).
- **R60** "Count the outline's changes in the toolbar", on the "Review" page right after the settings indented under "Review navigation in the outline" (R30), is on by default ([outline/46](../outline/46-toolbar-count.md)).
- **R61** "Label the sides Before and After", on the "In the Code" page right before "Highlight changed tokens in the SMART Diff viewer" (R23), is on by default ([outline/47](../outline/47-side-titles.md)).
- **R62** "Show declarations in the Git log and pull requests", on the "Changes Tree and Git Log" page right after "Show declarations in the Changes tree" (R10), is on by default ([changes-tree/07](../changes-tree/07-review-tree-summaries.md) R12).
- **R63** "Mark fully reviewed files as viewed in pull requests", on the "Changes Tree and Git Log" page after "Mark refactoring-only commits in the Git log" (R45), is off by default ([changes-tree/15](../changes-tree/15-viewed-when-reviewed.md) R6).
- **R64** "Outline position:", on the "Outline" page right after "List behavior changes first", offers "Right of the code", "Left of the code" and "Below the code", with "Right of the code" by default ([outline/65](../outline/65-outline-position.md)).

## References

- [Hide and filter in the Changes tree](../changes-tree/04-hide-and-filter.md)
- [Refactorings view](../relationships/06-refactorings-view.md)
- [Structure-view fallback](../languages/06-structure-view-fallback.md)
- [Comment-only changes](../outline/11-comment-only-changes.md) (R19)
- [Opt-in equivalence rules](../declarations/08-equivalence-rules.md) (R22)
- [Fine-grained differencing](../declarations/10-fine-grained-differencing.md) (R23)
- [Moves inside declarations](../relationships/08-moves-inside-declarations.md) (R24, and the `Moved code` entry of R17)
- [Tree-sitter engine](../engines/05-tree-sitter.md) (R25)
- [Generated files](../changes-tree/08-generated-files.md) (R27, R28)
- [Moved-code markers](../outline/13-moved-code-markers.md) (R20)
- [Moved lines in unsupported files](../engines/04-moved-lines.md) (R21)
- [Compact outline header](../outline/15-compact-outline-header.md), [review navigation](../outline/16-review-navigation.md), [quieter outline rows](../outline/17-quieter-outline-rows.md), [find in the outline](../outline/18-find-in-outline.md), [relationship gutter marker](../outline/19-relationship-gutter-marker.md) and [label legend](../outline/20-label-legend.md) (R29 to R35)
- [Review across files](../outline/21-review-across-files.md) (R37)
- [Moves across files](../relationships/09-moves-across-files.md) (R38)
- [Old and new signature](../outline/22-old-and-new-signature.md) (R39)
- [Riskiest changes first](../outline/23-riskiest-changes-first.md) (R40)
- [Labels in the code](../outline/24-labels-in-the-code.md) (R41)
- [Fold quiet declarations](../outline/25-fold-quiet-declarations.md) (R42)
- [Review buttons](../outline/26-review-buttons.md) (R43)
- [Comment marks in the outline](../outline/28-comment-marks.md) (R44)
- [Refactoring-only commits](../changes-tree/12-refactoring-only-commits.md) (R45)
- [Review thread details in the outline](../outline/29-review-thread-details.md) (R46)
- [Changes inside quiet declarations](../outline/30-changes-inside-quiet-declarations.md) (R47)
- [Review keys in the outline](../outline/31-outline-review-keys.md) (R48)
- [Hide and show the key hints](../outline/35-key-hints-toggle.md) (R49)
- [Quiet changes in the code](../outline/36-quiet-changes-in-code.md) (R50, retired for outline/41)
- [Reviewed code fades in the editors](../outline/37-reviewed-code-fades.md) (R51)
- [Minimized outline in narrow windows](../outline/38-minimised-outline-in-narrow-windows.md) (R52)
- [End of review](../outline/40-end-of-review.md) (R53)
- [Colors by kind of change](../outline/41-colors-by-kind-of-change.md) (R54, R55, R56)
- [Follow moved code](../outline/42-follow-moved-code.md) (R57)
- [A calmer divider](../outline/44-calmer-divider.md) (R58)
- [One count in the toolbar](../outline/46-toolbar-count.md) (R60)
- [Say which side is which](../outline/47-side-titles.md) (R61)
- [Extractions across files](../relationships/10-extractions-across-files.md) (R38)
- [Mark fully reviewed files as viewed](../changes-tree/15-viewed-when-reviewed.md) (R63)
- [Settings pages](04-settings-pages.md): the child pages that hold these settings
- [Setting help](02-setting-help.md): the help icon of each checkbox
- [Setting help examples](03-setting-help-examples.md): On and Off pictures in the help of the checkboxes whose effect can be seen
- [Technical specification §11](../../TECHNICAL-SPECIFICATION.md#11-settings)
