package io.github.agadek.smartdiff.ui.changes

import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Confidence
import io.github.agadek.smartdiff.engine.api.Content
import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.api.EquivalenceRule
import io.github.agadek.smartdiff.engine.api.Evidence
import io.github.agadek.smartdiff.engine.api.Presence
import io.github.agadek.smartdiff.engine.api.RangePair
import io.github.agadek.smartdiff.engine.api.Relationship
import io.github.agadek.smartdiff.engine.api.RelationshipEndpoint
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.ui.CrossFileFile
import io.github.agadek.smartdiff.ui.CrossFileKind
import io.github.agadek.smartdiff.ui.CrossFileLink
import io.github.agadek.smartdiff.ui.CrossFileMoves
import io.github.agadek.smartdiff.ui.MoveCandidate
import io.github.agadek.smartdiff.ui.OutlinePath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** The refactoring-only verdict of changes-tree/12, over comparison results built by hand. */
class RefactoringOnlyTest {

    private val text = "x".repeat(200)

    private fun method(name: String) = Subject.Declaration(DeclarationKind.METHOD, name, "")

    private fun node(
        name: String,
        presence: Presence = Presence.MATCHED,
        content: Content = Content.UNCHANGED,
        moved: Boolean = false,
        renamedFrom: Subject? = null,
        commentOnly: Boolean = false,
        rules: Set<EquivalenceRule> = emptySet(),
        signatureChanged: Boolean = false,
        start: Int = 0,
        children: List<ChangeNode> = emptyList(),
    ) = ChangeNode(
        method(name),
        TextRange(start, start + 10).takeIf { presence != Presence.ADDED },
        TextRange(start + 100, start + 110).takeIf { presence != Presence.REMOVED },
        presence,
        moved = moved,
        signatureChanged = signatureChanged,
        content = content,
        children = children,
        renamedFrom = renamedFrom,
        commentOnly = commentOnly,
        rewriteRules = rules,
    )

    private fun result(vararg changes: ChangeNode, status: Status = Status.ANALYZED, fileRegion: ChangeNode? = null) =
        ComparisonResult(EngineId("test"), "1", status, fileRegion = fileRegion, changes = changes.toList())

    private fun verdict(result: ComparisonResult, sameFile: Boolean = true) = RefactoringOnly.verdict(result, text, text, sameFile)

    @Test
    fun `test changes-tree 12 R6 R7 quiet labels give a verdict with their labels`() {
        // changes-tree/12-refactoring-only-commits R6, R7
        val verdict = verdict(
            result(
                node("moved", moved = true, start = 0),
                node("formatted", content = Content.FORMATTING_ONLY, start = 10),
                node("renamed", renamedFrom = method("old"), start = 20),
                node("comments", content = Content.CHANGED, commentOnly = true, start = 30),
                node("rewritten", content = Content.CHANGED, rules = setOf(EquivalenceRule.JAVA_NUMERIC_LITERALS), start = 40),
            ),
        )
        assertNotNull(verdict)
        assertEquals(
            setOf(
                RefactoringLabel.MOVED, RefactoringLabel.FORMATTING_ONLY, RefactoringLabel.RENAME_CANDIDATE,
                RefactoringLabel.COMMENT_ONLY, RefactoringLabel.REWRITE_ONLY,
            ),
            verdict!!.labels,
        )
        assertEquals("the rules the rewrite-only change needs", setOf(EquivalenceRule.JAVA_NUMERIC_LITERALS), verdict.rewriteRules)
    }

    @Test
    fun `test changes-tree 12 R6 a declaration whose only change is a renamed usage gives a verdict`() {
        // changes-tree/12-refactoring-only-commits R6
        val old = "int total() { return 2; }\nint twice() { return total() * 2; }\n"
        val new = "int sum() { return 2; }\nint twice() { return sum() * 2; }\n"
        val oldSubject = method("total")
        val newSubject = method("sum")
        val oldSum = TextRange(0, old.indexOf("}") + 1)
        val newSum = TextRange(0, new.indexOf("}") + 1)
        val sum = ChangeNode(newSubject, oldSum, newSum, Presence.MATCHED, renamedFrom = oldSubject)
        val twice = ChangeNode(
            method("twice"), TextRange(old.indexOf("int twice"), old.length), TextRange(new.indexOf("int twice"), new.length),
            Presence.MATCHED, content = Content.CHANGED,
        )
        val usage = Evidence.Reference(
            newSubject,
            TextRange(old.indexOf("total() * 2"), old.indexOf("total() * 2") + "total".length),
            TextRange(new.indexOf("sum() * 2"), new.indexOf("sum() * 2") + "sum".length),
        )
        val rename = Relationship(
            kinds = java.util.EnumSet.of(RelationshipKind.RENAME),
            old = listOf(RelationshipEndpoint(oldSubject, oldSum)),
            new = listOf(RelationshipEndpoint(newSubject, newSum)),
            confidence = Confidence.HIGH,
            evidence = listOf(Evidence.Name("total", "sum"), usage, Evidence.Score(0.9)),
        )
        val result = ComparisonResult(EngineId("test"), "1", Status.ANALYZED, changes = listOf(sum, twice), relationships = listOf(rename))

        val verdict = RefactoringOnly.verdict(result, old, new)

        assertNotNull(verdict)
        assertEquals(setOf(RefactoringLabel.RENAMED, RefactoringLabel.USAGES_RENAMED), verdict!!.labels)
    }

