# Point Markdown diffs to Markdown Review

Status: implemented, 2026-12-28

**Description:** A diff of a Markdown file shows a one-line notice above the code that names Markdown Review, a plugin by the same author that shows Markdown changes rendered. The notice goes away for good once the reviewer says so, and never shows while that plugin is installed.

**Use case:** A reviewer opens the diff of a README in a pull request. The [native diff](../../GLOSSARY.md#native-diff) and the outline show which sections changed, but a rewritten paragraph or a table edit is still hard to read as raw markup. The notice says that Markdown Review shows the same change rendered, and "View plugin" opens its Marketplace page, where the reviewer decides whether to install it.

## Requirements

- **R1** A diff window that shows a `.md` or `.markdown` file, or a file the IDE treats as Markdown, shows a notice above the code with the text `Reviewing Markdown? Markdown Review, a plugin by the author of SMART Diff, shows this change rendered.`
- **R2** The notice has two links: "View plugin" and "Don't show again".
- **R3** "View plugin" opens the plugin's JetBrains Marketplace page, `https://plugins.jetbrains.com/plugin/35246-markdown-review`, in the browser; nothing is downloaded or installed from the notice.
- **R4** "Don't show again" takes the notice away from every open diff, and no diff shows it again.
- **R5** The notice is not shown while Markdown Review (plugin id `pl.mdreview.markdown-review`) is installed, enabled or not.
- **R6** The notice shows in every viewer of the diff window, side-by-side, unified or one-sided, whether the outline is on or off.
- **R7** The notice is never shown for a file of another language, and never as a pop-up or balloon.
- **R8** "Reset tips and notices" ([outline/56](../outline/56-first-run-tips.md) R8) does not bring the notice back.
- **R9** The notice reads and stores nothing but its own "Don't show again" choice, and sends nothing anywhere.

## Out of scope

- AsciiDoc files, which Markdown Review also supports.
- Any other notice about another plugin.

## References

- [Details: design and tests](21-markdown-review-notice-details.md)
- [Markdown](14-markdown.md)
