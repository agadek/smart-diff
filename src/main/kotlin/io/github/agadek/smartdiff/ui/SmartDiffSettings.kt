package io.github.agadek.smartdiff.ui

import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.openapi.util.registry.Registry
import com.intellij.util.messages.Topic
import io.github.agadek.smartdiff.engine.api.ConfidencePolicy
import io.github.agadek.smartdiff.engine.api.EquivalenceRule
import io.github.agadek.smartdiff.engine.api.Limits
import io.github.agadek.smartdiff.engine.api.RelationshipKind

/**
 * Application-level settings under Settings | Tools | SMART Diff (technical specification §11). The default engine per
 * language is stored by the registry's `EngineDefaults`.
 */
@Service(Service.Level.APP)
@State(name = "SmartDiffSettings", storages = [Storage("smartdiff.xml")])
class SmartDiffSettings : PersistentStateComponent<SmartDiffSettings.SettingsState> {

    class SettingsState {
        /** Whether the outline toggle starts on in a new diff window. */
        var showOutline: Boolean = true

        /** Whether a visible outline starts minimised to its strip in a new diff window (outline/02 R14). */
        var outlineMinimised: Boolean = false

        /** Whether a diff narrower than about 1600 pixels starts with the outline minimised (outline/38 R1, settings/01 R52). */
        var minimiseOutlineWhenNarrow: Boolean = true

        /** Whether the Local Changes and Commit tree shows each file's structural summary. */
        var showChangesSummary: Boolean = true

        /** Whether the Local Changes and Commit tree shows each file's declaration rows (changes-tree/04 R23). */
        var localChangesDeclarations: Boolean = false

        /** Whether the review trees, the Git log's and the pull requests', show each file's declaration rows (changes-tree/07 R12). */
        var reviewTreeDeclarations: Boolean = true

        /** The former setting for both kinds of tree; read once, for review trees, where it was turned off (changes-tree/07 R23). */
        var showChangesDeclarations: Boolean = true

        /** Whether the Local Changes and Commit tree follows the caret in an editor (changes-tree/05 R4). */
        var followChangesTreeCaret: Boolean = false

        /** Show formatting-only changes inline instead of in a collapsed group per container. */
        var formattingOnlyInline: Boolean = false

        /** Label changed declarations whose only difference is in comments as comment-only in the outline (outline/11 R1). */
        var markCommentOnly: Boolean = false

        /** Label changed declarations whose only differences are rewrites an enabled equivalence rule names (declarations/08 R1). */
        var markRewriteOnly: Boolean = false

        /**
         * The [EquivalenceRule] names the user turned off, comma-separated; a rule added later is on by default
         * (declarations/08 R3).
         */
        var disabledEquivalenceRules: String = ""

        /** Show evidence in tooltips and shorten long outline rows (outline/17 R1, settings/01 R31). */
        var quieterOutlineRows: Boolean = true

        /** Offer the review navigation actions and the outline's status line (outline/16 R1, settings/01 R30). */
        var reviewNavigation: Boolean = true

        /** Go on into the next or previous file of the diff window at the end of a file (outline/21 R1, settings/01 R37). */
        var reviewAcrossFiles: Boolean = true

        /** Show what is left at the end of a review in place of the one-line message (outline/40 R1, settings/01 R53). */
        var endOfReviewPanel: Boolean = true
        /** Count the outline's changes in the diff toolbar (outline/46 R1, settings/01 R60). */
        var outlineCountInToolbar: Boolean = true

        /** Open a find field with the Find shortcut in the outline (outline/18 R1, settings/01 R32). */
        var findInOutline: Boolean = true

        /** Offer the label legend and point to it until it was opened (outline/20 R1, settings/01 R34). */
        var labelLegend: Boolean = true

        /** List rows with a behaviour change first inside each container (outline/23 R1, settings/01 R40). Off by default. */
        var riskiestChangesFirst: Boolean = false

        /** Show the quieter labels of declarations at their first lines in the diff editors (outline/24 R1, settings/01 R41). */
        var labelsInCode: Boolean = true

        /** Fold moved, reformatted and other quiet declarations in the diff editors of a new diff window (outline/25 R1, settings/01 R42). Off by default. */
        var foldQuietDeclarations: Boolean = false

        /**
         * Draw each change in the SMART Diff viewer in the color of its kind (outline/41 R1, settings/01 R54). The name is
         * that of outline/36's "Show quiet changes in grey", whose stored value it takes over.
         */
        var quietChangesInCode: Boolean = true

        /** How far a changed word's color is from its line's, in lightness points (outline/41 R2, settings/01 R55). */
        var wordHighlightContrast: Int = DEFAULT_WORD_HIGHLIGHT_CONTRAST
        /** Draw reviewed declarations faded in the diff editors (outline/37 R1, settings/01 R51). */
        var fadeReviewedCode: Boolean = true

        /** Mark outline rows with review threads in a pull or merge request diff (outline/28 R1, settings/01 R44). */
        var reviewCommentMarks: Boolean = true

