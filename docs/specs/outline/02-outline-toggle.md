# Outline toggle

Status: implemented, 2026-11-05; R7 amended 2026-12-30; the description and R8 amended with [outline position](65-outline-position.md), 2027-01-02

**Description:** The [outline toggle](../../GLOSSARY.md#outline-toggle), a Structural Outline button in every diff toolbar, shows or hides the [structural outline](../../GLOSSARY.md#structural-outline). The panel's header has its own Hide and Minimize buttons, the toggle has a default keyboard shortcut, and the outline can wait as a thin strip at the edge of the diff where the outline sits.

**Use case:** A reviewer wants the plain [native diff](../../GLOSSARY.md#native-diff) for a while. One click hides the outline, and another brings it back. When they need the width for the editors but expect to return to the outline soon, they minimize it to a strip and click the strip to restore it.

## Requirements

- **R1** The toggle is in the toolbar of every diff that can show the outline.
- **R2** Turning it off hides the outline and leaves the editors as they are.
- **R3** While the outline is hidden, no comparison runs.
- **R4** The toggle starts on when "Show structural outline automatically" is on, and off otherwise.
- **R5** The choice applies to the current diff window and to the next files it shows.
- **R6** Other diff windows keep their own choice.
- **R7** The outline panel's header shows a Hide button with the platform's Hide icon, last on its first row, that turns the outline toggle off for this diff window, as R2 to R6.
- **R8** The outline panel's header has a Minimize button that replaces the panel with a thin strip at the edge of the diff where the panel sat ([outline/65](65-outline-position.md) R8).
- **R9** The strip shows the outline's [summary line](../../GLOSSARY.md#summary-line), or the fallback title and reason, as its tooltip and accessible name, and says that the outline is minimized before a result exists.
- **R10** Clicking the strip restores the panel at its previous width.
- **R11** While the outline is minimized it stays computed, so restoring it does not compare again.
- **R12** The outline toggle has a default keyboard shortcut, `Ctrl+Alt+Shift+G` (`Cmd+Option+Shift+G` on macOS), that no other action of the IDE, its bundled plugins or the plugins the build pins has in the default keymaps, on the oldest supported and the newest IntelliJ IDEA, and Keymap lists it.
- **R13** The outline toggle stays discoverable in a narrow diff window.
- **R14** The minimized state and the panel width are remembered for the next diff.

## References

- [Details: design and tests](02-outline-toggle-details.md)
- [Technical specification §10](../../TECHNICAL-SPECIFICATION.md#10-structural-outline)
- [Issue #115](https://github.com/agadek/smart-diff/issues/115)
