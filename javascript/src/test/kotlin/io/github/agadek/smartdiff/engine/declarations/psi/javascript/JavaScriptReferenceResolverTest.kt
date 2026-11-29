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

    fun `test relationships 04 R20 a renamed getter groups its this access`() {
        val old = "class Order {\n  items = [];\n\n  get total() {\n    let sum = 0;\n    for (const item of this.items) {\n      sum += item.price * item.count;\n    }\n    return sum;\n  }\n\n  twice() {\n    return this.total * 2;\n  }\n}\n"
        val new = old.replace("total", "amount")

        assertEquals(listOf<String>("total -> amount"), spans(old, new))
    }

    fun `test relationships 04 R6 R13 a built-in call and an unresolved name stay ordinary`() {
        val old = "function total() {\n  return 2;\n}\n\nfunction show() {\n  return Math.max(total(), total2());\n}\n"
        val new = old.replace("total", "sum")

        assertEquals(listOf<String>("total -> sum"), spans(old, new))
    }

    fun `test relationships 04 R20 a renamed TypeScript class groups its type and new references`() {
        val old = "class Order {\n  id = 0;\n  name = \"\";\n}\n\nfunction make(): Order {\n  const o: Order = new Order();\n  return o;\n}\n"
        val new = old.replace("Order", "Purchase")

        assertEquals(listOf("Order -> Purchase", "Order -> Purchase", "Order -> Purchase"), typeScriptSpans(old, new))
    }

    fun `test relationships 04 R20 a renamed TypeScript interface groups its type references`() {
        val old = "interface Shape {\n  width: number;\n  height: number;\n}\n\nfunction area(s: Shape): number {\n  return s.width * s.height;\n}\n"
        val new = old.replace("Shape", "Box")

        assertEquals(listOf("Shape -> Box"), typeScriptSpans(old, new))
    }

    fun `test relationships 04 R20 a renamed TypeScript type alias and enum group their uses`() {
        val old = "type Id = string | number;\n\nenum Color {\n  Red,\n  Green,\n}\n\n" +
            "function paint(id: Id): Color {\n  return Color.Red;\n}\n"
        val new = old.replace("Id", "Key").replace("Color", "Tone")

        assertEquals(listOf("Color -> Tone", "Color -> Tone", "Id -> Key"), typeScriptSpans(old, new).sorted())
    }

    private fun outcome(old: String, new: String): ReferencePass.Outcome =
        ReferenceTestSupport.outcome(project, JavaScriptReferenceResolver(), "JavaScript", "a.js", old, new)

    private fun spans(old: String, new: String): List<String> =
        ReferenceTestSupport.spans(old, new, ReferenceTestSupport.references(outcome(old, new)))

    private fun typeScriptSpans(old: String, new: String): List<String> {
        val outcome = ReferenceTestSupport.outcome(project, JavaScriptReferenceResolver(), "TypeScript", "a.ts", old, new)
        return ReferenceTestSupport.spans(old, new, ReferenceTestSupport.references(outcome))
    }
}
