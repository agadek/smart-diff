package io.github.agadek.smartdiff.engine.declarations.psi.php

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.engine.declarations.psi.WordComparedTypes

/** The provider's word-compared token types, on the real lexer (declarations/10 R26). */
class PhpWordComparedTypesTest : BasePlatformTestCase() {

    // declarations/10-fine-grained-differencing R26
    fun `test PHP strings are word-compared`() = WordComparedTypes.check(
        "PHP",
        "<?php\n// a comment\n\$a = 'one wordmark';\n\$b = \"two wordmark\";\n",
        "a.php", expected = 2,
    )
}
