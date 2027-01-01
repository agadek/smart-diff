package io.github.agadek.smartdiff.relationships

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.relationships.CrossFileBenchmark.CaseResult
import io.github.agadek.smartdiff.relationships.CrossFileBenchmark.End
import io.github.agadek.smartdiff.relationships.CrossFileBenchmark.Group
import io.github.agadek.smartdiff.relationships.CrossFileBenchmark.GroupKind
import io.github.agadek.smartdiff.relationships.CrossFileBenchmark.Label
import io.github.agadek.smartdiff.relationships.CrossFileBenchmark.Link
import io.github.agadek.smartdiff.relationships.CrossFileBenchmark.LinkKind
import java.io.File
import java.nio.file.Files

/** relationships/13-cross-file-benchmark: the checked-in run and gate, labels, scoring, reports and the baseline. */
class CrossFileBenchmarkTest : BasePlatformTestCase() {

    fun `test relationships 13 R1 R13 R17 R18 R19 R21 R22 R23 the checked-in cases run and pass the gate and are reported`() {
        val output = File(CrossFileBenchmark.DEFAULT_OUTPUT)
        val report = CrossFileBenchmark.run(output = output)
        assertEquals("every checked-in case runs", CrossFileBenchmark.caseFolders().size, report.cases.size)
        assertEquals(emptyList<String>(), report.failures)
        val markdown = File(output, "report.md").readText()
        assertTrue(markdown.contains("Engine version: ${report.engineVersion}"))
        assertTrue(markdown.contains("Corpus revision: ${report.corpusRevision}"))
        for (section in listOf("Wrong links", "Wrong kinds", "Wrong groups", "Missed links", "Missed kinds", "Missed groups")) {
            assertTrue(section, markdown.contains("## $section"))
        }
        assertEquals(setOf("held-out", "tuning"), report.bySplit.keys)
        assertEquals(CrossFileBenchmark.CORPORA.toSet(), report.byCorpus.keys)
        assertEquals(CrossFileBenchmark.CATEGORIES.toSet(), report.byCategory.keys)
        val json = File(output, "report.json").readText()
        for (kind in LinkKind.entries.map { it.name } + GroupKind.entries.map { it.name }) assertTrue(kind, json.contains("\"$kind\""))
    }

    fun `test relationships 13 R17 a precision or recall with nothing to divide is n a`() {
        assertEquals("n/a", CrossFileBenchmark.Counts().precision)
        assertEquals("n/a", CrossFileBenchmark.Counts().recall)
        assertEquals("0.500", CrossFileBenchmark.Counts(tp = 1, fp = 1).precision)
        assertEquals("1.000", CrossFileBenchmark.Counts(tp = 1, fp = 1).recall)
    }

    fun `test relationships 13 R2 R3 R4 a method moved into an added file is found end to end`() {
        val root = Files.createTempDirectory("cross-file-cases").toFile()
        val output = Files.createTempDirectory("cross-file-report").toFile()
        try {
            val case = File(root, "java/relationships/cross-file/move-method-1")
            write(File(case, "old/OrderService.java"), SERVICE_WITH_METHOD)
            write(File(case, "new/OrderService.java"), SERVICE_WITHOUT_METHOD)
            write(File(case, "new/repository/OrderRepository.java"), REPOSITORY)
            write(File(case, "old/Obsolete.java"), "class Obsolete {\n}\n")
            write(File(case, "label.yaml"), MOVE_LABEL)
            val report = CrossFileBenchmark.run(root, output, File(root, "none.json"), listOf("java"))
            val links = report.cases.single().links
            assertEquals(1, links.size)
            assertEquals(setOf(LinkKind.MOVE), links.single().kinds)
            assertEquals(End("OrderService.java", "class OrderService", DeclarationKind.METHOD, "findByCustomer"), links.single().old.copy(signature = null))
            assertEquals("repository/OrderRepository.java", links.single().new.file)
            assertEquals("class OrderRepository", links.single().new.path)
            val score = report.scores.single()
            assertEquals(1, score.metrics.links.getValue(LinkKind.MOVE).tp)
            assertTrue(score.wrong.isEmpty())
            assertTrue(score.missedLinks.isEmpty())
        } finally {
            root.deleteRecursively()
            output.deleteRecursively()
        }
    }

