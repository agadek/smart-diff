package io.github.agadek.smartdiff.engine.declarations.psi.php

import com.intellij.testFramework.fixtures.BasePlatformTestCase

/** The PHP short array syntax rule on the PHP lexer's tokens (declarations/13 R3, R8, R9). */
class PhpArraySyntaxRuleTest : BasePlatformTestCase() {

    private val rule = PhpEquivalenceRules.ArraySyntax
    private fun same(a: String, b: String) = assertTrue("$a ~ $b", sameUnder(rule, a, b))
    private fun differ(a: String, b: String) = assertFalse("$a !~ $b", sameUnder(rule, a, b))

    // declarations/13-php-equivalence-rules R8
    fun `test array literals in either direction`() {
        same("\$a = array(1, 2);", "\$a = [1, 2];")
        same("\$a = [1, 2];", "\$a = array(1, 2);")
        same("\$a = array('a' => 1);", "\$a = ['a' => 1];")
        same("\$a = Array('a' => 1);", "\$a = ['a' => 1];")
        same("\$a = ARRAY();", "\$a = [];")
        same("\$a = array (1);", "\$a = [1];")
        same("\$a = array(array(1), [2, array(3)]);", "\$a = [[1], [2, [3]]];")
        same("f(array(g(1), 2));", "f([g(1), 2]);")
        same("function f(\$a = array()) {}", "function f(\$a = []) {}")
    }

    // declarations/13-php-equivalence-rules R9
    fun `test what stays different`() {
        differ("list(\$a, \$b) = \$c;", "[\$a, \$b] = \$c;")
        differ("Foo::array(1);", "Foo::[1];")
        differ("\$x->array(1);", "\$x->[1];")
        differ("function f(array \$a) {}", "function f([\$a]) {}")
        differ("\$a = array(1, 2);", "\$a = [2, 1];")
    }

    // declarations/13-php-equivalence-rules R3
    fun `test array inside an interpolated string keeps its text`() {
        differ("\$a = \"{\$f(array(1))}\";", "\$a = \"{\$f([1])}\";")
    }
}
