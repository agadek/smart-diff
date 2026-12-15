package io.github.agadek.smartdiff.engine.declarations.psi.php

import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.util.ThrowableComputable
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.declarations.psi.DeclarationEngine

/** Import-only file region changes of PHP (outline/25 R17 to R20, R25): the import blocks the engine reports. */
class PhpImportOnlyEngineTest : BasePlatformTestCase() {

    private fun compare(old: String, new: String, language: String, file: String): ComparisonResult {
        val result = ReadAction.compute(ThrowableComputable<ComparisonResult, RuntimeException> {
            DeclarationEngine(ProjectManager.getInstance().defaultProject)
                .compare(ComparisonRequest(old, new, language, file), Cancellation.NONE)
        })
        assertEquals(Status.ANALYZED, result.status)
        return result
    }

    /** The text of the old blocks, then of the new blocks, that the engine reports for the file region change. */
    private fun blocks(old: String, new: String, language: String = "PHP", file: String = "a.php"): Pair<List<String>, List<String>> {
        val pairs = compare(old, new, language, file).fileRegion?.importOnlyBlocks.orEmpty()
        return pairs.mapNotNull { it.old }.map { old.substring(it.start, it.end).trim() } to
            pairs.mapNotNull { it.new }.map { new.substring(it.start, it.end).trim() }
    }

    private fun assertNoBlocks(old: String, new: String, language: String = "PHP", file: String = "a.php") {
        val (oldBlocks, newBlocks) = blocks(old, new, language, file)
        assertTrue("no import fold, got $oldBlocks and $newBlocks", oldBlocks.isEmpty() && newBlocks.isEmpty())
    }

    // outline/25 R17, R19
    fun `test outline 25 R17 R19 PHP use imports are import-only`() {
        val old = "<?php\nuse App\\Model\\User;\nuse function App\\helper;\n\nfunction f() { return 1; }\n"
        val new = "<?php\nuse App\\Model\\Person as P;\nuse function App\\helper;\nuse const App\\LIMIT;\n\nfunction f() { return 1; }\n"
        val (oldBlocks, newBlocks) = blocks(old, new)
        assertEquals(listOf("use App\\Model\\User;\nuse function App\\helper;"), oldBlocks)
        assertEquals(listOf("use App\\Model\\Person as P;\nuse function App\\helper;\nuse const App\\LIMIT;"), newBlocks)
    }

    // outline/25 R19
    fun `test outline 25 R19 reordered PHP use imports are import-only`() {
        val (oldBlocks, newBlocks) = blocks(
            "<?php\nuse A\\B;\nuse C\\D;\n\nfunction f() { return 1; }\n",
            "<?php\nuse C\\D;\nuse A\\B;\n\nfunction f() { return 1; }\n",
        )
        assertEquals(1, oldBlocks.size)
        assertEquals(1, newBlocks.size)
    }

    // outline/25 R20
    fun `test outline 25 R20 a changed top-level statement next to a use change is not import-only in PHP`() {
        assertNoBlocks(
            "<?php\nuse A\\B;\n\nrun(1);\n\nfunction f() { return 1; }\n",
            "<?php\nuse A\\C;\n\nrun(2);\n\nfunction f() { return 1; }\n",
        )
    }

    // outline/25 R18, R28
    fun `test outline 25 R18 a use inside a named namespace belongs to the namespace and reports no block`() {
        assertNoBlocks(
            "<?php\nnamespace App;\n\nuse A\\B;\n\nfunction f() { return 1; }\n",
            "<?php\nnamespace App;\n\nuse A\\C;\n\nfunction f() { return 1; }\n",
        )
    }
}
