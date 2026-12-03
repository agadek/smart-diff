package io.github.agadek.smartdiff.engine.declarations.psi.php

import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.util.ThrowableComputable
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Content
import io.github.agadek.smartdiff.engine.api.EquivalenceRule
import io.github.agadek.smartdiff.engine.api.EquivalenceRule.PHP_ARRAY_SYNTAX
import io.github.agadek.smartdiff.engine.api.EquivalenceRule.PHP_KEYWORD_CASE
import io.github.agadek.smartdiff.engine.api.EquivalenceRule.PHP_NUMERIC_LITERALS
import io.github.agadek.smartdiff.engine.api.EquivalenceRule.PHP_REDUNDANT_PARENTHESES
import io.github.agadek.smartdiff.engine.api.EquivalenceRule.PHP_STRING_QUOTES
import io.github.agadek.smartdiff.engine.api.EquivalenceRule.PHP_TRAILING_COMMAS
import io.github.agadek.smartdiff.engine.api.EquivalenceRule.PHP_USE_ORDER
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.WhitespacePolicy
import io.github.agadek.smartdiff.engine.declarations.analysis.ContentClassifier
import io.github.agadek.smartdiff.engine.declarations.psi.DeclarationEngine
import io.github.agadek.smartdiff.engine.declarations.psi.Rendering
import io.github.agadek.smartdiff.ui.OutlineItem
import io.github.agadek.smartdiff.ui.OutlineModel

/** The engine's rewrite-only fact on the PHP provider (declarations/13). Classification itself stays changed. */
class PhpRewriteOnlyEngineTest : BasePlatformTestCase() {

    private var texts = "" to ""

    private val old = """
        <?php

        function quoted() { return "abc"; }

        function hex() { return 0xFF; }

        function listed() { return array(1, 2); }

        function comma(${'$'}a, ${'$'}b,) { return f(${'$'}a, ${'$'}b,); }

        function cased() { IF (TRUE) { RETURN NULL; } }

        function grouped(${'$'}a, ${'$'}b) { return (${'$'}a + ${'$'}b); }

        function interpolated(${'$'}a) { return "{${'$'}a} \x41"; }

        function fixed() { return 1; }
    """.trimIndent() + "\n"

    private val new = """
        <?php

        function quoted() { return 'abc'; }

        function hex() { return 255; }

        function listed() { return [1, 2]; }

        function comma(${'$'}a, ${'$'}b) { return f(${'$'}a, ${'$'}b); }

        function cased() { if (true) { return null; } }

        function grouped(${'$'}a, ${'$'}b) { return ${'$'}a + ${'$'}b; }

        function interpolated(${'$'}a) { return "{${'$'}a} A"; }

        function fixed() { return 2; }
    """.trimIndent() + "\n"

    // declarations/13-php-equivalence-rules R1, R3 to R15, R19
    fun `test a function with each rule is rewrite-only`() {
        val result = compare(old, new)
        assertRules(result, "quoted", setOf(PHP_STRING_QUOTES))
        assertRules(result, "hex", setOf(PHP_NUMERIC_LITERALS))
        assertRules(result, "listed", setOf(PHP_ARRAY_SYNTAX))
        assertRules(result, "comma", setOf(PHP_TRAILING_COMMAS))
        assertRules(result, "cased", setOf(PHP_KEYWORD_CASE))
        assertRules(result, "grouped", setOf(PHP_REDUNDANT_PARENTHESES))
        assertRules(result, "interpolated", emptySet())
        assertRules(result, "fixed", emptySet())
    }

    // declarations/13-php-equivalence-rules R2; declarations/08-equivalence-rules R3
    fun `test a rule turned off leaves its function changed`() {
        val result = compare(old, new)
        val all = EquivalenceRule.entries.toSet()
        fun label(rules: Set<EquivalenceRule>, name: String): String =
            flatten(OutlineModel.build(result, old, new, formattingInline = true, rewriteOnly = rules)).single { "$name(" in it }
        assertTrue(label(all, "listed"), label(all, "listed").endsWith("rewrite-only"))
        assertTrue(label(all - PHP_ARRAY_SYNTAX, "listed"), label(all - PHP_ARRAY_SYNTAX, "listed").endsWith("changed"))
        assertTrue("another rule keeps its row", label(all - PHP_ARRAY_SYNTAX, "hex").endsWith("rewrite-only"))
    }

