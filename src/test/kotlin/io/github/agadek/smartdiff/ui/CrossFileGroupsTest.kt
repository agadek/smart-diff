package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Content
import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.api.Presence
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Extracted groups across files (relationships/15) over hand-built results of several files, without the IDE. */
class CrossFileGroupsTest {

    /** One declaration of a hand-built file: a type with children, or a member with its code. */
    private class Decl(
        val kind: DeclarationKind,
        val name: String,
        val presence: Presence,
        val code: String = "",
        val children: List<Decl> = emptyList(),
        val oldSupertypes: List<String>? = null,
        val newSupertypes: List<String>? = null,
        val content: Content = Content.UNCHANGED,
    ) {
        val signature: String? get() = if (kind == DeclarationKind.METHOD) "()" else null
    }

    private fun method(name: String, presence: Presence, code: String = body(name)) = Decl(DeclarationKind.METHOD, name, presence, code)

    private fun type(
        name: String,
        presence: Presence,
        vararg children: Decl,
        kind: DeclarationKind = DeclarationKind.CLASS,
        supertypes: List<String>? = emptyList(),
        oldSupertypes: List<String>? = supertypes,
    ) = Decl(
        kind, name, presence, children = children.toList(),
        oldSupertypes = oldSupertypes.takeIf { presence != Presence.ADDED },
        newSupertypes = supertypes.takeIf { presence != Presence.REMOVED },
        // A class whose supertypes changed has a changed header, so its row is shown.
        content = if (presence == Presence.MATCHED && oldSupertypes != supertypes) Content.CHANGED else Content.UNCHANGED,
    )

    /** A method body long enough to move, different for each name. */
    private fun body(name: String) = """
        public List<String> $name() {
            return users.stream().filter(User::active).map(u -> u.$name()).sorted().toList();
        }
    """.trimIndent()

    private class FileFixture(val old: String, val new: String, val result: ComparisonResult)

    /** Lays [decls] out as text on each side and builds their change nodes. */
    private fun file(vararg decls: Decl): FileFixture {
        val old = StringBuilder()
        val new = StringBuilder()
        fun onOld(d: Decl) = d.presence != Presence.ADDED
        fun onNew(d: Decl) = d.presence != Presence.REMOVED
        fun build(d: Decl): ChangeNode {
            val oldStart = old.length
            val newStart = new.length
            val header = "${d.kind.name.lowercase()} ${d.name} {\n"
            val children = if (d.children.isEmpty()) {
                if (onOld(d)) old.append(d.code).append('\n')
                if (onNew(d)) new.append(d.code).append('\n')
                emptyList()
            } else {
                if (onOld(d)) old.append(header)
                if (onNew(d)) new.append(header)
                d.children.map(::build).also {
                    if (onOld(d)) old.append("}\n")
                    if (onNew(d)) new.append("}\n")
                }
            }
            return ChangeNode(
                Subject.Declaration(d.kind, d.name, d.signature),
                if (onOld(d)) TextRange(oldStart, old.length - 1) else null,
                if (onNew(d)) TextRange(newStart, new.length - 1) else null,
                d.presence, content = d.content, children = children,
                oldSupertypes = d.oldSupertypes, newSupertypes = d.newSupertypes,
            )
        }
        val nodes = decls.map(::build)
        return FileFixture(old.toString(), new.toString(), ComparisonResult(EngineId("e"), "1", Status.ANALYZED, changes = nodes))
    }

    private fun items(f: FileFixture) = OutlineModel.build(f.result, f.old, f.new, formattingInline = false)

    private fun scan(f: FileFixture) = CrossFileMoves.scan(items(f), f.old, f.new)

    /** A change set of [fixtures] named by [paths]. */
    private class Set(val paths: List<String>, val fixtures: List<FileFixture>, val test: CrossFileGroupsTest) {
        val files = paths.map { CrossFileFile(it.substringAfterLast('/'), it) }
        val scanned = fixtures.map { test.scan(it) }
        val candidates = scanned.map { it.candidates }
        val types = scanned.map { it.types }
        val pairs = CrossFileMoves.match(candidates, types)
        val groups = CrossFileMoves.matchGroups(files, candidates, types, pairs)
        val links = CrossFileMoves.links(files, candidates, types)

        /** The annotated rows of file [index]. */
        fun rows(index: Int) = CrossFileMoves.annotate(test.items(fixtures[index]), links[index])

