package io.github.agadek.smartdiff.engine.declarations.analysis

import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.Confidence
import io.github.agadek.smartdiff.engine.api.ConfidencePolicy
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.declarations.model.DeclarationTree
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** outline/63-snippet-comparisons R2: the lone declarations of two snippets pair whatever their content. */
class SnippetPairingTest {

    private val old = tree { function("parse_config_alt", "&str", "{ let a = split(text); for x in a { check(x); } build(a) }") }
    private val new = tree { function("parse_config", "&str", "{ text.lines().map(parse_line).collect::<Result<Vec<_>, _>>()?.into_iter().fold(Config::default(), merge) }") }

    @Test
    fun `R2 the only declarations of two snippets are a rename candidate of medium confidence`() {
        val matching = match(old, new, snippets = true)
        val pair = matching.ofOld(old.named("parse_config_alt"))!!
        assertEquals(MatchRule.RENAME_CANDIDATE, pair.rule)
        assertSame(new.named("parse_config"), pair.new)
        val rename = matching.relationships.single { RelationshipKind.RENAME in it.kinds }
        assertEquals(Confidence.MEDIUM, rename.confidence)
    }

    @Test
    fun `R2 R5 the same declarations in versions of one file stay removed and added`() {
        val matching = match(old, new, snippets = false)
        assertNull(matching.ofOld(old.named("parse_config_alt")))
        assertEquals(listOf("parse_config_alt"), matching.removed.map { it.name })
        assertEquals(listOf("parse_config"), matching.added.map { it.name })
    }

    @Test
    fun `R2 R5 a side with two declarations pairs nothing`() {
        val two = tree {
            function("parse_config", "&str", "{ one(); two(); three(); four(); }")
            function("helper", "", "{ five(); six(); seven(); eight(); }")
        }
        assertNull(match(old, two, snippets = true).ofOld(old.named("parse_config_alt")))
    }

    @Test
    fun `R2 declarations of different kinds are not paired`() {
        val cls = tree { cls("ParseConfig") }
        assertNull(match(old, cls, snippets = true).ofOld(old.named("parse_config_alt")))
    }

    @Test
    fun `R2 a pair another rule found keeps its rule`() {
        val renamedParameters = tree { function("parse_config_alt", "String", "{ other(); body(); here(); now(); }") }
        val pair = match(old, renamedParameters, snippets = true).ofOld(old.named("parse_config_alt"))!!
        assertEquals(MatchRule.SIGNATURE_CHANGED, pair.rule)
    }

    @Test
    fun `R2 the analysis passes the request's flag to the matcher`() {
        val result = DeclarationAnalysis(EngineId("smartdiff.test.declarations"), "1")
            .compare(old, new, 5_000, Cancellation.NONE, snippets = true)
        assertEquals(1, result.changes.size)
    }

    private fun match(old: DeclarationTree, new: DeclarationTree, snippets: Boolean) =
        DeclarationMatcher.match(old, new, ConfidencePolicy.DEFAULT, null, Cancellation.NONE, snippets)
}
