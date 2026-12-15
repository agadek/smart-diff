package io.github.agadek.smartdiff.engine.declarations.psi.javascript

import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.util.ThrowableComputable
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.declarations.psi.DeclarationEngine

/** Import-only file region changes of JavaScript and TypeScript (outline/25 R17 to R20, R25): the import blocks the engine reports. */
class JavaScriptImportOnlyEngineTest : BasePlatformTestCase() {

    private fun compare(old: String, new: String, language: String, file: String): ComparisonResult {
        val result = ReadAction.compute(ThrowableComputable<ComparisonResult, RuntimeException> {
            DeclarationEngine(ProjectManager.getInstance().defaultProject)
                .compare(ComparisonRequest(old, new, language, file), Cancellation.NONE)
        })
        assertEquals(Status.ANALYZED, result.status)
        return result
    }

    /** The text of the old blocks, then of the new blocks, that the engine reports for the file region change. */
    private fun blocks(old: String, new: String, language: String = "JavaScript", file: String = "a.js"): Pair<List<String>, List<String>> {
        val pairs = compare(old, new, language, file).fileRegion?.importOnlyBlocks.orEmpty()
        return pairs.mapNotNull { it.old }.map { old.substring(it.start, it.end).trim() } to
            pairs.mapNotNull { it.new }.map { new.substring(it.start, it.end).trim() }
    }

    private fun assertNoBlocks(old: String, new: String, language: String = "JavaScript", file: String = "a.js") {
        val (oldBlocks, newBlocks) = blocks(old, new, language, file)
        assertTrue("no import fold, got $oldBlocks and $newBlocks", oldBlocks.isEmpty() && newBlocks.isEmpty())
    }

    // outline/25 R17, R19
    fun `test outline 25 R17 R19 JavaScript imports are import-only`() {
        val old = "import a from 'a';\nimport { b } from 'b';\n\nexport function f() { return 1; }\n"
        val new = "import a from 'a';\nimport { c } from 'b';\nimport * as d from 'd';\n\nexport function f() { return 1; }\n"
        val (oldBlocks, newBlocks) = blocks(old, new)
        assertEquals(listOf("import a from 'a';\nimport { b } from 'b';"), oldBlocks)
        assertEquals(listOf("import a from 'a';\nimport { c } from 'b';\nimport * as d from 'd';"), newBlocks)
    }

    // outline/25 R17, R19
    fun `test outline 25 R17 R19 TypeScript import type is import-only`() {
        val old = "import type { A } from './a';\nimport { b } from './b';\n\nexport function f(): number { return 1; }\n"
        val new = "import type { B } from './a';\nimport { b } from './b';\n\nexport function f(): number { return 1; }\n"
        val (oldBlocks, newBlocks) = blocks(old, new, "TypeScript", "a.ts")
        assertEquals(1, oldBlocks.size)
        assertEquals(1, newBlocks.size)
    }

    // outline/25 R19
    fun `test outline 25 R19 reordered JavaScript and TypeScript imports are import-only`() {
        val old = "import a from 'a';\nimport b from 'b';\n\nexport function f() { return 1; }\n"
        val new = "import b from 'b';\nimport a from 'a';\n\nexport function f() { return 1; }\n"
        val (oldBlocks, newBlocks) = blocks(old, new)
        assertEquals(1, oldBlocks.size)
        assertEquals(1, newBlocks.size)
        val (oldTs, newTs) = blocks(old.replace("return 1", "return 1 as number"), new.replace("return 1", "return 1 as number"), "TypeScript", "a.ts")
        assertEquals(1, oldTs.size)
        assertEquals(1, newTs.size)
    }

    // outline/25 R18
    fun `test outline 25 R18 a dynamic import call is not a top-level import in JavaScript`() {
        // An import declaration is legal only at the top level of a module, so a dynamic `import()` call is the only nested case.
        assertNoBlocks(
            "import a from 'a';\n\nexport function f() { return import('x'); }\n",
            "import a from 'a';\n\nexport function f() { return import('y'); }\n",
        )
    }

    // outline/25 R20
    fun `test outline 25 R20 a changed require call next to an import change is not import-only in JavaScript`() {
        assertNoBlocks(
            "import a from 'a';\nrequire('x');\n\nexport function f() { return 1; }\n",
            "import b from 'b';\nrequire('y');\n\nexport function f() { return 1; }\n",
        )
    }

    // outline/25 R20
    fun `test outline 25 R20 a changed re-export next to an import change is not import-only in JavaScript`() {
        assertNoBlocks(
            "import a from 'a';\nexport { x } from './x';\n\nexport function f() { return 1; }\n",
            "import b from 'b';\nexport { x } from './y';\n\nexport function f() { return 1; }\n",
        )
    }

    // outline/25 R20
    fun `test outline 25 R20 a changed top-level statement next to an import change is not import-only in JavaScript`() {
        assertNoBlocks(
            "import a from 'a';\n\nconfigure(1);\n\nexport function f() { return 1; }\n",
            "import b from 'b';\n\nconfigure(2);\n\nexport function f() { return 1; }\n",
        )
    }
}
