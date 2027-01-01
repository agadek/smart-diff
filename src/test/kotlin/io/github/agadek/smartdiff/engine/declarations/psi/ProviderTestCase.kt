package io.github.agadek.smartdiff.engine.declarations.psi

import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.util.ThrowableComputable
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.declarations.model.Declaration
import io.github.agadek.smartdiff.engine.declarations.model.DeclarationTree

/** Builds declaration trees with a registered provider, the way the declaration engine does. */
abstract class ProviderTestCase : BasePlatformTestCase() {

    /** The provider registered for [languageId]; finding it checks that its descriptor registers it. */
    protected fun provider(languageId: String): DeclarationProvider {
        val providers = DeclarationProvider.EP_NAME.extensionList.filter { it.supports(languageId) }
        return providers.singleOrNull()
            ?: providers.singleOrNull { it.analysisNote == null }
            ?: error("expected exactly one provider for $languageId, found ${DeclarationProvider.EP_NAME.extensionList}")
    }

    protected fun build(languageId: String, text: String, fileName: String? = null): DeclarationTree {
        val provider = provider(languageId)
        val tree = ReadAction.compute(ThrowableComputable<DeclarationTree, RuntimeException> {
            val project = ProjectManager.getInstance().defaultProject
            provider.build(provider.parse(project, text, fileName, provider.dialect(project, listOf(text, text), fileName)), Cancellation.NONE)
        })
        assertSlicedExactly(tree, text)
        return tree
    }

    /**
     * The tokens tile the text: each declaration's own tokens are its source minus its children's, in order, and the
     * file region's tokens are the source outside all top-level declarations. Children are sorted, disjoint and inside
     * their container.
     */
    private fun assertSlicedExactly(tree: DeclarationTree, text: String) {
        fun outside(range: io.github.agadek.smartdiff.engine.api.TextRange, children: List<io.github.agadek.smartdiff.engine.api.TextRange>): String {
            var start = range.start
            val parts = StringBuilder()
            for (child in children) {
                assertTrue("children of $range are sorted, disjoint and inside it: $children", child.start >= start && child.end <= range.end)
                parts.append(text, start, child.start)
                start = child.end
            }
            return parts.append(text, start, range.end).toString()
        }
        fun rangeExtent(declaration: Declaration) =
            io.github.agadek.smartdiff.engine.api.TextRange(declaration.leadingWhitespace?.start ?: declaration.range.start, declaration.range.end)
        fun coveredExtent(declaration: Declaration): io.github.agadek.smartdiff.engine.api.TextRange {
            val layout = declaration.layout
            val end = if (layout != null && layout.start == declaration.range.end) layout.end else declaration.range.end
            return io.github.agadek.smartdiff.engine.api.TextRange(declaration.leadingWhitespace?.start ?: declaration.range.start, end)
        }
        fun check(declaration: Declaration) {
            declaration.leadingWhitespace?.let { leading ->
                assertEquals("leading whitespace of $declaration ends at its start", declaration.range.start, leading.end)
                assertTrue("leading whitespace of $declaration is blank", text.substring(leading.start, leading.end).isBlank())
            }
            val leading = declaration.leadingWhitespace?.let { text.substring(it.start, it.end) }.orEmpty()
            assertEquals("own tokens of $declaration", leading + outside(declaration.range, declaration.children.map(::rangeExtent)), declaration.ownTokens.joinToString("") { it.text })
            assertEquals("a start offset for each own token of $declaration", declaration.ownTokens.size, declaration.ownTokenStarts.size)
            declaration.ownTokens.zip(declaration.ownTokenStarts).forEach { (token, start) ->
                assertTrue("own token $token of $declaration starts at $start", text.startsWith(token.text, start))
            }
            declaration.body?.let { body ->
                assertTrue("body $body of $declaration is inside it", body.start >= declaration.range.start && body.end <= declaration.range.end)
            }
            declaration.children.forEach(::check)
        }
        tree.topLevel.forEach(::check)
        val whole = io.github.agadek.smartdiff.engine.api.TextRange(0, text.length)
        val expectedTokens = outside(whole, tree.topLevel.map(::rangeExtent))
        val actualTokens = tree.fileRegion.tokens.joinToString("") { it.text }
        if (actualTokens != expectedTokens) {
            assertEquals("file region tokens", outside(whole, tree.topLevel.map(::coveredExtent)), actualTokens)
            assertEquals("file region ranges", outside(whole, tree.topLevel.map(::coveredExtent)), tree.fileRegion.ranges.joinToString("") { text.substring(it.start, it.end) })
        } else {
            assertEquals("file region ranges", outside(whole, tree.topLevel.map(::rangeExtent)), tree.fileRegion.ranges.joinToString("") { text.substring(it.start, it.end) })
        }
    }

    /** Each declaration with a body and its body's text, trimmed, one per line: `method f(): return 1;`. */
    protected fun assertBodies(expected: String, tree: DeclarationTree, text: String) {
        val actual = tree.all.mapNotNull { declaration ->
            declaration.body?.let { body ->
                val signature = declaration.signature?.let { "($it)" } ?: ""
                "${declaration.kind.name.lowercase()} ${declaration.name}$signature: ${text.substring(body.start, body.end).trim()}"
            }
        }
        assertEquals(expected.trimIndent(), actual.joinToString("\n"))
    }

    /** Each declaration with recorded supertypes and their names, one per line: `class A: Base, Named`, or `none`. */
    protected fun assertSupertypes(expected: String, tree: DeclarationTree) {
        val actual = tree.all.mapNotNull { declaration ->
            declaration.supertypes?.let { "${declaration.kind.name.lowercase()} ${declaration.name}: ${it.joinToString(", ").ifEmpty { "none" }}" }
        }
        assertEquals(expected.trimIndent(), actual.joinToString("\n"))
    }

    protected fun assertTree(expected: String, tree: DeclarationTree, text: String) {
        assertEquals(expected.trimIndent() + "\n", Rendering.tree(tree, text))
    }
}
