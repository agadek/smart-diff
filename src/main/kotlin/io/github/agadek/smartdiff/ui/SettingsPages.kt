package io.github.agadek.smartdiff.ui

import com.intellij.ide.DataManager
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.observable.properties.AtomicBooleanProperty
import com.intellij.openapi.options.BoundConfigurable
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.ui.DialogPanel
import com.intellij.ui.SimpleListCellRenderer
import com.intellij.ui.components.ActionLink
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBLabel
import com.intellij.ui.dsl.builder.Cell
import com.intellij.ui.dsl.builder.Panel
import com.intellij.ui.dsl.builder.RightGap
import com.intellij.ui.dsl.builder.Row
import com.intellij.ui.dsl.builder.bind
import com.intellij.ui.dsl.builder.bindIntText
import com.intellij.ui.dsl.builder.bindIntValue
import com.intellij.ui.dsl.builder.bindItem
import com.intellij.ui.dsl.builder.bindSelected
import com.intellij.ui.dsl.builder.panel
import com.intellij.ui.dsl.builder.selected
import com.intellij.ui.layout.ComponentPredicate
import com.intellij.util.ui.ThreeStateCheckBox
import com.intellij.util.ui.UIUtil
import io.github.agadek.smartdiff.engine.api.ComparisonEngine
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.api.EquivalenceRule
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.registry.EngineDefaults
import io.github.agadek.smartdiff.engine.registry.EngineRegistry
import java.awt.Component
import javax.swing.JList

/**
 * One child page of Settings | Tools | SMART Diff (settings/04 R1). Applying a page tells open diffs that the settings
 * changed, as the single page did.
 */
abstract class SmartDiffSettingsPage(displayName: String) : BoundConfigurable(displayName) {

    /** The page's rows. */
    protected abstract fun Panel.content()

    override fun createPanel(): DialogPanel = panel { content() }

    override fun apply() {
        super.apply()
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
    }

    protected val settings: SmartDiffSettings get() = SmartDiffSettings.getInstance()

    companion object {
        /** The id of the parent page in plugin.xml; each child's id adds its own suffix. */
        const val PARENT_ID = "io.github.agadek.smartdiff.settings"
        const val OUTLINE_ID = "$PARENT_ID.outline"
        const val CODE_ID = "$PARENT_ID.code"
        const val REVIEW_ID = "$PARENT_ID.review"
        const val CHANGES_TREE_ID = "$PARENT_ID.changesTree"
        const val MERGE_ID = "$PARENT_ID.merge"
        const val ANALYSIS_ID = "$PARENT_ID.analysis"
    }
}

/**
 * A checkbox followed by its help icon, whose tooltip says what the setting does on and off (settings/02 R1, R2).
 * Both carry the help as [SettingHelp.KEY] (settings/02 R8). A setting with a picture gets an icon whose popup adds
 * it (settings/03 R1, R2).
 */
internal fun Row.toggle(text: String, help: ToggleHelp = SettingHelp.of(text)): Cell<JBCheckBox> {
    val box = checkBox(text).gap(RightGap.SMALL).applyToComponent { putClientProperty(SettingHelp.KEY, help) }
    if (text in SettingExamples.TEXTS) cell(SettingHelpIcon(help, text)) else contextHelp(help.description).applyToComponent { putClientProperty(SettingHelp.KEY, help) }
    return box
}

