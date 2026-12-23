package io.github.agadek.smartdiff.engine.declarations.psi.javascript

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.engine.declarations.psi.WordComparedTypes

/** The provider's word-compared token types, on the real lexer (declarations/10 R26). */
class JavaScriptWordComparedTypesTest : BasePlatformTestCase() {

    // declarations/10-fine-grained-differencing R26
    fun `test JavaScript strings and template text are word-compared`() = WordComparedTypes.check(
        "JavaScript",
        "// a comment\nconst a = \"one wordmark\";\nconst b = 'two wordmark';\nconst c = `three wordmark \${a}`;\n",
        "a.js", expected = 3,
    )
}