        /** Show a `Refactoring only` row in the Git log's commit details (changes-tree/12 R18, settings/01 R45). */
        var markRefactoringOnlyCommits: Boolean = true

        /** Tick "Viewed" in a pull or merge request once a file is fully reviewed (changes-tree/15 R6, settings/01 R63). */
        var tickViewedFiles: Boolean = false

        /** Whether the offer to tick "Viewed" was answered; not on the settings page (changes-tree/15 R5). */
        var tickViewedFilesAnswered: Boolean = false

        /** Whether the label legend was opened once, or its earlier notice closed; not on the settings page (outline/20 R10). */
        var labelLegendHintShown: Boolean = false

        /** Whether the reviewer has used an outline once; not on the settings page (outline/38 R9). */
        var outlineUsed: Boolean = false

        /**
         * The diff places, comma-separated, where the notice about the SMART Diff viewer is done: dismissed, or the viewer
         * shown there; not on the settings page (outline/48 R4, R5).
         */
        var smartDiffViewerNoticeDone: String = ""

        /**
         * How many diffs with an outline were opened while the first-run tips were in order (outline/56 R1); not on the
         * settings page. The default, [FirstRunTips.SETTLED], is what a stored state from before the tips had an order
         * loads as, and counts as done; the counts 0 to [FirstRunTips.DONE] differ from it, so they are always saved.
         */
        var firstRunDiffs: Int = FirstRunTips.SETTLED

        /** Leave reviewed changes out of the outline (outline/12 R12). Off by default. */
        var hideReviewed: Boolean = false

        /** Show only changes flagged for later (outline/26 R24). Off by default. */
        var onlyReviewLater: Boolean = false

        /** Show only changes whose text changed since they were reviewed (outline/39 R5). Off by default. */
        var onlyChangedSinceReview: Boolean = false

        /** Show the review buttons on the change row under the pointer (outline/26 R1, settings/01 R43). */
        var showReviewButtons: Boolean = true

        /** Run the review actions with single keys while the outline has the focus (outline/31 R1, settings/01 R48). */
        var singleKeyReview: Boolean = true

        /** Show the review keys and shortcuts in the outline's status line (outline/35 R1, settings/01 R49). */
        var showKeyHints: Boolean = true
        /** Mark moved declarations in both editors while the outline shows a result (outline/13 R1). */
        var markMovedCode: Boolean = true

        /** Scroll the other editor to a moved declaration's other end when the caret enters it (outline/42 R1, settings/01 R57). */
        var followMovedCode: Boolean = true

        /** Show one gutter marker for all relationships of a declaration (outline/19 R1, settings/01 R33). */
        var groupRelationshipMarkers: Boolean = true

        /** Link declarations moved to another file of the change set (relationships/09 R1, settings/01 R38). */
        var linkCrossFileMoves: Boolean = true

        /** Show what changed in a changed signature, such as `applyDiscount(Order, double → BigDecimal)` (outline/22 R1, settings/01 R39). */
        var showOldSignature: Boolean = true

        /** Count the behaviour changes inside a declaration whose own labels are quiet (outline/30 R1, settings/01 R47). */
        var showChangesInside: Boolean = true

        /** Start the SMART Diff viewer's side titles with "Before" and "After" (outline/47 R1, settings/01 R61). */
        var sideTitleTags: Boolean = true

        /** Highlight the changed runs inside changed lines in the SMART Diff viewer (declarations/10 R1). */
        var highlightChangedTokens: Boolean = true

        /** Show the SMART Diff viewer's apply and revert arrows only on the change under the pointer or the caret (outline/44 R1, settings/01 R58). */
        var arrowsWherePointing: Boolean = true

        /** List merge rows grouped by side instead of as the base's container tree. */
        var mergeGroupedBySide: Boolean = true

        /** Hide rows changed on both sides from the merge container tree. */
        var mergeHideBothSides: Boolean = false

        /** The [ChangeType] names hidden from the outline and the Changes tree, comma-separated (changes-tree/04 R19). */
        var hiddenChangeTypes: String = ""

        /** The [ChangeType] names hidden from the merge outline only, comma-separated; empty by default (merge/08 R1). */
        var mergeHiddenChangeTypes: String = ""

        /** The [OutlineView] name the outline starts in (relationships/06 R2); `CONTAINER_TREE` by default. */
        var outlineView: String = OutlineView.CONTAINER_TREE.name

        /** The [OutlinePosition] name: where the outline sits next to the code (outline/65 R1); `RIGHT` by default. */
        var outlinePosition: String = OutlinePosition.RIGHT.name

        /** The [RelationshipKind] names hidden from the refactorings view, comma-separated (relationships/06 R14). */
        var hiddenRelationshipKinds: String = ""