    // declarations/13-php-equivalence-rules R16, R18
    fun `test the file region is rewrite-only under use order`() {
        val old = "<?php\n\nuse B\\C;\nuse A\\{D, E};\n\nfunction f() {}\n"
        val new = "<?php\n\nuse A\\{E, D};\nuse B\\C;\n\nfunction f() {}\n"
        val result = compare(old, new)
        val region = result.fileRegion ?: error("no file region: ${Rendering.result(result, old, new)}")
        assertEquals(Content.CHANGED, region.content)
        assertEquals(setOf(PHP_USE_ORDER), region.rewriteRules)
    }

    // declarations/13-php-equivalence-rules R16, R18
    fun `test a namespace's imports are rewrite-only under use order`() {
        val old = "<?php\n\nnamespace App;\n\nuse B\\C;\nuse A\\D;\n\nfunction f() {}\n"
        val new = "<?php\n\nnamespace App;\n\nuse A\\D;\nuse B\\C;\n\nfunction f() {}\n"
        val result = compare(old, new)
        val changed = (listOfNotNull(result.fileRegion) + all(result.changes)).filter { it.content == Content.CHANGED }
        assertTrue("something changed: ${Rendering.result(result, old, new)}", changed.isNotEmpty())
        assertTrue(Rendering.result(result, old, new), changed.all { it.rewriteRules == setOf(PHP_USE_ORDER) })
    }

    // declarations/13-php-equivalence-rules R1
    fun `test a comment change stays changed`() {
        val old = "<?php\n\nfunction noted() {\n    return 0xFF; // hex\n}\n"
        val new = "<?php\n\nfunction noted() {\n    return 255; // decimal\n}\n"
        assertRules(compare(old, new), "noted", emptySet())
    }

    // declarations/13-php-equivalence-rules R1
    fun `test parentheses and a trailing comma together are the smallest set`() {
        fun rules(old: String, new: String) = ContentClassifier.rewriteRules(
            phpTokens(old), phpTokens(new), WhitespacePolicy.INSIGNIFICANT, parseError = false, rules = PhpEquivalenceRules.ALL,
        )
        assertEquals(setOf(PHP_REDUNDANT_PARENTHESES, PHP_TRAILING_COMMAS), rules("<?php g((\$a + 1), \$b,);", "<?php g(\$a + 1, \$b);"))
        assertEquals(setOf(PHP_TRAILING_COMMAS), rules("<?php g(\$a, \$b,);", "<?php g(\$a, \$b);"))
        assertEquals(setOf(PHP_ARRAY_SYNTAX, PHP_TRAILING_COMMAS), rules("<?php \$a = array(1, 2,);", "<?php \$a = [1, 2];"))
        assertEquals(emptySet<EquivalenceRule>(), rules("<?php g(\$a, \$b,); // old", "<?php g(\$a, \$b); // new"))
    }

    // declarations/13-php-equivalence-rules R19
    fun `test PHP never uses another language's rules`() {
        // JavaScript's \u0041 and Rust's \u{4_1} with an underscore are no PHP escapes, so each keeps a change.
        val old = "<?php\n\nfunction short() { return \"\\u0041\"; }\n\nfunction under() { return \"\\u{4_1}\"; }\n"
        val new = "<?php\n\nfunction short() { return 'A'; }\n\nfunction under() { return 'A'; }\n"
        val result = compare(old, new)
        assertRules(result, "short", emptySet())
        assertRules(result, "under", emptySet())
    }

    private fun compare(old: String, new: String): ComparisonResult {
        texts = old to new
        val result = ReadAction.compute(ThrowableComputable {
            DeclarationEngine(ProjectManager.getInstance().defaultProject)
                .compare(ComparisonRequest(old, new, "PHP", "a.php"), Cancellation.NONE)
        })
        assertEquals(Status.ANALYZED, result.status)
        return result
    }

    private fun all(nodes: List<ChangeNode>): List<ChangeNode> = nodes.flatMap { listOf(it) + all(it.children) }

    private fun declaration(result: ComparisonResult, name: String): ChangeNode =
        all(result.changes).firstOrNull { (it.subject as? Subject.Declaration)?.name == name }
            ?: error("no $name in ${Rendering.result(result, texts.first, texts.second)}")

    private fun assertRules(result: ComparisonResult, name: String, rules: Set<EquivalenceRule>) {
        val node = declaration(result, name)
        assertEquals("$name stays changed: ${Rendering.result(result, texts.first, texts.second)}", Content.CHANGED, node.content)
        assertEquals("$name rules", rules, node.rewriteRules)
    }

    private fun flatten(rows: List<OutlineItem>): List<String> = rows.flatMap { listOf(it.label) + flatten(it.children) }
}
