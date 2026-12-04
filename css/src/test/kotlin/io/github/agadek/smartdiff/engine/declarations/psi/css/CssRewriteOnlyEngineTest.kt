package io.github.agadek.smartdiff.engine.declarations.psi.css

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
import io.github.agadek.smartdiff.engine.api.EquivalenceRule.CSS_CASE
import io.github.agadek.smartdiff.engine.api.EquivalenceRule.CSS_HEX_COLORS
import io.github.agadek.smartdiff.engine.api.EquivalenceRule.CSS_LAST_SEMICOLON
import io.github.agadek.smartdiff.engine.api.EquivalenceRule.CSS_NUMBERS
import io.github.agadek.smartdiff.engine.api.EquivalenceRule.CSS_STRING_QUOTES
import io.github.agadek.smartdiff.engine.api.EquivalenceRule.CSS_ZERO_LENGTHS
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.WhitespacePolicy
import io.github.agadek.smartdiff.engine.declarations.analysis.ContentClassifier
import io.github.agadek.smartdiff.engine.declarations.psi.DeclarationEngine
import io.github.agadek.smartdiff.engine.declarations.psi.Rendering
import io.github.agadek.smartdiff.ui.OutlineItem
import io.github.agadek.smartdiff.ui.OutlineModel

/** The engine's rewrite-only fact on the stylesheet provider (declarations/14). Classification itself stays changed. */
class CssRewriteOnlyEngineTest : BasePlatformTestCase() {

    private var texts = "" to ""

    private val old = """
        .hex { color: #FFFFFF; }

        .num { opacity: 0.50; }

        .zero { margin: 0px; }

        .quote { content: 'x'; }

        .semi { color: red; }

        .case { COLOR: red; padding: 10PX; }

        .custom { --brand: #FFF; }

        .real { color: red; }
    """.trimIndent() + "\n"

    private val new = """
        .hex { color: #fff; }

        .num { opacity: .5; }

        .zero { margin: 0; }

        .quote { content: "x"; }

        .semi { color: red }

        .case { color: red; padding: 10px; }

        .custom { --brand: #fff; }

        .real { color: blue; }
    """.trimIndent() + "\n"

    private fun assertEachRule(dialect: String, extension: String) {
        val result = compare(old, new, dialect, "a.$extension")
        assertRules(result, ".hex", setOf(CSS_HEX_COLORS))
        assertRules(result, ".num", setOf(CSS_NUMBERS))
        assertRules(result, ".zero", setOf(CSS_ZERO_LENGTHS))
        assertRules(result, ".quote", setOf(CSS_STRING_QUOTES))
        assertRules(result, ".semi", setOf(CSS_LAST_SEMICOLON))
        assertRules(result, ".case", setOf(CSS_CASE))
        assertRules(result, "--brand", emptySet())
        assertRules(result, ".real", emptySet())
    }

    // declarations/14-css-equivalence-rules R1, R3 to R15, R16
    fun `test a CSS rule set with each rule is rewrite-only`() = assertEachRule("CSS", "css")

    // declarations/14-css-equivalence-rules R1, R3 to R15, R16
    fun `test an SCSS rule set with each rule is rewrite-only`() = assertEachRule("SCSS", "scss")

    // declarations/14-css-equivalence-rules R1, R3 to R15, R16
    fun `test a Less rule set with each rule is rewrite-only`() = assertEachRule("LESS", "less")

    // declarations/14-css-equivalence-rules R2; declarations/08-equivalence-rules R3
    fun `test a rule turned off leaves its rule set changed`() {
        val result = compare(old, new, "CSS", "a.css")
        val all = EquivalenceRule.entries.toSet()
        fun label(rules: Set<EquivalenceRule>, name: String): String =
            flatten(OutlineModel.build(result, old, new, formattingInline = true, rewriteOnly = rules)).single { name in it }
        assertTrue(label(all, ".zero"), label(all, ".zero").endsWith("rewrite-only"))
        assertTrue(label(all - CSS_ZERO_LENGTHS, ".zero"), label(all - CSS_ZERO_LENGTHS, ".zero").endsWith("changed"))
        assertTrue("another rule keeps its row", label(all - CSS_ZERO_LENGTHS, ".hex").endsWith("rewrite-only"))
    }

