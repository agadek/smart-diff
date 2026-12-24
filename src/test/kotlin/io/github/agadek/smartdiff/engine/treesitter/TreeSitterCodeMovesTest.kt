package io.github.agadek.smartdiff.engine.treesitter

import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Content
import io.github.agadek.smartdiff.engine.api.Evidence
import io.github.agadek.smartdiff.engine.api.LanguageIds
import io.github.agadek.smartdiff.engine.api.Relationship
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.declarations.model.Declaration
import io.github.agadek.smartdiff.engine.treesitter.TreeSitterTrees.Companion.all
import java.io.File
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Changed runs (declarations/10 R24, R25) and code moves (relationships/08 R22, R29, R30) for the Tree-sitter languages,
 * with the helper the build made.
 */
class TreeSitterCodeMovesTest {
    private val engine = TreeSitterEngine(TreeSitterHelpers { Path.of(System.getProperty(TreeSitterHelpers.HELPER_PROPERTY)) }, enabled = { true })

    /** One language's samples: a function with a local variable `size`, written as each test needs it. */
    private class Sample(
        val language: String,
        val directory: String,
        val extension: String,
        val area: String,
        /** [area] reformatted: indentation and spaces changed, and in C#, C and C++ joined onto fewer lines. */
        val reformatted: String,
        /** [area] with a syntax error inside the function. */
        val broken: String,
        /** The name the function has in the outline. */
        val function: String,
        /** A short statement that fits in the fixtures' `process`. */
        val short: String,
    )

    private val samples = listOf(
        Sample(
            LanguageIds.TREE_SITTER_SWIFT, "swift", "swift",
            area = "func area(width: Int, height: Int) -> Int {\n    let size = width * height\n    print(size)\n    return size\n}\n",
            // Swift reads spaces around an operator, so only indentation and the spaces inside parentheses change.
            reformatted = "func area(width: Int, height: Int) -> Int {\n  let size = width * height\n  print( size )\n  return size\n}\n",
            broken = "func area(width: Int, height: Int) -> Int {\n    let size = width * )\n    print(size)\n    return size\n}\n",
            function = "area",
            short = "        audit.log(order)\n",
        ),
        Sample(
            LanguageIds.TREE_SITTER_C_SHARP, "c-sharp", "cs",
            area = "class Shapes\n{\n    int Area(int width, int height)\n    {\n        var size = width * height;\n        Print(size);\n        return size;\n    }\n}\n",
            reformatted = "class Shapes\n{\n    int Area(int width, int height) {\n        var size = width*height; Print( size );\n        return size;\n    }\n}\n",
            broken = "class Shapes\n{\n    int Area(int width, int height)\n    {\n        var size = width * ;\n        Print(size);\n        return size;\n    }\n}\n",
            function = "Area",
            short = "        audit.Log(order);\n",
        ),
        Sample(
            LanguageIds.TREE_SITTER_C, "c", "c",
            area = "int area(int width, int height) {\n    int size = width * height;\n    print(size);\n    return size;\n}\n",
            reformatted = "int area(int width, int height)\n{\n  int size = width*height; print( size );\n  return size;\n}\n",
            broken = "int area(int width, int height) {\n    int size = width * ;\n    print(size);\n    return size;\n}\n",
            function = "area",
            short = "    audit_log(order);\n",
        ),
        Sample(
            LanguageIds.TREE_SITTER_CPP, "cpp", "cpp",
            area = "int area(int width, int height) {\n    auto size = width * height;\n    print(size);\n    return size;\n}\n",
            reformatted = "int area(int width, int height)\n{\n  auto size = width*height; print( size );\n  return size;\n}\n",
            broken = "int area(int width, int height) {\n    auto size = width * ;\n    print(size);\n    return size;\n}\n",
            function = "area",
            short = "    audit_.log(order);\n",
        ),
    )

    private fun compare(old: String, new: String, language: String): ComparisonResult =
        engine.compare(ComparisonRequest(old, new, language), Cancellation.NONE)

    private fun node(result: ComparisonResult, name: String): ChangeNode {
        fun find(nodes: List<ChangeNode>): ChangeNode? = nodes.firstNotNullOfOrNull { node ->
            if ((node.subject as? Subject.Declaration)?.name == name) node else find(node.children)
        }
        return find(result.changes) ?: error("no node $name in ${result.changes}")
    }

    private fun codeMoves(result: ComparisonResult): List<Relationship> =
        result.relationships.filter { RelationshipKind.CODE_MOVE in it.kinds }

