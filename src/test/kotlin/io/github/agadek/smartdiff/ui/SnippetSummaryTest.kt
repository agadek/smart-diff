package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.declarations.analysis.DeclarationAnalysis
import io.github.agadek.smartdiff.engine.declarations.analysis.tree
import io.github.agadek.smartdiff.engine.declarations.model.DeclarationTree
import org.junit.Assert.assertEquals
import org.junit.Test

/** outline/63-snippet-comparisons R3, R4: what the summary line says first about the lone pair of two snippets. */
class SnippetSummaryTest {

    private val body = "{ let a = split(text); for x in a { check(x); } build(a) }"

    @Test
    fun `R3 the same parameters and other code`() {
        val old = tree { function("parse_config_alt", "&str", body) }
        val new = tree { function("parse_config", "&str", "{ text.lines().map(parse_line).fold(Config::default(), merge) }") }
        assertEquals(listOf("same parameters", "code changed"), parts(old, new))
    }

    @Test
    fun `R3 R4 a rename alone is the same code`() {
        val old = tree { function("parse_config_alt", "&str", body) }
        val new = tree { function("parse_config", "&str", body) }
        assertEquals(listOf("same parameters", "same code"), parts(old, new))
    }

    @Test
    fun `R3 changed parameters`() {
        val old = tree { function("parse_config", "&str", body) }
        val new = tree { function("parse_config", "&str,bool", "{ other(); code(); here(); }") }
        assertEquals("parameters changed", parts(old, new).first())
    }

    @Test
    fun `R3 R5 declarations without parameters and a side with two declarations get no parts`() {
        assertEquals(emptyList<String>(), parts(tree { cls("Old") }, tree { cls("New") }))
        val two = tree {
            function("parse_config", "&str", body)
            function("helper", "", "{ more(); }")
        }
        assertEquals(emptyList<String>(), parts(tree { function("parse_config", "&str", body) }, two))
    }

    private fun parts(old: DeclarationTree, new: DeclarationTree): List<String> {
        val result = DeclarationAnalysis(EngineId("smartdiff.test.declarations"), "1").compare(old, new, 5_000, Cancellation.NONE, snippets = true)
        return OutlineModel.snippetParts(result).map { it.text }
    }
}
