package io.github.agadek.smartdiff.ui

import com.intellij.diff.DiffContext
import com.intellij.diff.DiffExtension
import com.intellij.diff.FrameDiffTool
import com.intellij.diff.contents.DocumentContent
import com.intellij.diff.requests.ContentDiffRequest
import com.intellij.diff.requests.DiffRequest
import com.intellij.diff.tools.fragmented.UnifiedDiffViewer
import com.intellij.diff.tools.util.base.DiffPanelBase
import com.intellij.diff.tools.util.side.OnesideTextDiffViewer
import com.intellij.diff.tools.util.side.ThreesideTextDiffViewer
import com.intellij.diff.tools.util.side.TwosideTextDiffViewer
import com.intellij.diff.util.Side
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.fileTypes.PlainTextLanguage
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vfs.VirtualFile
import io.github.agadek.smartdiff.engine.registry.EngineLanguage
import io.github.agadek.smartdiff.engine.registry.EngineRegistry
import io.github.agadek.smartdiff.ui.changes.CrossFileMoveService
import io.github.agadek.smartdiff.ui.changes.ReviewContexts
import io.github.agadek.smartdiff.ui.merge.MergeOutlineController
import com.intellij.openapi.vcs.changes.Change
import java.awt.BorderLayout

/**
 * Attaches the structural outline beside the editors of IntelliJ's own diff viewers (technical specification
 * §9.1, ADR 0005).
 *
 * The viewer's component is a `DiffPanelBase` whose `BorderLayout` centre holds the editors. That centre moves into a
 * splitter with the outline as the second component. A request opened from a declaration in the Changes tree (§9.4)
 * carries an [OutlinePath], and the outline selects that row once it is shown. Anything else, such as another viewer or
 * contents that are not supported, is left alone and shows the native diff only. A language no engine supports still
 * gets the outline, which says so in place of the tree (§10), except plain text: without an engine it is left alone so a
 * mixed change list does not show the message on every text file.
 *
 * A one-sided viewer (an added or deleted file) gets a one-sided outline on the shown side (changes-tree/06). A
 * three-sided viewer gets the merge outline (merge outline spec 03), with the middle pane as the base.
 */
class OutlineDiffExtension : DiffExtension() {

    override fun onViewerCreated(viewer: FrameDiffTool.DiffViewer, context: DiffContext, request: DiffRequest) {
        // languages/21 R1, R6: before the viewer's init reads the request's notices, in every viewer.
        MarkdownReviewNotice.attach(request)
        when (viewer) {
            is TwosideTextDiffViewer -> attachTwoSided(viewer, context, request)
            is ThreesideTextDiffViewer -> attachThreeSided(viewer, context, request)
            is OnesideTextDiffViewer -> attachOneSided(viewer, context, request)
            is UnifiedDiffViewer -> attachUnified(viewer, context, request)
        }
        // A file without an outline gets the review bar, which passes or stops a review step from the file before
        // (outline/60 R1, R12); one with the outline hidden stops it (outline/21 R5).
        val outline = OutlineController.of(viewer)
        when {
            outline == null -> ReviewBar.attach(viewer, context, request, context.project)
            !outline.isOutlineVisible -> ReviewAcrossFiles.take(context, viewer)
        }
    }

    /**
     * The language of a two-sided request the outline shows for, or null: two document contents of one language, and
     * plain text only with an engine or the line comparison.
     */
    private fun twoSidedLanguage(context: DiffContext, request: DiffRequest): String? {
        // relationships/09 R15: the Compare with Original popup shows one declaration and no outline.
        if (request.getUserData(CompareWithOriginal.NO_OUTLINE) == true) return null
        val contents = (request as? ContentDiffRequest)?.contents ?: return null
        if (contents.size != 2) return null
        val old = contents[0] as? DocumentContent ?: return null
        val new = contents[1] as? DocumentContent ?: return null
        val languageId = new.languageId(request) ?: return null
        if (old.languageId(request) != languageId) return null
        val project = context.project ?: ProjectManager.getInstance().defaultProject
        // Plain text gets no panel unless an engine supports it or the line comparison is on, so a mixed change list
        // does not add the message to every text file (engines/04 R1, R3).
        if (isTextWithoutEngine(project, languageId) && !SmartDiffSettings.getInstance().compareLinesWithoutEngine) return null
        return languageId
    }

    /**
     * The unified viewer cannot show the outline; while the outline is on for the window, a strip at its right edge says
     * so and switches to the SMART Diff viewer (outline/49 R1 to R5). Nothing is compared.
     */
    private fun attachUnified(viewer: UnifiedDiffViewer, context: DiffContext, request: DiffRequest) {
        if (twoSidedLanguage(context, request) == null) return
        val outlineOn = context.getUserData(OutlineVisibility.VISIBLE) ?: SmartDiffSettings.getInstance().showOutline
        if (!outlineOn) return
        val panel = viewer.component as? DiffPanelBase ?: return
        if ((panel.layout as? BorderLayout)?.getLayoutComponent(BorderLayout.EAST) != null) return
        panel.add(UnifiedViewerNotice(ViewerSwitch.of(context)), BorderLayout.EAST)
    }