        /**
         * The Changes tree's former separate filter. It is read only to move a stored value into [hiddenChangeTypes]
         * when the outline's filter is empty, and is then cleared (changes-tree/04 R21).
         */
        var hiddenChangesTreeChangeTypes: String = ""
        /** Analyze languages without a dedicated provider through the IDE's structure view (languages/06 R10). */
        var useStructureViewFallback: Boolean = true

        /** Compare two-sided diffs of files no engine supports by lines, showing moved blocks (engines/04 R1, R21). */
        var compareLinesWithoutEngine: Boolean = true

        /** Compare files the IDE has no language support for with Tree-sitter (engines/05 R1, R31). */
        var treeSitterLanguages: Boolean = true

        /** Detect code moved inside and between declarations in the outline (relationships/08 R1, settings/01 R24). */
        var detectCodeMoves: Boolean = true

        /** Mark generated, vendored, minified and lock files in the trees and the outline (changes-tree/08, settings/01 R27). */
        var markGeneratedFiles: Boolean = true

        /** Compare and summarize generated files in the Changes tree all the same (changes-tree/08 R14, settings/01 R28). */
        var summarizeGeneratedFiles: Boolean = false
        var maxChars: Int = Limits.DEFAULT.maxChars
        var maxDeclarations: Int = Limits.DEFAULT.maxDeclarations
        var timeoutMillis: Long = Limits.DEFAULT.timeoutMillis
    }

    @Volatile
    private var current = SettingsState()

    /** Moves when a setting that changes what a summary contains changes; display toggles and filters do not move it. */
    @Volatile
    var analysisRevision: Long = 0
        private set

    /**
     * Moves when a setting the Changes tree shows or analyzes changes, so the settings listener can rebuild the tree
     * only when something other than following or another display-only setting changed (settings/01 R14).
     */
    @Volatile
    var treeRevision: Long = 0
        private set

    /** The last malformed registry value that was logged, so one bad value logs one warning (R30). */
    @Volatile
    private var warnedConfidence: String? = null

    override fun getState(): SettingsState = current

    override fun loadState(state: SettingsState) {
        current = migrated(state)
    }

    /** A new installation, with nothing stored, starts the first-run tips from the first diff (outline/56 R1). */
    override fun noStateLoaded() {
        // Tests start with nothing stored too; they keep the settled behaviour unless they ask for the first run.
        if (com.intellij.openapi.application.ApplicationManager.getApplication()?.isUnitTestMode == true) return
        update { firstRunDiffs = 0 }
    }

    var showOutline: Boolean
        get() = current.showOutline
        set(value) = update { showOutline = value }

    /** Whether the next visible outline starts as its strip; the panel remembers the last choice (outline/02 R14). */
    var outlineMinimised: Boolean
        get() = current.outlineMinimised
        set(value) = update { outlineMinimised = value }

    /** Whether a narrow diff starts with the outline minimised (outline/38 R1). Read when a diff opens: no new comparison. */
    var minimiseOutlineWhenNarrow: Boolean
        get() = current.minimiseOutlineWhenNarrow
        set(value) = update { minimiseOutlineWhenNarrow = value }

    var showChangesSummary: Boolean
        get() = current.showChangesSummary
        set(value) = update { showChangesSummary = value }

    /** Whether the Changes tree shows its declaration rows under each summarized file; the tree's "Declarations" toggle. */
    var showChangesDeclarations: Boolean
        get() = current.localChangesDeclarations
        set(value) = update { localChangesDeclarations = value }

    /** Whether the review trees show their declaration rows under each summarized file (changes-tree/07 R12). */
    var showReviewTreeDeclarations: Boolean
        get() = current.reviewTreeDeclarations
        set(value) = update { reviewTreeDeclarations = value }

    /** Whether the Changes tree selects the declaration under the editor caret (changes-tree/05 R4). Display-only. */
    var followChangesTreeCaret: Boolean
        get() = current.followChangesTreeCaret
        set(value) = update { followChangesTreeCaret = value }

    var formattingOnlyInline: Boolean
        get() = current.formattingOnlyInline
        set(value) = update { formattingOnlyInline = value }

    /** Whether the outline labels comment-only changes (outline/11 R1, R2). Display-only: no new comparison (R12). */
    var markCommentOnly: Boolean
        get() = current.markCommentOnly
        set(value) = update { markCommentOnly = value }

    /** Whether the outline labels rewrite-only changes (declarations/08 R1, R2). Display-only: no new comparison (R17). */
    var markRewriteOnly: Boolean
        get() = current.markRewriteOnly
        set(value) = update { markRewriteOnly = value }

    /** The names of the equivalence rules the user turned off (declarations/08 R3). Display-only (R17). */
    var disabledEquivalenceRules: Set<String>
        get() = current.disabledEquivalenceRules.split(',').map { it.trim() }.filterTo(LinkedHashSet()) { it.isNotEmpty() }
        set(value) = update { disabledEquivalenceRules = value.map { it.trim() }.filter { it.isNotEmpty() }.sorted().joinToString(",") }

