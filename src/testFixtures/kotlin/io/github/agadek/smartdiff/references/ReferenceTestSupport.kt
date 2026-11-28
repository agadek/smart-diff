package io.github.agadek.smartdiff.references

import com.intellij.openapi.project.Project
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.Evidence
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.api.compareSafely
import io.github.agadek.smartdiff.engine.declarations.psi.DeclarationEngine

/**
 * Runs the engine and then the reference pass with one resolver, for the resolver tests of the language modules
 * (relationships/04 R20 to R24). The budget is generous: these tests check resolution, not time; R17 is checked by
 * `ReferencePassTest`.
 */
object ReferenceTestSupport {

    private const val TEST_BUDGET_MILLIS = 60_000L

    fun outcome(
        project: Project,
        resolver: ReferenceResolver,
        languageId: String,
        fileName: String,
        old: String,
        new: String,
    ): ReferencePass.Outcome {
        val request = ComparisonRequest(old, new, languageId, fileName)
        val result = compareSafely(DeclarationEngine(project), request, Cancellation.NONE)
        return ReferencePass.runWith(project, request, result, Cancellation.NONE, listOf(resolver), TEST_BUDGET_MILLIS)
    }

    /** The reference evidence on every rename of [outcome]. */
    fun references(outcome: ReferencePass.Outcome): List<Evidence.Reference> =
        outcome.result.relationships
            .filter { RelationshipKind.RENAME in it.kinds }
            .flatMap { it.evidence.filterIsInstance<Evidence.Reference>() }

    /** Each reference as the old and the new text it covers, such as `total -> sum`. */
    fun spans(old: String, new: String, references: List<Evidence.Reference>): List<String> =
        references.map {
            old.substring(it.oldRange.start, it.oldRange.end) + " -> " + new.substring(it.newRange.start, it.newRange.end)
        }
}