    fun `test relationships 13 R5 R6 R7 R8 R9 a label names links groups and ends`() {
        val file = File.createTempFile("label", ".yaml")
        try {
            file.writeText(GROUP_LABEL)
            val label = CrossFileBenchmark.parseLabel(file)
            assertEquals("java/extract-class-1", label.id)
            assertEquals(RelationshipBenchmark.Split.HELD_OUT, label.split)
            assertEquals(setOf(LinkKind.MOVE), label.links.single().kinds)
            assertNull("a signature is optional", label.links.single().old.signature)
            val group = label.groups.single()
            assertEquals(GroupKind.EXTRACTED_CLASS, group.kind)
            assertEquals("PriceCalculator", group.target.name)
            assertEquals(listOf("OrderService"), group.sources.map { it.name })
        } finally {
            file.delete()
        }
    }

    fun `test relationships 13 R7 an end with a signature matches only that signature`() {
        val any = end("a")
        val typed = end("a").copy(signature = "(String)")
        assertTrue(any.matches(typed.copy(signature = "int")))
        assertTrue(typed.matches(typed.copy(signature = "String")))
        assertFalse(typed.matches(typed.copy(signature = "int")))
        assertTrue("no arguments is one signature", end("a").copy(signature = "()").matches(end("a").copy(signature = "")))
        assertFalse("another file is another end", any.matches(any.copy(file = "B.java")))
        assertFalse("another container is another end", any.matches(any.copy(path = "class B")))
    }

    fun `test relationships 13 R6 R8 R9 R23 an unknown kind category or corpus or a missing list fails with the label path`() {
        val file = File.createTempFile("label", ".yaml")
        try {
            for ((from, to) in listOf("kinds: [MOVE]" to "kinds: [RENAME]", "EXTRACTED_CLASS" to "EXTRACTED_MODULE", "extract-class" to "inline-class", "corpus: java" to "corpus: rust", "  groups:" to "  grouped:", "kinds: [MOVE]" to "kinds: MOVE")) {
                file.writeText(GROUP_LABEL.replace(from, to))
                val error = org.junit.Assert.assertThrows(IllegalArgumentException::class.java) { CrossFileBenchmark.parseLabel(file) }
                assertTrue(error.message, error.message!!.contains(file.path))
            }
        } finally {
            file.delete()
        }
    }

    fun `test relationships 13 R10 R14 R15 links are scored by their ends and kinds`() {
        val label = label(
            links = listOf(
                Link(setOf(LinkKind.MOVE, LinkKind.PULL_UP), end("a"), end("a", "Base.java")),
                Link(setOf(LinkKind.MOVE), end("b"), end("b", "Other.java")),
            ),
        )
        val score = CrossFileBenchmark.score(
            CaseResult(
                label,
                listOf(
                    Link(setOf(LinkKind.MOVE, LinkKind.PUSH_DOWN), end("a"), end("a", "Base.java")),
                    Link(setOf(LinkKind.MOVE), end("c"), end("c", "Other.java")),
                ),
            ),
        )
        val move = score.metrics.links.getValue(LinkKind.MOVE)
        assertEquals(1, move.tp)
        assertEquals("the unlisted link", 1, move.fp)
        assertEquals("the unreported link", 1, move.fn)
        assertEquals(1, score.metrics.links.getValue(LinkKind.PUSH_DOWN).fp)
        assertEquals(1, score.metrics.links.getValue(LinkKind.PULL_UP).fn)
        assertEquals(1, score.wrongLinks.size)
        assertEquals(1, score.wrongKinds.size)
        assertEquals(1, score.missedLinks.size)
        assertEquals(1, score.missedKinds.size)
        assertEquals(2, score.wrong.size)
    }

