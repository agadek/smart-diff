package io.github.agadek.smartdiff.engine.declarations.psi.rust

import com.intellij.lang.Language
import io.github.agadek.smartdiff.engine.declarations.model.EquivalenceRuleImpl
import io.github.agadek.smartdiff.engine.declarations.model.Token
import io.github.agadek.smartdiff.engine.declarations.model.TokenKind
import io.github.agadek.smartdiff.engine.declarations.psi.languageTokens

/** [text] as the Rust lexer's tokens, the way the Rust provider records them. Needs the IDE. */
internal fun rustTokens(text: String): List<Token> = languageTokens(Language.findLanguageByID("Rust") ?: error("no Rust"), text)

/** Whether [rule] makes [a] and [b] the same tokens, whitespace ignored as the Rust provider ignores it. */
internal fun sameUnder(rule: EquivalenceRuleImpl, a: String, b: String): Boolean {
    fun of(text: String) = rule.rewrite(rustTokens(text)).filter { it.kind != TokenKind.WHITESPACE }.map { it.type to it.text }
    return of(a) == of(b)
}
