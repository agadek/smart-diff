package io.github.agadek.smartdiff.engine.declarations.psi.sql

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.references.ReferencePass
import io.github.agadek.smartdiff.references.ReferenceTestSupport

/** SQL rename usages (relationships/04 R20; languages/20-sql R15), resolved from light copies. */
class SqlReferenceResolverTest : BasePlatformTestCase() {

    fun `test relationships 04 R20 a renamed table groups its references in a view`() {
        val old = "CREATE TABLE orders (\n    id INTEGER PRIMARY KEY,\n    total INTEGER NOT NULL\n);\n\nCREATE VIEW big AS SELECT id FROM orders WHERE total > 10;\n"
        val new = "CREATE TABLE purchases (\n    id INTEGER PRIMARY KEY,\n    total INTEGER NOT NULL\n);\n\nCREATE VIEW big AS SELECT id FROM purchases WHERE total > 10;\n"

        assertEquals(listOf<String>("orders -> purchases"), spans(old, new))
    }

    fun `test relationships 04 R13 a usage in the file region stays ordinary`() {
        val old = "CREATE TABLE orders (\n    id INTEGER PRIMARY KEY,\n    total INTEGER NOT NULL\n);\n\nSELECT id FROM orders;\n"
        val new = "CREATE TABLE purchases (\n    id INTEGER PRIMARY KEY,\n    total INTEGER NOT NULL\n);\n\nSELECT id FROM purchases;\n"

        assertEquals(listOf<String>(), spans(old, new))
    }

    private fun outcome(old: String, new: String): ReferencePass.Outcome =
        ReferenceTestSupport.outcome(project, SqlReferenceResolver(), "SQL", "a.sql", old, new)

    private fun spans(old: String, new: String): List<String> =
        ReferenceTestSupport.spans(old, new, ReferenceTestSupport.references(outcome(old, new)))
}
