# README screenshots

All images in this folder come from a real IDE: an IntelliJ IDEA Community 2025.1.3 sandbox (build IC-251.26927.53)
started with `./gradlew runIde`, New UI, Dark theme, default editor font. They were captured on 2026-12-25 with
SMART Diff 0.6.0 built from `main` at commit 9dad809, after the UI fixes found while recording the first set.

## Settings

Every SMART Diff setting was at its default (the Reviewer preset), with one exception: for `commit-tree.gif` the
Commit tree's *Declarations* toggle was on, so the files expand to their changed declarations. For that clip the IDE's
own advanced setting that opens diffs as editor tabs was also on, so the diff opens beside the tree. The registry key
`editor.paint.empty.text` was off for that clip, so the empty editor area beside the tree shows no hint text. The first-run tips
had been seen before recording, so the key hints show in the outline's status line.

## Demo project

A small Git repository of Java and Kotlin sources, with commits by "Demo Dev" on `main`: "Initial shop", "Rename
Inventory.count to stockLevel" (a refactoring only) and "Round tax, flat shipping for light parcels". A `feature/tax`
branch ("Use the 23% tax rate") conflicts with `main` in `PriceRules.java`. Five files have uncommitted changes: the
`java/noisy-change` fixture as `OrderService.java` (a brace-style reformat plus real changes, an extraction and moves),
a method rename with its usages in `Customer.java`, two extractions in `Discounts.kt`, key changes in
`application.yaml`, and a `gradle.lockfile`. The module has the Kotlin standard library, so the Kotlin code shows no
errors.

## Capture method

A Groovy startup script in the sandbox drove the IDE: it opened the diffs, sent J and Space key events to the outline,
selected and double-clicked tree rows, and painted each frame from the window's own Swing components at twice the
window size into a PNG. The native macOS title bar is therefore not in the pictures; the diff-window clips also leave
out the empty strip above the toolbar and below the outline. Diff windows were 1680 × 950 logical pixels and the main
window 1700 × 950.

Each step of a clip is one painted frame, repeated to fill its time at 10 frames per second. The GIFs were encoded
with gifski 1.34 (`gifski --fps 10 --width 1600 --quality 90`), which merges the identical frames; they loop forever.
The two PNG stills are the 2× paintings as they are.

| File | Shows |
|---|---|
| `outline.gif` | The local change to `OrderService.java` in the SMART Diff side-by-side viewer: the summary line and the outline, then J steps through the changed declarations, each framed in both editors, ending on the extracted `describeItems` (13 s) |
| `review.gif` | `Customer.java` then `Discounts.kt` in one diff window: J selects the rename, Space marks each change reviewed and moves on until `All changes reviewed`, the next Space opens `Discounts.kt`, and its last change brings up the end-of-review panel `All 3 changes reviewed` (16 s) |
| `refactorings-view.png` | The refactorings view for `Customer.java`: the rename `fullName → displayName` with its two usages, selected and framed in both editors; the usages are listed only under the rename, so *Other changes* holds just `isCorporate()` |
| `git-log.gif` | The Git log: the SMART Diff column tags "Rename Inventory.count to stockLevel" as `refactoring only`; selecting commits shows their changed declarations in the details, and the refactoring-only commit starts with a `Refactoring only` row, then `Inventory.java 1 renamed · 1 with usages renamed` (7.5 s) |
| `commit-tree.gif` | The Commit tool window with each file's summary and the review ring in place of `Customer.java`'s file icon (2 of 4 reviewed); `OrderService.java` expands to its declarations, and a double-click on `describeItems` opens the diff as an editor tab with it selected (10 s) |
| `merge-outline.png` | The merge window for the `PriceRules.java` conflict (main ⇄ feature/tax): the outline grouped by side, with the conflicting `tax(int)` selected and framed in all three editors; the header summary sits on its own line below the outline's buttons |