    /** The equivalence rules that are on, whether or not "Mark rewrite-only changes" is (declarations/08 R3). */
    val enabledEquivalenceRules: Set<EquivalenceRule>
        get() = disabledEquivalenceRules.let { disabled -> EquivalenceRule.entries.filterTo(LinkedHashSet()) { it.name !in disabled } }

    /**
     * The rules the outline marks rewrite-only changes with: the enabled rules while "Mark rewrite-only changes" is on,
     * none while it is off (declarations/08 R1, R4, R7).
     */
    val rewriteOnlyRules: Set<EquivalenceRule>
        get() = if (markRewriteOnly) enabledEquivalenceRules else emptySet()

    /**
     * Whether the outline's rows carry less text (outline/17 R1). Display-only: applying it rebuilds open outlines from
     * the kept result without comparing again (R13).
     */
    var quieterOutlineRows: Boolean
        get() = current.quieterOutlineRows
        set(value) = update { quieterOutlineRows = value }

    /**
     * Whether the review navigation actions and the outline's status line are there (outline/16 R1). Display-only:
     * applying it updates open outlines without rebuilding their rows or comparing again (R15).
     */
    var reviewNavigation: Boolean
        get() = current.reviewNavigation
        set(value) = update { reviewNavigation = value }

    /**
     * Whether the SMART Diff viewer's toolbar counts the outline's changes (outline/46 R1). Display-only.
     */
    var outlineCountInToolbar: Boolean
        get() = current.outlineCountInToolbar
        set(value) = update { outlineCountInToolbar = value }

    var reviewAcrossFiles: Boolean
        get() = current.reviewAcrossFiles
        set(value) = update { reviewAcrossFiles = value }

    var endOfReviewPanel: Boolean
        get() = current.endOfReviewPanel
        set(value) = update { endOfReviewPanel = value }

    /**
     * Whether the Find shortcut opens a find field in the outline (outline/18 R1). Display-only: applying it updates open
     * outlines without comparing again (R15).
     */
    var findInOutline: Boolean
        get() = current.findInOutline
        set(value) = update { findInOutline = value }

    /**
     * Whether the outline offers the label legend and points to it until it was opened (outline/20 R1). Display-only: applying it updates
     * open outlines without comparing again (R12).
     */
    var labelLegend: Boolean
        get() = current.labelLegend
        set(value) = update { labelLegend = value }

    /** Whether the label legend was opened in this IDE installation, so nothing points to it any more (outline/20 R10). */
    var labelLegendHintShown: Boolean
        get() = current.labelLegendHintShown
        set(value) = update { labelLegendHintShown = value }

    /** Whether the reviewer has used an outline once, after which narrow diffs minimise it (outline/38 R9). */
    var outlineUsed: Boolean
        get() = current.outlineUsed
        set(value) = update { outlineUsed = value }

    /** The diff places where the notice about the SMART Diff viewer no longer shows (outline/48 R4, R5). */
    var smartDiffViewerNoticeDone: Set<String>
        get() = current.smartDiffViewerNoticeDone.split(',').map { it.trim() }.filterTo(LinkedHashSet()) { it.isNotEmpty() }
        set(value) = update { smartDiffViewerNoticeDone = value.filter { it.isNotBlank() && ',' !in it }.joinToString(",") }

    /** How many diffs with an outline were opened while the first-run tips were in order (outline/56 R1). */
    var firstRunDiffs: Int
        get() = current.firstRunDiffs
        set(value) = update { firstRunDiffs = value }

    /**
     * Shows the first-run tips and offers again (outline/56 R8): the label legend's dot, the notice about the SMART Diff
     * viewer in every place and the offer to tick Viewed. The order of the tips ends, so every tip shows at once.
     */
    fun resetTips() = update {
        labelLegendHintShown = false
        smartDiffViewerNoticeDone = ""
        tickViewedFilesAnswered = false
        firstRunDiffs = FirstRunTips.DONE
    }

    /** Whether the outline leaves reviewed changes out; a display setting for outline/10 R5 (outline/12 R12). */
    var hideReviewed: Boolean
        get() = current.hideReviewed
        set(value) = update { hideReviewed = value }

    /** Whether the outline shows only changes flagged for later; a display setting (outline/26 R24). */
    var onlyReviewLater: Boolean
        get() = current.onlyReviewLater
        set(value) = update {
            onlyReviewLater = value
            if (value) onlyChangedSinceReview = false
        }

    /** Whether the outline shows only changes that changed since they were reviewed; a display setting (outline/39 R5). */
    var onlyChangedSinceReview: Boolean
        get() = current.onlyChangedSinceReview
        set(value) = update {
            onlyChangedSinceReview = value
            if (value) onlyReviewLater = false
        }

    /**
     * Which changes the outline shows by their review state: one choice, kept in the two stored values above, of which
     * at most one is true (outline/52 R5, R6).
     */
    var showOnly: ShowOnly
        get() = when {
            current.onlyReviewLater -> ShowOnly.REVIEW_LATER
            current.onlyChangedSinceReview -> ShowOnly.CHANGED_SINCE_REVIEW
            else -> ShowOnly.ALL
        }
        set(value) = update {
            onlyReviewLater = value == ShowOnly.REVIEW_LATER
            onlyChangedSinceReview = value == ShowOnly.CHANGED_SINCE_REVIEW
        }

