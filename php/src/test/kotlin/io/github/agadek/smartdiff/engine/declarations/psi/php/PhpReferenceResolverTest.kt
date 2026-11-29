package io.github.agadek.smartdiff.engine.declarations.psi.php

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.references.ReferencePass
import io.github.agadek.smartdiff.references.ReferenceTestSupport

/** PHP rename usages (relationships/04 R20; languages/19-php R15), resolved from light copies. */
class PhpReferenceResolverTest : BasePlatformTestCase() {

    fun `test relationships 04 R20 a renamed function groups its calls`() {
        val old = "<?php\n\nfunction total(): int\n{\n    return 2;\n}\n\nfunction twice(): int\n{\n    return total() * 2;\n}\n"
        val new = "<?php\n\nfunction sum(): int\n{\n    return 2;\n}\n\nfunction twice(): int\n{\n    return sum() * 2;\n}\n"

        assertEquals(listOf<String>("total -> sum"), spans(old, new))
    }

    fun `test relationships 04 R20 a renamed method groups a this call`() {
        val old = "<?php\n\nclass Order\n{\n    public function total(): int\n    {\n        return 2;\n    }\n\n    public function twice(): int\n    {\n        return ${"$"}this->total() * 2;\n    }\n}\n"
        val new = "<?php\n\nclass Order\n{\n    public function sum(): int\n    {\n        return 2;\n    }\n\n    public function twice(): int\n    {\n        return ${"$"}this->sum() * 2;\n    }\n}\n"

        assertEquals(listOf<String>("total -> sum"), spans(old, new))
    }

    fun `test relationships 04 R20 a renamed class groups its type and new references`() {
        val old = "<?php\n\nclass Order\n{\n    public int ${"$"}id = 0;\n    public string ${"$"}name = \"\";\n}\n\nfunction make(): Order\n{\n    return new Order();\n}\n"
        val new = "<?php\n\nclass Purchase\n{\n    public int ${"$"}id = 0;\n    public string ${"$"}name = \"\";\n}\n\nfunction make(): Purchase\n{\n    return new Purchase();\n}\n"

        assertEquals(listOf<String>("Order -> Purchase", "Order -> Purchase"), spans(old, new))
    }

    fun `test relationships 04 R6 a method call on another variable stays ordinary`() {
        val old = "<?php\n\nclass Order\n{\n    public function total(): int\n    {\n        return 2;\n    }\n}\n\nfunction twice(Order ${"$"}o): int\n{\n    return ${"$"}o->total() * 2;\n}\n"
        val new = "<?php\n\nclass Order\n{\n    public function sum(): int\n    {\n        return 2;\n    }\n}\n\nfunction twice(Order ${"$"}o): int\n{\n    return ${"$"}o->sum() * 2;\n}\n"

        assertEquals(listOf<String>(), spans(old, new))
    }

    fun `test relationships 04 R21 R22 a class name call groups and a self call does not resolve and stays ordinary`() {
        val old = "<?php\n\nclass Order\n{\n    public static function total(): int\n    {\n        return 2;\n    }\n\n" +
            "    public static function twice(): int\n    {\n        return self::total() * 2;\n    }\n\n" +
            "    public static function thrice(): int\n    {\n        return Order::total() * 3;\n    }\n}\n"
        val new = old.replace("total", "sum")

        val references = ReferenceTestSupport.references(outcome(old, new))

        assertEquals(listOf(old.indexOf("total() * 3")), references.map { it.oldRange.start })
    }

    fun `test relationships 04 R6 R13 a built-in call and an unresolved name stay ordinary`() {
        val old = "<?php\n\nfunction total(): int\n{\n    return 2;\n}\n\n" +
            "function show(): int\n{\n    return max(total(), total2());\n}\n"
        val new = old.replace("total", "sum")

        assertEquals(listOf("total -> sum"), spans(old, new))
    }

    private fun outcome(old: String, new: String): ReferencePass.Outcome =
        ReferenceTestSupport.outcome(project, PhpReferenceResolver(), "PHP", "a.php", old, new)

    private fun spans(old: String, new: String): List<String> =
        ReferenceTestSupport.spans(old, new, ReferenceTestSupport.references(outcome(old, new)))
}
