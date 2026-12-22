# README screenshots

All images in this folder come from a real IDE: an IntelliJ IDEA Community 2025.1.3 sandbox started with
`./gradlew runIde`, dark theme, on a small demo project.

`hero.png` was captured manually on 2026-11-20 with SMART Diff 0.4.0, and its colours were reduced afterwards to keep
the file small.

The other four were captured on 2026-12-22 with SMART Diff 0.6.0. The demo project had one commit and uncommitted
changes to five files (the `java/noisy-change` fixture as `OrderService.java`, a method rename with its usages in
`Customer.java`, two extractions in `Discounts.kt`, key changes in `application.yaml` and a `gradle.lockfile`), plus a
`feature/tax` branch that conflicts with `main` in `PriceRules.java`. Each image was painted from the IDE window's own
components at twice the window size by a script in the IDE Scripting Console, so the native macOS title bar is not in
the pictures, and then cropped.

| File | Shows |
|---|---|
| `hero.png` | The local change to `OrderService.java` (a brace-style reformat plus a few real changes) in the SMART Diff side-by-side viewer, with the structural outline listing refactorings first and the reformat grouped as formatting-only |
| `refactorings-view.png` | The refactorings view for `Customer.java`: the rename `fullName → displayName` with its two usages, selected and framed in both editors |
| `reviewed-marks.png` | The outline for `Customer.java` with two of four changes marked as reviewed and `2 of 4 reviewed` in the summary line |
| `review-tree-summaries.png` | The Commit tool window with each changed file's summary, two files expanded to their changed declarations, and the lock file shown as `generated` |
| `merge-outline.png` | The merge window for the `PriceRules.java` conflict, with the outline grouped by side and the method changed on both sides framed in all three editors |