    /** Turns off every stored filter of the outline at once (outline/52 R3). */
    fun clearFilter() = update {
        hiddenChangeTypes = ""
        hiddenRelationshipKinds = ""
        hideReviewed = false
        onlyReviewLater = false
        onlyChangedSinceReview = false
    }

    /** Whether outline rows show the review buttons under the pointer; a display setting (outline/26 R1, R15). */
    var showReviewButtons: Boolean
        get() = current.showReviewButtons
        set(value) = update { showReviewButtons = value }

    /** Whether single keys run the review actions in the outline's tree; a display setting (outline/31 R1, R10). */
    var singleKeyReview: Boolean
        get() = current.singleKeyReview
        set(value) = update { singleKeyReview = value }

    /** Whether the outline's status line shows the review keys and shortcuts; a display setting (outline/35 R1, R7). */
    var showKeyHints: Boolean
        get() = current.showKeyHints
        set(value) = update { showKeyHints = value }
    /** Whether the editors show moved-code markers (outline/13 R1). Display-only: no new comparison (R12). */
    var markMovedCode: Boolean
        get() = current.markMovedCode
        set(value) = update { markMovedCode = value }

    /** Whether the caret entering moved code scrolls the other editor to its other end (outline/42 R1). Display-only. */
    var followMovedCode: Boolean
        get() = current.followMovedCode
        set(value) = update { followMovedCode = value }

    /** Whether a declaration's relationships share one gutter marker (outline/19 R1). Display-only: no new comparison (R14). */
    var groupRelationshipMarkers: Boolean
        get() = current.groupRelationshipMarkers
        set(value) = update { groupRelationshipMarkers = value }

    /** Whether the outline lists behavior changes first (outline/23 R1). Display-only: no new comparison (R12). */
    var riskiestChangesFirst: Boolean
        get() = current.riskiestChangesFirst
        set(value) = update { riskiestChangesFirst = value }

    /** Whether declarations show their quieter labels in the editors (outline/24 R1). Display-only: no new comparison (R14). */
    var labelsInCode: Boolean
        get() = current.labelsInCode
        set(value) = update { labelsInCode = value }

    /** The starting value of a diff window's "Fold Minor Declarations in Editors" (outline/25 R1, R3). Display-only: no new comparison (R4). */
    var foldQuietDeclarations: Boolean
        get() = current.foldQuietDeclarations
        set(value) = update { foldQuietDeclarations = value }

    /** Whether the SMART Diff viewer colors changes by kind (outline/41 R1). Display-only: no new comparison (R23). */
    var colorChangesByKind: Boolean
        get() = current.quietChangesInCode
        set(value) = update { quietChangesInCode = value }

    /**
     * The word highlight contrast, 0 to 40 lightness points; a stored value out of range is read as its nearest bound
     * (outline/41 R2). Display-only: no new comparison (R23).
     */
    var wordHighlightContrast: Int
        get() = current.wordHighlightContrast.coerceIn(0, WordColor.MAX_CONTRAST)
        set(value) = update { wordHighlightContrast = value.coerceIn(0, WordColor.MAX_CONTRAST) }
    /** Whether reviewed declarations are faded in the diff editors (outline/37 R1). Display-only: no new comparison (R8). */
    var fadeReviewedCode: Boolean
        get() = current.fadeReviewedCode
        set(value) = update { fadeReviewedCode = value }

    /** Whether rows with review threads get a comment mark in a review diff (outline/28 R1). Display-only: no new comparison (R18). */
    var reviewCommentMarks: Boolean
        get() = current.reviewCommentMarks
        set(value) = update { reviewCommentMarks = value }

    /**
     * Whether the Git log's commit details mark a refactoring-only commit (changes-tree/12 R18). It rebuilds the review
     * trees from the kept summaries, without comparing again.
     */
    var markRefactoringOnlyCommits: Boolean
        get() = current.markRefactoringOnlyCommits
        set(value) = update { markRefactoringOnlyCommits = value }

    /**
     * Whether a fully reviewed file of a pull or merge request is ticked "Viewed" there (changes-tree/15 R6). Changing it
     * answers the offer too.
     */
    var tickViewedFiles: Boolean
        get() = current.tickViewedFiles
        set(value) = update {
            if (value != tickViewedFiles) tickViewedFilesAnswered = true
            tickViewedFiles = value
        }

    /** Whether the offer of [tickViewedFiles] was answered, so it is not made again (changes-tree/15 R5). */
    var tickViewedFilesAnswered: Boolean
        get() = current.tickViewedFilesAnswered
        set(value) = update { tickViewedFilesAnswered = value }

