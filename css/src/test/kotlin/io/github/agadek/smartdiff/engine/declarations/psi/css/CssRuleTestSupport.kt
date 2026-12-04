package io.github.agadek.smartdiff.engine.declarations.psi.css

import com.intellij.lang.Language
import io.github.agadek.smartdiff.engine.declarations.model.EquivalenceRuleImpl
import io.github.agadek.smartdiff.engine.declarations.model.Token
import io.github.agadek.smartdiff.engine.declarations.model.TokenKind
import io.github.agadek.smartdiff.engine.declarations.psi.languageTokens

/** The three stylesheet dialects, as their language ids. */
internal val DIALECTS = listOf("CSS", "SCSS", "LESS")

/** [text] as the lexer of [dialect]'s tokens, the way the stylesheet provider records them. Needs the IDE. */
internal fun cssTokens(dialect: String, text: String): List<Token> =
    languageTokens(Language.findLanguageByID(dialect) ?: error("no $dialect"), text)

/** Whether [rule] makes [a] and [b] the same tokens in [dialect], whitespace ignored as the provider ignores it. */
internal fun sameUnder(rule: EquivalenceRuleImpl, dialect: String, a: String, b: String): Boolean {
    fun of(text: String) = rule.rewrite(cssTokens(dialect, text)).filter { it.kind != TokenKind.WHITESPACE }.map { it.type to it.text }
    return of(a) == of(b)
}

/** A rule set holding [declarations], so the lexer reads them as property declarations. */
internal fun block(declarations: String) = "a { $declarations }"
