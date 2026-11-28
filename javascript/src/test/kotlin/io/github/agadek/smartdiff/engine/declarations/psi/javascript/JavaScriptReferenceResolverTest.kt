package io.github.agadek.smartdiff.engine.declarations.psi.javascript

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.references.ReferencePass
import io.github.agadek.smartdiff.references.ReferenceTestSupport

/** JavaScript and TypeScript rename usages (relationships/04 R20; languages/16-javascript-typescript R20), resolved from light copies. */
class JavaScriptReferenceResolverTest : BasePlatformTestCase() {

    fun `test relationships 04 R20 a renamed function groups its calls`() {
        val old = "function total() {\n  return 2;\n}\n\nfunction twice() {\n  return total() * 2;\n}\n"
        val new = "function sum() {\n  return 2;\n}\n\nfunction twice() {\n  return sum() * 2;\n}\n"

        assertEquals(listOf<String>("total -> sum"), spans(old, new))
    }

    fun `test relationships 04 R20 a renamed method groups a this call`() {
        val old = "class Order {\n  total() {\n    return 2;\n  }\n\n  twice() {\n    return this.total() * 2;\n  }\n}\n"
        val new = "class Order {\n  sum() {\n    return 2;\n  }\n\n  twice() {\n    return this.sum() * 2;\n  }\n}\n"

        assertEquals(listOf<String>("total -> sum"), spans(old, new))
    }

    fun `test relationships 04 R20 a renamed class groups its new references`() {
        val old = "class Order {\n  constructor(id) {\n    this.id = id;\n  }\n}\n\nfunction make(id) {\n  return new Order(id);\n}\n"
        val new = "class Purchase {\n  constructor(id) {\n    this.id = id;\n  }\n}\n\nfunction make(id) {\n  return new Purchase(id);\n}\n"

        assertEquals(listOf<String>("Order -> Purchase"), spans(old, new))
    }

    fun `test relationships 04 R6 a method call on another value stays ordinary`() {
        val old = "class Order {\n  total() {\n    return 2;\n  }\n}\n\nfunction twice(o) {\n  return o.total() * 2;\n}\n"
        val new = "class Order {\n  sum() {\n    return 2;\n  }\n}\n\nfunction twice(o) {\n  return o.sum() * 2;\n}\n"

        assertEquals(listOf<String>(), spans(old, new))
    }

    private fun outcome(old: String, new: String): ReferencePass.Outcome =
        ReferenceTestSupport.outcome(project, JavaScriptReferenceResolver(), "JavaScript", "a.js", old, new)

    private fun spans(old: String, new: String): List<String> =
        ReferenceTestSupport.spans(old, new, ReferenceTestSupport.references(outcome(old, new)))
}
