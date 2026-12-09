package io.github.agadek.smartdiff.ui

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.compareSafely
import io.github.agadek.smartdiff.engine.declarations.psi.DeclarationEngine

/**
 * Cross-file extractions (relationships/10) end to end: two Java files compared by the declaration engine, whose changed
 * runs and body ranges feed the matching, as the outline and the trees do.
 */
class CrossFileExtractionsEngineTest : BasePlatformTestCase() {

    private val serviceOld = """
        class OrderService {
            String summary(Order order) {
                StringBuilder text = new StringBuilder();
                for (Item item : order.items()) {
                    BigDecimal cost = item.price().multiply(BigDecimal.valueOf(item.quantity()));
                    if (item.discount() != null) cost = cost.subtract(cost.multiply(item.discount().rate()));
                    text.append(item.name()).append(": ").append(cost);
                }
                return text.toString();
            }
        }
    """.trimIndent()

    // The call that replaced the arithmetic repeats `cost`, `item` and other tokens of the extracted code.
    private val serviceNew = """
        class OrderService {
            String summary(Order order) {
                StringBuilder text = new StringBuilder();
                for (Item item : order.items()) {
                    BigDecimal cost = calculator.costFor(item);
                    text.append(item.name()).append(": ").append(cost);
                }
                return text.toString();
            }
        }
    """.trimIndent()

    private val calculator = """
        class PriceCalculator {
            BigDecimal costFor(Item item) {
                BigDecimal cost = item.price().multiply(BigDecimal.valueOf(item.quantity()));
                if (item.discount() != null) cost = cost.subtract(cost.multiply(item.discount().rate()));
                return cost;
            }
        }
    """.trimIndent()

    private fun candidates(old: String, new: String, name: String): List<MoveCandidate> {
        val result = compareSafely(DeclarationEngine(project), ComparisonRequest(old, new, "JAVA", name), Cancellation.NONE)
        return CrossFileMoves.candidates(OutlineModel.build(result, old, new, formattingInline = false), old, new)
    }

    // relationships/10-extractions-across-files R3, R4, R5, R8, R9
    fun `test relationships 10 R5 a method extracted into another file is linked end to end`() {
        val service = candidates(serviceOld, serviceNew, "OrderService.java")
        val priceCalculator = candidates("", calculator, "PriceCalculator.java")
        assertTrue("summary is a source", service.any { it.changed && it.subject.name == "summary" })
        assertTrue("costFor has its body", priceCalculator.any { it.subject.name == "costFor" && it.sequence != null })

        val files = listOf(CrossFileFile("OrderService.java", "OrderService.java"), CrossFileFile("PriceCalculator.java", "PriceCalculator.java"))
        val links = CrossFileMoves.links(files, listOf(service, priceCalculator))

        assertEquals(listOf("code extracted to costFor in PriceCalculator.java"), links[0].values.flatten().map { it.note })
        assertEquals(listOf("extracted from summary in OrderService.java"), links[1].values.flatten().map { it.note })
        val origin = links[0].values.flatten().single().origin!!
        val extracted = serviceOld.substring(origin.start, origin.end)
        assertTrue(extracted, extracted.contains("item.price().multiply"))
        assertTrue(extracted, extracted.contains("discount().rate()"))
    }
}