/** Settings | Tools | SMART Diff | Outline (settings/04 R3). */
class OutlineSettingsPage : SmartDiffSettingsPage(TITLE) {
    override fun Panel.content() {
        // settings/01 R52, outline/38 R1.
        row {
            toggle("Minimize the outline in narrow diff windows")
                .bindSelected(settings::minimiseOutlineWhenNarrow)
                .comment("A diff narrower than about 1600 pixels opens with the outline as a strip at the right edge, so the code has the width. Click the strip to open it.")
        }
        row {
            toggle("Quieter outline rows")
                .bindSelected(settings::quieterOutlineRows)
                .comment("Show a relationship's evidence in the row's tooltip, leave out high confidence, and give rows that are too long for the outline a second line or shorten them.")
        }
        // settings/01 R40, outline/23 R1.
        row {
            toggle("List behaviour changes first")
                .bindSelected(settings::riskiestChangesFirst)
                .comment("Inside each class or other container, the outline lists behaviour changes (changed, signature changed, added, removed, rename candidate) before moved, formatting-only, rewrite-only and comment-only ones.")
        }
        // settings/01 R39, outline/22 R1.
        row {
            toggle("Show old and new signature")
                .bindSelected(settings::showOldSignature)
                .comment("A changed signature shows what changed, such as applyDiscount(Order, double → BigDecimal), in the outline, the Changes tree and copied summaries.")
        }
        // settings/01 R47, outline/30 R1.
        row {
            toggle("Show changes inside minor declarations")
                .bindSelected(settings::showChangesInside)
                .comment("A class that was only reformatted, moved or renamed but holds changed, added or removed members says so, such as formatting-only, 7 changes inside, in the outline and the trees.")
        }
        row {
            toggle("Find in the outline")
                .bindSelected(settings::findInOutline)
                .comment("The Find shortcut in the outline opens a field that keeps only the rows whose text matches.")
        }
        buttonsGroup("Formatting-only changes:") {
            row { radioButton("Collapsed in a group", false) }
            row { radioButton("Inline", true) }
        }.bind(settings::formattingOnlyInline)
        // settings/04 R3: the labels sit with the filter that hides them, so a hide box can follow its label's checkbox.
        lateinit var markCommentOnly: Cell<JBCheckBox>
        lateinit var markRewriteOnly: Cell<JBCheckBox>
        group(LABELS_GROUP) {
            row {
                markCommentOnly = toggle("Mark comment-only changes")
                    .bindSelected(settings::markCommentOnly)
                    .comment("Label changed declarations whose only difference is in comments as comment-only in the outline, so the filter can hide them.")
            }
            row {
                markRewriteOnly = toggle("Mark rewrite-only changes")
                    .bindSelected(settings::markRewriteOnly)
                    .comment("Label changed declarations whose only differences are rewrites the rules below name as rewrite-only in the outline, so the filter can hide them. A rule claims only the rewrite it names.")
            }
            // declarations/08 R3, settings/01 R22, settings/04 R5 to R7: one collapsed group per language.
            indent { equivalenceRules(markRewriteOnly) }
        }
        buttonsGroup("Hide from the outline and the Changes tree:") {
            for (type in ChangeType.entries) {
                row {
                    val box = toggle(type.text, SettingHelp.changeType(type)).bindSelected(
                        { type in settings.hiddenChangeTypes },
                        { hide -> settings.hiddenChangeTypes = if (hide) settings.hiddenChangeTypes + type else settings.hiddenChangeTypes - type },
                    )
                    // settings/01 R19: comment-only can be hidden only while it is marked.
                    if (type == ChangeType.COMMENT_ONLY) box.enabledIf(markCommentOnly.selected)
                    // settings/01 R22: rewrite-only can be hidden only while it is marked.
                    if (type == ChangeType.REWRITE_ONLY) box.enabledIf(markRewriteOnly.selected)
                }
            }
            row {
                // settings/01 R6, R26: one filter for the outline and the Changes tree.
                comment("Hidden changes still count in the file summary. Uncertain and unanalyzed changes are always shown. The Changes tree has no comment-only or rewrite-only labels.")
            }
        }
        buttonsGroup("Hide from the refactorings view:") {
            for (kind in RelationshipKind.entries) {
                row {
                    toggle(relationshipKindText(kind), SettingHelp.relationshipKind(kind)).bindSelected(
                        { kind in settings.hiddenRelationshipKinds },
                        { hide -> settings.hiddenRelationshipKinds = if (hide) settings.hiddenRelationshipKinds + kind else settings.hiddenRelationshipKinds - kind },
                    )
                }
            }
            row {
                comment("Hidden relationships still leave their declarations in Other changes.")
            }
        }
    }

