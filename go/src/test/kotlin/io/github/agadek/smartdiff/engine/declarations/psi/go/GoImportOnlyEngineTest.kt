package io.github.agadek.smartdiff.engine.declarations.psi.go

import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.util.ThrowableComputable
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.declarations.psi.DeclarationEngine

/** Import-only file region changes of Go (outline/25 R17 to R20, R25): the import blocks the engine reports. */
class GoImportOnlyEngineTest : BasePlatformTestCase() {

    private fun compare(old: String, new: String, language: String, file: String): ComparisonResult {
        val result = ReadAction.compute(ThrowableComputable<ComparisonResult, RuntimeException> {
            DeclarationEngine(ProjectManager.getInstance().defaultProject)
                .compare(ComparisonRequest(old, new, language, file), Cancellation.NONE)
        })
        assertEquals(Status.ANALYZED, result.status)
        return result
    }

    /** The text of the old blocks, then of the new blocks, that the engine reports for the file region change. */
    private fun blocks(old: String, new: String, language: String = "go", file: String = "a.go"): Pair<List<String>, List<String>> {
        val pairs = compare(old, new, language, file).fileRegion?.importOnlyBlocks.orEmpty()
        return pairs.mapNotNull { it.old }.map { old.substring(it.start, it.end).trim() } to
            pairs.mapNotNull { it.new }.map { new.substring(it.start, it.end).trim() }
    }

    private fun assertNoBlocks(old: String, new: String, language: String = "go", file: String = "a.go") {
        val (oldBlocks, newBlocks) = blocks(old, new, language, file)
        assertTrue("no import fold, got $oldBlocks and $newBlocks", oldBlocks.isEmpty() && newBlocks.isEmpty())
    }

    // outline/25 R17, R18, R19
    fun `test outline 25 R17 R19 Go imports, single and parenthesized, are import-only`() {
        val old = "package p\n\nimport \"os\"\nimport (\n\t\"fmt\"\n\t\"strings\"\n)\n\nfunc f() int { return 1 }\n"
        val new = "package p\n\nimport \"os\"\nimport (\n\t\"io\"\n\tstr \"strings\"\n\t\"sort\"\n)\n\nfunc f() int { return 1 }\n"
        val (oldBlocks, newBlocks) = blocks(old, new)
        assertEquals(listOf("import \"os\"\nimport (\n\t\"fmt\"\n\t\"strings\"\n)"), oldBlocks)
        assertEquals(listOf("import \"os\"\nimport (\n\t\"io\"\n\tstr \"strings\"\n\t\"sort\"\n)"), newBlocks)
    }

    // outline/25 R19
    fun `test outline 25 R19 reordered Go imports are import-only`() {
        val old = "package p\n\nimport (\n\t\"a\"\n\t\"b\"\n)\n\nfunc f() {}\n"
        val new = "package p\n\nimport (\n\t\"b\"\n\t\"a\"\n)\n\nfunc f() {}\n"
        val (oldBlocks, newBlocks) = blocks(old, new)
        assertEquals(1, oldBlocks.size)
        assertEquals(1, newBlocks.size)
    }

    // outline/25 R20
    fun `test outline 25 R20 a changed package clause next to an import change is not import-only in Go`() {
        assertNoBlocks("package p\n\nimport \"a\"\n\nfunc f() {}\n", "package q\n\nimport \"b\"\n\nfunc f() {}\n")
    }

    // outline/25 R25
    fun `test outline 25 R25 a Go file that gains its first import has only a new block`() {
        val (oldBlocks, newBlocks) = blocks("package p\n\nfunc f() {}\n", "package p\n\nimport \"a\"\nimport \"b\"\n\nfunc f() {}\n")
        assertEquals(emptyList<String>(), oldBlocks)
        assertEquals(listOf("import \"a\"\nimport \"b\""), newBlocks)
    }
}