    /** Whether declarations moved to another file are linked (relationships/09 R1). Display-only: no new comparison (R25). */
    var linkCrossFileMoves: Boolean
        get() = current.linkCrossFileMoves
        set(value) = update { linkCrossFileMoves = value }

    /** Whether a changed signature's row shows the old parameters too (outline/22 R1). Display-only: no new comparison (R9). */
    var showOldSignature: Boolean
        get() = current.showOldSignature
        set(value) = update { showOldSignature = value }

    /** Whether a quiet declaration's row counts the changes inside it (outline/30 R1). Display-only: no new comparison (R7). */
    var showChangesInside: Boolean
        get() = current.showChangesInside
        set(value) = update { showChangesInside = value }

    /** Whether the SMART Diff viewer's side titles start with "Before" and "After" (outline/47 R1). Display-only. */
    var sideTitleTags: Boolean
        get() = current.sideTitleTags
        set(value) = update { sideTitleTags = value }

    /**
     * Whether the SMART Diff viewer highlights changed runs in place of the native word highlights (declarations/10 R1).
     * Display-only: applying it rebuilds open outlines from the kept result without comparing again (R18).
     */
    var highlightChangedTokens: Boolean
        get() = current.highlightChangedTokens
        set(value) = update { highlightChangedTokens = value }

    /** Whether the SMART Diff viewer shows its apply arrows only where the reviewer points (outline/44 R1). Display-only. */
    var arrowsWherePointing: Boolean
        get() = current.arrowsWherePointing
        set(value) = update { arrowsWherePointing = value }

    var mergeGroupedBySide: Boolean
        get() = current.mergeGroupedBySide
        set(value) = update { mergeGroupedBySide = value }

    var mergeHideBothSides: Boolean
        get() = current.mergeHideBothSides
        set(value) = update { mergeHideBothSides = value }

    /** The change types hidden from every outline; a stored name that is no longer a type is ignored. */
    var hiddenChangeTypes: Set<ChangeType>
        get() = parseNames<ChangeType>(current.hiddenChangeTypes)
        set(value) = update { hiddenChangeTypes = joinNames(value) }

    /** The change types hidden from the merge outline, apart from the shared filter (merge/08 R1, R2). */
    var mergeHiddenChangeTypes: Set<ChangeType>
        get() = parseNames<ChangeType>(current.mergeHiddenChangeTypes)
        set(value) = update { mergeHiddenChangeTypes = joinNames(value) }

    /** Turns off the merge outline's filter: its types and the "Changed on both sides" entry (merge/08 R4). */
    fun clearMergeFilter() = update {
        mergeHiddenChangeTypes = ""
        mergeHideBothSides = false
    }

    /** The outline's view, the container tree or the refactorings view (relationships/06 R1, R2). */
    var outlineView: OutlineView
        get() = OutlineView.entries.firstOrNull { it.name == current.outlineView } ?: OutlineView.CONTAINER_TREE
        set(value) = update { outlineView = value.name }

    /** Where the outline sits next to the code, read when a diff is built (outline/65 R1, R5). No new comparison. */
    var outlinePosition: OutlinePosition
        get() = OutlinePosition.entries.firstOrNull { it.name == current.outlinePosition } ?: OutlinePosition.RIGHT
        set(value) = update { outlinePosition = value.name }

    /** The relationship kinds hidden from the refactorings view; a stored name that is no longer a kind is ignored. */
    var hiddenRelationshipKinds: Set<RelationshipKind>
        get() = parseNames<RelationshipKind>(current.hiddenRelationshipKinds)
        set(value) = update { hiddenRelationshipKinds = joinNames(value) }

    /** Analyze languages without a dedicated provider through the IDE's structure view (languages/06 R10). */
    var useStructureViewFallback: Boolean
        get() = current.useStructureViewFallback
        set(value) = update { useStructureViewFallback = value }

    /** Compare two-sided diffs of files no engine supports by lines, showing moved blocks (engines/04 R1, R21). */
    var compareLinesWithoutEngine: Boolean
        get() = current.compareLinesWithoutEngine
        set(value) = update { compareLinesWithoutEngine = value }

    /** Compare files the IDE has no language support for with Tree-sitter (engines/05 R1, R31). */
    var treeSitterLanguages: Boolean
        get() = current.treeSitterLanguages
        set(value) = update { treeSitterLanguages = value }

    /** Detect code moved inside and between declarations in the outline (relationships/08 R1, settings/01 R24). */
    var detectCodeMoves: Boolean
        get() = current.detectCodeMoves
        set(value) = update { detectCodeMoves = value }

    /** Whether generated files show `generated` in the trees and the outline (changes-tree/08, settings/01 R27). */
    var markGeneratedFiles: Boolean
        get() = current.markGeneratedFiles
        set(value) = update { markGeneratedFiles = value }

    /** Whether the trees still compare and summarize generated files (changes-tree/08 R14, settings/01 R28). */
    var summarizeGeneratedFiles: Boolean
        get() = current.summarizeGeneratedFiles
        set(value) = update { summarizeGeneratedFiles = value }