    @Test
    fun `test changes-tree 12 R21 a rename candidate counts only at high confidence`() {
        // changes-tree/12-refactoring-only-commits R21
        fun renamed(confidence: Confidence): RefactoringVerdict? {
            val node = node("sum", renamedFrom = method("total"))
            val rename = Relationship(
                kinds = java.util.EnumSet.of(RelationshipKind.RENAME),
                old = listOf(RelationshipEndpoint(method("total"), node.oldRange!!)),
                new = listOf(RelationshipEndpoint(method("sum"), node.newRange!!)),
                confidence = confidence,
                evidence = listOf(Evidence.Name("total", "sum")),
            )
            val inner = ComparisonResult(EngineId("test"), "1", Status.ANALYZED, changes = listOf(node), relationships = listOf(rename))
            return verdict(inner)
        }
        assertEquals(setOf(RefactoringLabel.RENAME_CANDIDATE), renamed(Confidence.HIGH)?.labels)
        assertNull("the pairing may be wrong", renamed(Confidence.MEDIUM))
    }

    @Test
    fun `test changes-tree 12 R20 changed comments are named in the row's text`() {
        // changes-tree/12-refactoring-only-commits R20
        fun title(vararg labels: RefactoringLabel) = RefactoringOnly.of(listOf(RefactoringVerdict(labels.toSet())), null, emptySet())!!.title
        assertEquals("Refactoring only", title(RefactoringLabel.MOVED))
        assertEquals("Refactoring only", title())
        assertEquals("Comments only", title(RefactoringLabel.COMMENT_ONLY))
        assertEquals("Refactoring and comments only", title(RefactoringLabel.COMMENT_ONLY, RefactoringLabel.MOVED))
    }

    @Test
    fun `test changes-tree 12 R6 R9 behaviour changes give no verdict`() {
        // changes-tree/12-refactoring-only-commits R6, R9
        assertNull("changed", verdict(result(node("a", content = Content.CHANGED))))
        assertNull("signature changed", verdict(result(node("a", signatureChanged = true))))
        assertNull("uncertain", verdict(result(node("a", presence = Presence.UNCERTAIN))))
        assertNull("unanalyzed", verdict(result(node("a", content = Content.UNANALYZED))))
        assertNull("a rewrite without a rule", verdict(result(node("a", content = Content.CHANGED))))
        assertNull(
            "a rename candidate that also changed",
            verdict(result(node("a", renamedFrom = method("b"), content = Content.CHANGED))),
        )
        val changedInside = node("inner", content = Content.CHANGED, start = 5)
        assertNull("a changed declaration under a moved one", verdict(result(node("outer", moved = true, children = listOf(changedInside)))))
    }

    @Test
    fun `test changes-tree 12 R12 partial and failed results give no verdict`() {
        // changes-tree/12-refactoring-only-commits R12
        assertNull(verdict(result(node("a", moved = true), status = Status.PARTIAL)))
        assertNull(verdict(result(node("a", moved = true), status = Status.FAILED)))
        assertNull(verdict(result(node("a", moved = true), status = Status.TOO_LARGE)))
    }

    @Test
    fun `test changes-tree 12 R10 a file region change that is not import-only gives no verdict`() {
        // changes-tree/12-refactoring-only-commits R10: a file region change with no import-only blocks
        val region = ChangeNode(Subject.Region("file"), TextRange(0, 10), TextRange(0, 12), Presence.MATCHED, content = Content.CHANGED)
        assertNull(verdict(result(node("a", moved = true, start = 20), fileRegion = region)))
    }

