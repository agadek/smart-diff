package io.github.agadek.smartdiff.engine.declarations.psi

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.api.Subject

/**
 * Short helpers that replaced their code with a call (declarations/05-extraction-detection R5, R18), on the Java and
 * Kotlin providers' real tokens.
 */
class ShortExtractionTest : BasePlatformTestCase() {

    private fun extractions(language: String, fileName: String, old: String, new: String): List<String> {
        val result = DeclarationEngine(project).compare(ComparisonRequest(old, new, language, fileName), Cancellation.NONE)
        return result.relationships.filter { RelationshipKind.EXTRACT in it.kinds }.map { relationship ->
            val source = relationship.old.single().subject as Subject.Declaration
            val target = relationship.new.single().subject as Subject.Declaration
            "${source.name} -> ${target.name}"
        }.sorted()
    }

    fun `test R18 a short helper links to every method whose code a call to it replaced`() {
        // declarations/05-extraction-detection R18
        val old = """
            class Range {
                char start;
                char end;
                boolean isFull() {
                    return start == 0 && end == Character.MAX_VALUE;
                }
                boolean touchesTop(Range other) {
                    return other.end == Character.MAX_VALUE;
                }
                boolean isTop() {
                    if (end == Character.MAX_VALUE) return true;
                    return false;
                }
            }
        """.trimIndent()
        val new = """
            class Range {
                char start;
                char end;
                boolean isFull() {
                    return start == 0 && isEndMax();
                }
                boolean touchesTop(Range other) {
                    return other.isEndMax();
                }
                boolean isTop() {
                    if (isEndMax()) return true;
                    return false;
                }
                private boolean isEndMax() {
                    return end == Character.MAX_VALUE;
                }
            }
        """.trimIndent()

        assertEquals(
            listOf("isFull -> isEndMax", "isTop -> isEndMax", "touchesTop -> isEndMax"),
            extractions("JAVA", "Range.java", old, new),
        )
    }

    fun `test R18 a short helper called where its code went stays added when its removed run is under a tile`() {
        // declarations/05-extraction-detection R5, R18: the run of removed code must have at least 5 tokens
        val old = "class Range {\n    int end;\n    boolean full() {\n        return end > 9;\n    }\n}\n"
        val new = "class Range {\n    int end;\n    boolean full() {\n        return isTop();\n    }\n" +
            "    private boolean isTop() {\n        return end > 9;\n    }\n}\n"

        assertEquals(emptyList<String>(), extractions("JAVA", "Range.java", old, new))
    }

    fun `test R5 R18 a short helper that is not called where the code went stays added`() {
        // declarations/05-extraction-detection R5, R18
        val old = """
            class Range {
                char end;
                boolean isFull() {
                    return end == Character.MAX_VALUE;
                }
            }
        """.trimIndent()
        val new = """
            class Range {
                char end;
                boolean isFull() {
                    return false;
                }
                private boolean isEndMax() {
                    return end == Character.MAX_VALUE;
                }
            }
        """.trimIndent()

        assertEquals(emptyList<String>(), extractions("JAVA", "Range.java", old, new))
    }

    fun `test R5 a getter shorter than a tile stays added even when it is called`() {
        // declarations/05-extraction-detection R5
        val old = "class Box {\n    int n;\n    int twice() {\n        return n * 2;\n    }\n}\n"
        val new = "class Box {\n    int n;\n    int twice() {\n        return size() * 2;\n    }\n    int size() {\n        return n;\n    }\n}\n"

        assertEquals(emptyList<String>(), extractions("JAVA", "Box.java", old, new))
    }

    fun `test R18 a Kotlin expression-bodied helper links to the code it replaced`() {
        // declarations/05-extraction-detection R15, R18
        val old = "class Cart(val items: List<Int>) {\n    fun summary(): String =\n        if (items.size == 0) \"none\" else \"some\"\n}\n"
        val new = "class Cart(val items: List<Int>) {\n    fun summary(): String =\n        if (isEmpty()) \"none\" else \"some\"\n\n" +
            "    private fun isEmpty() = items.size == 0\n}\n"

        assertEquals(listOf("summary -> isEmpty"), extractions("kotlin", "Cart.kt", old, new))
    }

    fun `test R19 a Kotlin extension property whose getter replaced a condition links to it`() {
        // declarations/05-extraction-detection R19
        val old = """
            object Provider {
                fun update(where: Boolean?, dialect: Dialect) {
                    if (where != null && (dialect as H2Dialect).h2Mode != H2Dialect.Mode.Oracle) {
                        throw IllegalStateException()
                    }
                }
            }
        """.trimIndent()
        val new = """
            object Provider {
                private val Dialect.isH2Oracle: Boolean
                    get() = h2Mode == H2Dialect.Mode.Oracle

                fun update(where: Boolean?, dialect: Dialect) {
                    if (where != null && !dialect.isH2Oracle) {
                        throw IllegalStateException()
                    }
                }
            }
        """.trimIndent()

        assertEquals(listOf("update -> isH2Oracle"), extractions("kotlin", "Provider.kt", old, new))
    }

    fun `test R19 a Java constant that replaced a call links to it`() {
        // declarations/05-extraction-detection R19
        val old = "class Reader {\n    boolean skip(Source source) {\n        return source.indexOf(ByteString.encodeUtf8(\"*/\")) != -1;\n    }\n}\n"
        val new = "class Reader {\n    private static final ByteString CLOSE = ByteString.encodeUtf8(\"*/\");\n" +
            "    boolean skip(Source source) {\n        return source.indexOf(CLOSE) != -1;\n    }\n}\n"

        assertEquals(listOf("skip -> CLOSE"), extractions("JAVA", "Reader.java", old, new))
    }

    fun `test R19 a property whose code was removed but which is not used in its place stays added`() {
        // declarations/05-extraction-detection R19
        val old = "class Cart(val items: List<Int>) {\n    fun summary(): String =\n        if (items.size == 0) \"none\" else \"some\"\n}\n"
        val new = "class Cart(val items: List<Int>) {\n    fun summary(): String = \"some\"\n\n" +
            "    private val isEmpty: Boolean get() = items.size == 0\n}\n"

        assertEquals(emptyList<String>(), extractions("kotlin", "Cart.kt", old, new))
    }
}
