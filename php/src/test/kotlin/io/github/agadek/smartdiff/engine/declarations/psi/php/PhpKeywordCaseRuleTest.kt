package io.github.agadek.smartdiff.engine.declarations.psi.php

import com.intellij.testFramework.fixtures.BasePlatformTestCase

/** The PHP keyword case rule on the PHP lexer's tokens (declarations/13 R3, R12, R13). */
class PhpKeywordCaseRuleTest : BasePlatformTestCase() {

    private val rule = PhpEquivalenceRules.KeywordCase
    private fun same(a: String, b: String) = assertTrue("$a ~ $b", sameUnder(rule, a, b))
    private fun differ(a: String, b: String) = assertFalse("$a !~ $b", sameUnder(rule, a, b))

    // declarations/13-php-equivalence-rules R12
    fun `test keywords and constants in another case`() {
        same("\$a = TRUE;", "\$a = true;")
        same("\$a = FaLsE;", "\$a = false;")
        same("\$a = NULL;", "\$a = null;")
        same("if (\$a) {} ELSE {}", "if (\$a) {} else {}")
        same("Function f() {}", "function f() {}")
        same("\$a = NEW Foo();", "\$a = new Foo();")
        same("IF (\$a) { ECHO 1; } ELSEIF (\$b) { RETURN; }", "if (\$a) { echo 1; } elseif (\$b) { return; }")
        same("\$a = ISSET(\$b) AND \$c INSTANCEOF D;", "\$a = isset(\$b) and \$c instanceof D;")
        same("\$a = ARRAY(1);", "\$a = array(1);")
        same("function f(?int \$a = NULL): ?Foo {}", "function f(?int \$a = null): ?Foo {}")
        same("switch (\$a) { CASE 1: BREAK; DEFAULT: }", "switch (\$a) { case 1: break; default: }")
    }

    // declarations/13-php-equivalence-rules R13
    fun `test names and other positions keep their case`() {
        differ("Foo();", "foo();")
        differ("\$a = new Foo();", "\$a = new foo();")
        differ("\$a = FOO;", "\$a = foo;")
        differ("\$a = MATCH (\$b) {};", "\$a = match (\$b) {};")
        differ("\$a = \\TRUE;", "\$a = \\true;")
        differ("\$a = Foo::TRUE;", "\$a = Foo::true;")
        differ("\$a = \$x->NULL;", "\$a = \$x->null;")
        differ("\$a = \$x->LIST();", "\$a = \$x->list();")
        differ("\$a = Foo::ARRAY();", "\$a = Foo::array();")
        differ("class K { function LIST() {} }", "class K { function list() {} }")
        differ("class K { const NULL = 1; }", "class K { const null = 1; }")
        differ("enum E { case Null; }", "enum E { case null; }")
        differ("\$a = NULL();", "\$a = null();")
        differ("f(NULL: 1);", "f(null: 1);")
        differ("\$Null = 1;", "\$null = 1;")
        differ("\$a = (INT) \$b;", "\$a = (int) \$b;")
        differ("class Identifier {}", "class identifier {}")
        differ("class Enum {}", "class enum {}")
        differ("interface From {}", "interface from {}")
        differ("trait Enum {}", "trait enum {}")
        differ("enum Enum {}", "enum enum {}")
        differ("\$a = new Enum();", "\$a = new enum();")
        differ("class K extends Enum implements From {}", "class K extends enum implements from {}")
        differ("\$a = \$b instanceof Enum;", "\$a = \$b instanceof enum;")
        differ("class List {}", "class list {}")
    }

    // declarations/13-php-equivalence-rules R3, R13
    fun `test text inside strings keeps its case`() {
        differ("\$a = 'TRUE';", "\$a = 'true';")
        differ("\$a = \"{\$b} TRUE\";", "\$a = \"{\$b} true\";")
        differ("\$a = <<<EOT\nNULL \$x\nEOT;\n", "\$a = <<<EOT\nnull \$x\nEOT;\n")
    }
}