    private fun Relationship.sourceName() = (old.single().subject as Subject.Declaration).name
    private fun Relationship.targetName() = (new.single().subject as Subject.Declaration).name
    private fun Relationship.content() = evidence.filterIsInstance<Evidence.Content>().single()

    private fun fixture(sample: Sample, case: String, side: String) =
        File("src/test/testData/declarations/code-moves/${sample.directory}/$case/$side.${sample.extension}").readText()

    private fun function(sample: Sample, text: String): Declaration =
        engine.trees(ComparisonRequest(text, text, sample.language), Cancellation.NONE)!!.first.all().single { it.name == sample.function }

    // declarations/10-fine-grained-differencing R24, R6, R8
    @Test
    fun `a renamed local variable gives changed runs only on its occurrences`() {
        for (sample in samples) {
            val new = sample.area.replace("size", "surface")
            val result = compare(sample.area, new, sample.language)
            val area = node(result, sample.function)
            assertEquals(sample.language, Content.CHANGED, area.content)
            assertTrue(sample.language, area.comparedByTokens)
            assertEquals(sample.language, 3, area.changedRuns.size)
            for (run in area.changedRuns) {
                assertEquals(sample.language, "size", sample.area.substring(run.old!!.start, run.old!!.end))
                assertEquals(sample.language, "surface", new.substring(run.new!!.start, run.new!!.end))
            }
        }
    }

    // declarations/10-fine-grained-differencing R24, R26
    @Test
    fun `a one-word change in a string highlights that word`() {
        for (sample in samples) {
            val old = sample.area.replace("rint(size)", "rint(\"total size\")")
            val new = sample.area.replace("rint(size)", "rint(\"total area\")")
            val area = node(compare(old, new, sample.language), sample.function)
            assertEquals(sample.language, 1, area.changedRuns.size)
            val run = area.highlightedRuns.single()
            assertEquals(sample.language, "size", old.substring(run.old!!.start, run.old!!.end))
            assertEquals(sample.language, "area", new.substring(run.new!!.start, run.new!!.end))
        }
    }

    // declarations/10-fine-grained-differencing R24, R2, R4
    @Test
    fun `a reformatted function is formatting-only with no changed runs`() {
        for (sample in samples) {
            val area = node(compare(sample.area, sample.reformatted, sample.language), sample.function)
            assertEquals(sample.language, Content.FORMATTING_ONLY, area.content)
            assertTrue(sample.language, area.comparedByTokens)
            assertTrue(sample.language, area.changedRuns.isEmpty())
        }
    }

    // declarations/10-fine-grained-differencing R24, R9
    @Test
    fun `a function with a parse error has no changed runs`() {
        for (sample in samples) {
            val area = node(compare(sample.area, sample.broken, sample.language), sample.function)
            assertFalse(sample.language, area.comparedByTokens)
            assertTrue(sample.language, area.changedRuns.isEmpty())
        }
    }

    // declarations/10-fine-grained-differencing R24, R2: the file region is compared by tokens too
    @Test
    fun `a changed file region gets changed runs`() {
        val old = "#include \"order.h\"\n#include <stdio.h>\n\nint area(int w, int h) { return w * h; }\n"
        val new = old.replace("<stdio.h>", "<stdlib.h>")
        val region = compare(old, new, LanguageIds.TREE_SITTER_C).fileRegion!!
        assertTrue(region.comparedByTokens)
        val run = region.changedRuns.single()
        assertEquals("stdio.h", old.substring(run.old!!.start, run.old!!.end).trim('<', '>'))
    }

    // declarations/10-fine-grained-differencing R25: a recovered function keeps its changed runs while the masked text is equal
    @Test
    fun `a function parsed with macro recovery gets changed runs when its masked text is the same`() {
        val old = "FMT_BEGIN_NAMESPACE\nFMT_API int area(int width, int height) {\n    int size = width * height;\n    return size;\n}\nFMT_END_NAMESPACE\n"
        val new = old.replace("size", "surface")
        val result = compare(old, new, LanguageIds.TREE_SITTER_CPP)
        val area = node(result, "area")
        assertEquals("FMT_API", function(samples[3], old).maskedText)
        assertTrue(area.comparedByTokens)
        assertEquals(2, area.changedRuns.size)
        for (run in area.changedRuns) assertEquals("size", old.substring(run.old!!.start, run.old!!.end))
    }

