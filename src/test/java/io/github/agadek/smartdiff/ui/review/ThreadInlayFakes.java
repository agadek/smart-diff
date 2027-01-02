package io.github.agadek.smartdiff.ui.review;

import com.intellij.collaboration.ui.codereview.editor.CodeReviewInlayModel;
import com.intellij.collaboration.async.CoroutineUtilKt;
import kotlinx.coroutines.flow.MutableStateFlow;
import kotlinx.coroutines.flow.StateFlow;
import kotlinx.coroutines.flow.StateFlowKt;
import org.jetbrains.plugins.github.pullrequest.ui.comment.GHPRCompactReviewThreadViewModel;
import org.jetbrains.plugins.github.pullrequest.ui.editor.GHPREditorMappedComponentModel;
import org.jetbrains.plugins.github.pullrequest.ui.editor.GHPRReviewNewCommentEditorViewModel;
import org.jetbrains.plugins.gitlab.mergerequest.ui.editor.GitLabMergeRequestEditorMappedComponentModel;
import org.jetbrains.plugins.gitlab.ui.comment.GitLabMergeRequestDiscussionViewModel;
import org.jetbrains.plugins.gitlab.ui.comment.GitLabNoteViewModel;
import org.jetbrains.plugins.gitlab.ui.comment.NewGitLabNoteViewModel;

/**
 * The GitHub and GitLab plugins' real editor inlay classes around fake view models (outline/29 tests). The inlay classes
 * are Kotlin {@code internal}, so only Java can subclass them, as only Java can name them in the plugin's accessors.
 */
public final class ThreadInlayFakes {

    private ThreadInlayFakes() {
    }

    /** A GitHub thread inlay on {@code line}, whose line can be changed through the returned inlay's flow. */
    public static CodeReviewInlayModel gitHubThread(GHPRCompactReviewThreadViewModel vm, int line) {
        MutableStateFlow<Integer> lineFlow = StateFlowKt.MutableStateFlow(line);
        return new GHPREditorMappedComponentModel.Thread<>(vm) {
            @Override
            public StateFlow<Integer> getLine() {
                return lineFlow;
            }

            @Override
            public StateFlow<Boolean> isVisible() {
                return StateFlowKt.MutableStateFlow(true);
            }
        };
    }

    /**
     * A GitHub thread inlay on {@code line} whose {@code isVisible} is, as in the plugin, the view option {@code view} and
     * not the inlay's own hidden state (outline/64 details §1).
     */
    public static CodeReviewInlayModel gitHubThread(GHPRCompactReviewThreadViewModel vm, int line, MutableStateFlow<Boolean> view) {
        return new GHPREditorMappedComponentModel.Thread<>(vm) {
            @Override
            public StateFlow<Integer> getLine() {
                return StateFlowKt.MutableStateFlow(line);
            }

            @Override
            public StateFlow<Boolean> isVisible() {
                return CoroutineUtilKt.combineState(view, getHiddenState(), (visible, hidden) -> visible && !hidden);
            }
        };
    }

    /** A GitLab discussion inlay on {@code line}, visible as {@link #gitHubThread(GHPRCompactReviewThreadViewModel, int, MutableStateFlow)} is. */
    public static CodeReviewInlayModel gitLabDiscussion(GitLabMergeRequestDiscussionViewModel vm, int line, MutableStateFlow<Boolean> view) {
        return new GitLabMergeRequestEditorMappedComponentModel.Discussion<>(vm) {
            @Override
            public StateFlow<Integer> getLine() {
                return StateFlowKt.MutableStateFlow(line);
            }

            @Override
            public StateFlow<Boolean> isVisible() {
                return CoroutineUtilKt.combineState(view, getHiddenState(), (visible, hidden) -> visible && !hidden);
            }
        };
    }

    /** A GitHub new-comment editor inlay on {@code line}. */
    public static CodeReviewInlayModel gitHubNewComment(GHPRReviewNewCommentEditorViewModel vm, int line) {
        return new GHPREditorMappedComponentModel.NewComment<>(vm) {
            @Override
            public Object getKey() {
                return "new";
            }

            @Override
            public StateFlow<Integer> getLine() {
                return StateFlowKt.MutableStateFlow(line);
            }

            @Override
            public StateFlow<Boolean> isVisible() {
                return StateFlowKt.MutableStateFlow(true);
            }
        };
    }

    /** A GitLab discussion inlay on {@code line}. */
    public static CodeReviewInlayModel gitLabDiscussion(GitLabMergeRequestDiscussionViewModel vm, int line) {
        return new GitLabMergeRequestEditorMappedComponentModel.Discussion<>(vm) {
            @Override
            public StateFlow<Integer> getLine() {
                return StateFlowKt.MutableStateFlow(line);
            }

            @Override
            public StateFlow<Boolean> isVisible() {
                return StateFlowKt.MutableStateFlow(true);
            }
        };
    }

    /** A GitLab draft note inlay on {@code line}. */
    public static CodeReviewInlayModel gitLabDraftNote(GitLabNoteViewModel vm, int line) {
        return new GitLabMergeRequestEditorMappedComponentModel.DraftNote<>(vm) {
            @Override
            public StateFlow<Integer> getLine() {
                return StateFlowKt.MutableStateFlow(line);
            }

            @Override
            public StateFlow<Boolean> isVisible() {
                return StateFlowKt.MutableStateFlow(true);
            }
        };
    }

    /** A GitLab new discussion editor inlay on {@code line}. */
    public static CodeReviewInlayModel gitLabNewDiscussion(NewGitLabNoteViewModel vm, int line) {
        return new GitLabMergeRequestEditorMappedComponentModel.NewDiscussion<>(vm) {
            @Override
            public Object getKey() {
                return "new";
            }

            @Override
            public StateFlow<Integer> getLine() {
                return StateFlowKt.MutableStateFlow(line);
            }

            @Override
            public StateFlow<Boolean> isVisible() {
                return StateFlowKt.MutableStateFlow(true);
            }

            @Override
            public void cancel() {
            }
        };
    }
}
