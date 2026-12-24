package io.github.agadek.smartdiff.ui.changes

import com.intellij.collaboration.util.RefComparisonChange
import com.intellij.diff.DiffContentFactory
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.changes.ContentRevision
import com.intellij.openapi.vcs.changes.SimpleContentRevision
import com.intellij.openapi.vcs.history.ShortVcsRevisionNumber
import com.intellij.openapi.vcs.history.VcsRevisionNumber
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.vcsUtil.VcsUtil
import io.github.agadek.smartdiff.ui.MarkContext
import io.github.agadek.smartdiff.ui.ReviewedMark

/** The review each kind of diff belongs to (outline/12 R18). */
class ReviewContextsTest : BasePlatformTestCase() {

    private val file by lazy { VcsUtil.getFilePath("/project/src/A.java", false) }

    private fun at(revision: String): ContentRevision = SimpleContentRevision("text", file, revision)

    private val current = object : ContentRevision {
        override fun getContent() = "text"
        override fun getFile() = this@ReviewContextsTest.file
        override fun getRevisionNumber(): VcsRevisionNumber = VcsRevisionNumber.NULL
    }

    fun `test R18 Local Changes stays one review when a commit or a pull moves its base`() {
        // outline/12-reviewed-marks R18
        val before = ReviewContexts.of(Change(at("aaa"), current), Change(at("aaa"), current))
        val afterCommit = ReviewContexts.of(Change(at("bbb"), current), Change(at("bbb"), current))

        assertEquals(MarkContext.LOCAL, before)
        assertEquals(before, afterCommit)
        assertTrue(
            "a mark made before the commit can still become changed since review",
            afterCommit.owns(ReviewedMark(state = ReviewedMark.REVIEWED, context = before.key)),
        )
    }

    fun `test R18 added and deleted files in Local Changes belong to it`() {
        // outline/12-reviewed-marks R18
        assertEquals(MarkContext.LOCAL, ReviewContexts.of(Change(null, current), Change(null, current)))
        assertEquals(MarkContext.LOCAL, ReviewContexts.of(Change(at("aaa"), null), Change(at("aaa"), null)))
    }

    fun `test R18 a commit and Compare with Branch are not Local Changes`() {
        // outline/12-reviewed-marks R18
        val local = Change(at("head"), current)
        val commit = ReviewContexts.of(Change(at("old"), at("head")), local)
        val branch = ReviewContexts.of(Change(at("branch"), current), local)

        assertEquals(MarkContext("old", working = false), commit)
        assertEquals(MarkContext("branch", working = true), branch)
        val mark = ReviewedMark(context = MarkContext.LOCAL.key)
        assertFalse(commit.owns(mark))
        assertFalse(branch.owns(mark))
    }

    fun `test R18 a working copy diff of a file with no local change is not Local Changes`() {
        // outline/12-reviewed-marks R18
        assertEquals(MarkContext("branch", working = true), ReviewContexts.of(Change(at("branch"), current), null))
    }

    fun `test R18 a pull request's tree and its diff are one review after a rebase`() {
        // outline/12-reviewed-marks R18, outline/39-changed-since-review use case
        fun number(revision: String): ShortVcsRevisionNumber = object : ShortVcsRevisionNumber {
            override fun asString() = revision
            override fun toShortString() = revision
            override fun compareTo(other: VcsRevisionNumber?) = asString().compareTo(other?.asString() ?: "")
        }
        fun change(base: String, head: String) = RefComparisonChange(number(base), file, number(head), file)
        fun tree(base: String, head: String) = ReviewContexts.of(CodeReviewTreeAdapter.toChange(project, change(base, head)), null)

        assertEquals(MarkContext.PULL_REQUEST, tree("base", "head"))
        assertEquals(MarkContext.PULL_REQUEST, tree("rebased", "pushed"))

        val content = DiffContentFactory.getInstance().create("text")
        val request = SimpleDiffRequest("A.java", content, content, "base", "head")
        assertFalse(GitHubTreeAdapter().isPullRequestDiff(request))
        request.putUserData(RefComparisonChange.KEY, change("base", "head"))
        assertTrue(GitHubTreeAdapter().isPullRequestDiff(request))
        assertTrue(GitLabTreeAdapter().isPullRequestDiff(request))
        assertFalse(MarkContext.PULL_REQUEST.owns(ReviewedMark(context = MarkContext.LOCAL.key)))
    }
}
