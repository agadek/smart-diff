package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.changes.SimpleContentRevision
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.vcsUtil.VcsUtil
import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.Origin
import io.github.agadek.smartdiff.engine.api.Presence
import io.github.agadek.smartdiff.engine.api.RangePair
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.ui.CrossFileFile
import io.github.agadek.smartdiff.ui.CrossFileKind
import io.github.agadek.smartdiff.ui.CrossFileLink
import io.github.agadek.smartdiff.ui.ItemKind
import io.github.agadek.smartdiff.ui.MoveCandidate
import io.github.agadek.smartdiff.ui.OutlineItem
import io.github.agadek.smartdiff.ui.OutlineModel
import io.github.agadek.smartdiff.ui.OutlinePath
import io.github.agadek.smartdiff.ui.ReviewedMark
import io.github.agadek.smartdiff.ui.Tag

/** How the overview groups, names and lists the changes of a set (changes-tree/17). */
class OverviewModelTest : BasePlatformTestCase() {

    private fun change(name: String): Change {
        val file = VcsUtil.getFilePath("${project.basePath}/src/$name", false)
        return Change(SimpleContentRevision("a", file, "1"), SimpleContentRevision("b", file, "2"))
    }

    private fun node(name: String, signature: String? = null, kind: DeclarationKind = DeclarationKind.METHOD, renamedFrom: String? = null, extracted: Boolean = false) =
        ChangeNode(
            Subject.Declaration(kind, name, signature), TextRange(0, 1), TextRange(0, 1), Presence.MATCHED,
            renamedFrom = renamedFrom?.let { Subject.Declaration(kind, it, signature) },
            extractedFrom = if (extracted) listOf(Origin(Subject.Declaration(kind, "total", signature), TextRange(0, 1), TextRange(0, 1))) else emptyList(),
        )

    private fun row(
        name: String,
        vararg tags: Tag,
        signature: String? = "",
        children: List<OutlineItem> = emptyList(),
        kind: DeclarationKind = DeclarationKind.METHOD,
        renamedFrom: String? = null,
        extracted: Boolean = false,
        links: List<CrossFileLink> = emptyList(),
    ): OutlineItem {
        val node = node(name, signature, kind, renamedFrom, extracted)
        return OutlineItem(ItemKind.CHANGE, "${kind.name.lowercase()} $name", tags.toList(), children = children, node = node, crossFileLinks = links)
    }

    private fun link(removed: Boolean, edits: Int?): CrossFileLink {
        val candidate = MoveCandidate(removed, Subject.Declaration(DeclarationKind.METHOD, "find", ""), TextRange(0, 10), OutlinePath.of(emptyList()), IntArray(0), -1)
        val files = listOf(CrossFileFile("A.java", "A.java"), CrossFileFile("B.java", "B.java"))
        return CrossFileLink(removed, candidate, 0, candidate, 1, files, "B.java", CrossFileKind.MOVE, edits = edits)
    }

    private val index get() = ReviewIndex(null, "local", emptySet(), emptyMap(), emptyMap())

    private fun file(name: String, vararg items: OutlineItem) =
        ChangeSetFile(index, null, generated = false, summary = FileSummary("…", items.toList(), review = index, analyzed = true), change = change(name))

    private fun build(vararg files: ChangeSetFile, marks: (ChangeSetFile) -> List<ReviewedMark> = { emptyList() }): Overview {
        val set = ChangeSet("pull request", files.toList())
        return OverviewModel.build(set, set.totals(marks), marks)
    }

    private fun Overview.group(group: OverviewGroup) = groups.firstOrNull { it.group == group }

    private val OverviewGroupRows.rows get() = files.flatMap { it.rows }

    private fun Overview.names(group: OverviewGroup) = group(group)?.rows.orEmpty().map { it.name }

    private fun imports() = OutlineItem(
        ItemKind.FILE_REGION, OutlineModel.IMPORTS_TITLE, listOf(Tag.CHANGED),
        node = ChangeNode(Subject.Region("imports"), null, null, Presence.MATCHED, importOnlyBlocks = listOf(RangePair(TextRange(0, 5), TextRange(0, 9)))),
    )

    private fun Overview.files(group: OverviewGroup) = group(group)?.files.orEmpty()

