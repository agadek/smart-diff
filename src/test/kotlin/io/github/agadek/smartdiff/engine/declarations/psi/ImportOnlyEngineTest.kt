package io.github.agadek.smartdiff.engine.declarations.psi

import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.util.ThrowableComputable
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Status

/**
 * Import-only file region changes on the providers of the root module (outline/25 R17 to R20, R25, R28): which import
 * blocks the engine reports for a change, and that any other file region change reports none.
 */
class ImportOnlyEngineTest : ProviderTestCase() {

    private fun compare(old: String, new: String, language: String, file: String): ComparisonResult {
        val result = ReadAction.compute(ThrowableComputable<ComparisonResult, RuntimeException> {
            DeclarationEngine(ProjectManager.getInstance().defaultProject)
                .compare(ComparisonRequest(old, new, language, file), Cancellation.NONE)
        })
        assertEquals(Status.ANALYZED, result.status)
        return result
    }

    /** The text of the old blocks, then of the new blocks, that the engine reports for the file region change. */
    private fun blocks(old: String, new: String, language: String, file: String): Pair<List<String>, List<String>> {
        val region = compare(old, new, language, file).fileRegion
        val pairs = region?.importOnlyBlocks.orEmpty()
        return pairs.mapNotNull { it.old }.map { old.substring(it.start, it.end).trim() } to
            pairs.mapNotNull { it.new }.map { new.substring(it.start, it.end).trim() }
    }

    private fun assertNoBlocks(old: String, new: String, language: String, file: String) {
        val (oldBlocks, newBlocks) = blocks(old, new, language, file)
        assertTrue("no import fold, got $oldBlocks and $newBlocks", oldBlocks.isEmpty() && newBlocks.isEmpty())
    }

    // outline/25 R17, R18, R19
    fun `test outline 25 R17 R19 added and removed Java imports are import-only`() {
        val old = "package p;\n\nimport java.util.List;\nimport java.util.Map;\nimport static java.lang.Math.abs;\n\nclass A {}\n"
        val new = "package p;\n\nimport java.util.List;\nimport java.util.Set;\nimport java.util.HashSet;\nimport static java.lang.Math.abs;\n\nclass A {}\n"
        val (oldBlocks, newBlocks) = blocks(old, new, "JAVA", "A.java")
        assertEquals(listOf("import java.util.List;\nimport java.util.Map;\nimport static java.lang.Math.abs;"), oldBlocks)
        assertEquals(listOf("import java.util.List;\nimport java.util.Set;\nimport java.util.HashSet;\nimport static java.lang.Math.abs;"), newBlocks)
    }

    // outline/25 R19
    fun `test outline 25 R19 reordered Java imports are import-only`() {
        val old = "import a.B;\nimport a.C;\nimport a.D;\n\nclass A {}\n"
        val new = "import a.D;\nimport a.B;\nimport a.C;\n\nclass A {}\n"
        val (oldBlocks, newBlocks) = blocks(old, new, "JAVA", "A.java")
        assertEquals(1, oldBlocks.size)
        assertEquals(1, newBlocks.size)
    }

    // outline/25 R18, R19
    fun `test outline 25 R18 a comment between imports stays inside the block`() {
        val old = "import a.B;\n// helpers\nimport a.C;\n\nclass A {}\n"
        val new = "import a.B;\n// utilities\nimport a.D;\n\nclass A {}\n"
        val (oldBlocks, newBlocks) = blocks(old, new, "JAVA", "A.java")
        assertEquals(listOf("import a.B;\n// helpers\nimport a.C;"), oldBlocks)
        assertEquals(listOf("import a.B;\n// utilities\nimport a.D;"), newBlocks)
    }

    // outline/25 R20
    fun `test outline 25 R20 a changed package line next to an import change is not import-only in Java`() {
        val old = "package p;\n\nimport a.B;\n\nclass A {}\n"
        val new = "package q;\n\nimport a.C;\n\nclass A {}\n"
        assertNoBlocks(old, new, "JAVA", "A.java")
    }

    // outline/25 R20
    fun `test outline 25 R20 a changed licence header outside the imports is not import-only in Java`() {
        val old = "// Copyright 2025\nimport a.B;\n\nclass A {}\n"
        val new = "// Copyright 2026\nimport a.C;\n\nclass A {}\n"
        assertNoBlocks(old, new, "JAVA", "A.java")
    }

