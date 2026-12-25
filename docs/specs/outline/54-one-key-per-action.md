# One key per review action

Status: implemented, 2026-12-24; R16 amended 2026-12-25

**Description:** Each review action has one key, and the key is the same wherever nothing can be typed: in the [structural outline](../../GLOSSARY.md#structural-outline) and in a read-only editor of the diff. The editors stay calm: a line has one SMART Diff icon at most, and the [review buttons](26-review-buttons.md) show there only while the outline, which has the same buttons, is minimized. Clearing the [reviewed marks](../../GLOSSARY.md#reviewed-mark) of a file asks first and can be undone.

**Use case:** A reviewer reads a commit with the focus in the right editor. Space marks the change and goes to the next, J and K step, and the same keys work after a click in the outline. In Local Changes, where the right side can be edited, Space types a space and Ctrl+Alt+Shift+Space does the work, which is what the button's tooltip says there. A mark set by mistake goes with Shift+Space.

## Requirements

### Keys

- **R1** While "Single-key review shortcuts in the outline" and [review navigation](16-review-navigation.md) are on and the outline's tree has the focus, Space does "Mark Reviewed and Next", and Shift+Space marks the selected row reviewed or unmarks it.
- **R2** The list of keys, the status line and the tooltips of the outline's review buttons name these keys.
- **R3** With the single keys off, Space and Shift+Space both mark or unmark the selected row.
- **R4** With review navigation off, Space marks or unmarks the selected row as Shift+Space does, and the list of keys leaves out the keys of review navigation.
- **R5** While both settings are on and the outline shows a change row, Space, Shift+Space, J and K do the same in an editor of a side-by-side diff that is read-only. In an editor that can be edited they type.
- **R6** With the IdeaVim plugin on, the keys of R5 are IdeaVim's, whose J, K and Space move the caret.
- **R7** A comment field inside an editor, such as that of a pull request, keeps every key.
- **R8** "Review Later" has the default shortcut Ctrl+Alt+Shift+; (Cmd+Alt+Shift+; on macOS). On a row whose changes are all flagged it takes the flag off, and its name in Find Action is then "Remove Review Later". The context menu keeps its two entries.
- **R9** A minimized outline follows the caret as an open one does ([outline/07](07-outline-caret-follow.md)), so the keys and shortcuts act on the declaration at the caret.
- **R17** "Comment on This Change" has the default shortcut Ctrl+Alt+Shift+' (Cmd+Alt+Shift+' on macOS), next to the one of R8.

### Editors

- **R10** The editors show the review buttons only while the outline is minimized.
- **R11** The declaration at the caret shows them too, after the caret has stayed for a moment. While the pointer is on another declaration, that one shows them instead.
- **R12** The tooltip of "Mark as Reviewed" in an editor names Shift+Space where R5 holds, and otherwise the shortcut of "Mark Reviewed and Next", saying that it also goes to the next change. That of "Unmark Reviewed" names no key in an editor that can be edited.
- **R13** A line of an editor has one icon of SMART Diff at most. Declarations that start on the same line share one [relationship marker](19-relationship-gutter-marker.md), which lists the relationships of all of them, and a line without a relationship has the icon of its first moved declaration. The scrollbar marks stay.
- **R14** On the first line of a [reviewed declaration that is faded](37-reviewed-code-fades.md), such an icon is drawn in grey and its tooltip says `reviewed`, in place of a check mark beside it.

### Clearing marks

- **R15** "Clear Reviewed Marks in This File…" in the outline's context menu and "Clear Reviewed Marks…" in the trees' menus ask before they clear, and name the file, or how many files there are.
- **R16** A notification then says what was cleared, and "Undo Clear" in it puts the marks and the review-later flags back. A change that got a new mark since keeps the new one.

## Out of scope

- The keys of the [merge outline](../merge/02-merge-outline.md) and of the trees, where Space keeps the platform's meaning.
- L, C, N, E and `?` in the editors.
- The single keys in the unified viewer, which has no outline.

## References

- [Details: design and tests](54-one-key-per-action-details.md)
- [Review keys in the outline](31-outline-review-keys.md), [review navigation](16-review-navigation.md), [reviewed marks](12-reviewed-marks.md) R2, R11
- [Review buttons](26-review-buttons.md) R5, R21, R36, R37 to R44, [comment on a change](27-comment-on-a-change.md) R2
- [Relationship gutter marker](19-relationship-gutter-marker.md), [moved-code markers](13-moved-code-markers.md), [reviewed code fades](37-reviewed-code-fades.md) R3
