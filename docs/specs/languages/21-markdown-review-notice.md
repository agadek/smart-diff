# Point Markdown diffs to Markdown Review

Status: implemented, 2026-12-30

**Description:** A diff of a Markdown file shows a one-line notice above the code that names Markdown Review, a plugin by the same author that shows Markdown changes rendered. The notice goes away for good once the reviewer says so, and never shows while that plugin is installed. When the plugin is installed but turned off, a second notice says so instead and leads to the Plugins page to turn it on.

**Use case:** A reviewer opens the diff of a README in a pull request. The [native diff](../../GLOSSARY.md#native-diff) and the outline show which sections changed, but a rewritten paragraph or a table edit is still hard to read as raw markup. The notice says that Markdown Review shows the same change rendered, and "View plugin" opens its Marketplace page, where the reviewer decides whether to install it.

**Use case:** A reviewer turned Markdown Review off some time ago, perhaps by mistake, and now a README diff opens as text instead of rendered. The notice says that Markdown Review is installed but turned off, and "Turn it on" opens the Plugins page with it selected.

## Requirements

- **R1** A diff window that shows a `.md` or `.markdown` file, or a file the IDE treats as Markdown, shows a notice above the code with the text `Reviewing Markdown? Markdown Review, a plugin by the author of SMART Diff, shows this change rendered.`
- **R2** The notice has two links: "View plugin" and "Don't show again".
- **R3** "View plugin" opens the plugin's JetBrains Marketplace page, `https://plugins.jetbrains.com/plugin/35246-markdown-review`, in the browser; nothing is downloaded or installed from the notice.
- **R4** "Don't show again" takes the notice away from every open diff, and no diff shows it again.
- **R5** The notice of R1 is not shown while Markdown Review (plugin id `pl.mdreview.markdown-review`) is installed, enabled or not.
- **R6** Each notice of this feature shows in every viewer of the diff window, side-by-side, unified or one-sided, whether the outline is on or off.
- **R7** Neither notice is ever shown for a file of another language, and never as a pop-up or balloon.
- **R8** "Reset tips and notices" ([outline/56](../outline/56-first-run-tips.md) R8) brings neither notice back.
- **R9** The notices read and store nothing but their own "Don't show again" choices, and send nothing anywhere.
- **R10** While Markdown Review is installed but disabled, a diff of a Markdown file (as in R1) shows instead a notice with the text `Markdown Review is installed but turned off, so this change shows as text.` and two links: "Turn it on" and "Don't show again".
- **R11** "Turn it on" opens the Plugins settings with Markdown Review selected and ticked on; the plugin is turned on only when the reviewer confirms the dialog, and the notice turns nothing on by itself. If Markdown Review is no longer installed, as when it was uninstalled while the notice was open, the link does nothing.
- **R12** The "Don't show again" of R10 takes that notice away from every open diff, and no diff shows it again. It is stored apart from the choice of R4: neither hides the other notice.
- **R13** No notice of this feature shows while Markdown Review is installed and enabled.

## Out of scope

- AsciiDoc files, which Markdown Review also supports.
- Any other notice about another plugin.
- Turning Markdown Review on from the notice without the Plugins settings.

## References

- [Details: design and tests](21-markdown-review-notice-details.md)
- [Markdown](14-markdown.md)