    // declarations/10-fine-grained-differencing R25: a change in source that macro recovery masked gives no changed runs
    @Test
    fun `a function whose masked text differs has no changed runs`() {
        val old = "FMT_BEGIN_NAMESPACE\nFMT_API int area(int width, int height) {\n    int size = width * height;\n    return size;\n}\nFMT_END_NAMESPACE\n"
        val new = old.replace("FMT_API", "FMT_EXPORT")
        val area = node(compare(old, new, LanguageIds.TREE_SITTER_CPP), "area")
        assertEquals(Content.CHANGED, area.content)
        assertFalse(area.comparedByTokens)
        assertTrue(area.changedRuns.isEmpty())
    }

    // relationships/08-moves-inside-declarations R29: each grammar's statements, with the node type as their kind
    @Test
    fun `statements are the children of each grammar's code blocks`() {
        val kinds = samples.associate { sample -> sample.language to function(sample, sample.area).statements.map { it.kind } }
        assertEquals(listOf("property_declaration", "call_expression", "control_transfer_statement"), kinds[LanguageIds.TREE_SITTER_SWIFT])
        assertEquals(listOf("local_declaration_statement", "expression_statement", "return_statement"), kinds[LanguageIds.TREE_SITTER_C_SHARP])
        assertEquals(listOf("declaration", "expression_statement", "return_statement"), kinds[LanguageIds.TREE_SITTER_C])
        assertEquals(listOf("declaration", "expression_statement", "return_statement"), kinds[LanguageIds.TREE_SITTER_CPP])
        for (sample in samples) {
            val statements = function(sample, sample.area).statements
            assertEquals(sample.language, listOf(0, 1, 2), statements.map { it.index })
            assertTrue(sample.language, statements.all { it.parent == null && it.block == 0 })
        }
    }

    // relationships/08-moves-inside-declarations R29: a statement nested in another names its parent and its own block
    @Test
    fun `a nested statement names its parent statement`() {
        for (sample in samples) {
            val text = fixture(sample, "reordered-block", "old")
            val statements = engine.trees(ComparisonRequest(text, text, sample.language), Cancellation.NONE)!!
                .first.all().single { it.name.endsWith("process") || it.name == "Process" }.statements
            val nested = statements.filter { it.parent != null }
            assertTrue(sample.language, nested.isNotEmpty())
            for (statement in nested) {
                val parent = statements[statement.parent!!]
                assertTrue(sample.language, statement.range.start >= parent.range.start && statement.range.end <= parent.range.end)
                assertNotEquals(sample.language, parent.block, statement.block)
            }
        }
    }

    // relationships/08-moves-inside-declarations R30: a local function or type separates the statements around it, and
    // its body's statements are the enclosing function's, in a block of their own, as a closure's are
    @Test
    fun `a local function is no statement and separates the statements around it`() {
        val swift = "func f() {\n    first()\n    func local() { inner() }\n    second()\n}\n"
        val swiftStatements = engine.trees(ComparisonRequest(swift, swift, LanguageIds.TREE_SITTER_SWIFT), Cancellation.NONE)!!
            .first.all().single { it.name == "f" }.statements
        val swiftOuter = swiftStatements.filter { it.block == 0 }
        assertEquals(listOf("first()", "second()"), swiftOuter.map { swift.substring(it.range.start, it.range.end) })
        assertEquals(listOf(0, 2), swiftOuter.map { it.index })
        assertEquals(listOf("inner()"), swiftStatements.filter { it.block != 0 }.map { swift.substring(it.range.start, it.range.end) })
        val cs = "class A\n{\n    void F()\n    {\n        First();\n        int Local() { return 1; }\n        Second();\n    }\n}\n"
        val csStatements = engine.trees(ComparisonRequest(cs, cs, LanguageIds.TREE_SITTER_C_SHARP), Cancellation.NONE)!!
            .first.all().single { it.name == "F" }.statements
        val csOuter = csStatements.filter { it.block == 0 }
        assertEquals(listOf("First();", "Second();"), csOuter.map { cs.substring(it.range.start, it.range.end) })
        assertEquals(listOf(0, 2), csOuter.map { it.index })
        assertEquals(listOf("return 1;"), csStatements.filter { it.block != 0 }.map { cs.substring(it.range.start, it.range.end) })
    }

    // relationships/08-moves-inside-declarations R30: a directive separates statements, and an #if branch is its own block
    @Test
    fun `a directive in a C function body separates statements and a branch is a block of its own`() {
        val text = "void f(void) {\n    first();\n#define X 1\n    second();\n#ifdef DEBUG\n    third();\n    fourth();\n#endif\n}\n"
        val statements = engine.trees(ComparisonRequest(text, text, LanguageIds.TREE_SITTER_C), Cancellation.NONE)!!
            .first.all().single { it.name == "f" }.statements
        assertEquals(4, statements.size)
        val (first, second, third, fourth) = statements
        assertEquals(first.block, second.block)
        assertEquals("the #define line lies between them", 2, second.index - first.index)
        assertNotEquals(first.block, third.block)
        assertEquals(third.block, fourth.block)
        assertEquals(1, fourth.index - third.index)
    }

