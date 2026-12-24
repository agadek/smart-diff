package io.github.agadek.smartdiff.engine.declarations.psi.rust

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.engine.declarations.psi.WordComparedTypes

/** The provider's word-compared token types, on the real lexer (declarations/10 R26). */
class RustWordComparedTypesTest : BasePlatformTestCase() {

    // declarations/10-fine-grained-differencing R26
    fun `test Rust strings are word-compared`() = WordComparedTypes.check(
        "Rust",
        "// a comment\nfn f() {\n    let a = \"one wordmark\";\n    let b = r\"two wordmark\";\n}\n",
        "a.rs", expected = 2,
    )
}
