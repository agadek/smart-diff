# Setting help: details

Status: implemented, 2026-12-01

**Feature:** [Setting help](02-setting-help.md)

## Design

### Where the texts live (R2 to R6)

`SettingHelp` (in `io.github.agadek.smartdiff.ui`) holds one `ToggleHelp(on, off)` per checkbox, keyed by the checkbox text, and three functions that write the help of the generated checkboxes from their item:

- `changeType(ChangeType)`: hiding `Changes labelled "<type>"` from the outline and the Changes tree, and, for comment-only and rewrite-only, that the checkbox is enabled only while that type is marked (R5, R6);
- `relationshipKind(RelationshipKind)`: hiding the kind from the refactorings view, with its declarations still in Other changes (R6);
- `equivalenceRule(EquivalenceRule)`: the rule's language and name, and that it is enabled only while "Mark rewrite-only changes" is on (R5, R6).

`ToggleHelp.description` is `On: <on><p>Off: <off>`; `HelpTooltip` splits a description at `<p>` into paragraphs, so the two parts show as two paragraphs (R2).

The `Off:` texts follow the features' own "with it off" requirements, such as [moved-code markers](../outline/13-moved-code-markers.md) R1 and [generated files](../changes-tree/08-generated-files.md) R17 (R4). Where the plugin has exceptions, the `Off:` text names them: a diff opened at a declaration still shows the outline, plain-text files get no outline without moved lines ([moved lines](../engines/04-moved-lines.md) R1 to R3), and the refactorings view's rename highlights stay with moved-code markers off, so that text names only the gutter and the scrollbar.

### The page (R1, R7)

`SmartDiffConfigurable` adds each checkbox through `Row.toggle(text, help)`, which calls `checkBox(text)` and then the UI DSL's `contextHelp(help.description)` in the same row, so the platform's context help icon (`AllIcons.General.ContextHelp`) follows the checkbox text and shows a `HelpTooltip` on hover. Both the checkbox and the icon carry `help` as the client property `SettingHelp.KEY`, for the test. The bindings, the `enabledIf` conditions and the comments are unchanged (R7). A disabled row disables its icon too, as the platform does for every component in the row.

`contextHelp` is public, stable UI DSL API in 2025.1, so the [platform API inventory](../../PLATFORM-API.md) gets no row.

### Failure

There is no runtime failure: the texts are constants. A new checkbox added with plain `checkBox` has no help, which the test below catches (R8).

## Tests

`SettingHelpTest` (a `BasePlatformTestCase` that builds the page):

- every `JBCheckBox` on the page carries a `ToggleHelp`, and the page has one help icon per checkbox carrying the same help (R1, R6, R8);
- every help text has a non-blank `On:` and `Off:` part, and its description has both paragraphs (R2 to R4, R8);
- the help of the checkboxes enabled only while another setting is on names that setting (R5);
- the generated help names its change type, relationship kind or rule (R6);
- the page with the icons starts unmodified and stores a checkbox as before (R7).

`SmartDiffConfigurableTest` keeps checking each setting's default and storage (R7).