        /** The row named [name] of file [index], searched depth first. */
        fun row(index: Int, name: String): OutlineItem {
            fun named(item: OutlineItem) = item.title.substringBefore('(').substringAfterLast(' ') == name
            fun find(level: List<OutlineItem>): OutlineItem? = level.firstNotNullOfOrNull { if (named(it)) it else find(it.children) }
            return find(rows(index)) ?: error("no row $name in ${paths[index]}")
        }
    }

    private fun set(vararg files: kotlin.Pair<String, FileFixture>) = Set(files.map { it.first }, files.map { it.second }, this)

    /** `UserBase` added with two methods pulled up from `UserService` and `UserAudit`. */
    private fun superclass(vararg sources: String = arrayOf("UserService", "UserAudit"), methods: List<String> = listOf("activeNames", "initials")): Set {
        val base = "UserBase.java" to file(type("UserBase", Presence.ADDED, *methods.map { method(it, Presence.ADDED) }.toTypedArray()))
        val subs = sources.map { name ->
            "$name.java" to file(
                type(name, Presence.MATCHED, *methods.map { method(it, Presence.REMOVED) }.toTypedArray(), supertypes = listOf("UserBase"), oldSupertypes = emptyList()),
            )
        }
        return set(*(subs + base).toTypedArray())
    }

    @Test
    fun `test relationships 15 R1 a new class that receives pull ups from two classes is one extracted superclass`() {
        val set = superclass()
        val group = set.groups.single()
        assertEquals(CrossFileKind.EXTRACTED_SUPERCLASS, group.kind)
        assertEquals(2, group.targetFile)
        assertEquals(listOf("UserAudit", "UserService"), group.sources.map { set.types[it.file][it.index].subject.name })
        assertEquals(4, group.members.size)
        val one = superclass("UserService", methods = listOf("activeNames"))
        assertEquals(CrossFileKind.EXTRACTED_SUPERCLASS, one.groups.single().kind)
    }

    @Test
    fun `test relationships 15 R1 a pull up into a new interface or trait is no group, and its members keep their notes`() {
        for (kind in listOf(DeclarationKind.INTERFACE, DeclarationKind.TRAIT)) {
            val set = set(
                "UserService.java" to file(type("UserService", Presence.MATCHED, method("activeNames", Presence.REMOVED), supertypes = listOf("Named"), oldSupertypes = emptyList())),
                "Named.java" to file(type("Named", Presence.ADDED, method("activeNames", Presence.ADDED), kind = kind)),
            )
            assertEquals(listOf(MoveKind.PULL_UP), set.pairs.map { it.kind })
            assertTrue(set.groups.isEmpty())
            assertEquals("pulled up unchanged from UserService.java", set.row(1, "activeNames").note)
        }
    }

    /** `OrderFormatter` added with [methods] moved from `OrderService`, which is [presence]. */
    private fun extractedClass(methods: List<String>, presence: Presence = Presence.MATCHED, kind: DeclarationKind = DeclarationKind.CLASS) = set(
        "OrderService.java" to file(type("OrderService", presence, *methods.map { method(it, Presence.REMOVED) }.toTypedArray())),
        "OrderFormatter.java" to file(type("OrderFormatter", Presence.ADDED, *methods.map { method(it, Presence.ADDED) }.toTypedArray(), kind = kind)),
    )

    @Test
    fun `test relationships 15 R2 a new class or object that receives two moves is an extracted class, one move is not`() {
        assertEquals(CrossFileKind.EXTRACTED_CLASS, extractedClass(listOf("format", "label")).groups.single().kind)
        assertEquals(CrossFileKind.EXTRACTED_CLASS, extractedClass(listOf("format", "label"), kind = DeclarationKind.OBJECT).groups.single().kind)
        assertTrue("one move", extractedClass(listOf("format")).groups.isEmpty())
    }

    @Test
    fun `test relationships 15 R2 moves from a class that was deleted are no extracted class`() {
        val set = extractedClass(listOf("format", "label"), presence = Presence.REMOVED)
        assertTrue(set.groups.isEmpty())
    }

    /** `Named` added with [declared] methods; each class of [sources] has [had] on the old side and [has] on the new. */
    private fun extractedInterface(
        declared: List<String> = listOf("activeNames"),
        had: List<String> = declared,
        has: List<String> = declared,
        alreadyNamed: Boolean = false,
        kind: DeclarationKind = DeclarationKind.CLASS,
        sources: List<String> = listOf("UserService", "UserAudit"),
    ): Set {
        val named = "Named.java" to file(type("Named", Presence.ADDED, *declared.map { Decl(DeclarationKind.METHOD, it, Presence.ADDED, "String $it();") }.toTypedArray(), kind = DeclarationKind.INTERFACE))
        val classes = sources.map { name ->
            val methods = (had + has).distinct().map { m ->
                method(m, if (m in had && m in has) Presence.MATCHED else if (m in has) Presence.ADDED else Presence.REMOVED)
            }
            "$name.java" to file(
                type(name, Presence.MATCHED, *methods.toTypedArray(), kind = kind, supertypes = listOf("Named"), oldSupertypes = if (alreadyNamed) listOf("Named") else emptyList()),
            )
        }
        return set(*(classes + named).toTypedArray())
    }

