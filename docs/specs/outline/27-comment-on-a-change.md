# Comment on a change

Status: implemented, 2026-12-14

**Description:** In a [review diff](../../GLOSSARY.md#review-diff), "Comment on This Change" opens the GitHub or GitLab plugin's own new-comment editor over the first changed lines of the selected [declaration](../../GLOSSARY.md#declaration). Posting, replying and resolving stay in the plugins' inline [review threads](../../GLOSSARY.md#review-thread).

**Use case:** A reviewer reads a pull request in the [structural outline](../../GLOSSARY.md#structural-outline) and finds a method whose signature changed in a way they want to question. With the row selected they press one shortcut, and the plugin's comment editor opens on the method's changed lines, without hunting for the line in the diff and dragging over it in the gutter.

## Requirements

- **R1** "Comment on This Change" is in the outline's context menu and in Keymap under SMART Diff.
- **R2** It has a default shortcut that no platform, GitHub or GitLab action has in the default and macOS keymaps.
- **R3** The action is shown only in a review diff whose plugin lets the user comment, and only on a row of a declaration with a range in an editor.
- **R4** It opens the plugin's new-comment editor over the lines of the declaration's first change on the [new side](../../GLOSSARY.md#new-side), or on the [old side](../../GLOSSARY.md#old-side) for a [removed](../../GLOSSARY.md#removed) declaration.
- **R5** When the plugin cannot comment on all of those lines at once, the editor opens on the first of them the plugin accepts.
- **R6** When the plugin accepts no line of the declaration's changes, it opens on the first line of the declaration's range the plugin accepts.
- **R7** When the plugin accepts no line of the declaration's range, the action is disabled and its tooltip says `Not part of the pull request's changes`.
- **R8** The editor scrolls to the comment editor, and the keyboard focus moves into it as the IDE's own "Add Comment" action (`Code.Review.Editor.New.Comment`) does.
- **R9** The action works in the native side-by-side viewer and in the [SMART Diff viewer](../../GLOSSARY.md#smart-diff-viewer), from the outline and from either editor.
- **R10** It works the same way in the [container tree](../../GLOSSARY.md#container-tree) and the [refactorings view](../../GLOSSARY.md#refactorings-view).
- **R11** On a declaration row of a GitHub pull request's or GitLab merge request's [review tree](../../GLOSSARY.md#review-tree), the action opens the file's diff with the declaration selected and then opens the comment editor as R4 to R7 say.
- **R12** When the GitHub or GitLab plugin has not made the diff opened by R11 a review diff within 10 s, the diff stays open with the declaration selected and nothing else happens.
- **R13** The plugin's inline review threads and gutter comment icons and the IDE's "Add Comment" action show and work the same way in the SMART Diff viewer as in the native side-by-side viewer.
- **R14** The plugin loads, and every other feature is unchanged, when the GitHub and GitLab plugins are missing or disabled, or when their review classes change ([platform/01](../platform/01-platform-api-stability.md)).
- **R15** SMART Diff itself sends nothing to GitHub or GitLab, stores no comment text and holds no account data.

## Out of scope

- Comment marks on the outline rows and stepping through commented changes: [comment marks in the outline](28-comment-marks.md).
- SMART Diff's own comment popup, comment text filled in by SMART Diff, and replying or resolving outside the plugins' threads.
- Notes on a change outside a review diff; the review buttons of [outline/26](26-review-buttons.md) show their "Comment on This Change" button only where this action is available.
- The unified diff viewer, the merge window and three-sided diffs.
- Review hosts other than the bundled GitHub and GitLab plugins.

## References

- [Details: design and tests](27-comment-on-a-change-details.md)
- [ADR 0017](../../adr/0017-review-comments-through-the-collaboration-tools-editor-model.md)
- [UI idea 7](../../UI-IDEAS.md#7-pr-comments-in-smart-diff), step 1
- [Summaries in the Git log and pull requests](../changes-tree/07-review-tree-summaries.md) R10, [review navigation](16-review-navigation.md), [SMART Diff viewer](04-smart-diff-viewer.md)
- [Platform API stability](../platform/01-platform-api-stability.md), [platform API inventory](../../PLATFORM-API.md)