    private fun attachTwoSided(viewer: TwosideTextDiffViewer, context: DiffContext, request: DiffRequest) {
        val languageId = twoSidedLanguage(context, request) ?: return
        val contents = (request as ContentDiffRequest).contents
        val old = contents[0] as DocumentContent
        val new = contents[1] as DocumentContent
        val project = context.project ?: ProjectManager.getInstance().defaultProject

        val splitter = insertOutlineSplitter(viewer.component, "smartdiff.outline.proportion") ?: return

        val fileName = (new.highlightFile ?: old.highlightFile)?.name ?: request.fileName()
        // The new side's file, or the old side's when the new side has none; the reference pass needs it for R3.
        val file = new.highlightFile ?: old.highlightFile
        val reveal = takeReveal(request, project, file, fileName)
        val change = request.change()
        val pullRequest = ReviewContexts.isPullRequest(request)
        val controller = OutlineController(
            project, viewer, context, splitter, languageId, fileName, file,
            old.document, new.document, viewer.editor1, viewer.editor2, reveal,
            lineComparison = true,
            change = change,
            pullRequest = pullRequest,
            // outline/63 R1, R5: two pieces of code that are not versions of one file, such as a selection and the clipboard.
            snippets = SnippetComparison.of(old, new, change, pullRequest),
        )
        Disposer.register(viewer, controller)
        controller.start()
    }

    private fun attachOneSided(viewer: OnesideTextDiffViewer, context: DiffContext, request: DiffRequest) {
        val contentRequest = request as? ContentDiffRequest ?: return
        val shown = viewer.side.select(contentRequest.contents) as? DocumentContent ?: return
        val languageId = shown.languageId(request) ?: return
        val project = context.project ?: ProjectManager.getInstance().defaultProject
        if (isTextWithoutEngine(project, languageId)) return

        val splitter = insertOutlineSplitter(viewer.component, "smartdiff.outline.proportion") ?: return

        val fileName = shown.highlightFile?.name
        val file = shown.highlightFile
        val reveal = takeReveal(request, project, file, fileName)
        val empty = EditorFactory.getInstance().createDocument("")
        val oldDocument = if (viewer.side == Side.LEFT) shown.document else empty
        val newDocument = if (viewer.side == Side.RIGHT) shown.document else empty
        val oldEditor = if (viewer.side == Side.LEFT) viewer.editor else null
        val newEditor = if (viewer.side == Side.RIGHT) viewer.editor else null
        val controller = OutlineController(
            project, viewer, context, splitter, languageId, fileName, file,
            oldDocument, newDocument, oldEditor, newEditor, reveal,
            change = request.change(),
            pullRequest = ReviewContexts.isPullRequest(request),
        )
        Disposer.register(viewer, controller)
        controller.start()
    }

    /** Attaches the merge outline to a three-sided diff; the middle content is the base (merge outline spec 03). */
    private fun attachThreeSided(viewer: ThreesideTextDiffViewer, context: DiffContext, request: DiffRequest) {
        val contentRequest = request as? ContentDiffRequest ?: return
        if (contentRequest.contents.size != 3) return
        val contents = contentRequest.contents.map { it as? DocumentContent ?: return }
        val languageId = contents.map { it.languageId(request) }.toSet().singleOrNull() ?: return
        val project = context.project ?: ProjectManager.getInstance().defaultProject
        if (EngineRegistry.getInstance(project).select(languageId).selected == null) return

        val splitter = insertOutlineSplitter(viewer.component, "smartdiff.merge.outline.proportion") ?: return
        val fileName = contents.firstNotNullOfOrNull { it.highlightFile }?.name ?: request.fileName()
        val controller = MergeOutlineController.threeSided(
            project,
            viewer,
            context,
            splitter,
            languageId,
            fileName,
            contents[1].document,
            contents[0].document,
            contents[2].document,
            contentRequest.contentTitles,
        )
        Disposer.register(viewer, controller)
        controller.start()
    }
}

/** Plain text, or a language only Tree-sitter knows, when no engine is selected for it. */
private fun isTextWithoutEngine(project: Project, languageId: String): Boolean =
    (languageId == PlainTextLanguage.INSTANCE.id || EngineLanguage.isTreeSitter(languageId)) &&
        EngineRegistry.getInstance(project).select(languageId).selected == null

/**
 * The row the outline of [request] selects first: the one the request carries, taken off it so showing it again later
 * does not select the row again, or else the one a review tree left for the file.
 */
private fun takeReveal(request: DiffRequest, project: Project, file: VirtualFile?, fileName: String?): OutlinePath? =
    request.getUserData(OutlinePath.KEY)?.also { request.putUserData(OutlinePath.KEY, null) }
        ?: pendingReveal(project, file, fileName)

/** The change a request built from a change shows, for its change set (relationships/09 R3, R4); null for any other. */
internal fun DiffRequest.change(): Change? = CrossFileMoveService.changeKey()?.let(::getUserData)

/**
 * The outline path a review tree left for the diff of [file], or of a file named [fileName] when the diff's content has
 * no file (changes-tree/07 R10), taken once.
 */
private fun pendingReveal(project: Project, file: VirtualFile?, fileName: String?): OutlinePath? =
    if (project.isDefault) null else PendingOutlineReveal.getInstance(project).take(file?.path, fileName)

/**
 * The language an engine is selected by for a document content: the language of its content type or else its file, or
 * the Tree-sitter language of its file name when the IDE has no language for it (ADR 0015, engines/05 R2).
 */
internal fun DocumentContent.languageId(request: DiffRequest? = null): String? {
    val fileType = contentType ?: highlightFile?.fileType
    return EngineLanguage.of((fileType as? LanguageFileType)?.language?.id, highlightFile?.name ?: request?.fileName())
}

/**
 * The file name a diff request's title names, for content without a file, such as a revision of a file that is not on
 * disk: the title's last path segment, without a ` (…)` note after it.
 */
internal fun DiffRequest.fileName(): String? =
    title?.substringAfterLast('/')?.substringAfterLast('\\')?.substringBefore(" (")?.trim()?.takeIf { it.isNotEmpty() }