    /** The limits passed to engines; a stored value that is out of range falls back to its default. */
    var limits: Limits
        get() = Limits(
            maxChars = current.maxChars.takeIf { it > 0 } ?: Limits.DEFAULT.maxChars,
            maxDeclarations = current.maxDeclarations.takeIf { it > 0 } ?: Limits.DEFAULT.maxDeclarations,
            timeoutMillis = current.timeoutMillis.takeIf { it > 0 } ?: Limits.DEFAULT.timeoutMillis,
        )
        set(value) = update {
            maxChars = value.maxChars
            maxDeclarations = value.maxDeclarations
            timeoutMillis = value.timeoutMillis
        }

    /**
     * The [ConfidencePolicy] passed to engines beside [limits], from the `smartdiff.relationships.confidence` registry key
     * (relationships/02 R14, R15). An empty value leaves the default; a malformed one logs a single warning and leaves
     * the default too (R30).
     */
    val confidence: ConfidencePolicy
        get() {
            val raw = registryConfidence()
            val policy = ConfidencePolicy.parse(raw)
            if (policy == null && !raw.isNullOrBlank() && raw != warnedConfidence) {
                warnedConfidence = raw
                thisLogger().warn("Ignoring malformed $CONFIDENCE_KEY '$raw', expected high,medium such as 0.82,0.7; using the default")
            }
            return policy ?: ConfidencePolicy.DEFAULT
        }

    private fun registryConfidence(): String? = try {
        Registry.get(CONFIDENCE_KEY).asString()
    } catch (e: Exception) {
        null
    }

    /**
     * Moves the Changes tree's former separate filter into the shared one: the outline's stored filter wins, and the
     * tree's is used only when the outline's is empty (changes-tree/04 R21). "Show Only Review Later" and "Show Only
     * Changed Since Review", which could both be on, now exclude each other, so both together show every change again
     * (outline/52 R6). Declarations turned off when one setting served both kinds of tree stay off in the review trees
     * (changes-tree/07 R23).
     */
    private fun migrated(state: SettingsState): SettingsState {
        if (!state.showChangesDeclarations) {
            state.reviewTreeDeclarations = false
            state.showChangesDeclarations = true
        }
        if (state.onlyReviewLater && state.onlyChangedSinceReview) {
            state.onlyReviewLater = false
            state.onlyChangedSinceReview = false
        }
        val legacy = state.hiddenChangesTreeChangeTypes
        if (legacy.isBlank()) return state
        if (state.hiddenChangeTypes.isBlank()) state.hiddenChangeTypes = legacy
        state.hiddenChangesTreeChangeTypes = ""
        return state
    }

    /** The entries of [E] named in [stored], comma-separated, in stored order; an unknown name is ignored. */
    private inline fun <reified E : Enum<E>> parseNames(stored: String): Set<E> =
        stored.split(',').mapNotNullTo(LinkedHashSet()) { name -> enumValues<E>().firstOrNull { it.name == name.trim() } }

    /** The names of [values], comma-separated, in declaration order. */
    private inline fun <reified E : Enum<E>> joinNames(values: Set<E>): String =
        enumValues<E>().filter { it in values }.joinToString(",") { it.name }

