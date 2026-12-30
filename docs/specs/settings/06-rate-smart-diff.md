# Ask for a rating on JetBrains Marketplace

Status: implemented, 2026-12-30

**Description:** After the reviewer has marked enough changes reviewed on several days, one notification asks them to rate SMART Diff on JetBrains Marketplace, with "Rate", "Later" and "Don't ask again". The settings page always has a link to the plugin's reviews page. SMART Diff and Markdown Review together ask at most once in 30 days.

**Use case:** A developer has used SMART Diff for a week of reviews and would leave a rating if they thought of it, but the IDE never points to the plugin's page. After their twentieth [reviewed mark](../../GLOSSARY.md#reviewed-mark), on their third day of use, one notification asks once, in neutral words, and never interrupts a review again once they answer. Someone who wants to rate it earlier finds the link on the settings page.

## Requirements

- **R1** Marking a change reviewed adds it to the reviewed changes counted and records the local calendar day; each change counts once, however often it is unmarked and marked again, and a review-later flag and an unmark add nothing.
- **R2** A reviewed mark that leaves the count at 20 or more, with reviewed changes marked on at least 3 different days, shows one notification titled `Rate SMART Diff`, with the text `If SMART Diff helps your reviews, a rating or a review on JetBrains Marketplace helps other developers find it.` and the actions "Rate", "Later" and "Don't ask again".
- **R3** The notification never offers anything in return, never asks for a particular rating, and shows the same way whatever the reviewer did before.
- **R4** "Rate" opens SMART Diff's reviews page, `https://plugins.jetbrains.com/plugin/36327-smart-diff/reviews`, in the browser, and the notification never shows again.
- **R5** "Don't ask again" closes the notification, and it never shows again.
- **R6** "Later", or closing the notification without an answer, shows it again no sooner than 30 days later, at the next reviewed mark.
- **R7** The notification shows at most once per IDE session and at most 3 times in all.
- **R8** The main settings page has a link "Rate SMART Diff on JetBrains Marketplace" in its "More Settings" group, which opens the reviews page of R4 and ends the notification as "Rate" does.
- **R9** The count, the days and the answers are stored only in the IDE's own settings, and the plugin sends none of them anywhere.
- **R10** "Reset tips and notices" ([outline/56](../outline/56-first-run-tips.md) R8) does not bring the notification back.
- **R11** The notification does not show within 30 days after a rating request from SMART Diff or Markdown Review. Showing it records the day in the IDE's application settings under `agadek.plugins.lastRatingRequestDay`, which Markdown Review reads and writes the same way. A recorded day after today, as after the clock was set back, counts as no request. A request that waits for this uses up no ask, and the settings link of R8 records nothing.

## Out of scope

- Asking from anywhere but a notification and the settings link, such as a dialog or the outline.
- Rating inside the IDE.

## References

- [Details: design and tests](06-rate-smart-diff-details.md)
- [Reviewed marks](../outline/12-reviewed-marks.md)
- [Settings page](01-settings-page.md)
- [JetBrains Marketplace content moderation terms](https://www.jetbrains.com/legal/docs/terms/marketplace-content-moderation/)