    fun `test changes-tree 17 R2 R9 R12 rows are grouped by their earliest label, in file and outline order`() {
        // changes-tree/17-change-set-overview R2, R9, R12
        val overview = build(
            file(
                "Shop.java",
                row(
                    "Cart", kind = DeclarationKind.CLASS, signature = null,
                    children = listOf(
                        row("total", Tag.CHANGED, signature = "Order"),
                        row("format", Tag.FORMATTING_ONLY),
                        row("audit", Tag.MOVED, Tag.CHANGED),
                        row("log", Tag.MOVED),
                    ),
                ),
            ),
            file("Invoice.kt", row("due", Tag.ADDED), row("note", Tag.COMMENT_ONLY), row("sum", Tag.RENAMED, renamedFrom = "total")),
        )
        assertEquals(listOf(OverviewGroup.BEHAVIOUR, OverviewGroup.MOVES, OverviewGroup.MINOR), overview.groups.map { it.group })
        assertEquals(
            "a moved and changed declaration is a behaviour change (R9)",
            listOf("Cart.total", "Cart.audit", "due"),
            overview.names(OverviewGroup.BEHAVIOUR),
        )
        assertEquals(listOf("Cart.log", "total → sum"), overview.names(OverviewGroup.MOVES))
        assertEquals(listOf("Cart.format", "note"), overview.names(OverviewGroup.MINOR))
        assertEquals("R2: each group counts its changes and files", "3 in 2 files", overview.group(OverviewGroup.BEHAVIOUR)!!.count)
        assertEquals("1 in 1 file", OverviewGroupRows(OverviewGroup.MOVES, overview.files(OverviewGroup.MOVES).take(1)).count)
        assertEquals("R12: files in the tree's order", listOf("Shop.java", "Invoice.kt"), overview.files(OverviewGroup.BEHAVIOUR).map { it.name })
    }

    fun `test changes-tree 17 R19 a file row counts its changes in the group as the tree does`() {
        // changes-tree/17-change-set-overview R19
        val imports = imports()
        val overview = build(
            file("app/Cart.java", row("added", Tag.ADDED), row("total", Tag.CHANGED), row("tax", Tag.CHANGED), row("pad", Tag.FORMATTING_ONLY)),
            file("lib/Cart.java", imports, row("fee", Tag.CHANGED)),
            file("guide.md", row("Setup", Tag.CHANGED, kind = DeclarationKind.SECTION, signature = null), row("Usage", Tag.CHANGED, kind = DeclarationKind.SECTION, signature = null)),
            file("docs/Note.kt", imports),
            file("src/Fee.kt", row("rate", Tag.FORMATTING_ONLY)),
            file("src/legacy/Fee.kt", row("rate", Tag.FORMATTING_ONLY)),
        )
        val behaviour = overview.files(OverviewGroup.BEHAVIOUR)
        assertEquals("changed before added, as the tree counts them", "2 changed · 1 added", behaviour[0].counts)
        assertEquals(listOf("app", "lib"), behaviour.map { it.folder })
        val minor = overview.files(OverviewGroup.MINOR)
        assertEquals("1 formatting-only", minor[0].counts)
        assertNull("a name no other file of the group has shows no folder", minor[0].folder)
        assertEquals("a folder inside the other's: the fewest last folders, never the whole path", listOf(null, "src", "legacy"), minor.map { it.folder })
        val docs = overview.files(OverviewGroup.DOCS)
        assertEquals(listOf("Cart.java", "guide.md", "Note.kt"), docs.map { it.name })
        assertEquals("an imports row has no number", "imports", docs[0].counts)
        assertEquals("a Markdown file counts sections", "2 sections changed", docs[1].counts)
    }

    fun `test changes-tree 17 R18 imports and Markdown changes are docs and imports`() {
        // changes-tree/17-change-set-overview R18
        val imports = imports()
        val overview = build(
            file("A.java", imports, row("a", Tag.CHANGED)),
            file("README.md", row("Install", Tag.MOVED, kind = DeclarationKind.SECTION, signature = null), row("Build", Tag.ADDED, kind = DeclarationKind.SECTION, signature = null)),
        )
        assertEquals(listOf("a"), overview.names(OverviewGroup.BEHAVIOUR))
        assertEquals(listOf("imports", "Install", "Build"), overview.names(OverviewGroup.DOCS))
        assertNull(overview.group(OverviewGroup.MOVES))
    }