    /** Replaces the state rather than changing it, so a reader on another thread sees either the old or the new values. */
    private fun update(change: SettingsState.() -> Unit) {
        val old = current
        val next = SettingsState().also {
            it.showOutline = old.showOutline
            it.outlineMinimised = old.outlineMinimised
            it.minimiseOutlineWhenNarrow = old.minimiseOutlineWhenNarrow
            it.showChangesSummary = old.showChangesSummary
            it.localChangesDeclarations = old.localChangesDeclarations
            it.reviewTreeDeclarations = old.reviewTreeDeclarations
            it.showChangesDeclarations = old.showChangesDeclarations
            it.followChangesTreeCaret = old.followChangesTreeCaret
            it.formattingOnlyInline = old.formattingOnlyInline
            it.markCommentOnly = old.markCommentOnly
            it.markRewriteOnly = old.markRewriteOnly
            it.disabledEquivalenceRules = old.disabledEquivalenceRules
            it.quieterOutlineRows = old.quieterOutlineRows
            it.reviewNavigation = old.reviewNavigation
            it.reviewAcrossFiles = old.reviewAcrossFiles
            it.endOfReviewPanel = old.endOfReviewPanel
            it.outlineCountInToolbar = old.outlineCountInToolbar
            it.findInOutline = old.findInOutline
            it.labelLegend = old.labelLegend
            it.riskiestChangesFirst = old.riskiestChangesFirst
            it.labelsInCode = old.labelsInCode
            it.foldQuietDeclarations = old.foldQuietDeclarations
            it.quietChangesInCode = old.quietChangesInCode
            it.wordHighlightContrast = old.wordHighlightContrast
            it.fadeReviewedCode = old.fadeReviewedCode
            it.reviewCommentMarks = old.reviewCommentMarks
            it.markRefactoringOnlyCommits = old.markRefactoringOnlyCommits
            it.tickViewedFiles = old.tickViewedFiles
            it.tickViewedFilesAnswered = old.tickViewedFilesAnswered
            it.labelLegendHintShown = old.labelLegendHintShown
            it.outlineUsed = old.outlineUsed
            it.smartDiffViewerNoticeDone = old.smartDiffViewerNoticeDone
            it.firstRunDiffs = old.firstRunDiffs
            it.hideReviewed = old.hideReviewed
            it.onlyReviewLater = old.onlyReviewLater
            it.onlyChangedSinceReview = old.onlyChangedSinceReview
            it.showReviewButtons = old.showReviewButtons
            it.singleKeyReview = old.singleKeyReview
            it.showKeyHints = old.showKeyHints
            it.markMovedCode = old.markMovedCode
            it.followMovedCode = old.followMovedCode
            it.groupRelationshipMarkers = old.groupRelationshipMarkers
            it.linkCrossFileMoves = old.linkCrossFileMoves
            it.showOldSignature = old.showOldSignature
            it.showChangesInside = old.showChangesInside
            it.sideTitleTags = old.sideTitleTags
            it.highlightChangedTokens = old.highlightChangedTokens
            it.arrowsWherePointing = old.arrowsWherePointing
            it.mergeGroupedBySide = old.mergeGroupedBySide
            it.mergeHideBothSides = old.mergeHideBothSides
            it.hiddenChangeTypes = old.hiddenChangeTypes
            it.mergeHiddenChangeTypes = old.mergeHiddenChangeTypes
            it.hiddenChangesTreeChangeTypes = old.hiddenChangesTreeChangeTypes
            it.outlineView = old.outlineView
            it.outlinePosition = old.outlinePosition
            it.hiddenRelationshipKinds = old.hiddenRelationshipKinds
            it.useStructureViewFallback = old.useStructureViewFallback
            it.compareLinesWithoutEngine = old.compareLinesWithoutEngine
            it.treeSitterLanguages = old.treeSitterLanguages
            it.detectCodeMoves = old.detectCodeMoves
            it.markGeneratedFiles = old.markGeneratedFiles
            it.summarizeGeneratedFiles = old.summarizeGeneratedFiles
            it.maxChars = old.maxChars
            it.maxDeclarations = old.maxDeclarations
            it.timeoutMillis = old.timeoutMillis
            it.change()
        }
        current = next
        if (old.analysisSignature() != next.analysisSignature()) analysisRevision++
        if (old.treeSignature() != next.treeSignature()) treeRevision++
    }

    /** The settings that change what a summary contains; display toggles, filters and merge options do not. */
    private fun SettingsState.analysisSignature(): List<Any> =
        listOf(
            maxChars, maxDeclarations, timeoutMillis, formattingOnlyInline, useStructureViewFallback, treeSitterLanguages,
            markGeneratedFiles, summarizeGeneratedFiles,
        )

    /**
     * The settings the Changes tree shows or analyzes. Outline, merge and follow settings are display-only for this
     * tree, so changing them keeps the tree and its summaries as they are (settings/01 R14).
     */
    private fun SettingsState.treeSignature(): List<Any> =
        listOf(
            showChangesSummary, localChangesDeclarations, reviewTreeDeclarations, hiddenChangeTypes,
            formattingOnlyInline, maxChars, maxDeclarations, timeoutMillis, useStructureViewFallback, treeSitterLanguages,
            markGeneratedFiles, summarizeGeneratedFiles, hideReviewed, linkCrossFileMoves, showOldSignature,
            showChangesInside,
            // changes-tree/04 R24, R25: the rest of the shared filter; marking comment-only changes matters only while they are hidden.
            onlyReviewLater, onlyChangedSinceReview, markCommentOnly && ChangeType.COMMENT_ONLY.name in hiddenChangeTypes,
            // changes-tree/12 R7, R18: the review trees rebuild the refactoring-only row from the kept verdicts, which also
            // follow the rewrite-only option and its rules; rebuilding compares nothing again.
            markRefactoringOnlyCommits, markRewriteOnly, disabledEquivalenceRules,
        )

    /** Told after the settings page is applied, so views that show results outside a diff can update. */
    fun interface Listener {
        fun settingsChanged()
    }

    companion object {
        /** The default word highlight contrast, in lightness points (outline/41 R2). */
        const val DEFAULT_WORD_HIGHLIGHT_CONTRAST = 10

        /** The registry key that sets [confidence] in a running IDE; plugin.xml declares it with the default `0.82,0.7`. */
        const val CONFIDENCE_KEY = "smartdiff.relationships.confidence"

        @Topic.AppLevel
        val CHANGED: Topic<Listener> = Topic(Listener::class.java, Topic.BroadcastDirection.NONE)

        fun getInstance(): SmartDiffSettings = service()
    }
}
