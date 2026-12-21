package io.github.agadek.smartdiff.ui.review

import com.intellij.collaboration.ui.codereview.editor.CodeReviewCommentableEditorModel
import com.intellij.collaboration.ui.codereview.editor.CodeReviewEditorGutterControlsModel
import com.intellij.collaboration.ui.codereview.editor.CodeReviewEditorInlaysModel
import com.intellij.diff.util.LineRange
import com.intellij.ide.plugins.PluginManagerCore
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.extensions.PluginId
import io.github.agadek.smartdiff.engine.api.ApiGuard
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import javax.swing.Icon

/**
 * The only class that uses the collaboration tools' editor review model, which the bundled GitHub and GitLab plugins put
 * on each editor of a pull or merge request diff (outline/27 details §1, §2, outline/28 details §1, ADR 0017). Nothing of the GitHub or GitLab
 * plugins' own classes is used.
 *
 * Every call checks first that the GitHub or the GitLab plugin is installed and enabled, so without either the review
 * classes are never loaded, and then runs inside [ApiGuard.run] for [GuardedFeature.REVIEW_COMMENTS]: a missing or
 * changed class turns only the comment features off (R14). With the feature off every call answers "not a review editor".
 * The review classes are named only in [Models], which is loaded inside the guard.
 */
internal object ReviewCommentsAdapter {

    private val PLUGINS = listOf("org.jetbrains.plugins.github", "org.jetbrains.plugins.gitlab")

    /** Tests set it to stand for the plugins' presence; null asks the plugin manager. */
    @Volatile
    internal var pluginsEnabledForTests: Boolean? = null

    /** Whether the GitHub or the GitLab plugin is installed and enabled. */
    fun reviewPluginEnabled(): Boolean = pluginsEnabledForTests ?: PLUGINS.any { id ->
        val pluginId = PluginId.getId(id)
        PluginManagerCore.isPluginInstalled(pluginId) && !PluginManagerCore.isDisabled(pluginId)
    }

    /** Whether a review plugin has put its review model on [editor], which makes its diff a review diff. */
    fun isReviewEditor(editor: Editor): Boolean = guarded(false) { Models.has(editor) }

    /**
     * Whether the plugin accepts one new comment over all of [lines] of [editor]; only a plugin that offers comments on
     * a range of lines can, otherwise a range of more than one line is refused.
     */
    fun canComment(editor: Editor, lines: IntRange): Boolean = guarded(false) { Models.canComment(editor, lines) }

    /** Opens the plugin's new-comment editor over [lines] of [editor], or on its first line when the plugin takes one line only. */
    fun requestComment(editor: Editor, lines: IntRange) = guarded(Unit) { Models.request(editor, lines) }

    /**
     * The 0-based lines of [editor] with a review thread the plugin shows, or null when [editor] is not a review editor
     * (outline/28 R2, R6). A plugin that shows no gutter controls gives an empty set.
     */
    fun commentedLines(editor: Editor): Set<Int>? = guarded(null) { Models.commentedLines(editor) }

    /**
     * The inlays the plugin's editor model holds for [editor], one per thread it knows there, shown or hidden, plus its
     * drafts and new-comment editors; null when [editor] is not a review editor or its model has no inlays (outline/29
     * details §1). Each keeps the plugin's own inlay object, which only that plugin's [ReviewThreadSource] reads. It runs
     * under the source's own [feature], so a missing or changed inlay class turns off only that plugin's thread details
     * and leaves the comment marks of outline/28 (outline/29 R22).
     */
    fun inlays(editor: Editor, feature: GuardedFeature): List<ReviewInlay>? {
        if (!reviewPluginEnabled()) return null
        return ApiGuard.run(feature, fallback = { null }) { Models.inlays(editor) }
    }

    /** Shows the review threads on [line] of [editor] when they are hidden and hides them otherwise, as their gutter icon does (outline/28 R12). */
    fun toggleThreads(editor: Editor, line: Int) = guarded(Unit) { Models.toggle(editor, line) }

    /** The comment icon of the plugins' own review views, or null without them (outline/28 R2). */
    fun commentIcon(): Icon? = guarded(null) { Models.icon() }

    private fun <T> guarded(fallback: T, block: () -> T): T {
        if (!reviewPluginEnabled()) return fallback
        return ApiGuard.run(GuardedFeature.REVIEW_COMMENTS, fallback = { fallback }, block = block)
    }

    /** The calls that name the review classes. */
    private object Models {
        private fun model(editor: Editor): CodeReviewCommentableEditorModel? = editor.getUserData(CodeReviewCommentableEditorModel.KEY)

        fun has(editor: Editor): Boolean = model(editor) != null

        fun commentedLines(editor: Editor): Set<Int>? {
            val model = model(editor) ?: return null
            return (model as? CodeReviewEditorGutterControlsModel)?.gutterControlsState?.value?.linesWithComments.orEmpty()
        }

        fun inlays(editor: Editor): List<ReviewInlay>? {
            val model = model(editor) as? CodeReviewEditorInlaysModel<*> ?: return null
            return model.inlays.value.map { ReviewInlay(it, it.line.value) }
        }

        fun toggle(editor: Editor, line: Int) {
            (model(editor) as? CodeReviewEditorGutterControlsModel)?.toggleComments(line)
        }

        fun icon(): Icon = icons.CollaborationToolsIcons.Comment

        fun canComment(editor: Editor, lines: IntRange): Boolean {
            val model = model(editor) ?: return false
            return when {
                lines.isEmpty() -> false
                lines.first == lines.last -> model.canCreateComment(lines.first)
                model is CodeReviewCommentableEditorModel.WithMultilineComments -> model.canCreateComment(lineRange(lines))
                else -> false
            }
        }

        fun request(editor: Editor, lines: IntRange) {
            val model = model(editor) ?: return
            if (lines.first != lines.last && model is CodeReviewCommentableEditorModel.WithMultilineComments) {
                model.requestNewComment(lineRange(lines))
            } else {
                model.requestNewComment(lines.first)
            }
        }

        /** The platform's line range is end-exclusive. */
        private fun lineRange(lines: IntRange): LineRange = LineRange(lines.first, lines.last + 1)
    }
}

/** One inlay of a review editor: the plugin's own inlay [model], and its 0-based [line], null while it is not mapped to the editor. */
class ReviewInlay(val model: Any, val line: Int?)