    // outline/25 R20
    fun `test outline 25 R20 a change that is only a package line is not import-only in Java`() {
        assertNoBlocks("package p;\n\nimport a.B;\n\nclass A {}\n", "package q;\n\nimport a.B;\n\nclass A {}\n", "JAVA", "A.java")
    }

    // outline/25 R25
    fun `test outline 25 R25 a side without imports has no block in Java`() {
        val old = "class A {}\n"
        val new = "import a.B;\nimport a.C;\n\nclass A {}\n"
        val (oldBlocks, newBlocks) = blocks(old, new, "JAVA", "A.java")
        assertEquals(emptyList<String>(), oldBlocks)
        assertEquals(listOf("import a.B;\nimport a.C;"), newBlocks)
    }

    // outline/25 R25
    fun `test outline 25 R25 removing every import leaves only the old block in Java`() {
        val old = "import a.B;\nimport a.C;\n\nclass A {}\n"
        val new = "class A {}\n"
        val (oldBlocks, newBlocks) = blocks(old, new, "JAVA", "A.java")
        assertEquals(listOf("import a.B;\nimport a.C;"), oldBlocks)
        assertEquals(emptyList<String>(), newBlocks)
    }

    // outline/25 R17, R19
    fun `test outline 25 R17 R19 Kotlin imports and aliases are import-only`() {
        val old = "package p\n\nimport a.B\nimport a.C as D\nimport a.E\n\nfun f() = 1\n"
        val new = "package p\n\nimport a.B\nimport a.C as F\nimport a.G\n\nfun f() = 1\n"
        val (oldBlocks, newBlocks) = blocks(old, new, "kotlin", "A.kt")
        assertEquals(listOf("import a.B\nimport a.C as D\nimport a.E"), oldBlocks)
        assertEquals(listOf("import a.B\nimport a.C as F\nimport a.G"), newBlocks)
    }

    // outline/25 R20
    fun `test outline 25 R20 a changed package line next to an import change is not import-only in Kotlin`() {
        assertNoBlocks("package p\n\nimport a.B\n\nfun f() = 1\n", "package q\n\nimport a.C\n\nfun f() = 1\n", "kotlin", "A.kt")
    }

    // outline/25 R17
    fun `test outline 25 R17 a changed declaration beside an import change leaves the file region change import-only in Kotlin`() {
        // A property is a declaration, so the file region holds only the imports.
        val old = "import a.B\n\nval x = 1\n"
        val new = "import a.C\n\nval x = 2\n"
        val (oldBlocks, newBlocks) = blocks(old, new, "kotlin", "A.kt")
        assertEquals(listOf("import a.B"), oldBlocks)
        assertEquals(listOf("import a.C"), newBlocks)
    }

    // outline/25 R19
    fun `test outline 25 R19 reordered Kotlin imports are import-only`() {
        val (oldBlocks, newBlocks) = blocks("import a.B\nimport a.C\n\nfun f() = 1\n", "import a.C\nimport a.B\n\nfun f() = 1\n", "kotlin", "A.kt")
        assertEquals(1, oldBlocks.size)
        assertEquals(1, newBlocks.size)
    }

    // outline/25 R19
    fun `test outline 25 R19 reordered Scala imports are import-only`() {
        val (oldBlocks, newBlocks) = blocks("import a.B\nimport a.C\n\nclass A\n", "import a.C\nimport a.B\n\nclass A\n", "Scala", "A.scala")
        assertEquals(1, oldBlocks.size)
        assertEquals(1, newBlocks.size)
    }

    // outline/25 R19
    fun `test outline 25 R19 reordered Python imports are import-only`() {
        val (oldBlocks, newBlocks) = blocks("import a\nimport b\n\n\ndef f():\n    return 1\n", "import b\nimport a\n\n\ndef f():\n    return 1\n", "Python", "a.py")
        assertEquals(1, oldBlocks.size)
        assertEquals(1, newBlocks.size)
    }