    @Test
    fun `test changes-tree 12 R10 an import-only file region change counts and adds imports`() {
        // changes-tree/12-refactoring-only-commits R10, outline/25 R17
        val region = ChangeNode(
            Subject.Region("file"), TextRange(0, 10), TextRange(0, 12), Presence.MATCHED, content = Content.CHANGED,
            importOnlyBlocks = listOf(RangePair(TextRange(0, 10), null), RangePair(null, TextRange(0, 12))),
        )
        val verdict = verdict(result(node("a", moved = true, start = 20), fileRegion = region))
        assertNotNull(verdict)
        assertEquals(setOf(RefactoringLabel.MOVED, RefactoringLabel.IMPORTS), verdict!!.labels)
        assertEquals("imports alone count too", setOf(RefactoringLabel.IMPORTS), verdict(result(fileRegion = region))!!.labels)
    }



    @Test
    fun `test changes-tree 12 R11 a file with no reported change gets an empty verdict`() {
        // changes-tree/12-refactoring-only-commits R11
        val same = verdict(result())
        assertNotNull(same)
        assertEquals(emptySet<RefactoringLabel>(), same!!.labels)
        assertNull("an added or deleted file with no change is not one", verdict(result(), sameFile = false))
    }

    @Test
    fun `test changes-tree 12 R8 R9 added and removed declarations count only as unchanged cross-file moves`() {
        // changes-tree/12-refactoring-only-commits R8, R9
        val removedVerdict = verdict(result(node("find", presence = Presence.REMOVED)))!!
        val addedVerdict = verdict(result(node("find", presence = Presence.ADDED)))!!
        val removedEnd = removedVerdict.crossFileEnds.single()
        val addedEnd = addedVerdict.crossFileEnds.single()
        val verdicts = listOf(removedVerdict, addedVerdict)

        fun links(edits: Int?, kind: CrossFileKind = CrossFileKind.MOVE): List<Map<CrossFileMoves.End, List<CrossFileLink>>> =
            listOf(mapOf(removedEnd to listOf(link(true, 1, edits, kind))), mapOf(addedEnd to listOf(link(false, 0, edits, kind))))

        val row = RefactoringOnly.of(verdicts, links(edits = 0), emptySet())
        assertNotNull("an unchanged move counts", row)
        assertEquals(listOf(RefactoringLabel.MOVED), row!!.labels)
        assertEquals("2 files · moved", row.detail)
        assertNull("a move with edits", RefactoringOnly.of(verdicts, links(edits = 1), emptySet()))
        assertNull("a move whose edits were not counted", RefactoringOnly.of(verdicts, links(edits = null), emptySet()))
        assertNull("an extraction", RefactoringOnly.of(verdicts, links(edits = 0, kind = CrossFileKind.EXTRACT), emptySet()))
        assertNull("no link, as with the cross-file setting off", RefactoringOnly.of(verdicts, null, emptySet()))
        val oneEdited = listOf(
            mapOf(removedEnd to listOf(link(true, 1, 0, CrossFileKind.MOVE), link(true, 1, 2, CrossFileKind.MOVE))),
            mapOf(addedEnd to listOf(link(false, 0, 0, CrossFileKind.MOVE))),
        )
        assertNull("an end with two moves, one of them edited", RefactoringOnly.of(verdicts, oneEdited, emptySet()))
    }

    @Test
    fun `test changes-tree 12 R5 R7 every file must have a verdict and its rules turned on`() {
        // changes-tree/12-refactoring-only-commits R5, R7
        val moved = RefactoringVerdict(setOf(RefactoringLabel.MOVED))
        val rewritten = RefactoringVerdict(setOf(RefactoringLabel.REWRITE_ONLY), rewriteRules = setOf(EquivalenceRule.JAVA_NUMERIC_LITERALS))
        assertNull("no files", RefactoringOnly.of(emptyList(), null, emptySet()))
        assertNull("one file without a verdict", RefactoringOnly.of(listOf(moved, null), null, emptySet()))
        assertNull("a rule turned off", RefactoringOnly.of(listOf(moved, rewritten), null, emptySet()))
        val row = RefactoringOnly.of(listOf(rewritten, moved), null, setOf(EquivalenceRule.JAVA_NUMERIC_LITERALS))
        assertEquals("labels in the fixed order", "2 files · moved, rewrite-only", row!!.detail)
        assertEquals("1 file", RefactoringOnly.of(listOf(RefactoringVerdict(emptySet())), null, emptySet())!!.detail)
    }

    private fun link(removed: Boolean, other: Int, edits: Int?, kind: CrossFileKind): CrossFileLink {
        val files = listOf(CrossFileFile("A.java", "A.java"), CrossFileFile("B.java", "B.java"))
        val candidate = MoveCandidate(removed, method("find"), TextRange(0, 10), OutlinePath.of(emptyList()), IntArray(0), -1)
        return CrossFileLink(removed, candidate, 1 - other, candidate, other, files, files[other].name, kind, edits = edits)
    }
}
