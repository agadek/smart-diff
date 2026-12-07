package io.github.agadek.smartdiff.engine.declarations.psi.go

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.engine.api.WhitespacePolicy
import io.github.agadek.smartdiff.references.ReferencePass
import io.github.agadek.smartdiff.references.ReferenceTestSupport

/** Go rename usages (relationships/04 R20; languages/17-go R18), resolved from light copies without a Go SDK. */
class GoReferenceResolverTest : BasePlatformTestCase() {

    fun `test relationships 04 R20 a renamed function groups its calls`() {
        val old = "package p\n\nfunc Total() int {\n\treturn 2\n}\n\nfunc Twice() int {\n\treturn Total() * 2\n}\n"
        val new = "package p\n\nfunc Sum() int {\n\treturn 2\n}\n\nfunc Twice() int {\n\treturn Sum() * 2\n}\n"

        assertEquals(listOf("Total -> Sum"), spans(old, new))
    }

    fun `test relationships 04 R20 a renamed type groups its type references`() {
        val old = "package p\n\ntype Order struct {\n\tID   int\n\tName string\n}\n\n" +
            "func Make(id int) Order {\n\treturn Order{ID: id}\n}\n"
        val new = "package p\n\ntype Purchase struct {\n\tID   int\n\tName string\n}\n\n" +
            "func Make(id int) Purchase {\n\treturn Purchase{ID: id}\n}\n"

        assertEquals(listOf("Order -> Purchase", "Order -> Purchase"), spans(old, new))
    }

    fun `test relationships 04 R20 a renamed constant groups its uses`() {
        val old = "package p\n\nconst Limit = 10\n\nfunc Over(n int) bool {\n\treturn n > Limit\n}\n"
        val new = "package p\n\nconst Max = 10\n\nfunc Over(n int) bool {\n\treturn n > Max\n}\n"

        assertEquals(listOf("Limit -> Max"), spans(old, new))
    }

    fun `test relationships 04 R6 a method call through a selector does not resolve and stays ordinary`() {
        val old = "package p\n\ntype Order struct{ n int }\n\nfunc (o Order) Total() int {\n\treturn o.n\n}\n\n" +
            "func Twice(o Order) int {\n\treturn o.Total() * 2\n}\n"
        val new = old.replace("Total", "Sum")

        val outcome = outcome(old, new)

        assertEquals(ReferencePass.Status.NOT_GROUPED, outcome.status)
        assertTrue(ReferenceTestSupport.references(outcome).isEmpty())
    }

    fun `test relationships 04 R6 R13 a call into another package and an unresolved name stay ordinary`() {
        val old = "package p\n\nimport \"fmt\"\n\nfunc Total() int {\n\treturn 2\n}\n\n" +
            "func Show() {\n\tfmt.Println(Total)\n\tTotal2()\n}\n"
        val new = "package p\n\nimport \"fmt\"\n\nfunc Sum() int {\n\treturn 2\n}\n\n" +
            "func Show() {\n\tfmt.Println(Sum)\n\tSum2()\n}\n"

        assertEquals(listOf("Total -> Sum"), spans(old, new))
    }

    fun `test relationships 04 R10 the resolver reports the Go whitespace policy and pairs calls by order`() {
        val old = "package p\n\nfunc Total() int {\n\treturn 2\n}\n\nfunc Use() int {\n\treturn Total() + Total()\n}\n"
        val new = "package p\n\nfunc Sum() int {\n\treturn 2\n}\n\nfunc Use() int {\n\treturn Sum()\n}\n"

        val outcome = outcome(old, new)
        val reference = ReferenceTestSupport.references(outcome).single()

        assertEquals(old.indexOf("Total() +"), reference.oldRange.start)
        assertEquals(WhitespacePolicy.LINE_BREAKS_SIGNIFICANT, outcome.whitespacePolicy)
    }

    private fun outcome(old: String, new: String): ReferencePass.Outcome =
        ReferenceTestSupport.outcome(project, GoReferenceResolver(), "go", "p.go", old, new)

    private fun spans(old: String, new: String): List<String> {
        val outcome = outcome(old, new)
        assertEquals(ReferencePass.Status.GROUPED, outcome.status)
        return ReferenceTestSupport.spans(old, new, ReferenceTestSupport.references(outcome))
    }
}
