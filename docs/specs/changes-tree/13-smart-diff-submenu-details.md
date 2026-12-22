# A SMART Diff submenu in the trees' context menus: details

Status: implemented, 2026-12-22

**Feature:** [A SMART Diff submenu in the trees' context menus](13-smart-diff-submenu.md)

## Design

smartdiff-vcs.xml registers `SmartDiff.ChangesTree.Menu`, a flat group with a separator, the two reviewed mark actions and `SmartDiff.ChangesTree.Submenu`, a popup group named "SMART Diff" that references the other tree actions and the `SmartDiff.ReviewComments` group (R1, R2). `ReviewedTreeMenus.installNow` adds only `SmartDiff.ChangesTree.Menu` to the menus it finds, once each; `CopySummaryMenus.installNow` calls it, so either startup path adds the same group. The former `SmartDiff.ChangesTree.Reviewed` and `SmartDiff.ChangesTree.CopySummary` groups stay registered with their children for tests and Keymap, but no menu holds them. The comment actions hide themselves outside a pull or merge request tree, as they did, so the submenu's last section shows only there (R2, R3). The View Options group starts with `<separator text="SMART Diff"/>` (R4).

## Tests

| Requirement | Test |
| --- | --- |
| R1, R2 | `ReviewProgressTest` `test changes-tree 13 R1 R2 R3 the menus keep the reviewed marks and put the rest in a submenu` |
| R2 | `ReviewProgressTest` `test changes-tree 13 R2 the comment actions hide outside a review tree` |
| R3 | `ReviewProgressTest` `test R11 …`, `CopyStructuralSummaryActionTest` `test R1 R2 R4 …` |
| R4 | `ReviewProgressTest` `test changes-tree 13 R4 the view options have a SMART Diff header` |
