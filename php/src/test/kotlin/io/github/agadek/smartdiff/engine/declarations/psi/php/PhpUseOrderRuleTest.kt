package io.github.agadek.smartdiff.engine.declarations.psi.php

import com.intellij.testFramework.fixtures.BasePlatformTestCase

/** The PHP `use` order rule on the PHP lexer's tokens (declarations/13 R16 to R18). */
class PhpUseOrderRuleTest : BasePlatformTestCase() {

    private val rule = PhpEquivalenceRules.UseOrder
    private fun same(a: String, b: String) = assertTrue("$a ~ $b", sameUnder(rule, a, b))
    private fun differ(a: String, b: String) = assertFalse("$a !~ $b", sameUnder(rule, a, b))

    // declarations/13-php-equivalence-rules R16, R18
    fun `test imports of one scope are a set`() {
        same("use B;\nuse A;\n", "use A;\nuse B;\n")
        same("use A\\B;\n\nuse C;\nuse D\\E;\n", "use D\\E;\nuse C;\nuse A\\B;\n")
        same("namespace N;\nuse B;\nuse A;\nclass K {}", "namespace N;\nuse A;\nuse B;\nclass K {}")
        same("namespace N { use B; use A; }", "namespace N { use A; use B; }")
        same("namespace { use B; use A; }", "namespace { use A; use B; }")
    }

    // declarations/13-php-equivalence-rules R16
    fun `test groups are sets`() {
        same("use A\\{B, C};", "use A\\{C, B};")
        same("use A\\{B, C,};\nuse D;", "use D;\nuse A\\{C, B,};")
        same("use A\\{function b, const C as D, E};", "use A\\{E, const C as D, function b};")
        differ("use A\\{B, C,};", "use A\\{B, C};")
    }

    // declarations/13-php-equivalence-rules R16, R17
    fun `test an alias and a kind stay with their name`() {
        same("use A as X;\nuse B;", "use B;\nuse A as X;")
        same("use function A\\f;\nuse const A\\C;\nuse A;", "use A;\nuse const A\\C;\nuse function A\\f;")
        differ("use A as X;\nuse B as Y;", "use A as Y;\nuse B as X;")
        differ("use function A\\f;\nuse B;", "use A\\f;\nuse function B;")
        differ("use A\\B;\nuse C;", "use A\\D;\nuse C;")
    }

    // declarations/13-php-equivalence-rules R17
    fun `test what stays a change`() {
        differ("use A;\n// note\nuse B;", "use B;\n// note\nuse A;")
        differ("// note\nuse A;\nuse B;", "// note\nuse B;\nuse A;")
        differ("use A /* x */;\nuse B;", "use B;\nuse A /* x */;")
        differ("class K { use T1; use T2; }", "class K { use T2; use T1; }")
        differ("class K { use T1, T2; }", "class K { use T2, T1; }")
        differ("\$f = function () use (\$a, \$b) {};", "\$f = function () use (\$b, \$a) {};")
        differ("use A;\nfunction f() {}\nuse B;", "use B;\nfunction f() {}\nuse A;")
    }
}
