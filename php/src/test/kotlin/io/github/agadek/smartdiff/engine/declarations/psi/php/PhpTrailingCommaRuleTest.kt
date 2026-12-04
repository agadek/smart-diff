package io.github.agadek.smartdiff.engine.declarations.psi.php

import com.intellij.testFramework.fixtures.BasePlatformTestCase

/** The PHP trailing comma rule on the PHP lexer's tokens (declarations/13 R3, R10, R11). */
class PhpTrailingCommaRuleTest : BasePlatformTestCase() {

    private val rule = PhpEquivalenceRules.TrailingCommas
    private fun same(a: String, b: String) = assertTrue("$a ~ $b", sameUnder(rule, a, b))
    private fun differ(a: String, b: String) = assertFalse("$a !~ $b", sameUnder(rule, a, b))

    // declarations/13-php-equivalence-rules R10
    fun `test arrays, calls and parameter lists`() {
        same("\$a = [1, 2,];", "\$a = [1, 2];")
        same("\$a = ['a' => 1,];", "\$a = ['a' => 1];")
        same("\$a = array(1, 2,);", "\$a = array(1, 2);")
        same("f(\$a, \$b,);", "f(\$a, \$b);")
        same("\$o->m(\$a,);", "\$o->m(\$a);")
        same("Foo::m(\$a,);", "Foo::m(\$a);")
        same("\$f(\$a,);", "\$f(\$a);")
        same("f()(\$a,);", "f()(\$a);")
        same("\$a[0](\$x,);", "\$a[0](\$x);")
        same("new Foo(\$a,);", "new Foo(\$a);")
        same("new static(\$a,);", "new static(\$a);")
        same("new class(\$a,) {};", "new class(\$a) {};")
        same("function f(\$a, \$b,) {}", "function f(\$a, \$b) {}")
        same("\$c = function (\$x,) {};", "\$c = function (\$x) {};")
        same("\$c = fn (\$x,) => \$x;", "\$c = fn (\$x) => \$x;")
        same("\$c = function () use (\$y, \$z,) {};", "\$c = function () use (\$y, \$z) {};")
        same("\$a = isset(\$a, \$b,);", "\$a = isset(\$a, \$b);")
        same("unset(\$a,);", "unset(\$a);")
        same("unset(\$a, \$b,);", "unset(\$a, \$b);")
    }

    // declarations/13-php-equivalence-rules R10
    fun `test match bodies, grouped imports and attributes`() {
        same("\$m = match (\$v) { 1 => 'a', default => 'b', };", "\$m = match (\$v) { 1 => 'a', default => 'b' };")
        same("\$m = MATCH (\$v) { 1 => 'a', };", "\$m = MATCH (\$v) { 1 => 'a' };")
        same("use A\\{B, C,};", "use A\\{B, C};")
        same("#[Attr(1, 2,)] function f() {}", "#[Attr(1, 2)] function f() {}")
        same("#[A, B,] function f() {}", "#[A, B] function f() {}")
    }

    // declarations/13-php-equivalence-rules R11
    fun `test destructuring keeps its commas`() {
        differ("[\$a, \$b,] = \$c;", "[\$a, \$b] = \$c;")
        differ("['x' => \$a,] = \$c;", "['x' => \$a] = \$c;")
        differ("[[\$a, \$b,], \$c] = \$d;", "[[\$a, \$b], \$c] = \$d;")
        differ("list(\$a, \$b,) = \$c;", "list(\$a, \$b) = \$c;")
        differ("list([\$a,], \$b) = \$c;", "list([\$a], \$b) = \$c;")
        differ("foreach (\$x as [\$a, \$b,]) {}", "foreach (\$x as [\$a, \$b]) {}")
        differ("foreach (\$x as \$k => [\$a,]) {}", "foreach (\$x as \$k => [\$a]) {}")
        same("foreach ([1, 2,] as \$a) {}", "foreach ([1, 2] as \$a) {}")
        differ("[\$a, , \$b] = \$c;", "[\$a, \$b] = \$c;")
        differ("[\$a, ,] = \$c;", "[\$a,] = \$c;")
    }

    // declarations/13-php-equivalence-rules R11
    fun `test a comma before the parenthesis of anything that is not a call stays`() {
        differ("\$a = empty(\$a,);", "\$a = empty(\$a);")
        differ("eval('1;',);", "eval('1;');")
        differ("isset(\$a, , \$b);", "isset(\$a, \$b);")
        differ("exit(1,);", "exit(1);")
        differ("declare(strict_types=1,);", "declare(strict_types=1);")
        differ("for (\$i = 0, \$j = 1,; ;) {}", "for (\$i = 0, \$j = 1; ;) {}")
        differ("if (\$a,) {}", "if (\$a) {}")
        differ("\$c = function &(\$x,) {};", "\$c = function &(\$x) {};")
        differ("\$m = match (\$v,) { 1 => 'a' };", "\$m = match (\$v) { 1 => 'a' };")
    }

    // declarations/13-php-equivalence-rules R3
    fun `test a comma in an interpolated string stays`() {
        differ("\$a = \"{\$o->m(1,)}\";", "\$a = \"{\$o->m(1)}\";")
    }
}
