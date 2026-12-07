package io.github.agadek.smartdiff.engine.declarations.psi.php

import com.intellij.lang.Language
import io.github.agadek.smartdiff.engine.declarations.model.EquivalenceRuleImpl
import io.github.agadek.smartdiff.engine.declarations.model.Token
import io.github.agadek.smartdiff.engine.declarations.model.TokenKind
import io.github.agadek.smartdiff.engine.declarations.psi.languageTokens

/** [text] as the PHP lexer's tokens, the way the PHP provider records them. Needs the IDE. */
internal fun phpTokens(text: String): List<Token> = languageTokens(Language.findLanguageByID("PHP") ?: error("no PHP"), text)

/** Whether [rule] makes the PHP code [a] and [b] (without `<?php`) the same tokens, whitespace ignored as the provider ignores it. */
internal fun sameUnder(rule: EquivalenceRuleImpl, a: String, b: String): Boolean {
    fun of(text: String) = rule.rewrite(phpTokens("<?php $text")).filter { it.kind != TokenKind.WHITESPACE }.map { it.type to it.text }
    return of(a) == of(b)
}