    /**
     * One row per language: a box that turns all of its rules on or off, how many are on, and a link that shows or
     * hides the rules' own checkboxes, hidden when the page opens (settings/04 R5 to R7).
     */
    private fun Panel.equivalenceRules(markRewriteOnly: Cell<JBCheckBox>) {
        for ((language, rules) in EquivalenceRule.entries.groupBy { it.language }) {
            val boxes = mutableListOf<JBCheckBox>()
            val all = ThreeStateCheckBox(allRulesText(language))
            val count = JBLabel(rulesCount(rules.size, rules.size)).apply { foreground = UIUtil.getContextHelpForeground() }
            val shown = AtomicBooleanProperty(false)
            var syncing = false
            fun refresh() {
                val on = boxes.count { it.isSelected }
                count.text = rulesCount(on, boxes.size)
                syncing = true
                all.state = when (on) {
                    boxes.size -> ThreeStateCheckBox.State.SELECTED
                    0 -> ThreeStateCheckBox.State.NOT_SELECTED
                    else -> ThreeStateCheckBox.State.DONT_CARE
                }
                syncing = false
            }
            row {
                cell(all).gap(RightGap.SMALL)
                // Not a setting of its own, so it carries no SettingHelp.KEY (settings/04 R7).
                contextHelp("Turns every $language rule on or off. Mixed while only some of them are on.").gap(RightGap.SMALL)
                cell(count).gap(RightGap.SMALL)
                link(SHOW_RULES) { event ->
                    shown.set(!shown.get())
                    (event.source as? ActionLink)?.text = if (shown.get()) HIDE_RULES else SHOW_RULES
                }
            }.enabledIf(markRewriteOnly.selected)
            indent {
                for (rule in rules) {
                    row {
                        boxes += toggle(rule.displayName, SettingHelp.equivalenceRule(rule)).bindSelected(
                            { rule.name !in settings.disabledEquivalenceRules },
                            { on ->
                                settings.disabledEquivalenceRules =
                                    if (on) settings.disabledEquivalenceRules - rule.name else settings.disabledEquivalenceRules + rule.name
                            },
                        ).component
                    }.visibleIf(shown).enabledIf(markRewriteOnly.selected)
                }
            }
            // A reset that leaves every box as it was fires no item event, so the count and the box follow the reset too.
            onReset { refresh() }
            all.isThirdStateEnabled = false
            all.addActionListener {
                if (syncing) return@addActionListener
                val on = all.state != ThreeStateCheckBox.State.NOT_SELECTED
                boxes.forEach { it.isSelected = on }
                refresh()
            }
            // A rule box changes by a click or when the page is reset; the count and the box follow either.
            boxes.forEach { box -> box.addItemListener { refresh() } }
        }
    }

    companion object {
        const val TITLE = "Outline"
        const val LABELS_GROUP = "Labels"

        /** How many of a language's rules are on, such as `3 of 3 on` (settings/04 R6). */
        fun rulesCount(on: Int, total: Int): String = "$on of $total on"

        const val SHOW_RULES = "Show rules"
        const val HIDE_RULES = "Hide rules"

        /** The box that turns all of a language's rules on or off (settings/04 R7). */
        fun allRulesText(language: String): String = "All $language rules"
    }
}

/** Settings | Tools | SMART Diff | In the Code (settings/04 R3). */
class CodeSettingsPage : SmartDiffSettingsPage(TITLE) {
    override fun Panel.content() {
        // settings/01 R41, outline/24 R1.
        row {
            toggle("Show change labels in the code")
                .bindSelected(settings::labelsInCode)
                .comment("A declaration that was moved, reformatted, renamed or extracted shows the outline's label, such as moved or formatting-only, at the end of its header line in the diff.")
        }
        // settings/01 R42, outline/25 R1.
        row {
            toggle("Fold minor declarations in the code")
                .bindSelected(settings::foldQuietDeclarations)
                .comment("A declaration that was only moved, reformatted, renamed or changed in comments is folded below its header line in a new diff window. The outline's \"More\" menu switches it per window.")
        }
        // settings/01 R54, outline/41 R1.
        lateinit var byKind: Cell<JBCheckBox>
        row {
            byKind = toggle(COLOR_BY_KIND)
                .bindSelected(settings::colorChangesByKind)
                .comment("In the SMART Diff viewer, each change is drawn in the color of its kind: changed, added and removed strong, moved, renamed, rewritten, comment and formatting changes faint.")
        }
        indent {
            // settings/01 R55, outline/41 R2.
            row(CONTRAST) {
                spinner(0..WordColor.MAX_CONTRAST)
                    .bindIntValue(settings::wordHighlightContrast)
                    .gap(RightGap.SMALL)
                label("lightness points")
            }.rowComment(CONTRAST_HELP).enabledIf(byKind.selected)
            // settings/01 R56, outline/41 R3.
            row {
                link(CHANGE_COLORS) { event ->
                    KindColors.opener(DataManager.getInstance().getDataContext(event.source as? Component))
                }
            }.enabledIf(byKind.selected)
        }
        // settings/01 R51, outline/37 R1.
        row {
            toggle("Fade reviewed code in the editors")
                .bindSelected(settings::fadeReviewedCode)
                .comment("A declaration marked reviewed in the outline is drawn in grey text with a check mark in the gutter, in both editors of the diff.")
        }
        lateinit var markMovedCode: Cell<JBCheckBox>
        row {
            markMovedCode = toggle("Mark moved code in the editors")
                .bindSelected(settings::markMovedCode)
                .comment("Mark each moved declaration in the gutter and on the scrollbar of both editors while the outline shows the result.")
        }
        indent {
            row {
                // settings/01 R33: "Mark moved code in the editors" stays the switch for every gutter marker.
                toggle("Group relationship markers in the editor gutter")
                    .bindSelected(settings::groupRelationshipMarkers)
                    .comment("One gutter icon shows how many relationships a declaration has and lists them, while \"Mark moved code in the editors\" is on.")
            }.enabledIf(markMovedCode.selected)
        }
        // settings/01 R57, outline/42 R1.
        row {
            toggle("Follow moved code in the editors")
                .bindSelected(settings::followMovedCode)
                .comment("When the caret enters moved code, the other editor scrolls to where it moved, and both ends are framed as when its outline row is selected.")
        }
        row {
            // settings/01 R61, outline/47 R1
            toggle("Label the sides Before and After")
                .bindSelected(settings::sideTitleTags)
                .comment("In the SMART Diff viewer, the title above the left code starts with \"Before\" and the one above the right code with \"After\". Diffs opened from now on follow it.")
        }
        row {
            // settings/01 R23, declarations/10 R1
            toggle("Highlight changed tokens in the SMART Diff viewer")
                .bindSelected(settings::highlightChangedTokens)
                .comment("Inside changed declarations, highlight only the tokens that changed, so reformatted code is not highlighted.")
        }
        row {
            // settings/01 R58, outline/44 R1
            toggle("Show apply arrows only where you point")
                .bindSelected(settings::arrowsWherePointing)
                .comment("In the SMART Diff viewer, the arrows that apply or revert a change show only on the change under the pointer and the change with the caret.")
        }
    }