    @Test
    fun `test relationships 15 R3 a new interface that two classes now implement with methods they had is an extracted interface`() {
        val set = extractedInterface()
        val group = set.groups.single()
        assertEquals(CrossFileKind.EXTRACTED_INTERFACE, group.kind)
        assertEquals(listOf("UserAudit", "UserService"), group.sources.map { set.types[it.file][it.index].subject.name })
        assertTrue(group.members.isEmpty())
    }

    @Test
    fun `test relationships 15 R3 a method added in the change, a supertype already named, an interface source or no method make no group`() {
        assertTrue("the method is added in the change", extractedInterface(had = emptyList()).groups.isEmpty())
        assertTrue("the class already named it", extractedInterface(alreadyNamed = true).groups.isEmpty())
        assertTrue("an interface that now extends it", extractedInterface(kind = DeclarationKind.INTERFACE).groups.isEmpty())
        assertTrue("a marker interface", extractedInterface(declared = emptyList(), had = listOf("activeNames")).groups.isEmpty())
    }

    @Test
    fun `test relationships 15 R4 a class moved from another file, a class inside it, and a moved object are no group`() {
        for (kind in listOf(DeclarationKind.CLASS, DeclarationKind.OBJECT)) {
            val inner = type("Inner", Presence.REMOVED, method("format", Presence.REMOVED), method("label", Presence.REMOVED))
            val innerNew = type("Inner", Presence.ADDED, method("format", Presence.ADDED), method("label", Presence.ADDED))
            val set = set(
                "a/Formatter.java" to file(type("Formatter", Presence.REMOVED, method("title", Presence.REMOVED), inner, kind = kind)),
                "b/Formatter.java" to file(type("Formatter", Presence.ADDED, method("title", Presence.ADDED), innerNew, kind = kind)),
            )
            assertEquals(1, set.pairs.size)
            assertTrue(set.groups.isEmpty())
        }
    }

    @Test
    fun `test relationships 15 R5 R6 the target's note names at most three sources in file order, then the rest`() {
        assertEquals("extracted superclass from UserService", superclass("UserService").row(1, "UserBase").note)
        assertEquals("extracted superclass from UserAudit, UserService", superclass().row(2, "UserBase").note)
        val four = superclass("UserService", "UserAudit", "Admin", "Guest")
        assertEquals("extracted superclass from Admin, Guest, UserAudit +1 more", four.row(4, "UserBase").note)
        assertEquals(listOf(Tag.ADDED), four.row(4, "UserBase").tags)
        assertEquals("extracted class from OrderService", extractedClass(listOf("format", "label")).row(1, "OrderFormatter").note)
        assertEquals("extracted interface from UserAudit, UserService", extractedInterface().row(2, "Named").note)
    }

    @Test
    fun `test relationships 15 R7 R8 R9 each source's note names the target and its file, and member notes stay`() {
        val set = superclass()
        assertEquals("superclass extracted to UserBase in UserBase.java", set.row(0, "UserService").note)
        assertEquals("superclass extracted to UserBase in UserBase.java", set.row(1, "UserAudit").note)
        assertEquals("pulled up unchanged to UserBase.java", set.row(0, "activeNames").note)
        assertEquals("pulled up unchanged from UserService.java, pulled up unchanged from UserAudit.java", set.row(2, "activeNames").note)
        assertEquals("class extracted to OrderFormatter in OrderFormatter.java", extractedClass(listOf("format", "label")).row(0, "OrderService").note)
        assertEquals("interface extracted to Named in Named.java", extractedInterface().row(0, "UserService").note)
    }

