# One key per review action: details

Status: implemented, 2026-12-24

**Feature:** [One key per review action](54-one-key-per-action.md)

## Design

### Keys of the outline (R1 to R4)

`OutlineKeys.Key` has `MARK_AND_NEXT` on Space and `TOGGLE` on Shift+Space. The tree's key listener runs the entry; Space with review navigation off, and both keys with the single keys off, fall through to the branch that toggles the mark. `OutlineKeys.toggleKey()` is the key that toggles at the moment, for the tooltips of the outline's buttons, and `help()` lists the keys as the settings leave them.

### Keys of a read-only editor (R5 to R7)

`EditorReviewKeys` registers one action for each of the four keys on the editor's own component with `registerCustomShortcutSet`, until the outline goes away. The platform's key dispatcher asks these actions before the editor types, and swallows the typed character of a key an action took. A disabled action leaves the key alone, so everything is in `update`:

- `DiffUtil.isEditable` says that the editor cannot be edited: it shows an old revision, or the "Disable Editing" lock of the diff toolbar is on, which can switch at any time;
- `singleKeyReview` and `reviewNavigation` are on, and IdeaVim (`IdeaVIM`) is not installed or is disabled;
- the focus is in the editor's own component, not in a field inside it;
- the outline is shown, open or minimized, and has a change row.

The dispatcher takes a plain letter in a text component for typing unless the component allows letter shortcuts, and an old revision's editor counts as one, since only its document is read-only. Such an editor gets the client property `ActionUtil.ALLOW_PlAIN_LETTER_SHORTCUTS`; one that can be edited does not. The property is behind `ApiGuard` (`EDITOR_LETTER_KEYS`): without it, only J and K stop working there.

The action then runs the panel's `runKey`, as the tree's key listener does.

### Shortcuts (R8, R17)

Ctrl+Alt+Shift+C, the first choice for the comment, is the platform's "Copy Reference" in the default keymap. Ctrl+Alt+Shift+M is Extract Function to Scope. The apostrophe is free and sits beside the semicolon, which goes to "Review Later". Tests ask the bundled keymaps for every action on both strokes.

"Review Later" is one action for both ways anywhere but in a context menu (`AnActionEvent.isFromContextMenu`). "Remove Review Later" keeps its place in Keymap without a shortcut, and tooltips that name it fall back to the shortcut of "Review Later".

### The buttons in the editors (R9 to R12)

`EditorReviewButtons.Target.enabled` also asks whether the outline is minimized. The caret listener remembers the editor the caret last moved in and calls `rest()` 150 ms later, so the buttons do not flicker while the caret runs over lines; `rest()` puts them on the declaration at the caret, or removes them. When the pointer leaves a declaration, `rest()` runs after the 300 ms that let the pointer reach the buttons. Minimizing and restoring the outline and a new result call it at once.

`followLastCaret` no longer stops for a minimized outline, so the selected row, which every key, shortcut and action uses, is the one at the caret. Follow moved code ([outline/42](42-follow-moved-code.md) R4) still leaves a minimized outline's editors where they are.

### The gutter (R13, R14)

`MovedCodeMarkers.show` works a side at a time. It groups the relationship targets by the line they start on and merges those of one line into one target; a relationship that two of them share is listed once. A moved declaration gets its icon only on a line that has none. The lines with an icon are in `oldIconLines` and `newIconLines`, and `ReviewedFades.show`, which runs after it, leaves out its check mark there. The icon knows the title of the reviewed declaration that starts on its line, draws itself with `IconLoader.getDisabledIcon`, and adds `<title>: reviewed` to its tooltip and accessible name.

### Clearing (R15, R16)

`ClearMarks.ask` holds the question, the notification and their words for the outline and the trees. What clears returns a function that restores: `ReviewedMarks.clear` returns the removed marks and `ReviewedMarks.restore` adds those whose path and text have no mark now, and the marks of a file without a path in the project are put back in the outline or the tree they were in, if it is still open. The notification group `SMART Diff` is a balloon, and "Undo" closes it.

## Tests

| Requirement | Test |
| --- | --- |
| R1 to R4 | `OutlineKeysTest`; `OutlineIntegrationTest` `test outline 31 R2 R3 R11 R12 single keys run the review actions in the tree`; `RowButtonsTest` for the tooltips |
| R5 to R7 | `EditorReviewButtonsTest` `test outline 54 R5 R6 R7 the review keys work in a read-only editor only` |
| R8 | `OutlineIntegrationTest` `test outline 54 R8 one shortcut flags a change and takes the flag off`; `RowButtonsTest` |
| R9 | `EditorReviewButtonsTest` `test outline 54 R9 the keys act on the declaration at the caret while the outline is minimized` |
| R10, R11 | `EditorReviewButtonsTest` `test outline 54 R10 R11 the buttons show only while the outline is minimized, also at the caret` |
| R12 | `EditorReviewButtonsTest` `test outline 54 R12 the tooltip in an editable editor names no key that types there` and `test outline 26 R5 R9 the tooltips name the action that undoes a set state` |
| R13, R14 | `MovedCodeMarkersTest` `test outline 54 R13 a line has one icon at most` and `test outline 54 R14 a reviewed declaration's marker says so instead of a second icon` |
| R15, R16 | `OutlineIntegrationTest` `test outline 12 R11 Clear Reviewed Marks removes every mark of the file` and `test outline 54 R16 Undo in the notification puts the cleared marks back`; `ReviewProgressTest` for the trees |
| R17 | `CommentOnChangeActionTest` for the shortcut in every bundled keymap |

Manual check: in a commit of the Git log, Space, Shift+Space, J and K in either editor review without a "read-only" hint; in Local Changes, Space types in the right editor and reviews in the left one.