    fun `test relationships 13 R16 a group matches by kind target and the set of sources`() {
        val group = Group(GroupKind.EXTRACTED_SUPERCLASS, end("Base", "Base.java", kind = DeclarationKind.CLASS), listOf(end("A", kind = DeclarationKind.CLASS), end("B", "B.java", kind = DeclarationKind.CLASS)))
        val label = label(groups = listOf(group))
        val same = CrossFileBenchmark.score(CaseResult(label, emptyList(), listOf(group.copy(sources = group.sources.reversed()))))
        assertEquals(1, same.metrics.groups.getValue(GroupKind.EXTRACTED_SUPERCLASS).tp)
        assertTrue(same.wrong.isEmpty())
        val fewer = CrossFileBenchmark.score(CaseResult(label, emptyList(), listOf(group.copy(sources = group.sources.take(1)))))
        assertEquals(1, fewer.wrongGroups.size)
        assertEquals(1, fewer.missedGroups.size)
        val otherKind = CrossFileBenchmark.score(CaseResult(label, emptyList(), listOf(group.copy(kind = GroupKind.EXTRACTED_CLASS))))
        assertEquals(1, otherKind.metrics.groups.getValue(GroupKind.EXTRACTED_CLASS).fp)
        assertEquals(1, otherKind.metrics.groups.getValue(GroupKind.EXTRACTED_SUPERCLASS).fn)
    }

    fun `test relationships 13 R20 editing a label changes the corpus revision`() {
        val root = Files.createTempDirectory("cross-file-cases").toFile()
        try {
            val case = File(root, "java/relationships/cross-file/move-method-1")
            write(File(case, "old/OrderService.java"), SERVICE_WITH_METHOD)
            write(File(case, "label.yaml"), MOVE_LABEL)
            val before = CrossFileBenchmark.corpusRevision(listOf(case), root)
            write(File(case, "label.yaml"), MOVE_LABEL.replace("tuning", "held-out"))
            assertFalse(before == CrossFileBenchmark.corpusRevision(listOf(case), root))
        } finally {
            root.deleteRecursively()
        }
    }

    fun `test relationships 13 R21 the gate fails only on wrong findings the baseline lacks`() {
        val baseline = File.createTempFile("baseline", ".json")
        try {
            baseline.writeText("{ \"wrong\": [\"link a\"] }")
            assertEquals(emptyList<String>(), CrossFileBenchmark.gateFailures(listOf("link a"), baseline))
            assertEquals(listOf("new wrong kind b"), CrossFileBenchmark.gateFailures(listOf("link a", "kind b"), baseline))
            assertEquals(listOf("baseline not found: missing.json"), CrossFileBenchmark.gateFailures(emptyList(), File("missing.json")))
        } finally {
            baseline.delete()
        }
    }

    fun `test relationships 13 R12 R23 a category below the minimum is a shortfall`() {
        val labels = CrossFileBenchmark.CATEGORIES.flatMap { category -> List(3) { label().copy(category = category) } }
        assertEquals(emptyList<String>(), CrossFileBenchmark.shortfalls(labels, listOf("java")))
        val short = CrossFileBenchmark.shortfalls(labels.drop(1), listOf("java"))
        assertEquals(listOf("java move-class has 2 cases, fewer than 3"), short)
        assertEquals("every Kotlin category is short", CrossFileBenchmark.CATEGORIES.size, CrossFileBenchmark.shortfalls(labels, listOf("java", "kotlin")).size)
    }

    fun `test relationships 13 R11 the categories follow RefactoringMiner's list`() {
        assertEquals(
            listOf(
                "move-class", "move-method", "move-and-rename-method", "extract-and-move-method", "pull-up-method",
                "push-down-method", "extract-superclass", "extract-interface", "extract-class", "same-name-elsewhere",
            ),
            CrossFileBenchmark.CATEGORIES,
        )
        val labels = CrossFileBenchmark.caseFolders().map { CrossFileBenchmark.parseLabel(File(it, "label.yaml")) }
        assertTrue("same name elsewhere has no correct link", labels.filter { it.category == "same-name-elsewhere" }.all { it.links.isEmpty() && it.groups.isEmpty() })
    }

    fun `test relationships 13 R13 a tuning case has two sources or two targets where its category has them`() {
        val labels = CrossFileBenchmark.caseFolders().map { CrossFileBenchmark.parseLabel(File(it, "label.yaml")) }
        val manyToOne = { label: CrossFileBenchmark.Label -> label.links.size > 1 || label.groups.any { it.sources.size > 1 } }
        for ((key, cases) in labels.groupBy { it.corpus to it.category }.filterValues { cases -> cases.any(manyToOne) }) {
            assertTrue("$key has a tuning case with two sources or two targets", cases.any { it.split == RelationshipBenchmark.Split.TUNING && manyToOne(it) })
        }
    }

