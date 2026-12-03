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
        differ("\$a = new READONLY class {};", "\$a = new readonly class {};")
    }

    // declarations/13-php-equivalence-rules R13
    fun `test a keyword-typed name after a class-like keyword keeps its case`() {
        // `list` is a reserved word, so none of these is valid PHP; the lexer still gives `LIST` its keyword type, and
        // each line fails without its entry in KEEP_AFTER. Other names, such as `Enum`, are identifiers.
        differ("class LIST {}", "class list {}")
        differ("interface LIST {}", "interface list {}")
        differ("trait LIST {}", "trait list {}")
        differ("enum LIST {}", "enum list {}")
        differ("class K extends LIST {}", "class K extends list {}")
        differ("class K implements LIST {}", "class K implements list {}")
        differ("\$a = new LIST();", "\$a = new list();")
        differ("\$a = \$b instanceof LIST;", "\$a = \$b instanceof list;")
    }

    // declarations/13-php-equivalence-rules R12
    fun `test a keyword after a class-like keyword that is no name is still lowered`() {
        same("\$a = new CLASS(\$b) {};", "\$a = new class(\$b) {};")
        same("\$a = new STATIC();", "\$a = new static();")
        same("\$a = \$b instanceof STATIC;", "\$a = \$b instanceof static;")
        same("\$a = new class EXTENDS Foo IMPLEMENTS Bar {};", "\$a = new class extends Foo implements Bar {};")
        same("class K EXTENDS A IMPLEMENTS B {}", "class K extends A implements B {}")
        same("INTERFACE I {} TRAIT T {} ENUM E {}", "interface I {} trait T {} enum E {}")
    }

    // declarations/13-php-equivalence-rules R3, R13
    fun `test text inside strings keeps its case`() {
        differ("\$a = 'TRUE';", "\$a = 'true';")
        differ("\$a = \"{\$b} TRUE\";", "\$a = \"{\$b} true\";")
        differ("\$a = <<<EOT\nNULL \$x\nEOT;\n", "\$a = <<<EOT\nnull \$x\nEOT;\n")
    }
}
