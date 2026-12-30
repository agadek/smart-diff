# Ask for a rating on JetBrains Marketplace: details

Status: implemented, 2026-12-30

**Feature:** [Ask for a rating on JetBrains Marketplace](06-rate-smart-diff.md)

## Design

### Counting (R1, R9)

`ReviewedMarks.add` is where every reviewed mark is stored, from the outline, the editor's review buttons and keys, and the review trees. With the state `REVIEWED`, it takes the marks whose path and fingerprint were not already reviewed in that file and passes their keys to `RatingPrompt.reviewed(project, keys)`. A key, `RatingPrompt.changeKey`, is the first 8 bytes of the SHA-256 of the file key, path and fingerprint, in hex, so the stored state names no file or declaration (R9). The state keeps a set of keys, so a change unmarked, or cleared, and marked again counts once (R1). A diff whose content has no stored file key keeps its marks in the outline, or in the review tree, only; `OutlineController.setState` and `ReviewedTreeActions.put` pass those too, with keys whose file part is `local:` and the file's name or the tree's local key. `RatingPrompt.newlyReviewed` picks the newly reviewed marks for all three places.

`RatingPromptState` is an application service saved in `smartdiff.xml` under its own name, `SmartDiffRatingPrompt`, apart from `SmartDiffSettings`, so `resetTips` leaves it alone (R10). It holds:

| Value | Meaning |
| --- | --- |
| `changeKeys` | The keys of the changes counted for R1, at most 20; the count is their number |
| `reviewDays` | The local days, as epoch days, on which a change was marked reviewed; at most 3 are kept |
| `askAfterDay` | The first epoch day on which the notification may show again (R6) |
| `asked` | How many times it has shown (R7) |
| `done` | Whether "Rate", the settings link or "Don't ask again" ended it (R4, R5, R8) |
| `laterDays` | The wait `askAfterDay` was set with; a state saved before it existed waited 14 days, so loading it moves `askAfterDay` 16 days later (R6) |

The state is changed in place under one lock. Nothing else is stored, and nothing is sent (R9).

### When it shows (R2, R6, R7, R11)

After counting, `RatingPrompt` shows the notification when it is not `done`, `asked` is below 3, the count is at least 20, `reviewDays` holds 3 days, today is at least `askAfterDay`, at least 30 days have passed since the shared last request day, and it has not shown in this IDE session. The notification is shown in an `invokeLater`, which skips a disposed project and checks the conditions again, so two queued calls cannot both show it and a closed project uses up no ask. Showing it adds one to `asked`, sets `askAfterDay` to today plus 30 and writes today to the shared last request day, so "Later" only expires the notification, and closing it without an answer counts as "Later" (R6). The thresholds:

| Value | Reason |
| --- | --- |
| 20 changes | A few files' review, so the reviewer has seen the outline and the marks work |
| 3 days | The plugin is in use, not only tried once |
| 30 days after "Later" | Rare enough not to nag, and the same as the shared gap, which a shorter wait could never get past |
| 30 days after either plugin asked | SMART Diff and Markdown Review are often used together, and two requests in a week look pushy |
| 3 times in all | After three answers of "Later" it stops |

The notification is in its own group, `SMART Diff Rating`, a balloon, so it can be turned off in the IDE's notification settings like any other. It is shown on the UI thread, after the mark is stored. The wording does not depend on anything the reviewer did, and nothing is offered in return (R3), as the JetBrains Marketplace content moderation terms ask.

### Shared with Markdown Review (R11)

The shared last request day is the local epoch day, as a decimal string, in the application-level `PropertiesComponent` under `agadek.plugins.lastRatingRequestDay`. Markdown Review uses the same key, so neither plugin needs the other installed or loaded, and a plugin installed alone reads only its own writes. A stored day after today, left by a clock that was set back, counts as no request, so it cannot hold the notification back for longer than 30 days. Only a showing writes it; "Rate", "Don't ask again" and the settings link do not, and each plugin's own answers end only its own requests.

### Links (R4, R8)

"Rate" and the settings link call `BrowserUtil.browse` with the reviews page and set `done`. The link sits in the "More Settings" group of `SmartDiffConfigurable`, after "Reset tips and notices".

### Tests

The day and the browser are replaced through `RatingPrompt.today` and `RatingPrompt.browse`, and the notification through `RatingPrompt.show`, so the tests run without a balloon. Outside these tests, unit-test mode counts nothing, so no other test can show the notification.

## Tests

| Requirement | Test |
| --- | --- |
| R1 | `RatingPromptTest`: a new reviewed mark counts one and records the day; the same mark again, a review-later flag and a second mark of the same change count nothing |
| R1 | `RatingPromptTest`: mark, unmark and mark again counts one change; clearing the file and marking again counts nothing extra; the stored keys name no file or declaration |
| R7 | `RatingPromptTest`: a call for a disposed project shows nothing and uses up no ask |
| R1 | `RatingPromptTest`: marks kept only in an outline or a tree count once, a flag and an already reviewed mark count nothing |
| R9 | `RatingPromptTest`: the state survives saving and loading |
| R2, R3 | `RatingPromptTest`: 20 changes on 2 days show nothing, a mark on a third day shows the notification with its title, text and three actions |
| R4, R5 | `RatingPromptTest`: "Rate" opens the reviews page and ends it; "Don't ask again" ends it |
| R6, R7 | `RatingPromptTest`: after one showing, a mark 29 days later shows nothing, 30 days later it shows again in a new session, at most 3 times, and never twice in one session |
| R6 | `RatingPromptTest`: a state saved by 0.7.2, with `askAfterDay` 14 days after its showing, waits 30 days from that showing, and is moved only once |
| R11 | `RatingPromptTest`: a request from the other plugin 29 days ago holds it back without using up an ask, 30 days lets it show and record the day, a newer request from the other plugin holds back the next one, and a day after today counts as none |
| R8, R11 | `RatingPromptTest`: the settings link records no request |
| R8 | `SmartDiffConfigurableTest`: the settings link opens the reviews page and ends the notification |
| R10 | `RatingPromptTest`: `FirstRunTips.reset()` keeps it done |
| R2 | Manual check: the balloon shows in the IDE after the stored count and days are set near the thresholds |