    @Test
    fun `test relationships 15 R10 Go to reads Original on the target, Extracted on a source, and lists several sources`() {
        val set = superclass()
        val target = set.row(2, "UserBase").crossFileLinks
        assertEquals(OutlinePanel.GO_TO_ORIGINAL_DECLARATION, OutlinePanel.goToText(target))
        val choices = target.flatMap { it.choices() }
        assertEquals(listOf("UserAudit in UserAudit.java", "UserService in UserService.java"), choices.map { it.label })
        assertEquals(listOf(1, 0), choices.map { it.otherFile })
        assertEquals("class UserAudit", choices.first().other.path.steps.last().title)
        val source = set.row(0, "UserService").crossFileLinks
        assertEquals(OutlinePanel.GO_TO_EXTRACTED_DECLARATION, OutlinePanel.goToText(source))
        assertEquals(source, source.flatMap { it.choices() })
        assertEquals(2, source.single().otherFile)
    }

    /** The texts of [set]'s files, as the popup reads them. */
    private fun sides(set: Set, link: CrossFileLink) =
        CompareWithOriginal.groupSides(link, { set.fixtures[it].old }, { set.fixtures[it].new })

    @Test
    fun `test relationships 15 R11 R14 the superclass popup stacks every member's copies in file order beside the new class`() {
        val set = superclass()
        val sides = sides(set, set.row(2, "UserBase").crossFileLinks.single())
        val copies = listOf(body("activeNames"), body("activeNames"), body("initials"), body("initials"))
        assertEquals(copies.joinToString("\n\n"), sides.oldCode)
        assertEquals("UserAudit.java, UserService.java", sides.oldTitle)
        assertTrue(sides.newCode.startsWith("class UserBase {"))
        assertEquals("UserBase.java, lines 1–8", sides.newTitle)
        assertEquals("UserBase: UserAudit.java, UserService.java → UserBase.java", CompareWithOriginal.title(set.row(2, "UserBase").crossFileLinks.single()))
    }

    @Test
    fun `test relationships 15 R12 the interface popup stacks each source's methods that the interface declares`() {
        val set = extractedInterface(declared = listOf("activeNames"), had = listOf("activeNames", "initials"), has = listOf("activeNames", "initials"))
        val sides = sides(set, set.row(2, "Named").crossFileLinks.single())
        assertEquals(listOf(body("activeNames"), body("activeNames")).joinToString("\n\n"), sides.oldCode)
        assertEquals("UserAudit.java, UserService.java", sides.oldTitle)
    }

    @Test
    fun `test relationships 15 R13 a source's popup takes only the members that source gave`() {
        val set = superclass()
        val sides = sides(set, set.row(0, "UserService").crossFileLinks.single())
        assertEquals(listOf(body("activeNames"), body("initials")).joinToString("\n\n"), sides.oldCode)
        assertEquals("UserService.java", sides.oldTitle)
    }

    @Test
    fun `test relationships 15 R15 the marker rows of a target and a source`() {
        val set = superclass()
        val target = CrossFileMoves.targets(set.rows(2), emptyList()).first { it.newRange != null && it.rows.any { r -> r.title.startsWith("extracted") } }
        assertEquals(listOf("extracted superclass from UserAudit, UserService"), target.rows.map { it.title })
        assertEquals(setOf(RelationshipKind.MOVE), target.rows.single().kinds)
        val source = CrossFileMoves.targets(set.rows(0), emptyList()).first { it.rows.any { r -> r.title.startsWith("superclass") } }
        assertEquals(listOf("superclass extracted to UserBase in UserBase.java"), source.rows.map { it.title })
    }

    @Test
    fun `test relationships 15 R16 types without supertypes give no group`() {
        val set = set(
            "UserService.java" to file(type("UserService", Presence.MATCHED, method("activeNames", Presence.REMOVED), method("initials", Presence.REMOVED), supertypes = null)),
            "UserBase.java" to file(type("UserBase", Presence.ADDED, method("activeNames", Presence.ADDED), method("initials", Presence.ADDED), supertypes = null)),
        )
        assertEquals(2, set.pairs.size)
        assertTrue(set.groups.isEmpty())
    }

    @Test
    fun `test relationships 15 R16 a move from a type without supertypes does not count toward an extracted class`() {
        val set = set(
            // Legacy records no supertypes on the old side, so it is no source, though it owns its removed member.
            "Legacy.java" to file(type("Legacy", Presence.MATCHED, method("format", Presence.REMOVED), supertypes = emptyList(), oldSupertypes = null)),
            "OrderService.java" to file(type("OrderService", Presence.MATCHED, method("label", Presence.REMOVED))),
            "OrderFormatter.java" to file(type("OrderFormatter", Presence.ADDED, method("format", Presence.ADDED), method("label", Presence.ADDED))),
        )
        assertEquals(2, set.pairs.size)
        assertTrue("only one eligible member", set.groups.isEmpty())
    }

