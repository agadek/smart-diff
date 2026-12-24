# Setting help examples

Status: implemented, 2026-12-01

**Description:** The help of a checkbox whose effect can be seen shows a small picture of the view with the setting on and with it off, next to the [setting help](02-setting-help.md) texts.

**Use case:** A developer reads "Quieter outline rows" and its help text, but cannot tell what "evidence" rows look like. Hovering the help icon shows the same relationship row twice: once alone, once with its confidence and evidence rows under it, so they see what they turn off without opening a diff.

## Requirements

- **R1** These checkboxes have a picture: "Show structural summary in the Changes tree", "Show declarations in the Changes tree", "Mark generated files", "Summarize generated files in the Changes tree", "Mark comment-only changes", "Mark rewrite-only changes", "Detect code moved inside declarations", "Mark moved code in the editors", "Highlight changed tokens in the SMART Diff viewer", "Color changes by kind" ([outline/41](../outline/41-colors-by-kind-of-change.md)), "Compact outline header", "Quieter outline rows", "Review navigation in the outline", "Mention hidden unreviewed changes when all shown ones are reviewed", "List behaviour changes first" ([outline/23](../outline/23-riskiest-changes-first.md)) and "Group relationship markers in the editor gutter". The other checkboxes keep the text-only help of settings/02.
- **R2** Hovering the help icon of such a checkbox shows a popup with the `On:` and `Off:` texts of settings/02, then two pictures captioned `On` and `Off`.
- **R3** The two pictures of a setting differ in what the setting changes: rows, labels, icons, highlights or lines.
- **R4** A picture is drawn with the components, icons, label colors and diff colors the plugin uses, in the current theme and editor color scheme, so it follows light and dark themes and the screen's scale.
- **R5** The popup closes when the pointer leaves both the icon and the popup, on Esc and on a click outside; it takes no focus and changes no setting.
- **R6** The plugin's tests fail when a listed checkbox has no picture, a picture is of a checkbox not on the page, or the two pictures of a setting are the same.

## Out of scope

- Pictures for the per change type, relationship kind and equivalence rule checkboxes.
- Pictures of real source from the open project.
- Animations.

## References

- [Setting help](02-setting-help.md)
- [Settings page](01-settings-page.md)
- [Details](03-setting-help-examples-details.md)
