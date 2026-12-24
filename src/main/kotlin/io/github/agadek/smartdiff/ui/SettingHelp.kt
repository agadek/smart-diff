package io.github.agadek.smartdiff.ui

import com.intellij.openapi.util.Key
import io.github.agadek.smartdiff.engine.api.EquivalenceRule
import io.github.agadek.smartdiff.engine.api.RelationshipKind

/** What a settings checkbox does while it is on, and what changes when it is off (settings/02 R2 to R4). */
data class ToggleHelp(val on: String, val off: String) {
    /** The context help tooltip: `HelpTooltip` shows each part split at `<p>` as its own paragraph (settings/02 R2). */
    val description: String get() = "On: $on<p>Off: $off"
}

/** The help icon text of every checkbox on the settings page (settings/02). */
object SettingHelp {

    /** Set on each checkbox and on its help icon, so tests can pair them (settings/02 R8). */
    val KEY: Key<ToggleHelp> = Key.create("smartdiff.settingHelp")

    private const val MARK_MOVED_CODE = "\"Mark moved code in the editors\""
    private const val REVIEW_NAVIGATION = "\"Review navigation in the outline\""

    /** Keyed by the checkbox text. */
    val byText: Map<String, ToggleHelp> = mapOf(
        "Show structural outline automatically" to ToggleHelp(
            on = "Every diff opens with the structural outline next to the editors.",
            off = "A diff opens with the outline hidden, unless it is opened at a declaration, such as from a declaration row in the Changes tree. The outline button in the diff toolbar still shows it.",
        ),
        "Show structural summary in the Changes tree" to ToggleHelp(
            on = "Each changed file in Local Changes, the Commit tool window, the Git log and pull request trees shows a summary such as \"2 changed · 1 added\".",
            off = "File rows show only the file name, as the IDE shows them without the plugin. Same as the tree's \"Structural Summary\" view option.",
        ),
        "Show declarations in the Changes tree" to ToggleHelp(
            on = "Each summarized file in Local Changes and the Commit tool window can be expanded to list its changed declarations, and double-clicking one opens the diff at it.",
            off = "Files there cannot be expanded to declarations. Same as the tree's \"Declarations\" view option.",
        ),
        "Show declarations in the Git log and pull requests" to ToggleHelp(
            on = "Each summarized file in a commit's details, a pull request or a merge request can be expanded to list its changed declarations, and double-clicking one opens the diff at it.",
            off = "Files there show only their summary and cannot be expanded to declarations.",
        ),
        "Follow the caret in the Changes tree" to ToggleHelp(
            on = "Moving the caret in an editor or a diff selects the changed declaration under it in the Changes tree.",
            off = "Moving the caret never changes the Changes tree selection. Same as the tree's \"Follow Caret\" view option.",
        ),
        "Use the IDE's structure view for other languages" to ToggleHelp(
            on = "A language without a dedicated SMART Diff provider is compared by the declarations of the IDE's structure view.",
            off = "Such a file is not compared by declarations: the outline says no comparison engine supports it, or lists moved lines when that setting is on.",
        ),
        "Show moved lines in files without an engine" to ToggleHelp(
            on = "A two-sided diff of a file no comparison engine supports lists moved blocks of lines in the outline.",
            off = "Plain-text files, and files the IDE opens as plain text, get no outline; other such files' outlines only say that no comparison engine supports them. The native diff still shows every change.",
        ),
        "Compare languages the IDE cannot parse with Tree-sitter" to ToggleHelp(
            on = "Swift, C#, C and C++ files the IDE opens as plain text get a structural outline from grammars bundled with the plugin, parsed on this computer.",
            off = "Those files get no structural outline, as before this feature; the native diff is unchanged.",
        ),
        "Detect code moved inside declarations" to ToggleHelp(
            on = "Statements moved inside a method, or between methods of the same file, are listed as moved code in the outline.",
            off = "The methods are listed as changed, and the moved statements show only as removed and added lines in the native diff.",
        ),
        "Mark generated files" to ToggleHelp(
            on = "Lock files, minified files, code generator output such as protobuf stubs, files with a generated-code header and paths .gitattributes marks as generated or vendored show \"generated\" in the Changes tree and are not compared there.",
            off = "Generated files are summarized and compared like any other file, as before this feature.",
        ),
        "Summarize generated files in the Changes tree" to ToggleHelp(
            on = "Generated files are compared all the same, and their summary follows \"generated · \".",
            off = "Generated files show only \"generated\", and are not compared in the tree. Enabled only while \"Mark generated files\" is on.",
        ),
        "Mark comment-only changes" to ToggleHelp(
            on = "Declarations whose only difference is in comments are labelled comment-only, so the change type filter can hide them.",
            off = "Those declarations are labelled changed, and the filter has no comment-only entry.",
        ),
        "Mark rewrite-only changes" to ToggleHelp(
            on = "Declarations whose only differences are the rewrites the rules below name are labelled rewrite-only, so the change type filter can hide them.",
            off = "Those declarations are labelled changed, the rules below are disabled, and the filter has no rewrite-only entry.",
        ),
        "Mark moved code in the editors" to ToggleHelp(
            on = "Moved declarations are marked in the gutter and on the scrollbar of both editors while the outline shows the result.",
            off = "The editors show no moved-code or relationship markers in the gutter or on the scrollbar, as without this feature.",
        ),
        "Label the sides Before and After" to ToggleHelp(
            on = "In the SMART Diff viewer, the titles above the code start with \"Before\" on the left and \"After\" on the right, so it is clear which side is the old code.",
            off = "The titles above the code are the platform's own, as in the native diff.",
        ),
        "Show apply arrows only where you point" to ToggleHelp(
            on = "In the SMART Diff viewer, a change shows its apply and revert arrows only while the pointer or the caret is on it.",
            off = "The SMART Diff viewer shows the apply and revert arrows on every change, as the native diff does.",
        ),
        "Follow moved code in the editors" to ToggleHelp(
            on = "When the caret enters moved code, the other editor scrolls to its other end and both ends are framed, while the outline is open.",
            off = "The caret entering moved code selects its outline row and frames both ends, and the other editor stays where it is.",
        ),
        "Highlight changed tokens in the SMART Diff viewer" to ToggleHelp(
            on = "Inside changed declarations only the tokens that changed are highlighted, so re-indented or re-wrapped code is not. Inside comments, strings and docstrings, only the changed words are highlighted.",
            off = "The SMART Diff viewer highlights changed lines and words as the native diff does.",
        ),
        "Minimize the outline in narrow diff windows" to ToggleHelp(
            on = "A diff narrower than about 1600 pixels, such as one on a laptop screen, opens with the outline minimized to the strip at the right edge, which shows how many changes are left to review. Click the strip to open the outline; it then stays open in that window. Wide diffs open as before.",
            off = "The outline opens docked or minimized as you last left it, whatever the window's width.",
        ),
        "Quieter outline rows" to ToggleHelp(
            on = "A relationship's evidence is in its row's tooltip, \"high\" confidence is left out, and a row too long for the outline shows where its code went on a second line, or is shortened with \"…\".",
            off = "Evidence and confidence show as rows under each relationship, and long rows scroll sideways, as before this feature.",
        ),
        "Review navigation in the outline" to ToggleHelp(
            on = "\"Mark Reviewed and Next\", \"Next Change\" and \"Previous Change\" step through the changes, with the progress and the shortcuts at the bottom of the outline.",
            off = "The outline has no review actions, progress line or shortcut hints, as before this feature.",
        ),
        "Mention hidden unreviewed changes when all shown ones are reviewed" to ToggleHelp(
            on = "When every shown change is reviewed but the filter, Hide Reviewed or the find field hides unreviewed ones, the outline says \"All shown changes reviewed (N hidden)\".",
            off = "The outline always says \"All changes reviewed\" then. Enabled only while $REVIEW_NAVIGATION is on.",
        ),
        "Continue review navigation in the next file" to ToggleHelp(
            on = "In a diff that shows several files, a second press at the end of a file opens the next or previous file. \"Mark Reviewed and Next\" passes files whose changes are all reviewed and selects the first unreviewed change.",
            off = "The review actions stop at the end of each file. Enabled only while $REVIEW_NAVIGATION is on.",
        ),
        "Show what is left at the end of a review" to ToggleHelp(
            on = "When \"Mark Reviewed and Next\" finds nothing left to review, a panel under the outline says so and offers the changes flagged for later, the unresolved comments, the changes a filter hides and \"Copy Structural Summary\".",
            off = "The outline shows \"All changes reviewed\" in the status line for a moment, as before this feature. Enabled only while $REVIEW_NAVIGATION is on.",
        ),
        "Count the outline's changes in the toolbar" to ToggleHelp(
            on = "While the outline lists changes, the SMART Diff viewer's toolbar says \"13 changes · 2/13 reviewed\".",
            off = "The toolbar counts the differences, as in the native diff.",
        ),
        "Single-key review shortcuts in the outline" to ToggleHelp(
            on = "While the outline has the focus, Space marks the change reviewed and goes to the next unreviewed one, Shift+Space marks or unmarks it, J and K step through the changes, L flags the change for later, C comments on it, N and Shift+N go to the next and previous unresolved comment, E expands the declaration and ? lists the keys. Space, Shift+Space, J and K work in a read-only editor of the diff too, where nothing is typed, unless the IdeaVim plugin is on.",
            off = "In the outline, only Space (toggle the reviewed mark) and Enter (go to the code) work without a modifier; the Ctrl+Alt+Shift shortcuts work either way.",
        ),
        "Show key hints at the bottom of the outline" to ToggleHelp(
            on = "The status line under the outline lists the review keys, such as Space next unreviewed, J/K move, L later and ? keys, after the review progress.",
            off = "The status line shows only the review progress and messages; the keys keep working and ? still lists them. Enabled only while $REVIEW_NAVIGATION is on.",
        ),
        "Find in the outline" to ToggleHelp(
            on = "The Find shortcut with the focus in the outline opens a field that keeps only the rows whose text matches.",
            off = "The Find shortcut in the outline does what it did before this feature, and no find field opens.",
        ),
        // settings/04 R8, R9.
        MergeSettingsPage.GROUP_BY_SIDE to ToggleHelp(
            on = "A merge outline opens with the rows changed on both sides first, then each side's own rows. Same as the merge window's \"Group by side\" button.",
            off = "A merge outline opens as a container tree, where each row carries both sides' labels.",
        ),
        MergeSettingsPage.HIDE_BOTH_SIDES to ToggleHelp(
            on = "In the merge outline's container tree, rows changed on both sides are hidden. Same as the merge window's filter entry. Enabled only while \"${MergeSettingsPage.GROUP_BY_SIDE}\" is off.",
            off = "The container tree lists rows changed on both sides.",
        ),
        "Show label legend and first-run hint" to ToggleHelp(
            on = "A help button in the outline explains each label, and has a dot until you open it once.",
            off = "The outline has no legend button.",
        ),
        "List behaviour changes first" to ToggleHelp(
            on = "Inside each class or other container, the outline lists the rows labelled changed, signature changed, added, removed, rename candidate, uncertain or unanalyzed first, then the moved, formatting-only, rewrite-only and comment-only ones. Review navigation follows the same order.",
            off = "The outline lists rows in file order, as before this feature.",
        ),
        "Show change labels in the code" to ToggleHelp(
            on = "A declaration whose outline row says moved, formatting-only, comment-only, rewrite-only, rename candidate or where its code went shows those words in a small chip in the color of their kind at the end of its header line in each editor of the diff. Changed, added and removed declarations get no label, since the diff colours show them.",
            off = "The editors show only the diff's own colours and markers, as before this feature.",
        ),
        "Fold minor declarations in the code" to ToggleHelp(
            on = "A new diff window folds each declaration that was only moved, reformatted, renamed, or changed in comments or by a rewrite rule, below its header line, in both editors, and each block of imports whose change only adds, removes or reorders imports. A click on the placeholder opens it. \"Fold Minor Declarations in Code\" in the outline's \"More\" menu switches it for one window.",
            off = "A new diff window folds nothing, as before this feature. The outline's \"More\" menu can still switch folding on for one window.",
        ),
        "Color changes by kind" to ToggleHelp(
            on = "Draws each change in the SMART Diff viewer in the color of its kind: added, removed, changed, moved, comment-only, rewrite-only, formatting-only or usages renamed. Changed, added and removed code is strong; the minor kinds are faint. A change type the outline's filter hides is still faded.",
            off = "The SMART Diff viewer draws every change in the diff colors, as before this feature.",
        ),
        "Fade reviewed code in the editors" to ToggleHelp(
            on = "A declaration marked reviewed in the outline, or a class whose changes are all reviewed, is drawn in grey text in both editors of the diff, with a check mark in the gutter at its first line. Its diff colours stay, and it comes back in full colour once its mark is dropped.",
            off = "Reviewed declarations look the same as the others in the editors, as before this feature. The outline still shows their check marks.",
        ),
        "Show review buttons on changes" to ToggleHelp(
            on = "While the pointer is over a change in the outline, the row shows a Mark as Reviewed button and a Review Later button at its right edge. While the outline is minimized, the change under the pointer or at the caret in an editor shows them after its first line. A flag for later is shown as `review later`, and \"Review Later Only\" in the outline's filter menu shows only flagged changes.",
            off = "Rows show no buttons, as before this feature. Space and the context menu still mark and flag changes.",
        ),
        "Show review comments in the outline" to ToggleHelp(
            on = "In a diff opened from a GitHub pull request or a GitLab merge request, each outline row whose code has review threads ends with a comment icon and the number of commented lines, and the status line counts them. \"Next Commented Change\", \"Previous Commented Change\" and \"Show Review Threads\" are in the outline's context menu.",
            off = "The outline shows no comment marks and no comment actions, as before this feature.",
        ),
        "Show review thread details in the outline" to ToggleHelp(
            on = "A comment mark counts the review threads on the row's code, resolved ones included, and shows the number of unresolved threads in the accent colour; its tooltip lists each thread's author and first line. The status line counts the unresolved threads, \"Next Unresolved Comment\" and \"Previous Unresolved Comment\" step through them, and the filter menu's \"Show Only Unresolved Comments\" hides every other row. Enabled only while \"Show review comments in the outline\" is on.",
            off = "Comment marks count the commented lines in grey, as before this feature.",
        ),
        "Mark refactoring-only commits in the Git log" to ToggleHelp(
            on = "When every change of the commit selected in the Git log is a move, a rename, a renamed usage, or a formatting-only, comment-only or rewrite-only change, its commit details start with a `Refactoring only` row that counts the files and names the labels found. With changed comments the row says `Refactoring and comments only`, or `Comments only`. A rename with weaker evidence keeps the commit unmarked. The \"SMART Diff\" column of the commit list tags such commits `refactoring only`, except those with changed comments; it compares the commits on screen in the background, once each.",
            off = "The commit details show only the changed files, no commit in the list has a tag, and none is compared for one.",
        ),
        "Mark fully reviewed files as viewed in pull requests" to ToggleHelp(
            on = "When you mark the last change of a file reviewed, the file is also ticked Viewed in its GitHub pull request, or in the IDE's view of its GitLab merge request. A notification says so, with an \"Undo\". It works in the outline and in the request's tree, while the request shows all its changes.",
            off = "Reviewed marks stay in SMART Diff, and you tick Viewed yourself. The first time you finish a file of a request, SMART Diff offers to turn this on.",
        ),
        "Group relationship markers in the editor gutter" to ToggleHelp(
            on = "A declaration with relationships has one gutter icon in each editor, with their number, a tooltip listing them and a click to jump to one.",
            off = "Each moved declaration gets its own moved-code marker, as before this feature. Enabled only while $MARK_MOVED_CODE is on.",
        ),
        "Link code moved or extracted to another file" to ToggleHelp(
            on = "A declaration removed from one file of the change set and added to another shows `moved unchanged to OrderRepository.java` and `moved unchanged from OrderService.java`, or `moved with 2 edits …` when its code changed on the way, with \"Go to Moved Declaration\" and \"Compare with Original\" in its context menu and gutter marker. A method extracted into another file shows `extracted from summary in OrderService.java`, and the method it came from `code extracted to costFor in PriceCalculator.java`.",
            off = "Such declarations show only as removed, added or changed in each file, as before this feature.",
        ),
        "Show old and new signature" to ToggleHelp(
            on = "A declaration whose signature changed shows the old and the new parameters in its row, such as `applyDiscount(Order, double → BigDecimal)`, in the outline, the Changes tree, the review trees and copied summaries.",
            off = "Such a declaration shows only its new signature, as before this feature.",
        ),
        "Show changes inside minor declarations" to ToggleHelp(
            on = "A declaration whose own labels are all minor, such as `formatting-only`, `moved` or `rename candidate`, and that holds changed, added, removed or signature-changed rows, ends with their number, such as `formatting-only, 7 changes inside`, in the outline, the Changes tree and the review trees, so a collapsed row does not look safe to skip.",
            off = "Such a declaration shows only its own labels, as before this feature.",
        ),
    )