    // outline/25 R18
    fun `test outline 25 R18 an import inside a class or a method is not a top-level import in Scala`() {
        assertNoBlocks(
            "class A {\n  import a.B\n  def f = 1\n}\n",
            "class A {\n  import a.C\n  def f = 1\n}\n",
            "Scala", "A.scala",
        )
        assertNoBlocks(
            "object A {\n  def f = {\n    import a.B\n    1\n  }\n}\n",
            "object A {\n  def f = {\n    import a.C\n    1\n  }\n}\n",
            "Scala", "A.scala",
        )
    }

    // outline/25 R17, R19
    fun `test outline 25 R17 R19 Scala imports are import-only`() {
        val old = "package p\n\nimport a.B\nimport a.{C, D}\n\nclass A\n"
        val new = "package p\n\nimport a.B\nimport a.{C, E}\nimport a.F\n\nclass A\n"
        val (oldBlocks, newBlocks) = blocks(old, new, "Scala", "A.scala")
        assertEquals(listOf("import a.B\nimport a.{C, D}"), oldBlocks)
        assertEquals(listOf("import a.B\nimport a.{C, E}\nimport a.F"), newBlocks)
    }

    // outline/25 R20
    fun `test outline 25 R20 a changed package line next to an import change is not import-only in Scala`() {
        assertNoBlocks("package p\n\nimport a.B\n\nclass A\n", "package q\n\nimport a.C\n\nclass A\n", "Scala", "A.scala")
    }

    // outline/25 R17, R19
    fun `test outline 25 R17 R19 Python imports are import-only`() {
        val old = "from __future__ import annotations\nimport os\nfrom a import b\n\n\ndef f():\n    return 1\n"
        val new = "from __future__ import annotations\nimport os\nimport sys\nfrom a import c as d\n\n\ndef f():\n    return 1\n"
        val (oldBlocks, newBlocks) = blocks(old, new, "Python", "a.py")
        assertEquals(listOf("from __future__ import annotations\nimport os\nfrom a import b"), oldBlocks)
        assertEquals(listOf("from __future__ import annotations\nimport os\nimport sys\nfrom a import c as d"), newBlocks)
    }

    // outline/25 R20
    fun `test outline 25 R20 a changed module docstring next to an import change is not import-only in Python`() {
        val old = "\"\"\"Old.\"\"\"\nimport os\n\n\ndef f():\n    return 1\n"
        val new = "\"\"\"New.\"\"\"\nimport sys\n\n\ndef f():\n    return 1\n"
        assertNoBlocks(old, new, "Python", "a.py")
    }

    // outline/25 R20
    fun `test outline 25 R20 a changed top-level statement next to an import change is not import-only in Python`() {
        val old = "import os\n\nsetup(False)\n\n\ndef f():\n    return 1\n"
        val new = "import sys\n\nsetup(True)\n\n\ndef f():\n    return 1\n"
        assertNoBlocks(old, new, "Python", "a.py")
    }

    // outline/25 R18, R20
    fun `test outline 25 R18 an import under TYPE_CHECKING is not a top-level import in Python`() {
        val old = "import os\n\nif TYPE_CHECKING:\n    import a\n\n\ndef f():\n    return 1\n"
        val new = "import os\n\nif TYPE_CHECKING:\n    import b\n\n\ndef f():\n    return 1\n"
        assertNoBlocks(old, new, "Python", "a.py")
    }

    // outline/25 R18
    fun `test outline 25 R18 a top-level statement between imports ends the block in Python`() {
        val old = "import a\nimport b\nX = 1\nimport c\nimport d\n"
        val new = "import a\nimport e\nX = 1\nimport c\nimport f\n"
        val (oldBlocks, newBlocks) = blocks(old, new, "Python", "a.py")
        assertEquals(listOf("import a\nimport b", "import c\nimport d"), oldBlocks)
        assertEquals(listOf("import a\nimport e", "import c\nimport f"), newBlocks)
    }

    // outline/25 R28
    fun `test outline 25 R28 a provider without imports reports no block`() {
        assertNoBlocks("# old\nkey=1\n", "# new\nkey=1\n", "Properties", "a.properties")
        assertNoBlocks("import a.B\n\nclass A {}\n", "import a.C\n\nclass A {}\n", "Groovy", "A.groovy")
    }
}
