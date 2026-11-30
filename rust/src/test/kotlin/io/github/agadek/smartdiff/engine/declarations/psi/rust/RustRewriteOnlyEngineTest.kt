package io.github.agadek.smartdiff.engine.declarations.psi.rust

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
import io.github.agadek.smartdiff.engine.api.EquivalenceRule.RUST_NUMERIC_LITERALS
import io.github.agadek.smartdiff.engine.api.EquivalenceRule.RUST_REDUNDANT_PARENTHESES
import io.github.agadek.smartdiff.engine.api.EquivalenceRule.RUST_STRING_LITERALS
import io.github.agadek.smartdiff.engine.api.EquivalenceRule.RUST_TRAILING_COMMAS
import io.github.agadek.smartdiff.engine.api.EquivalenceRule.RUST_USE_ORDER
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.WhitespacePolicy
import io.github.agadek.smartdiff.engine.declarations.analysis.ContentClassifier
import io.github.agadek.smartdiff.engine.declarations.psi.DeclarationEngine
import io.github.agadek.smartdiff.engine.declarations.psi.Rendering
import io.github.agadek.smartdiff.ui.OutlineItem
import io.github.agadek.smartdiff.ui.OutlineModel

/** The engine's rewrite-only fact on the Rust provider (declarations/12). Classification itself stays changed. */
class RustRewriteOnlyEngineTest : BasePlatformTestCase() {

    private var texts = "" to ""

    private val old = """
        fn hex() -> u32 { 0xFF_FF }

        fn quoted() -> &'static str { "A\x21" }

        fn comma(a: u8, b: u8,) -> [u8; 2] { [a, b,] }

        fn grouped(a: u8, b: u8) -> u8 { return (a + b); }

        fn printed() { println!("\x41"); }

        fn fixed() -> u8 { 1 }
    """.trimIndent() + "\n"

    private val new = """
        fn hex() -> u32 { 65535 }

        fn quoted() -> &'static str { r"A!" }

        fn comma(a: u8, b: u8) -> [u8; 2] { [a, b] }

        fn grouped(a: u8, b: u8) -> u8 { return a + b; }

        fn printed() { println!("A"); }

        fn fixed() -> u8 { 2 }
    """.trimIndent() + "\n"

    // declarations/12-rust-equivalence-rules R1, R3 to R11, R15
    fun `test a function with each rule is rewrite-only`() {
        val result = compare(old, new)
        assertRules(result, "hex", setOf(RUST_NUMERIC_LITERALS))
        assertRules(result, "quoted", setOf(RUST_STRING_LITERALS))
        assertRules(result, "comma", setOf(RUST_TRAILING_COMMAS))
        assertRules(result, "grouped", setOf(RUST_REDUNDANT_PARENTHESES))
        assertRules(result, "printed", emptySet())
        assertRules(result, "fixed", emptySet())
    }

    // declarations/12-rust-equivalence-rules R2; declarations/08-equivalence-rules R3
    fun `test a rule turned off leaves its function changed`() {
        val result = compare(old, new)
        val all = EquivalenceRule.entries.toSet()
        fun label(rules: Set<EquivalenceRule>, name: String): String =
            flatten(OutlineModel.build(result, old, new, formattingInline = true, rewriteOnly = rules)).single { "$name(" in it }
        assertTrue(label(all, "comma"), label(all, "comma").endsWith("rewrite-only"))
        assertTrue(label(all - RUST_TRAILING_COMMAS, "comma"), label(all - RUST_TRAILING_COMMAS, "comma").endsWith("changed"))
        assertTrue("another rule keeps its row", label(all - RUST_TRAILING_COMMAS, "hex").endsWith("rewrite-only"))
    }

    // declarations/12-rust-equivalence-rules R9
    fun `test a struct and an enum definition with a trailing comma stay changed`() {
        val result = compare(
            "struct S {\n    a: u8,\n    b: u8,\n}\n\nenum E {\n    A,\n    B(u8, u16,),\n}\n",
            "struct S {\n    a: u8,\n    b: u8\n}\n\nenum E {\n    A,\n    B(u8, u16)\n}\n",
        )
        // Their fields and variants are declarations of their own, so their own tokens keep only the separators.
        assertRules(result, "S", emptySet())
        assertRules(result, "E", emptySet())
    }