    fun `test changes-tree 17 R20 a change is named by its short name`() {
        // changes-tree/17-change-set-overview R20
        val overview = build(
            file(
                "SmartDiffSettings.kt",
                row(
                    "SmartDiffSettings", kind = DeclarationKind.CLASS, signature = null,
                    children = listOf(row("SettingsState", kind = DeclarationKind.CLASS, signature = null, children = listOf(row("treeSignature", Tag.CHANGED)))),
                ),
            ),
            file("OrderService.java", row("OrderService", Tag.CHANGED, kind = DeclarationKind.CLASS, signature = null)),
            file("A.kt", row("Outer", kind = DeclarationKind.CLASS, signature = null, children = listOf(row("sum", Tag.RENAME_CANDIDATE, signature = "Order", renamedFrom = "total")))),
            file("CartTest.kt", row("CartTest", kind = DeclarationKind.CLASS, signature = null, children = listOf(row("test total adds tax", Tag.ADDED)))),
            file("B.kt", OutlineItem(ItemKind.UNANALYZED_RANGE, "Unanalyzed source, new 3–4")),
            file("Fee.kt", OutlineItem(ItemKind.UNCERTAIN_GROUP, "Uncertain (1)", children = listOf(row("Fee", kind = DeclarationKind.CLASS, signature = null, children = listOf(row("rate", Tag.UNCERTAIN)))))),
        )
        assertEquals(
            "a class named as its file is left out under the Uncertain group too",
            listOf("SettingsState.treeSignature", "OrderService", "Outer.total → sum", "total adds tax", "Unanalyzed source, new 3–4", "rate"),
            overview.names(OverviewGroup.BEHAVIOUR),
        )

        val design = row("Design", kind = DeclarationKind.SECTION, signature = null, children = listOf(row("Per-file verdict", Tag.CHANGED, kind = DeclarationKind.SECTION, signature = null)))
        val markdown = build(file("README.md", row("Install", kind = DeclarationKind.SECTION, signature = null, children = listOf(design))))
        assertEquals(
            "a Markdown heading is kept: the summary cannot tell an only top-level heading from one of several",
            listOf("Install.Design.Per-file verdict"),
            markdown.names(OverviewGroup.DOCS),
        )
    }

    fun `test changes-tree 17 R10 R9 a cross-file move is one row, a behaviour change when it was edited`() {
        // changes-tree/17-change-set-overview R9, R10
        val overview = build(
            file("A.java", row("find", Tag.REMOVED, links = listOf(link(removed = true, edits = 0)))),
            file(
                "B.java",
                row("find", Tag.ADDED, links = listOf(link(removed = false, edits = 0))),
                row("save", Tag.ADDED, links = listOf(link(removed = false, edits = 2))),
                row("load", Tag.ADDED, links = listOf(link(removed = false, edits = null))),
                row("price", Tag.ADDED, extracted = true),
            ),
        )
        assertEquals("the removed end is not listed", listOf("find", "price"), overview.names(OverviewGroup.MOVES))
        assertEquals("edits, or uncounted ones, make it a behaviour change", listOf("save", "load"), overview.names(OverviewGroup.BEHAVIOUR))
    }

    fun `test changes-tree 17 R9 a method pulled up from two classes is moved only when neither copy was edited`() {
        // changes-tree/17-change-set-overview R9; relationships/14 R8: every link of the row counts, not the first.
        val overview = build(
            file(
                "B.java",
                row("find", Tag.ADDED, links = listOf(link(removed = false, edits = 0), link(removed = false, edits = 0))),
                row("save", Tag.ADDED, links = listOf(link(removed = false, edits = 0), link(removed = false, edits = 2))),
            ),
        )
        assertEquals(listOf("find"), overview.names(OverviewGroup.MOVES))
        assertEquals("one edited copy is a behaviour change", listOf("save"), overview.names(OverviewGroup.BEHAVIOUR))
    }

    fun `test changes-tree 17 R11 every labelled row is listed, but not containers, code moves or relationships`() {
        // changes-tree/17-change-set-overview R11
        val codeMove = OutlineItem(ItemKind.CODE_MOVE, "moved lines", listOf(Tag.MOVED))
        val region = OutlineItem(ItemKind.FILE_REGION, "File region", listOf(Tag.CHANGED), node = ChangeNode(Subject.Region("header"), null, null, Presence.MATCHED))
        val unanalyzed = OutlineItem(ItemKind.UNANALYZED_GROUP, "Unanalyzed (1)", children = listOf(OutlineItem(ItemKind.UNANALYZED_RANGE, "Unanalyzed source, new 3–4")))
        val formatting = OutlineItem(ItemKind.FORMATTING_GROUP, "Formatting-only (1)", children = listOf(row("pad", Tag.FORMATTING_ONLY)))
        val relationship = OutlineItem(ItemKind.RELATIONSHIP, "a → b", listOf(Tag.MOVED))
        val overview = build(
            file(
                "A.java",
                region,
                row("Cart", kind = DeclarationKind.CLASS, signature = null, children = listOf(row("total", Tag.CHANGED, children = listOf(codeMove)))),
                formatting,
                unanalyzed,
                relationship,
            ),
        )
        assertEquals(
            "the container-only class is not listed, its member is; an unanalyzed range is a behaviour change",
            listOf("File region", "Cart.total", "Unanalyzed source, new 3–4"),
            overview.names(OverviewGroup.BEHAVIOUR),
        )
        assertEquals(listOf("pad"), overview.names(OverviewGroup.MINOR))
        assertNull("no code move or relationship row", overview.group(OverviewGroup.MOVES))
        val path = overview.group(OverviewGroup.BEHAVIOUR)!!.rows[1].path
        assertEquals("the path reaches the row through its container", 2, path.steps.size)
    }

