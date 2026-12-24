package io.github.agadek.smartdiff.engine.declarations.psi

import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.util.ThrowableComputable
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.declarations.model.DeclarationTree
import io.github.agadek.smartdiff.engine.declarations.model.Token
import io.github.agadek.smartdiff.engine.declarations.model.TokenKind
import io.github.agadek.smartdiff.engine.declarations.model.WordComparison
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/**
 * Checks a provider's word-compared token types on the real lexer (declarations/10 R26, details, Word-compared tokens):
 * every token of [text] that holds [MARK] and is not a comment must be word-compared, so a renamed lexer type fails here
 * instead of falling back to whole-token runs silently.
 */
object WordComparedTypes {
    const val MARK = "wordmark"

    /** The tree of [text] as [languageId]'s provider builds it. */
    fun tree(languageId: String, text: String, fileName: String): DeclarationTree = ReadAction.compute(ThrowableComputable {
        val provider = DeclarationProvider.EP_NAME.extensionList.first { it.supports(languageId) }
        provider.build(provider.parse(ProjectManager.getInstance().defaultProject, text, fileName, null, languageId), Cancellation.NONE)
    })

    /** Every own token of [tree] with its start offset. */
    fun tokens(tree: DeclarationTree): List<Pair<Token, Int>> =
        tree.all.flatMap { it.ownTokens.zip(it.ownTokenStarts) } + tree.fileRegion.tokens.zip(tree.fileRegion.tokenStarts)

    /** Asserts that [expected] tokens of [text] hold [MARK], and that each is word-compared as [comparison]. */
    fun check(languageId: String, text: String, fileName: String, expected: Int, comparison: (Token) -> WordComparison = { WordComparison.EXACT }) {
        val tree = tree(languageId, text, fileName)
        val marked = tokens(tree).filter { (token, _) -> token.kind != TokenKind.COMMENT && token.text.contains(MARK) }
        assertEquals("tokens holding $MARK: ${marked.map { it.first }}", expected, marked.size)
        for ((token, start) in marked) {
            assertEquals("${token.type} `${token.text}`", comparison(token), tree.wordComparison(token, start))
        }
        val comments = tokens(tree).filter { (token, _) -> token.kind == TokenKind.COMMENT }
        assertFalse("a comment in the sample", comments.isEmpty())
        comments.forEach { (token, start) -> assertEquals(WordComparison.PROSE, tree.wordComparison(token, start)) }
        assertTrue(tree.wordComparedTypes.isNotEmpty())
    }
}