    // declarations/12-rust-equivalence-rules R12, R14
    fun `test the file region is rewrite-only under use order`() {
        val old = "use std::io;\nuse std::{fmt, collections::HashMap};\n\nfn f() {}\n"
        val new = "use std::{collections::HashMap, fmt};\nuse std::io;\n\nfn f() {}\n"
        val result = compare(old, new)
        val region = result.fileRegion ?: error("no file region: ${Rendering.result(result, old, new)}")
        assertEquals(Content.CHANGED, region.content)
        assertEquals(setOf(RUST_USE_ORDER), region.rewriteRules)
    }

    // declarations/12-rust-equivalence-rules R1
    fun `test a comment change stays changed`() {
        val old = "fn noted() -> u32 {\n    0xFF // hex\n}\n"
        val new = "fn noted() -> u32 {\n    255 // decimal\n}\n"
        assertRules(compare(old, new), "noted", emptySet())
    }

    // declarations/12-rust-equivalence-rules R1
    fun `test parentheses and a trailing comma together are the smallest set`() {
        fun rules(old: String, new: String) = ContentClassifier.rewriteRules(
            rustTokens(old), rustTokens(new), WhitespacePolicy.INSIGNIFICANT, parseError = false, rules = RustEquivalenceRules.ALL,
        )
        assertEquals(setOf(RUST_REDUNDANT_PARENTHESES, RUST_TRAILING_COMMAS), rules("fn f() { g((a), b,); }", "fn f() { g(a, b); }"))
        assertEquals(setOf(RUST_TRAILING_COMMAS), rules("fn f() { g(a, b,); }", "fn f() { g(a, b); }"))
        assertEquals(emptySet<EquivalenceRule>(), rules("fn f() { g(a, b,); } // old", "fn f() { g(a, b); } // new"))
    }

    // declarations/12-rust-equivalence-rules R15
    fun `test Rust never uses another language's rules`() {
        // Kotlin's \$, Go's and Python's octal \101 and JavaScript's \u0041 are invalid escapes in Rust and keep their text.
        val old = "fn dollar() -> &'static str { \"\\$\" }\n\nfn octal() -> &'static str { \"\\101\" }\n\nfn short() -> &'static str { \"\\u0041\" }\n"
        val new = "fn dollar() -> &'static str { \"$\" }\n\nfn octal() -> &'static str { \"A\" }\n\nfn short() -> &'static str { \"A\" }\n"
        val result = compare(old, new)
        assertRules(result, "dollar", emptySet())
        assertRules(result, "octal", emptySet())
        assertRules(result, "short", emptySet())
    }

    private fun compare(old: String, new: String): ComparisonResult {
        texts = old to new
        val result = ReadAction.compute(ThrowableComputable {
            DeclarationEngine(ProjectManager.getInstance().defaultProject)
                .compare(ComparisonRequest(old, new, "Rust", "a.rs"), Cancellation.NONE)
        })
        assertEquals(Status.ANALYZED, result.status)
        return result
    }

    private fun declaration(result: ComparisonResult, name: String): ChangeNode {
        fun find(nodes: List<ChangeNode>): ChangeNode? =
            nodes.firstNotNullOfOrNull { node -> node.takeIf { (it.subject as? Subject.Declaration)?.name == name } ?: find(node.children) }
        return find(result.changes) ?: error("no $name in ${Rendering.result(result, texts.first, texts.second)}")
    }

    private fun assertRules(result: ComparisonResult, name: String, rules: Set<EquivalenceRule>) {
        val node = declaration(result, name)
        assertEquals("$name stays changed: ${Rendering.result(result, texts.first, texts.second)}", Content.CHANGED, node.content)
        assertEquals("$name rules", rules, node.rewriteRules)
    }

    private fun flatten(rows: List<OutlineItem>): List<String> = rows.flatMap { listOf(it.label) + flatten(it.children) }
}