    @Test
    fun `test relationships 15 R11 every file a group's members come from is read for the popup`() {
        val set = superclass()
        val link = set.row(2, "UserBase").crossFileLinks.single()
        assertEquals(listOf(1 to true, 0 to true, 2 to false), CompareWithOriginal.groupTexts(link))
        assertEquals(listOf(0 to true, 2 to false), CompareWithOriginal.groupTexts(set.row(0, "UserService").crossFileLinks.single()))
    }

    @Test
    fun `test relationships 15 R3 an interface name that two files declare makes no group`() {
        val base = extractedInterface()
        val twin = "other/Named.java" to file(type("Named", Presence.ADDED, Decl(DeclarationKind.METHOD, "activeNames", Presence.ADDED, "String activeNames();"), kind = DeclarationKind.INTERFACE))
        val set = set(*(base.paths.zip(base.fixtures) + twin).toTypedArray())
        assertTrue(set.groups.isEmpty())
    }

    @Test
    fun `test relationships 15 R1 R11 a member pulled up from a trait is no member of the group`() {
        val set = set(
            "UserService.java" to file(type("UserService", Presence.MATCHED, method("activeNames", Presence.REMOVED), supertypes = listOf("UserBase"), oldSupertypes = emptyList())),
            "Named.java" to file(type("Named", Presence.MATCHED, method("initials", Presence.REMOVED), kind = DeclarationKind.TRAIT, supertypes = listOf("UserBase"), oldSupertypes = emptyList())),
            "UserBase.java" to file(type("UserBase", Presence.ADDED, method("activeNames", Presence.ADDED), method("initials", Presence.ADDED))),
        )
        assertEquals(2, set.pairs.count { it.kind == MoveKind.PULL_UP })
        val group = set.groups.single()
        assertEquals(1, group.members.size)
        val link = set.row(2, "UserBase").crossFileLinks.single()
        assertEquals("extracted superclass from UserService", link.note)
        assertEquals(body("activeNames"), sides(set, link).oldCode)
    }

    @Test
    fun `test relationships 15 R2 one member moved as two pairs counts once`() {
        val set = extractedClass(listOf("format", "label"))
        val one = set.pairs.first()
        // Two pairs that share their added end are one member, so they make no extracted class.
        val twice = listOf(one, one.copy(removedIndex = set.pairs.last().removedIndex))
        assertTrue(CrossFileMoves.matchGroups(set.files, set.candidates, set.types, twice).isEmpty())
        assertEquals(1, CrossFileMoves.matchGroups(set.files, set.candidates, set.types, set.pairs).size)
    }

    @Test
    fun `test relationships 15 R15 the trees match a change set whose implementers have no candidates`() {
        val set = extractedInterface()
        assertTrue(set.candidates.take(2).all { it.isEmpty() })
        val summaries = set.scanned.map { io.github.agadek.smartdiff.ui.changes.FileSummary("", emptyList(), candidates = it.candidates, types = it.types) }
        assertTrue(io.github.agadek.smartdiff.ui.changes.CrossFileMoveService.mayLink(summaries))
        assertTrue("one file alone links nothing", !io.github.agadek.smartdiff.ui.changes.CrossFileMoveService.mayLink(summaries.takeLast(1)))
    }

    @Test
    fun `test relationships 15 R13 a source's popup takes only its own members when two sources share a file`() {
        val set = set(
            "Users.kt" to file(
                type("UserService", Presence.MATCHED, method("activeNames", Presence.REMOVED), supertypes = listOf("UserBase"), oldSupertypes = emptyList()),
                type("UserAudit", Presence.MATCHED, method("initials", Presence.REMOVED), supertypes = listOf("UserBase"), oldSupertypes = emptyList()),
            ),
            "UserBase.kt" to file(type("UserBase", Presence.ADDED, method("activeNames", Presence.ADDED), method("initials", Presence.ADDED))),
        )
        assertEquals(2, set.groups.single().sources.size)
        assertEquals(body("activeNames"), sides(set, set.row(0, "UserService").crossFileLinks.single()).oldCode)
        assertEquals(body("initials"), sides(set, set.row(0, "UserAudit").crossFileLinks.single()).oldCode)
    }

    @Test
    fun `test relationships 15 R18 labels stay and rows without links are the same rows`() {
        val set = superclass()
        assertEquals(listOf(Tag.ADDED), set.row(2, "UserBase").tags)
        val rows = items(set.fixtures[0])
        assertSame(rows, CrossFileMoves.annotate(rows, emptyMap()))
        assertNull(rows.single().crossFileMove)
    }
}
