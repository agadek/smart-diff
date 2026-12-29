# Review across files

Status: implemented, 2026-12-03

**Description:** In a diff window that shows several files, the [review navigation](16-review-navigation.md) actions go on into the next or previous file of the window's [file list](../../GLOSSARY.md#file-list) at the end of a file, after a second press. "Mark Reviewed and Next" passes files whose changes are all reviewed. A setting turns it off.

**Use case:** A reviewer opens a pull request with nine changed files and presses "Mark Reviewed and Next" after reading each method. At the last change of a file the outline says to press again; the second press opens the next file that still has unreviewed changes and selects its first one, so the whole pull request is reviewed from the keyboard without going back to the Changes tree.

## Requirements

- **R1** "Continue review navigation in the next file", indented under "Review navigation in the outline" on the settings page, is on by default and is enabled only while that setting is on.
- **R2** When "Mark Reviewed and Next" finds no unreviewed change row left in the file ([outline/16](16-review-navigation.md) R4) and the file list has a file after this one, the message of outline/16 R4 or R20 is followed by "Press again to go to the next file".
- **R3** Pressing the action again, with no other row selected in between, shows the next file of the file list and selects its first unreviewed change row as a click does.
- **R4** A file whose outline has at least one change a [reviewed mark](../../GLOSSARY.md#reviewed-mark) can be put on and shows no unreviewed change row is passed, and the action goes on to the file after it.
- **R5** The action stops at a file without an outline, with the outline hidden, with an outline that shows no analyzed result, or whose outline has no change a reviewed mark can be put on, and selects no row there; a file with the [review bar](60-review-bar.md) is passed or stopped at as outline/60 R12 says.
- **R6** When it passed at least one file, the outline of the file it stops at says "Passed 1 reviewed file" or "Passed N reviewed files" for 3 s.
- **R7** When the last file of the file list would be passed, it stays there and shows the message of outline/16 R4 or R20, after the message of R6 when it passed other files.
- **R8** "Next Change" on the last change row and "Previous Change" on the first one say "Press again to go to the next file" or "Press again to go to the previous file" when the file list has such a file.
- **R9** Pressed again, "Next Change" shows the next file and selects its first change row, and "Previous Change" shows the previous file and selects its last change row; neither passes a file.
- **R10** While the shown file has no change row, or no outline, the three actions are available and go to the next file, or for "Previous Change" the previous file, at the first press, except "Mark Reviewed and Next" in a file with the review bar ([outline/60](60-review-bar.md) R11).
- **R11** Selecting another row between the two presses cancels the second press; the next press at the end of the file shows the message again.
- **R12** The file list's order is the order of the diff window's "Compare Next File" and "Compare Previous File"; at its last file, or its first for "Previous Change", the actions are as in outline/16, without the second press.
- **R13** Going to another file marks nothing beyond what outline/16 R2 marks.
- **R14** With the setting off, or in a diff that shows one file, the actions are exactly as outline/16 describes.
- **R15** Changing the setting applies at the next press, without reopening the diff and without comparing again.
- **R16** The actions go on into the next file the same way in diff windows and editor tabs opened from Local Changes, the Commit tool window, the Git log and a pull or merge request.

## Out of scope

- Going on from the last file to the first one.
- Knowing which files are reviewed without showing them, from the Changes tree's summaries.
- The diff that shows all files in one scrolling view, and the merge outline and three-sided diffs.
- Opening files from the Changes tree by double-click or single-click preview (issues #111 and #144).

## References

- [Details: design and tests](21-review-across-files-details.md)
- [Review navigation](16-review-navigation.md), [reviewed marks](12-reviewed-marks.md), [analysis fallback](05-analysis-fallback.md)
- [Settings page](../settings/01-settings-page.md) R37
