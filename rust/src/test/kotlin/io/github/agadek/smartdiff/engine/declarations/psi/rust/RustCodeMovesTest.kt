package io.github.agadek.smartdiff.engine.declarations.psi.rust

import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.util.ThrowableComputable
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.declarations.model.Declaration
import io.github.agadek.smartdiff.engine.declarations.model.Statement
import io.github.agadek.smartdiff.engine.declarations.psi.CodeMovesFixtures
import io.github.agadek.smartdiff.engine.declarations.psi.DeclarationEngine
import io.github.agadek.smartdiff.engine.declarations.psi.DeclarationProvider
import java.io.File

/** Statements and code moves in Rust (languages/05-rust R19, R20; relationships/08 R22). */
class RustCodeMovesTest : BasePlatformTestCase() {

    private fun engine() = DeclarationEngine(ProjectManager.getInstance().defaultProject)

    private fun compare(old: String, new: String): ComparisonResult = ReadAction.compute(ThrowableComputable {
        engine().compare(ComparisonRequest(old, new, "Rust", "file.rs"), Cancellation.NONE)
    })

    private fun declarations(text: String): List<Declaration> = ReadAction.compute(ThrowableComputable {
        val provider = DeclarationProvider.EP_NAME.extensionList.single { it.supports("Rust") }
        val file = provider.parse(ProjectManager.getInstance().defaultProject, text, "file.rs", null)
        provider.build(file, Cancellation.NONE).all
    })

    private fun statements(text: String, function: String): List<Statement> = declarations(text).single { it.name == function }.statements

    private fun texts(text: String, statements: List<Statement>) = statements.map { text.substring(it.range.start, it.range.end) }

    private fun codeMoves(result: ComparisonResult) = result.relationships.filter { RelationshipKind.CODE_MOVE in it.kinds }

    fun `test R19 golden code move fixtures`() {
        // languages/05-rust R19; relationships/08-moves-inside-declarations R2 to R16, R20, R22
        val root = listOf(File("src/test/testData"), File("../src/test/testData")).first { it.isDirectory }
        val failures = ReadAction.compute(ThrowableComputable {
            CodeMovesFixtures.check(File(root, "declarations/code-moves/rust"), engine(), "Rust", "rs")
        })
        if (failures.isNotEmpty()) fail("${failures.size} rust fixtures failed:\n\n" + failures.joinToString("\n"))
    }

    fun `test R19 the statements of a function body and its nested blocks`() {
        // languages/05-rust R19: a trailing expression without `;` is a statement too
        val text = """
            fn total(items: &[Item]) -> u32 {
                let mut sum = 0;
                for item in items {
                    sum += item.price;
                }
                sum
            }
        """.trimIndent()
        val statements = statements(text, "total")
        assertEquals(listOf("let mut sum = 0;", "for item in items {\n        sum += item.price;\n    }", "sum += item.price;", "sum"), texts(text, statements))
        assertEquals(listOf(0, 1, 0, 2), statements.map { it.index })
        assertEquals(listOf(null, null, 1, null), statements.map { it.parent })
    }

    fun `test R19 an if and a for are statements of different kinds`() {
        // relationships/08 details, step 4: the expression's class is the kind of an expression statement
        val text = "fn f(x: u32) {\n    if x > 0 { a(); }\n    for i in 0..x { b(i); }\n}\n"
        val kinds = statements(text, "f").filter { it.parent == null }.map { it.kind }
        assertEquals(2, kinds.size)
        assertFalse("if and for differ: $kinds", kinds[0] == kinds[1])
    }

    fun `test R20 an item inside a function body is no statement and separates the statements around it`() {
        // languages/05-rust R9, R20
        val text = "fn f() {\n    first();\n    fn helper() { inner(); }\n    second();\n}\n"
        val statements = statements(text, "f")
        assertEquals(listOf("first();", "second();"), texts(text, statements))
        assertEquals(listOf(0, 2), statements.map { it.index })
    }

    fun `test R20 code inside a macro invocation's arguments holds no statements`() {
        // languages/05-rust R14, R20
        val text = "fn f() {\n    first();\n    assert!({ let a = 1; a == 1 });\n}\n"
        val statements = statements(text, "f")
        assertEquals(listOf("first();", "assert!({ let a = 1; a == 1 });"), texts(text, statements))
    }

    fun `test R19 a block reordered in one function is one code move`() {
        // languages/05-rust R19; relationships/08 R2, R3, R22
        val result = compare(fixture("reordered-block", "old"), fixture("reordered-block", "new"))
        val move = codeMoves(result).single()
        assertEquals("process", (move.old.single().subject as Subject.Declaration).name)
        assertEquals("process", (move.new.single().subject as Subject.Declaration).name)
    }

    fun `test R19 a block moved between functions is one code move`() {
        // languages/05-rust R19; relationships/08 R3, R7, R13, R22
        val result = compare(fixture("moved-between-functions", "old"), fixture("moved-between-functions", "new"))
        val move = codeMoves(result).single()
        assertEquals("process", (move.old.single().subject as Subject.Declaration).name)
        assertEquals("finish", (move.new.single().subject as Subject.Declaration).name)
    }

    fun `test R19 a short statement moved alone is no code move`() {
        // relationships/08 R4
        val old = "fn f() {\n    let a = compute();\n    audit(a);\n    store(a);\n}\n"
        val new = "fn f() {\n    audit(a);\n    let a = compute();\n    store(a);\n}\n"
        assertTrue(codeMoves(compare(old, new)).isEmpty())
    }

    private fun fixture(case: String, side: String): String {
        val root = listOf(File("src/test/testData"), File("../src/test/testData")).first { it.isDirectory }
        return File(root, "declarations/code-moves/rust/$case/$side.rs").readText()
    }
}
