package io.github.agadek.smartdiff.ui

import com.intellij.lang.Language
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.options.BoundConfigurable
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.ui.DialogPanel
import com.intellij.ui.SimpleListCellRenderer
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.dsl.builder.Cell
import com.intellij.ui.dsl.builder.RightGap
import com.intellij.ui.dsl.builder.Row
import com.intellij.ui.dsl.builder.bind
import com.intellij.ui.dsl.builder.bindIntText
import com.intellij.ui.dsl.builder.bindItem
import com.intellij.ui.dsl.builder.bindSelected
import com.intellij.ui.dsl.builder.panel
import com.intellij.ui.dsl.builder.selected
import io.github.agadek.smartdiff.engine.api.ComparisonEngine
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.api.EquivalenceRule
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.registry.EngineDefaults
import io.github.agadek.smartdiff.engine.registry.EngineRegistry
import javax.swing.JList

/** Settings | Tools | SMART Diff (technical specification §11). */
class SmartDiffConfigurable : BoundConfigurable("SMART Diff") {

    override fun createPanel(): DialogPanel {
        val settings = SmartDiffSettings.getInstance()
        val defaults = EngineDefaults.getInstance()
        val engines = EngineRegistry.getInstance(ProjectManager.getInstance().defaultProject).engines()
        return panel {
            row {
                toggle("Show structural outline automatically")
                    .bindSelected(settings::showOutline)
                    .comment("When off, the outline starts hidden; the toolbar button in each diff still shows it.")
            }
            row {
                toggle("Show structural summary in the Changes tree")
                    .bindSelected(settings::showChangesSummary)
                    .comment("Each changed file in Local Changes and the Commit tool window shows a summary such as \"2 changed · 1 added\".")
            }
            row {
                toggle("Show declarations in the Changes tree")
                    .bindSelected(settings::showChangesDeclarations)
                    .comment("Each summarized file can be expanded to show its changed declarations.")
            }
            row {
                toggle("Follow the caret in the Changes tree")
                    .bindSelected(settings::followChangesTreeCaret)
                    .comment("Select the changed declaration under the caret in the editor or a diff; moving the caret never opens a diff or changes the commit.")
            }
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
            buttonsGroup("Formatting-only changes:") {
                row { radioButton("Collapsed in a group", false) }
                row { radioButton("Inline", true) }
            }.bind(settings::formattingOnlyInline)
            lateinit var markCommentOnly: Cell<JBCheckBox>
            row {
                markCommentOnly = toggle("Mark comment-only changes")
                    .bindSelected(settings::markCommentOnly)
                    .comment("Label changed declarations whose only difference is in comments as comment-only in the outline, so the filter can hide them.")
            }
            lateinit var markRewriteOnly: Cell<JBCheckBox>
            row {
                markRewriteOnly = toggle("Mark rewrite-only changes")
                    .bindSelected(settings::markRewriteOnly)
                    .comment("Label changed declarations whose only differences are rewrites the rules below name as rewrite-only in the outline, so the filter can hide them. A rule claims only the rewrite it names.")
            }
            // declarations/08 R3, settings/01 R22: one checkbox per rule, grouped by language, all on by default.
            indent {
                for ((language, rules) in EquivalenceRule.entries.groupBy { it.language }) {
                    row { label(language) }.enabledIf(markRewriteOnly.selected)
                    indent {
                        for (rule in rules) {
                            row {
                                toggle(rule.displayName, SettingHelp.equivalenceRule(rule)).bindSelected(
                                    { rule.name !in settings.disabledEquivalenceRules },
                                    { on ->
                                        settings.disabledEquivalenceRules =
                                            if (on) settings.disabledEquivalenceRules - rule.name else settings.disabledEquivalenceRules + rule.name
                                    },
                                ).enabledIf(markRewriteOnly.selected)
                            }
                        }
                    }
                }
            }
            lateinit var markMovedCode: Cell<JBCheckBox>
            row {
                markMovedCode = toggle("Mark moved code in the editors")
                    .bindSelected(settings::markMovedCode)
                    .comment("Mark each moved declaration in the gutter and on the scrollbar of both editors while the outline shows the result.")
            }
            row {
                // settings/01 R23, declarations/10 R1
                toggle("Highlight changed tokens in the SMART Diff viewer")
                    .bindSelected(settings::highlightChangedTokens)
                    .comment("Inside changed declarations, highlight only the tokens that changed, so reformatted code is not highlighted.")
            }
            buttonsGroup("Outline view:") {
                row { radioButton("Container tree", OutlineView.CONTAINER_TREE) }
                row { radioButton("Refactorings", OutlineView.REFACTORINGS) }
            }.bind(settings::outlineView)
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
            // settings/01 R29 to R35.
            group("Interface") {
                row {
                    toggle("Compact outline header")
                        .bindSelected(settings::compactOutlineHeader)
                        .comment("Show the outline's summary on its own line, and keep Refresh, Settings, Minimise and Hide in one menu.")
                }
                row {
                    toggle("Quieter outline rows")
                        .bindSelected(settings::quieterOutlineRows)
                        .comment("Show a relationship's evidence in the row's tooltip, leave out high confidence, and shorten rows that are too long for the outline.")
                }
                lateinit var reviewNavigation: Cell<JBCheckBox>
                row {
                    reviewNavigation = toggle("Review navigation in the outline")
                        .bindSelected(settings::reviewNavigation)
                        .comment("Step through the changes with \"Mark Reviewed and Go to Next Unreviewed\", \"Next Change\" and \"Previous Change\", with the progress and the shortcuts at the bottom of the outline.")
                }
                indent {
                    row {
                        toggle("Mention hidden unreviewed changes when all shown ones are reviewed")
                            .bindSelected(settings::mentionHiddenUnreviewed)
                    }.enabledIf(reviewNavigation.selected)
                    // settings/01 R37, outline/21 R1.
                    row {
                        toggle("Continue review navigation in the next file")
                            .bindSelected(settings::reviewAcrossFiles)
                    }.enabledIf(reviewNavigation.selected)
                }
                // settings/01 R48, outline/31 R1.
                row {
                    toggle("Single-key review shortcuts in the outline")
                        .bindSelected(settings::singleKeyReview)
                        .comment("While the outline has the focus, Shift+Space, J, K, L, C, N and E run the review actions; ? lists them.")
                }
                row {
                    toggle("Find in the outline")
                        .bindSelected(settings::findInOutline)
                        .comment("The Find shortcut in the outline opens a field that keeps only the rows whose text matches.")
                }
                row {
                    toggle("Show label legend and first-run hint")
                        .bindSelected(settings::labelLegend)
                        .comment("A help button in the outline explains each label, and a notice points to it once.")
                }
                // settings/01 R40, outline/23 R1.
                row {
                    toggle("List behaviour changes first")
                        .bindSelected(settings::riskiestChangesFirst)
                        .comment("Inside each class or other container, the outline lists behaviour changes (changed, signature changed, added, removed, rename candidate) before moved, formatting-only, rewrite-only and comment-only ones.")
                }
                // settings/01 R41, outline/24 R1.
                row {
                    toggle("Show change labels in the code")
                        .bindSelected(settings::labelsInCode)
                        .comment("A declaration that was moved, reformatted, renamed or extracted shows the outline's label, such as moved or formatting-only, at the end of its header line in the diff.")
                }
                // settings/01 R42, outline/25 R1.
                row {
                    toggle("Fold quiet declarations in the code")
                        .bindSelected(settings::foldQuietDeclarations)
                        .comment("A declaration that was only moved, reformatted, renamed or changed in comments is folded below its header line in a new diff window. The outline's filter menu switches it per window.")
                }
                // settings/01 R43, outline/26 R1.
                row {
                    toggle("Show review buttons on changes")
                        .bindSelected(settings::showReviewButtons)
                        .comment("While the pointer is over a change in the outline, buttons mark it as reviewed or flag it to review later.")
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
                // settings/01 R45, changes-tree/12 R18.
                row {
                    toggle("Mark refactoring-only commits in the Git log")
                        .bindSelected(settings::markRefactoringOnlyCommits)
                        .comment("The commit details of a commit whose every change is a move, a rename, a formatting, comment or rewrite-only change start with a \"Refactoring only\" row.")
                }
                row {
                    // settings/01 R33: "Mark moved code in the editors" stays the switch for every gutter marker.
                    toggle("Group relationship markers in the editor gutter")
                        .bindSelected(settings::groupRelationshipMarkers)
                        .comment("One gutter icon shows how many relationships a declaration has and lists them, while \"Mark moved code in the editors\" is on.")
                }.enabledIf(markMovedCode.selected)
                // settings/01 R38, relationships/09 R1.
                row {
                    toggle("Link code moved or extracted to another file")
                        .bindSelected(settings::linkCrossFileMoves)
                        .comment("A declaration moved to another file of a commit, pull request or change list, or a method extracted into one, says where its code went or came from, with \"Go to\" and \"Compare with Original\" actions.")
                }
                // settings/01 R39, outline/22 R1.
                row {
                    toggle("Show old and new signature")
                        .bindSelected(settings::showOldSignature)
                        .comment("A changed signature shows what changed, such as applyDiscount(Order, double → BigDecimal), in the outline, the Changes tree and copied summaries.")
                }
                // settings/01 R47, outline/30 R1.
                row {
                    toggle("Show changes inside quiet declarations")
                        .bindSelected(settings::showChangesInside)
                        .comment("A class that was only reformatted, moved or renamed but holds changed, added or removed members says so, such as formatting-only, 7 changes inside, in the outline and the trees.")
                }
            }
            group("Default Comparison Engine") {
                val languages = languagesWithEngines(engines)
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
    }

    /**
     * A checkbox followed by its help icon, whose tooltip says what the setting does on and off (settings/02 R1, R2).
     * Both carry the help as [SettingHelp.KEY] (settings/02 R8). A setting with a picture gets an icon whose popup adds
     * it (settings/03 R1, R2).
     */
    private fun Row.toggle(text: String, help: ToggleHelp = SettingHelp.of(text)): Cell<JBCheckBox> {
        val box = checkBox(text).gap(RightGap.SMALL).applyToComponent { putClientProperty(SettingHelp.KEY, help) }
        if (text in SettingExamples.TEXTS) cell(SettingHelpIcon(help, text)) else contextHelp(help.description).applyToComponent { putClientProperty(SettingHelp.KEY, help) }
        return box
    }

    override fun apply() {
        super.apply()
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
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
        /** Each registered language that at least one engine supports, with those engines, sorted by display name. */
        fun languagesWithEngines(engines: List<ComparisonEngine>): List<Pair<Language, List<ComparisonEngine>>> =
            Language.getRegisteredLanguages()
                .filter { it != Language.ANY }
                .map { language -> language to engines.filter { it.supports(language.id) } }
                .filter { (_, candidates) -> candidates.isNotEmpty() }
                .sortedBy { (language, _) -> language.displayName.lowercase() }
    }
}
