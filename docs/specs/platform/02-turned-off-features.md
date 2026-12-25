# Turned-off features on the settings page

Status: implemented, 2026-12-25

**Description:** Lists at the top of Settings | Tools | SMART Diff each feature that [platform/01](01-platform-api-stability.md) R10 turned off in this IDE session, with the reason, so a feature that disappeared after an IDE update reads as turned off, not broken, and can be reported in one click.

**Use case:** After updating to IntelliJ IDEA 2026.3.2, a reviewer no longer sees the SMART Diff column in the Git log. They open Settings | Tools | SMART Diff and read `1 feature is off in this IDE (IntelliJ IDEA 2026.3.2 …)`, with the column named and the reason, and click "Report a Problem".

## Requirements

- **R1** While any feature is turned off in this IDE session, Settings | Tools | SMART Diff starts with a warning that lists them; while none is, the page has no such list.
- **R2** Each line names the feature, why it is off in plain words, such as "a method it calls is missing" or "a class it needs was not found", and the API it needs.
- **R3** The lines are in one fixed order, whatever order the features were turned off in.
- **R4** The heading counts the features and names the IDE with its version and build: `2 features are off in this IDE (IntelliJ IDEA 2026.3.2 (IU-263.1234.5))`.
- **R5** Under the lines, the page says that everything else keeps working and that the features stay off until the IDE restarts.
- **R6** A "Report a Problem" link opens a new issue on the plugin's repository, filled in with the lines, the IDE and the plugin version, and no code.
- **R7** A feature turned off a second time keeps the reason of the first time.

## Out of scope

- A balloon when a feature is turned off.
- Turning a feature on again without restarting the IDE.

## References

- [Details: design and tests](02-turned-off-features-details.md)
- [Platform API stability](01-platform-api-stability.md) R10 to R14
