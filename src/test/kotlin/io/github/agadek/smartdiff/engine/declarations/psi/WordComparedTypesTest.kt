package io.github.agadek.smartdiff.engine.declarations.psi

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.engine.declarations.model.WordComparison

/** The word-compared token types of the PSI providers, on the real lexers (declarations/10 R26, R28). */
class WordComparedTypesTest : BasePlatformTestCase() {

    // declarations/10-fine-grained-differencing R26
    fun `test Java strings and text blocks are word-compared`() = WordComparedTypes.check(
        "JAVA",
        "class A {\n    // a comment\n    String a = \"one wordmark\";\n    String b = \"\"\"\n        two wordmark\n        \"\"\";\n}\n",
        "A.java", expected = 2,
    )

    // declarations/10-fine-grained-differencing R26
    fun `test Kotlin string parts are word-compared`() = WordComparedTypes.check(
        "kotlin",
        "class A {\n    // a comment\n    val a = \"one wordmark\"\n    val b = \"\"\"two wordmark\"\"\"\n    val c = \"three wordmark \$a\"\n}\n",
        "A.kt", expected = 3,
    )

    // declarations/10-fine-grained-differencing R26
    fun `test Scala strings are word-compared`() = WordComparedTypes.check(
        "Scala",
        "object A {\n  // a comment\n  val a = \"one wordmark\"\n  val b = \"\"\"two wordmark\"\"\"\n  val c = s\"three wordmark \$a\"\n}\n",
        "A.scala", expected = 3,
    )

    // declarations/10-fine-grained-differencing R26, R28
    fun `test Python strings are word-compared and docstrings compare as prose`() {
        val text = "def f():\n    \"\"\"One wordmark.\"\"\"\n    # a comment\n    a = \"two wordmark\"\n    b = \"\"\"three wordmark\"\"\"\n    c = f\"four wordmark {a}\"\n    return a\n"
        WordComparedTypes.check("Python", text, "a.py", expected = 4) { token ->
            if (token.text.startsWith("\"\"\"One")) WordComparison.PROSE else WordComparison.EXACT
        }
    }
}
