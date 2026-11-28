package io.github.agadek.smartdiff.engine.declarations.psi.rust

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.references.ReferencePass
import io.github.agadek.smartdiff.references.ReferenceTestSupport

/** Rust rename usages (relationships/04 R20; languages/05-rust R18), resolved from light copies. */
class RustReferenceResolverTest : BasePlatformTestCase() {

    fun `test relationships 04 R20 a renamed function groups its calls`() {
        val old = "fn total() -> i32 {\n    2\n}\n\nfn twice() -> i32 {\n    total() * 2\n}\n"
        val new = "fn sum() -> i32 {\n    2\n}\n\nfn twice() -> i32 {\n    sum() * 2\n}\n"

        assertEquals(listOf<String>("total -> sum"), spans(old, new))
    }

    fun `test relationships 04 R20 a renamed struct groups its type references and literals`() {
        val old = "struct Order {\n    id: u32,\n    name: String,\n}\n\nfn make(id: u32) -> Order {\n    Order { id, name: String::new() }\n}\n"
        val new = "struct Purchase {\n    id: u32,\n    name: String,\n}\n\nfn make(id: u32) -> Purchase {\n    Purchase { id, name: String::new() }\n}\n"

        assertEquals(listOf<String>("Order -> Purchase", "Order -> Purchase"), spans(old, new))
    }

    fun `test relationships 04 R6 a method call does not resolve without the standard library and stays ordinary`() {
        val old = "struct Order {\n    n: i32,\n}\n\nimpl Order {\n    fn total(&self) -> i32 {\n        self.n\n    }\n\n    fn twice(&self) -> i32 {\n        self.total() * 2\n    }\n}\n"
        val new = "struct Order {\n    n: i32,\n}\n\nimpl Order {\n    fn sum(&self) -> i32 {\n        self.n\n    }\n\n    fn twice(&self) -> i32 {\n        self.sum() * 2\n    }\n}\n"

        assertEquals(listOf<String>(), spans(old, new))
    }

    fun `test relationships 04 R6 R13 a call into the standard library and an unresolved name stay ordinary`() {
        val old = "fn total() -> i32 {\n    2\n}\n\nfn show() -> i32 {\n    std::cmp::max(total(), total2())\n}\n"
        val new = "fn sum() -> i32 {\n    2\n}\n\nfn show() -> i32 {\n    std::cmp::max(sum(), sum2())\n}\n"

        assertEquals(listOf<String>("total -> sum"), spans(old, new))
    }

    private fun outcome(old: String, new: String): ReferencePass.Outcome =
        ReferenceTestSupport.outcome(project, RustReferenceResolver(), "Rust", "lib.rs", old, new)

    private fun spans(old: String, new: String): List<String> =
        ReferenceTestSupport.spans(old, new, ReferenceTestSupport.references(outcome(old, new)))
}