    fun `test changes-tree 17 R8 R13 files without a summary and the empty states`() {
        // changes-tree/17-change-set-overview R8, R13
        val binary = ChangeSetFile(null, null, generated = false, summary = FileSummary("binary", emptyList()), change = change("logo.png"))
        val generated = ChangeSetFile(null, null, generated = true, summary = FileSummary("generated", emptyList()), change = change("package-lock.json"))
        val pending = ChangeSetFile(null, null, generated = false, pending = true, change = change("Big.java"))
        val none = ChangeSetFile(null, null, generated = false, change = change("README"))
        val listed = build(file("A.java", row("a", Tag.ADDED)), binary, generated, pending, none)
        assertEquals(
            listOf("logo.png" to "binary", "package-lock.json" to "generated", "Big.java" to OverviewModel.COMPUTING, "README" to OverviewModel.NO_SUMMARY),
            listed.notSummarized.map { it.name to it.reason },
        )
        assertFalse(listed.noChanges)

        val empty = build(file("A.java"), binary)
        assertTrue("every summarized file has no change", empty.noChanges)
        assertTrue(empty.groups.isEmpty())
        assertEquals(1, empty.notSummarized.size)

        val waiting = build(pending, binary)
        assertFalse("with nothing summarized yet only the last group shows", waiting.noChanges)
        assertTrue(waiting.groups.isEmpty())
        assertEquals(2, waiting.notSummarized.size)
    }

    fun `test changes-tree 17 R6 the first line is the set's progress and reviewed rows are marked`() {
        // changes-tree/17-change-set-overview R6
        val total = row("total", Tag.CHANGED)
        val tax = row("tax", Tag.CHANGED)
        val marked = ReviewIndex("k", "local", setOf(total.node!!, tax.node!!), mapOf(total.node!! to "total", tax.node!! to "tax"), mapOf(total.node!! to "f1", tax.node!! to "f2"))
        val a = ChangeSetFile(marked, null, generated = false, summary = FileSummary("2 changed", listOf(total, tax), review = marked, analyzed = true), change = change("A.java"))
        val b = file("B.java", row("b", Tag.ADDED))
        val overview = build(a, b) { if (it === a) listOf(ReviewedMark("k", "total", "f1")) else emptyList() }
        assertEquals("1 of 2 files · 1 of 2 changes reviewed", overview.progress)
        assertEquals(listOf(true, false, false), overview.group(OverviewGroup.BEHAVIOUR)!!.rows.map { it.item.reviewed })
        assertEquals("a file is reviewed when all its changes are", listOf(false, false), overview.files(OverviewGroup.BEHAVIOUR).map { it.reviewed })
        val all = build(a, b) { if (it === a) listOf(ReviewedMark("k", "total", "f1"), ReviewedMark("k", "tax", "f2")) else emptyList() }
        assertEquals(listOf(true, false), all.files(OverviewGroup.BEHAVIOUR).map { it.reviewed })

        // An unanalyzed range cannot be marked, so it does not keep its file from being reviewed.
        val range = OutlineItem(ItemKind.UNANALYZED_RANGE, "Unanalyzed source, new 3–4")
        val c = ChangeSetFile(marked, null, generated = false, summary = FileSummary("…", listOf(total, tax, range), review = marked, analyzed = true), change = change("C.java"))
        val withRange = build(c) { listOf(ReviewedMark("k", "total", "f1"), ReviewedMark("k", "tax", "f2")) }
        assertEquals(3, withRange.group(OverviewGroup.BEHAVIOUR)!!.rows.size)
        assertTrue(withRange.files(OverviewGroup.BEHAVIOUR).single().reviewed)
    }

    fun `test changes-tree 17 R7 a row flagged for later is drawn again`() {
        // changes-tree/17-change-set-overview R7
        val total = row("total", Tag.CHANGED)
        val index = ReviewIndex("k", "local", setOf(total.node!!), mapOf(total.node!! to "total"), mapOf(total.node!! to "f1"))
        val a = ChangeSetFile(index, null, generated = false, summary = FileSummary("1 changed", listOf(total), review = index, analyzed = true), change = change("A.java"))
        val before = build(a) { emptyList() }
        val later = build(a) { listOf(ReviewedMark("k", "total", "f1", state = ReviewedMark.LATER)) }
        assertTrue(later.group(OverviewGroup.BEHAVIOUR)!!.rows.single().item.later)
        assertFalse("the review later label changes what the view draws", before.key == later.key)
    }
}
