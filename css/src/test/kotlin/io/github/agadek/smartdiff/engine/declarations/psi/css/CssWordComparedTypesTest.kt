package io.github.agadek.smartdiff.engine.declarations.psi.css

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.engine.declarations.psi.WordComparedTypes

/** The provider's word-compared token types, on the real lexer (declarations/10 R26). */
class CssWordComparedTypesTest : BasePlatformTestCase() {

    // declarations/10-fine-grained-differencing R26
    fun `test CSS strings are word-compared`() = WordComparedTypes.check(
        "CSS",
        "/* a comment */\na::after { content: \"one wordmark\"; }\n",
        "a.css", expected = 1,
    )
}