    companion object {
        const val TITLE = "In the Code"
        const val COLOR_BY_KIND = "Color changes by kind"
        const val CONTRAST = "Word highlight contrast:"
        const val CHANGE_COLORS = "Change colors…"
        const val CONTRAST_HELP = "How much lighter (dark theme) or darker (light theme) a changed word is than its line. Higher is easier to spot; above 10, text on highlights can get hard to read in dark themes."
    }
}

/** Settings | Tools | SMART Diff | Review (settings/04 R3). */
class ReviewSettingsPage : SmartDiffSettingsPage(TITLE) {
    override fun Panel.content() {
        lateinit var reviewNavigation: Cell<JBCheckBox>
        row {
            reviewNavigation = toggle("Review navigation in the outline")
                .bindSelected(settings::reviewNavigation)
                .comment("Step through the changes with \"Mark Reviewed and Next\", \"Next Change\" and \"Previous Change\", with the progress and the shortcuts at the bottom of the outline.")
        }
        indent {
            row {
                toggle("Mention hidden unreviewed changes when all shown ones are reviewed")
                    .bindSelected(settings::mentionHiddenUnreviewed)
            }.enabledIf(reviewNavigation.selected)
            // settings/01 R53, outline/40 R1.
            row {
                toggle("Show what is left at the end of a review")
                    .bindSelected(settings::endOfReviewPanel)
            }.enabledIf(reviewNavigation.selected)
            // settings/01 R37, outline/21 R1.
            row {
                toggle("Continue review navigation in the next file")
                    .bindSelected(settings::reviewAcrossFiles)
            }.enabledIf(reviewNavigation.selected)
        }
        // settings/01 R60, outline/46 R1.
        row {
            toggle("Count the outline's changes in the toolbar")
                .bindSelected(settings::outlineCountInToolbar)
                .comment("In the SMART Diff viewer, the toolbar counts the changes the outline lists instead of the differences in the text.")
        }
        // settings/01 R48, outline/31 R1.
        row {
            toggle("Single-key review shortcuts in the outline")
                .bindSelected(settings::singleKeyReview)
                .comment("While the outline has the focus, Space, J, K, L, C, N and E run the review actions; ? lists them. Space, J and K also work in the read-only editors of the diff.")
        }
        // settings/01 R49, outline/35 R1.
        row {
            toggle("Show key hints at the bottom of the outline")
                .bindSelected(settings::showKeyHints)
                .comment("The review keys or shortcuts at the bottom of the outline. \"Show Key Hints\" in the outline's More menu, or a right-click on the line, switches them too.")
        }.enabledIf(reviewNavigation.selected)
        // settings/01 R43, outline/26 R1.
        row {
            toggle("Show review buttons on changes")
                .bindSelected(settings::showReviewButtons)
                .comment("While the pointer is over a change in the outline, buttons mark it as reviewed or flag it to review later. The editors show them while the outline is minimized.")
        }
        // settings/01 R44, outline/28 R1.
        lateinit var reviewCommentMarks: Cell<JBCheckBox>
        row {
            reviewCommentMarks = toggle("Show review comments in the outline")
                .bindSelected(settings::reviewCommentMarks)
                .comment("In a pull or merge request diff, a row whose code has review threads shows a comment icon and the number of commented lines, with actions to go to the next one and show its threads.")
        }
        // settings/01 R46, outline/29 R1, R2.
        indent {
            row {
                toggle("Show review thread details in the outline")
                    .bindSelected(settings::reviewThreadDetails)
                    .comment("The comment icon counts the review threads, shows the unresolved ones in the accent colour and previews them in its tooltip, with actions to go to the next unresolved one and a filter that shows only them.")
            }.enabledIf(reviewCommentMarks.selected)
        }
    }