    // declarations/14-css-equivalence-rules R3
    fun `test a rewrite inside a custom property, a selector and an at-rule prelude stays changed`() {
        val old = ".a { --size: 0px; } .B:nth-child(2.0n) { color: red; } @media (min-width: 0.5em) { .c { color: red; } }\n"
        val new = ".a { --size: 0; } .B:nth-child(2n) { color: red; } @media (min-width: .5em) { .c { color: red; } }\n"
        val result = compare(old, new, "CSS", "a.css")
        val changed = all(result.changes).filter { it.content == Content.CHANGED }
        assertTrue(Rendering.result(result, old, new), changed.isNotEmpty())
        assertTrue(Rendering.result(result, old, new), changed.all { it.rewriteRules.isEmpty() })
    }

    // declarations/14-css-equivalence-rules R3
    fun `test an SCSS interpolation and a Less escape keep their rewrites changed`() {
        val scssOld = ".a { width: #{0.50}px; margin: { top: 0px; } }\n"
        val scssNew = ".a { width: #{.5}px; margin: { top: 0; } }\n"
        assertRules(compare(scssOld, scssNew, "SCSS", "a.scss"), ".a", emptySet())
        val lessOld = ".a { width: ~\"0.50px\"; height: e(\"0px\"); }\n"
        val lessNew = ".a { width: ~\"0.5px\"; height: e(\"0\"); }\n"
        assertRules(compare(lessOld, lessNew, "LESS", "a.less"), ".a", emptySet())
    }

    // declarations/14-css-equivalence-rules R12, R13
    fun `test the file region and an SCSS mixin follow the same rules`() {
        val old = "@mixin m(\$a) { color: #FFF; margin: 0px; }\n\n.b { @include m(1px); }\n"
        val new = "@mixin m(\$a) { color: #fff; margin: 0; }\n\n.b { @include m(1px); }\n"
        val result = compare(old, new, "SCSS", "a.scss")
        assertRules(result, "m", setOf(CSS_HEX_COLORS, CSS_ZERO_LENGTHS))
    }

    // declarations/14-css-equivalence-rules R1
    fun `test a comment change stays changed`() {
        val old = ".noted { margin: 0px; /* zero */ }\n"
        val new = ".noted { margin: 0; /* none */ }\n"
        assertRules(compare(old, new, "CSS", "a.css"), ".noted", emptySet())
    }

    // declarations/14-css-equivalence-rules R1
    fun `test a number and a zero length together are the smallest set`() {
        fun rules(old: String, new: String) = ContentClassifier.rewriteRules(
            cssTokens("CSS", old), cssTokens("CSS", new), WhitespacePolicy.INSIGNIFICANT, parseError = false, rules = CssEquivalenceRules.ALL,
        )
        assertEquals(setOf(CSS_NUMBERS, CSS_ZERO_LENGTHS), rules("a { margin: 0.0px .50em; }", "a { margin: 0 0.5em; }"))
        assertEquals(setOf(CSS_ZERO_LENGTHS), rules("a { margin: 0px; }", "a { margin: 0; }"))
        assertEquals(setOf(CSS_LAST_SEMICOLON, CSS_HEX_COLORS), rules("a { color: #FFF; }", "a { color: #fff }"))
        assertEquals(emptySet<EquivalenceRule>(), rules("a { margin: 0px; } /* old */", "a { margin: 0; } /* new */"))
    }

    // declarations/14-css-equivalence-rules R16
    fun `test stylesheets never use another language's rules`() {
        // Rust's and PHP's escapes and Java's number formats mean nothing in a stylesheet; each keeps a change.
        val old = ".a { content: '\\u{41}'; width: 0x10px; height: 1_000px; }\n"
        val new = ".a { content: 'A'; width: 16px; height: 1000px; }\n"
        assertRules(compare(old, new, "CSS", "a.css"), ".a", emptySet())
    }

    private fun compare(old: String, new: String, dialect: String, fileName: String): ComparisonResult {
        texts = old to new
        val result = ReadAction.compute(ThrowableComputable {
            DeclarationEngine(ProjectManager.getInstance().defaultProject)
                .compare(ComparisonRequest(old, new, dialect, fileName), Cancellation.NONE)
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
