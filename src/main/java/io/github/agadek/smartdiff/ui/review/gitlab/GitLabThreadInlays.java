package io.github.agadek.smartdiff.ui.review.gitlab;

import org.jetbrains.annotations.Nullable;
import org.jetbrains.plugins.gitlab.mergerequest.ui.editor.GitLabMergeRequestEditorMappedComponentModel;
import org.jetbrains.plugins.gitlab.ui.comment.GitLabMergeRequestDiscussionViewModel;

/**
 * Names the GitLab plugin's editor inlay classes, which are Kotlin {@code internal} and so cannot be named from Kotlin
 * code of another plugin; Java sees them as the public classes they are in bytecode (outline/29 details §2, ADR 0018).
 * Only {@link GitLabReviewThreads} calls it, inside its guard.
 */
public final class GitLabThreadInlays {

    private GitLabThreadInlays() {
    }

    /** Whether {@code inlay} is one of the GitLab plugin's editor inlays: a discussion, a draft note or a new discussion. */
    public static boolean isGitLabInlay(Object inlay) {
        return inlay instanceof GitLabMergeRequestEditorMappedComponentModel;
    }

    /** The discussion view model of a discussion inlay, or null for a draft note, a new discussion and every other inlay (R5). */
    public static @Nullable GitLabMergeRequestDiscussionViewModel discussion(Object inlay) {
        if (inlay instanceof GitLabMergeRequestEditorMappedComponentModel.Discussion<?> discussion) {
            return discussion.getVm();
        }
        return null;
    }
}
