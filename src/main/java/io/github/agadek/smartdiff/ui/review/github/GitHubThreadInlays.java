package io.github.agadek.smartdiff.ui.review.github;

import org.jetbrains.annotations.Nullable;
import org.jetbrains.plugins.github.pullrequest.ui.comment.GHPRCompactReviewThreadViewModel;
import org.jetbrains.plugins.github.pullrequest.ui.editor.GHPREditorMappedComponentModel;

/**
 * Names the GitHub plugin's editor inlay classes, which are Kotlin {@code internal} and so cannot be named from Kotlin
 * code of another plugin; Java sees them as the public classes they are in bytecode (outline/29 details §2, ADR 0018).
 * Only {@link GitHubReviewThreads} calls it, inside its guard.
 */
public final class GitHubThreadInlays {

    private GitHubThreadInlays() {
    }

    /** Whether {@code inlay} is one of the GitHub plugin's editor inlays: a thread, a new comment or another kind. */
    public static boolean isGitHubInlay(Object inlay) {
        return inlay instanceof GHPREditorMappedComponentModel;
    }

    /** The thread view model of a thread inlay, or null for a new comment and every other inlay (R5). */
    public static @Nullable GHPRCompactReviewThreadViewModel thread(Object inlay) {
        if (inlay instanceof GHPREditorMappedComponentModel.Thread<?> thread) {
            return thread.getVm();
        }
        return null;
    }
}