    // relationships/08-moves-inside-declarations R30: source that macro recovery masked separates the statements around it
    @Test
    fun `masked source in a recovered C function body separates statements`() {
        val text = "int f(int x) {\n    first();\n#ifdef WIN32\n    second();\n#else\n    other();\n#endif\n    third();\n}\nFMT_BEGIN_NAMESPACE\n"
        val (tree, _) = engine.trees(ComparisonRequest(text, text, LanguageIds.TREE_SITTER_C), Cancellation.NONE)!!
        val statements = tree.all().single { it.name == "f" }.statements
        assertEquals(listOf("first();", "second();", "third();"), statements.map { text.substring(it.range.start, it.range.end) })
        assertTrue("masked directives lie between them", statements.zipWithNext().all { (a, b) -> b.index - a.index > 1 })
    }

    // relationships/08-moves-inside-declarations R2, R3, R22, R29
    @Test
    fun `a block reordered in one function is one code move`() {
        for (sample in samples) {
            val result = compare(fixture(sample, "reordered-block", "old"), fixture(sample, "reordered-block", "new"), sample.language)
            val move = codeMoves(result).single()
            assertEquals(sample.language, move.sourceName(), move.targetName())
            assertTrue(sample.language, move.targetName().endsWith("process") || move.targetName() == "Process")
        }
    }

    // relationships/08-moves-inside-declarations R3, R7, R13, R22, R29: the moved loop takes its nested statement with it
    @Test
    fun `a block moved between two functions is one code move with its nested statements`() {
        for (sample in samples) {
            val case = if (sample.language == LanguageIds.TREE_SITTER_SWIFT || sample.language == LanguageIds.TREE_SITTER_C_SHARP) {
                "moved-between-methods"
            } else {
                "moved-between-functions"
            }
            val old = fixture(sample, case, "old")
            val result = compare(old, fixture(sample, case, "new"), sample.language)
            val move = codeMoves(result).single()
            assertNotEquals(sample.language, move.sourceName(), move.targetName())
            assertTrue(sample.language, move.targetName().endsWith("finish") || move.targetName() == "Finish")
            val moved = old.substring(move.content().oldRange.start, move.content().oldRange.end)
            assertTrue(sample.language + ": " + moved, moved.trimStart().startsWith("for"))
            assertTrue(sample.language + ": " + moved, moved.trimEnd().endsWith("}"))
        }
    }

    // relationships/08-moves-inside-declarations R4, R29: a short statement moved alone is no code move
    @Test
    fun `a short statement moved alone is no code move`() {
        for (sample in samples) {
            val old = fixture(sample, "reordered-block", "old")
            val new = fixture(sample, "reordered-block", "new")
            val moved = movedBlock(old, new)
            val shortOld = old.replace(moved, sample.short)
            val shortNew = new.replace(moved, sample.short)
            assertTrue(sample.language, codeMoves(compare(shortOld, shortNew, sample.language)).isEmpty())
            assertEquals(sample.language, 1, codeMoves(compare(old, new, sample.language)).size)
        }
    }

    // relationships/08-moves-inside-declarations R6: a block copied to a second place and kept is no code move
    @Test
    fun `a duplicated block is no code move`() {
        for (sample in samples) {
            val result = compare(fixture(sample, "duplicated-block", "old"), fixture(sample, "duplicated-block", "new"), sample.language)
            assertTrue(sample.language, codeMoves(result).isEmpty())
        }
    }

    // relationships/08-moves-inside-declarations R2, R30: two statements with a directive between them are two runs
    @Test
    fun `statements moved with a directive between them are two code moves`() {
        val sample = samples[2]
        val result = compare(fixture(sample, "directive-between-statements", "old"), fixture(sample, "directive-between-statements", "new"), sample.language)
        assertEquals(2, codeMoves(result).size)
    }

    /** The block that moved to the start of `process`: the new side's lines from the first difference to the old block's end. */
    private fun movedBlock(old: String, new: String): String {
        val newLines = new.lines()
        val oldLines = old.lines()
        val start = newLines.indices.first { newLines[it] != oldLines[it] }
        // The block ends where the new side's lines meet the old side's first differing line again.
        val end = (start until newLines.size).first { newLines[it] == oldLines[start] }
        return newLines.subList(start, end).joinToString("\n", postfix = "\n")
    }
}