    fun `test relationships 13 R24 the baseline is checked in and recorded in VALIDATION`() {
        val baseline = File(CrossFileBenchmark.BASELINE)
        assertTrue("the baseline is checked in", baseline.isFile)
        val json = baseline.readText()
        assertTrue("the baseline has no shortfall", json.contains("\"shortfalls\": []"))
        val revision = Regex("\"corpusRevision\":\\s*\"([0-9a-f]+)\"").find(json)!!.groupValues[1]
        val validation = File("docs/VALIDATION.md").readText()
        assertTrue("VALIDATION.md records the baseline revision $revision", validation.contains(revision))
        assertTrue(validation.contains(CrossFileBenchmark.BASELINE))
    }

    fun `test relationships 13 R25 two runs give the same report apart from times`() {
        val first = Files.createTempDirectory("cross-file-first").toFile()
        val second = Files.createTempDirectory("cross-file-second").toFile()
        try {
            CrossFileBenchmark.run(output = first, corpora = listOf("java"))
            CrossFileBenchmark.run(output = second, corpora = listOf("java"))
            val time = Regex("\"(medianMillis|slowestMillis)\"\\s*:\\s*\\d+")
            assertEquals(File(first, "report.json").readText().replace(time, ""), File(second, "report.json").readText().replace(time, ""))
        } finally {
            first.deleteRecursively()
            second.deleteRecursively()
        }
    }

    private fun end(name: String, file: String = "A.java", kind: DeclarationKind = DeclarationKind.METHOD) =
        End(file, if (kind == DeclarationKind.CLASS) "" else "class ${file.removeSuffix(".java")}", kind, name)

    private fun label(links: List<Link> = emptyList(), groups: List<Group> = emptyList()) =
        Label("case-1", "java", "move-method", RelationshipBenchmark.Split.TUNING, links, groups)

    private fun write(file: File, text: String) {
        file.parentFile.mkdirs()
        file.writeText(text)
    }

    private companion object {
        val SERVICE_WITH_METHOD = """
            class OrderService {
                List<Order> findByCustomer(String customer) {
                    List<Order> found = new ArrayList<>();
                    for (Order order : orders) {
                        if (order.customer().equals(customer)) found.add(order);
                    }
                    return found;
                }

                int count() { return orders.size(); }
            }
        """.trimIndent() + "\n"

        val SERVICE_WITHOUT_METHOD = """
            class OrderService {
                int count() { return orders.size(); }
            }
        """.trimIndent() + "\n"

        val REPOSITORY = """
            package repository;

            class OrderRepository {
                List<Order> findByCustomer(String customer) {
                    List<Order> found = new ArrayList<>();
                    for (Order order : orders) {
                        if (order.customer().equals(customer)) found.add(order);
                    }
                    return found;
                }
            }
        """.trimIndent() + "\n"

        val MOVE_LABEL = """
            case: move-method-1
            corpus: java
            category: move-method
            split: tuning
            expected:
              links:
                - kinds: [MOVE]
                  old: { file: OrderService.java, path: "class OrderService", kind: METHOD, name: findByCustomer }
                  new: { file: repository/OrderRepository.java, path: "class OrderRepository", kind: METHOD, name: findByCustomer }
              groups: []
        """.trimIndent() + "\n"

        val GROUP_LABEL = """
            case: extract-class-1
            corpus: java
            category: extract-class
            split: held-out
            expected:
              links:
                - kinds: [MOVE]
                  old: { file: OrderService.java, path: "class OrderService", kind: METHOD, name: costFor }
                  new: { file: PriceCalculator.java, path: "class PriceCalculator", kind: METHOD, name: costFor }
              groups:
                - kind: EXTRACTED_CLASS
                  new: { file: PriceCalculator.java, path: "", kind: CLASS, name: PriceCalculator }
                  old:
                    - { file: OrderService.java, path: "", kind: CLASS, name: OrderService }
            notes: "One method moves into a new class."
        """.trimIndent() + "\n"
    }
}