    companion object {
        const val TITLE = "Review"
    }
}

/** Settings | Tools | SMART Diff | Changes Tree and Git Log (settings/04 R3). */
class ChangesTreeSettingsPage : SmartDiffSettingsPage(TITLE) {
    override fun Panel.content() {
        row {
            toggle("Show structural summary in the Changes tree")
                .bindSelected(settings::showChangesSummary)
                .comment("Each changed file in Local Changes and the Commit tool window shows a summary such as \"2 changed · 1 added\".")
        }
        row {
            toggle("Show declarations in the Changes tree")
                .bindSelected(settings::showChangesDeclarations)
                .comment("In Local Changes and the Commit tool window, each summarized file can be expanded to show its changed declarations.")
        }
        // settings/01 R62, changes-tree/07 R12.
        row {
            toggle("Show declarations in the Git log and pull requests")
                .bindSelected(settings::showReviewTreeDeclarations)
                .comment("In a commit's details and in pull and merge requests, each summarized file can be expanded to show its changed declarations.")
        }
        row {
            toggle("Follow the caret in the Changes tree")
                .bindSelected(settings::followChangesTreeCaret)
                .comment("Select the changed declaration under the caret in the editor or a diff; moving the caret never opens a diff or changes the commit.")
        }
        // changes-tree/08, settings/01 R27, R28.
        lateinit var markGenerated: Cell<JBCheckBox>
        row {
            markGenerated = toggle("Mark generated files")
                .bindSelected(settings::markGeneratedFiles)
                .comment("Lock files, minified files, code generator output such as protobuf stubs, files with a generated-code header and paths .gitattributes marks linguist-generated, linguist-vendored or gitlab-generated show \"generated\" in the Changes tree instead of a summary, and are not compared there. Their rows stay.")
        }
        indent {
            row {
                toggle("Summarize generated files in the Changes tree")
                    .bindSelected(settings::summarizeGeneratedFiles)
                    .comment("Compare generated files all the same, and show their summary after \"generated · \".")
            }.enabledIf(markGenerated.selected)
        }
        // settings/01 R45, changes-tree/12 R18.
        row {
            toggle("Mark refactoring-only commits in the Git log")
                .bindSelected(settings::markRefactoringOnlyCommits)
                .comment("The commit details of a commit whose every change is a move, a rename, a formatting, comment or rewrite-only change start with a \"Refactoring only\" row, and the log's SMART Diff column tags the commit.")
        }
        // settings/01 R63, changes-tree/15 R6.
        row {
            toggle("Mark fully reviewed files as viewed in pull requests")
                .bindSelected(settings::tickViewedFiles)
                .comment("Once every change of a file is reviewed, tick it Viewed in its GitHub pull request, or in the IDE's view of its GitLab merge request.")
        }
    }

    companion object {
        const val TITLE = "Changes Tree and Git Log"
    }
}

/** Settings | Tools | SMART Diff | Merge: the merge outline's two remembered choices (settings/04 R8 to R10). */
class MergeSettingsPage : SmartDiffSettingsPage(TITLE) {
    override fun Panel.content() {
        lateinit var grouped: Cell<JBCheckBox>
        row {
            grouped = toggle(GROUP_BY_SIDE)
                .bindSelected(settings::mergeGroupedBySide)
                .comment("The merge outline opens with changes on both sides first, then each side's own. The merge window's \"Group by side\" button changes the same setting.")
        }
        row {
            toggle(HIDE_BOTH_SIDES)
                .bindSelected(settings::mergeHideBothSides)
                .comment("In the merge outline's container tree, rows changed on both sides are hidden. The merge window's filter changes the same setting.")
        }.enabledIf(
            object : ComponentPredicate() {
                override fun invoke(): Boolean = !grouped.component.isSelected
                override fun addListener(listener: (Boolean) -> Unit) = grouped.component.addItemListener { listener(invoke()) }
            },
        )
    }

