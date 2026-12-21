package io.github.agadek.smartdiff.engine.declarations.psi

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.ConfidencePolicy
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.api.Subject

/**
 * A rename whose old name a new declaration took (relationships/03-relationship-matching R22) and a rename known only
 * from its uses (R23), on the Java and Kotlin providers' real tokens.
 */
class RecallMissesTest : BasePlatformTestCase() {

    private fun renames(
        language: String,
        fileName: String,
        old: String,
        new: String,
        confidence: ConfidencePolicy = ConfidencePolicy.DEFAULT,
    ): List<String> {
        val request = ComparisonRequest(old, new, language, fileName, confidence = confidence)
        val result = DeclarationEngine(project).compare(request, Cancellation.NONE)
        return result.relationships.filter { RelationshipKind.RENAME in it.kinds }.map { relationship ->
            val source = relationship.old.single().subject as Subject.Declaration
            val target = relationship.new.single().subject as Subject.Declaration
            "${source.name} -> ${target.name} ${relationship.confidence}"
        }.sorted()
    }

    fun `test R22 a renamed test whose old name a new test took is a rename`() {
        // relationships/03-relationship-matching R22
        val old = """
            class CallTest {
                @Test
                fun httpWithExcessiveHeaders() {
                    val longLine = "HTTP/1.1 200 " + stringFill('O', 256 * 1024) + "K"
                    server.protocols = listOf(Protocol.HTTP_1_1)
                    server.enqueue(MockResponse.Builder().status(longLine).body("I'm not even supposed to be here today.").build())
                    executeSynchronously("/").assertFailureMatches(".*unexpected end of stream on " + server.url("/").redact())
                }

                private fun stringFill(fillChar: Char, length: Int): String {
                    val value = CharArray(length)
                    Arrays.fill(value, fillChar)
                    return String(value)
                }
            }
        """.trimIndent()
        val new = """
            class CallTest {
                @Test
                fun httpWithExcessiveStatusLine() {
                    val longLine = "HTTP/1.1 200 " + "O".repeat(256 * 1024) + "K"
                    server.protocols = listOf(Protocol.HTTP_1_1)
                    server.enqueue(MockResponse.Builder().status(longLine).body("I'm not even supposed to be here today.").build())
                    executeSynchronously("/").assertFailureMatches(".*unexpected end of stream on " + server.url("/").redact())
                }

                @Test
                fun httpWithExcessiveHeaders() {
                    server.protocols = listOf(Protocol.HTTP_1_1)
                    server.enqueue(MockResponse.Builder().addHeader("Set-Cookie", "a=" + "A".repeat(255 * 1024)).build())
                    executeSynchronously("/").assertFailureMatches(".*unexpected end of stream")
                }
            }
        """.trimIndent()

        val result = renames("kotlin", "CallTest.kt", old, new)
        assertEquals(1, result.size)
        assertTrue(result.single(), result.single().startsWith("httpWithExcessiveHeaders -> httpWithExcessiveStatusLine "))
    }

    fun `test R22 a method that calls the added one is an extraction, not a reused name`() {
        // relationships/03-relationship-matching R22, condition 5
        val old = """
            class Order {
                String render(List<String> lines) {
                    StringBuilder out = new StringBuilder();
                    for (String line : lines) {
                        out.append(line).append('\n');
                    }
                    return out.toString();
                }
            }
        """.trimIndent()
        val new = """
            class Order {
                String render(List<String> lines) {
                    return renderLines(lines);
                }
                private String renderLines(List<String> lines) {
                    StringBuilder out = new StringBuilder();
                    for (String line : lines) {
                        out.append(line).append('\n');
                    }
                    return out.toString();
                }
            }
        """.trimIndent()

        assertEquals(emptyList<String>(), renames("JAVA", "Order.java", old, new))
    }

    fun `test R22 a same-name pair stays when no added declaration is clearly closer`() {
        // relationships/03-relationship-matching R22
        val old = """
            class Totals {
                int total(int[] items) {
                    int sum = 0;
                    for (int item : items) sum += item;
                    return sum;
                }
            }
        """.trimIndent()
        val new = """
            class Totals {
                int total(int[] items) {
                    int sum = 0;
                    for (int item : items) sum += item * 2;
                    return sum;
                }
                int legacyTotal(int[] items) {
                    int sum = 0;
                    for (int item : items) sum += item;
                    return sum;
                }
            }
        """.trimIndent()

        assertEquals(emptyList<String>(), renames("JAVA", "Totals.java", old, new))
    }

    private val readerOld = """
        final class Reader {
            int next() throws IOException {
                if (!skipTo("*/")) {
                    throw syntaxError("Unterminated comment");
                }
                buffer.readByte();
                return 0;
            }

            private boolean skipTo(String toFind) throws IOException {
                outer:
                for (; source.request(toFind.length()); ) {
                    for (int c = 0; c < toFind.length(); c++) {
                        if (buffer.getByte(c) != toFind.charAt(c)) {
                            buffer.readByte();
                            continue outer;
                        }
                    }
                    return true;
                }
                return false;
            }
        }
    """.trimIndent()

    private val readerNew = """
        final class Reader {
            int next() throws IOException {
                if (!skipToEndOfBlockComment()) {
                    throw syntaxError("Unterminated comment");
                }
                return 0;
            }

            private boolean skipToEndOfBlockComment() throws IOException {
                long index = source.indexOf(CLOSING_BLOCK_COMMENT);
                boolean found = index != -1;
                buffer.skip(found ? index + CLOSING_BLOCK_COMMENT.size() : buffer.size());
                return found;
            }
        }
    """.trimIndent()

    fun `test R23 a method renamed and rewritten pairs by its replaced call`() {
        // relationships/03-relationship-matching R23
        assertEquals(listOf("skipTo -> skipToEndOfBlockComment MEDIUM"), renames("JAVA", "Reader.java", readerOld, readerNew))
    }

    fun `test R23 a raised medium threshold makes a call-site rename low`() {
        // relationships/03-relationship-matching R19, R23
        val raised = ConfidencePolicy(high = 0.82, medium = 0.75)
        assertEquals(listOf("skipTo -> skipToEndOfBlockComment LOW"), renames("JAVA", "Reader.java", readerOld, readerNew, raised))
    }

    fun `test R23 a removed name still used, or used beside another new name, does not pair`() {
        // relationships/03-relationship-matching R23
        val stillUsed = readerOld.replace("buffer.readByte();\n        return 0;", "buffer.readByte();\n        return skipTo(\"x\") ? 1 : 0;")
        val stillUsedNew = readerNew.replace("return 0;\n    }\n\n    private", "return skipTo(\"x\") ? 1 : 0;\n    }\n\n    private")
        assertEquals(emptyList<String>(), renames("JAVA", "Reader.java", stillUsed, stillUsedNew))

        val twoNames = readerNew
            .replace("if (!skipToEndOfBlockComment()) {", "if (!(skipBlank() || skipToEndOfBlockComment())) {")
            .replace("    private boolean skipToEndOfBlockComment()", "    private boolean skipBlank() {\n        return true;\n    }\n\n    private boolean skipToEndOfBlockComment()")
        assertEquals(emptyList<String>(), renames("JAVA", "Reader.java", readerOld, twoNames))
    }
}
