# Hide and show the key hints

Status: implemented, 2026-12-23; R9 amended 2026-12-24 and 2026-12-25

**Description:** The [status line](16-review-navigation.md) under the [structural outline](../../GLOSSARY.md#structural-outline) lists the review keys or shortcuts. A setting, a "Show Key Hints" checkbox in the outline's More menu and in the status line's context menu, and a link in the `?` popup hide them and bring them back.

**Use case:** A reviewer who has learned the keys no longer needs the hints and wants the room for rows. They right-click the line and untick "Show Key Hints", and the outline keeps only the review progress. When they forget a key, `?` still lists the keys, and its link brings the hints back.

## Requirements

- **R1** "Show key hints at the bottom of the outline", on the "Review" page right after "Single-key review shortcuts in the outline", is on by default.
- **R2** While it is off, the status line shows no keys and no shortcuts, only the review progress and comment counts; with nothing else to show it takes no room, and review navigation messages such as `All changes reviewed` still show in it.
- **R3** Hiding the hints changes no key and no shortcut: the single keys, `?` and the Keymap shortcuts keep working.
- **R4** The outline's More menu has a "Show Key Hints" checkbox, the same setting as R1.
- **R5** A right-click on the status line opens a menu with the same "Show Key Hints" checkbox.
- **R6** The `?` popup ends with a link, "Hide key hints" while the hints show and "Show key hints" while they are hidden, that switches the setting and closes the popup.
- **R7** A change from any of R1, R4, R5 or R6 updates every open outline without reopening the diff and without comparing again.
- **R8** While review navigation is off, the setting can't be changed on the settings page, and R4, R5 and R6 do not show.
- **R9** With the setting on, the status line shows the keys that have room in it ([outline/53](53-roomier-outline.md) R4), from the third diff on ([outline/56](56-first-run-tips.md) R3).

## Out of scope

- Hiding the review progress in the status line; the summary line shows it too, but the line also carries review navigation messages.

## References

- [Details: design and tests](35-key-hints-toggle-details.md)
- [Review navigation](16-review-navigation.md) R12 to R14
- [Review keys in the outline](31-outline-review-keys.md) R6, R9
- [Settings page](../settings/01-settings-page.md) R49
