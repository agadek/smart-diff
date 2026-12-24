package io.github.agadek.smartdiff.engine.declarations.psi.go

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.engine.declarations.psi.WordComparedTypes

/** The provider's word-compared token types, on the real lexer (declarations/10 R26). */
class GoWordComparedTypesTest : BasePlatformTestCase() {

    // declarations/10-fine-grained-differencing R26
    fun `test Go strings are word-compared`() = WordComparedTypes.check(
        "go",
        "package a\n\n// a comment\nvar a = \"one wordmark\"\nvar b = `two wordmark`\n",
        "a.go", expected = 2,
    )
}