    /** settings/02 R6: one checkbox per change type under "Hide from the outline and the Changes tree". */
    fun changeType(type: ChangeType): ToggleHelp {
        val name = "Changes labelled \"${type.text}\""
        val enabledOnly = when (type) {
            ChangeType.COMMENT_ONLY -> " Enabled only while \"Mark comment-only changes\" is on."
            ChangeType.REWRITE_ONLY -> " Enabled only while \"Mark rewrite-only changes\" is on."
            else -> ""
        }
        val where = if (type in ChangeType.withoutCommentOnly) "the outline and the Changes tree" else "the outline"
        return ToggleHelp(
            on = "$name are hidden from $where. They still count in the file summary.",
            off = "$name are shown.$enabledOnly",
        )
    }

    /** settings/02 R6: one checkbox per relationship kind under "Hide from the refactorings view". */
    fun relationshipKind(kind: RelationshipKind): ToggleHelp {
        val name = relationshipKindText(kind)
        return ToggleHelp(
            on = "$name relationships are hidden from the refactorings view; their declarations stay in Other changes.",
            off = "$name relationships are listed in the refactorings view.",
        )
    }

    /** settings/02 R5, R6: one checkbox per rule under "Mark rewrite-only changes". */
    fun equivalenceRule(rule: EquivalenceRule): ToggleHelp = ToggleHelp(
        on = "In ${rule.language}, a declaration whose only difference is \"${rule.displayName.lowercase()}\" can be labelled rewrite-only.",
        off = "That rewrite keeps the declaration labelled changed. Enabled only while \"Mark rewrite-only changes\" is on.",
    )

    /** The help of a fixed checkbox; a missing text is a programming error that the tests catch (settings/02 R8). */
    fun of(text: String): ToggleHelp = byText[text] ?: error("No setting help for \"$text\"")
}
