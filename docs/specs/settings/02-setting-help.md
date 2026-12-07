# Setting help

Status: implemented, 2026-12-01

**Description:** Each checkbox on the settings page has a help icon whose tooltip says what the plugin does with the setting on and what changes when it is off.

**Use case:** A developer opens Settings | Tools | SMART Diff and sees more than twenty checkboxes. Before turning one off, they hover its help icon and read what they gain and what they lose, without opening the documentation or trying each setting in a diff.

## Requirements

- **R1** Each checkbox on the settings page has a help icon right after its text.
- **R2** Hovering the help icon shows a tooltip with an `On:` paragraph and an `Off:` paragraph.
- **R3** The `On:` paragraph says what the plugin shows or does while the setting is on.
- **R4** The `Off:` paragraph says what is different while the setting is off, and names the view that then looks as the IDE shows it without the plugin, when there is one.
- **R5** The tooltip of a checkbox that is enabled only while another setting is on names that setting.
- **R6** The checkboxes made per [change type](../../GLOSSARY.md#change-type), relationship kind and equivalence rule each have their own help icon, with the item's name in the tooltip.
- **R7** The help icons change no setting, no default and no comment under a checkbox.
- **R8** The plugin's tests fail when a checkbox on the settings page has no help icon or a tooltip without both paragraphs.

## Out of scope

- Help icons for the radio button groups, the default comparison engine table and the limits.
- Help in the outline's own menus, such as the change type filter menu.

## References

- [Settings page](01-settings-page.md)
- [Details](02-setting-help-details.md)