    companion object {
        const val TITLE = "Merge"
        const val GROUP_BY_SIDE = "Group the merge outline by side"
        const val HIDE_BOTH_SIDES = "Hide rows changed on both sides in the container tree"
    }
}

/** Settings | Tools | SMART Diff | Analysis: what is compared and how (settings/04 R3). */
class AnalysisSettingsPage : SmartDiffSettingsPage(TITLE) {
    override fun Panel.content() {
        row {
            toggle("Use the IDE's structure view for other languages")
                .bindSelected(settings::useStructureViewFallback)
                .comment("Analyze languages without a dedicated provider through the IDE's structure view.")
        }
        row {
            toggle("Show moved lines in files without an engine")
                .bindSelected(settings::compareLinesWithoutEngine)
                .comment("In a two-sided diff of a file no comparison engine supports, list moved blocks of lines in the structural outline; the native diff always shows every change.")
        }
        row {
            toggle("Compare languages the IDE cannot parse with Tree-sitter")
                .bindSelected(settings::treeSitterLanguages)
                .comment("Swift, C#, C and C++ files the IDE opens as plain text get a structural outline from grammars bundled with the plugin; the source never leaves this computer.")
        }
        row {
            toggle("Detect code moved inside declarations")
                .bindSelected(settings::detectCodeMoves)
                .comment("List statements moved inside a method or between methods of the same file in the structural outline; the native diff always shows every changed line.")
        }
        // settings/01 R38, relationships/09 R1.
        row {
            toggle("Link code moved or extracted to another file")
                .bindSelected(settings::linkCrossFileMoves)
                .comment("A declaration moved to another file of a commit, pull request or change list, or a method extracted into one, says where its code went or came from, with \"Go to\" and \"Compare with Original\" actions.")
        }
        val defaults = EngineDefaults.getInstance()
        val engines = EngineRegistry.getInstance(ProjectManager.getInstance().defaultProject).engines()
        group("Default Comparison Engine") {
            val languages = SmartDiffConfigurable.languagesWithEngines(engines)
            if (languages.isEmpty()) row { comment("No installed comparison engine supports a language of this IDE.") }
            for ((language, candidates) in languages) {
                val stored = defaults.get(language.id)?.value
                // A stored engine that is not installed stays selectable, so saving the page does not drop it.
                val choices = listOf<String?>(null) + candidates.map { it.id.value } +
                    listOfNotNull(stored?.takeIf { id -> candidates.none { it.id.value == id } })
                row("${language.displayName}:") {
                    comboBox(choices, engineRenderer(candidates))
                        .bindItem({ defaults.get(language.id)?.value }, { defaults.set(language.id, it?.let(::EngineId)) })
                }
            }
        }
        group("Limits") {
            row("Largest file to analyze (characters):") {
                intTextField(1..Int.MAX_VALUE)
                    .bindIntText({ settings.limits.maxChars }, { settings.limits = settings.limits.copy(maxChars = it) })
            }
            row("Most declarations per side:") {
                intTextField(1..Int.MAX_VALUE)
                    .bindIntText({ settings.limits.maxDeclarations }, { settings.limits = settings.limits.copy(maxDeclarations = it) })
            }
            row("Analysis time limit (ms):") {
                intTextField(1..Int.MAX_VALUE)
                    .bindIntText(
                        { settings.limits.timeoutMillis.coerceAtMost(Int.MAX_VALUE.toLong()).toInt() },
                        { settings.limits = settings.limits.copy(timeoutMillis = it.toLong()) },
                    )
            }
        }
    }

    private fun engineRenderer(candidates: List<ComparisonEngine>) = object : SimpleListCellRenderer<String?>() {
        override fun customize(list: JList<out String?>, id: String?, index: Int, selected: Boolean, hasFocus: Boolean) {
            text = when (id) {
                null -> "First registered" + (candidates.firstOrNull()?.let { " (${it.displayName})" } ?: "")
                else -> candidates.firstOrNull { it.id.value == id }?.displayName ?: "$id (not installed)"
            }
        }
    }

    companion object {
        const val TITLE = "Analysis"
    }
}
