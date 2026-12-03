package io.github.agadek.smartdiff.engine.declarations.psi.php

import com.intellij.testFramework.fixtures.BasePlatformTestCase

/** The PHP redundant parentheses rule on the PHP lexer's tokens (declarations/13 R3, R14, R15). */
class PhpRedundantParenthesesRuleTest : BasePlatformTestCase() {

    private val rule = PhpEquivalenceRules.RedundantParentheses
    private fun same(a: String, b: String) = assertTrue("$a ~ $b", sameUnder(rule, a, b))
    private fun differ(a: String, b: String) = assertFalse("$a !~ $b", sameUnder(rule, a, b))

    // declarations/13-php-equivalence-rules R14
    fun `test each row of the table`() {
        same("\$a = (1 + 2);", "\$a = 1 + 2;")
        for (op in listOf("+=", "-=", "*=", "/=", ".=", "%=", "**=", "??=", "&=", "|=", "^=", "<<=", ">>=")) {
            same("\$a $op (\$b + 1);", "\$a $op \$b + 1;")
        }
        same("f(\$a = (1));", "f(\$a = 1);")
        same("function f() { return (\$a); }", "function f() { return \$a; }")
        same("function f() { return (\$a + \$b); }", "function f() { return \$a + \$b; }")
        same("print (\$a);", "print \$a;")
        same("function g() { yield (\$a); }", "function g() { yield \$a; }")
        same("throw (new E());", "throw new E();")
        same("echo (\$a), 'b';", "echo \$a, 'b';")
        same("echo (\$a);", "echo \$a;")
        same("if ((\$a)) {}", "if (\$a) {}")
        same("while ((\$a < 1)) {}", "while (\$a < 1) {}")
        same("switch ((\$a)) {}", "switch (\$a) {}")
        same("f((\$a + 1), \$b);", "f(\$a + 1, \$b);")
        same("f(\$a, (\$b . 'x'));", "f(\$a, \$b . 'x');")
        same("\$a = [(1 + 2), 3];", "\$a = [1 + 2, 3];")
        same("\$a = \$b[(\$i)];", "\$a = \$b[\$i];")
        same("\$a = ((1 + 2));", "\$a = 1 + 2;")
        same("\$a = (1) ?>", "\$a = 1 ?>")
        same("\$a = (\$b);", "\$a = \$b;")
    }

    // declarations/13-php-equivalence-rules R15
    fun `test what keeps its parentheses`() {
        differ("\$a = new (\$b);", "\$a = new \$b;")
        differ("\$a = (clone \$x)->m();", "\$a = clone \$x->m();")
        differ("\$a = (new Foo)->m();", "\$a = new Foo->m();")
        differ("\$a = (function () {})();", "\$a = function () {}();")
        differ("\$a = (fn () => 1)();", "\$a = fn () => 1();")
        differ("\$a = &(\$b);", "\$a = &\$b;")
        differ("\$a = @(\$b);", "\$a = @\$b;")
        differ("\$a = (\$b + 1) * 2;", "\$a = \$b + 1 * 2;")
        differ("print (\$a) . 'b';", "print \$a . 'b';")
        differ("include ('a.php');", "include 'a.php';")
        differ("\$a = [(\$k => \$v)];", "\$a = [\$k => \$v];")
        differ("\$a = (\$b ? \$c : \$d);", "\$a = \$b ? \$c : \$d;")
        differ("\$a = (\$b ?: \$d);", "\$a = \$b ?: \$d;")
        differ("\$a = (\$b ?? \$c);", "\$a = \$b ?? \$c;")
        differ("\$a = (\$b and \$c);", "\$a = \$b and \$c;")
        differ("\$a = (\$b or \$c);", "\$a = \$b or \$c;")
        differ("\$a = (\$b xor \$c);", "\$a = \$b xor \$c;")
        differ("\$a = (yield \$b);", "\$a = yield \$b;")
        differ("foreach ((\$a) as \$b) {}", "foreach (\$a as \$b) {}")
    }

    // declarations/13-php-equivalence-rules R15
    fun `test a variable argument and a by-reference return keep their parentheses`() {
        differ("f((\$a));", "f(\$a);")
        differ("f(\$x, (\$a->b));", "f(\$x, \$a->b);")
        differ("f((\$a[0]));", "f(\$a[0]);")
        differ("f((Foo::\$a));", "f(Foo::\$a);")
        differ("f(((\$a)));", "f(\$a);")
        same("f(((\$a)));", "f((\$a));")
        same("f((\$a->m()));", "f(\$a->m());")
        same("\$x = [(\$a)];", "\$x = [\$a];")
        differ("function &f() { return (\$a); }", "function &f() { return \$a; }")
        differ("function &g() { yield (\$a); }", "function &g() { yield \$a; }")
    }

    // declarations/13-php-equivalence-rules R3
    fun `test a pair inside an interpolated string stays`() {
        differ("\$a = \"{\$o->m((1))}\";", "\$a = \"{\$o->m(1)}\";")
    }
}
