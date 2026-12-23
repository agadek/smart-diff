package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ComparisonEngine
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.api.grouped
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

class FallbackReportTest {

    private object TimeoutEngine : ComparisonEngine {
        override val id = EngineId("e")
        override val displayName = "e"
        override val version = "1"
        override fun supports(languageId: String) = true
        override fun compare(request: ComparisonRequest, cancellation: Cancellation): ComparisonResult = error("not compared")
    }

    @Test
    fun `outline 05 R16 limits and sizes are written with thousands separators`() {
        // outline/05-analysis-fallback R16
        assertEquals("1,200,000", grouped(1_200_000))
        assertEquals("1,048,576", grouped(1024 * 1024))
        assertEquals("10", grouped(10))
        assertEquals("a timeout is grouped too", "timed out after 10,000 ms", ComparisonResult.timedOut(TimeoutEngine, 10_000).fallbackReason)
    }

    @Test
    fun `outline 05 R15 a long multi-line reason is one line of at most 300 characters`() {
        // outline/05-analysis-fallback R15
        val reason = "engine x failed: unexpected token\n" + "    val secret = 1\n".repeat(40)
        val result = ComparisonResult(EngineId("e"), "1", Status.FAILED, fallbackReason = reason)
        val line = FallbackReport.body(result, "Kotlin", null, null).lines().single { it.startsWith("- Reason: ") }.removePrefix("- Reason: ")
        assertEquals(FallbackReport.REASON_LIMIT, line.length)
        assertTrue(line, line.startsWith("engine x failed: unexpected token val secret = 1"))
        assertTrue(line.endsWith("…"))
        assertEquals("a short reason is kept", "timed out", FallbackReport.oneLine("timed out"))
    }

    @Test
    fun `outline 05 R15 the report names the reason, engine, language, IDE and version`() {
        // outline/05-analysis-fallback R15
        val result = ComparisonResult(EngineId("smartdiff.declarations"), "3", Status.FAILED, fallbackReason = "stack overflow")
        val body = FallbackReport.body(result, "Kotlin", "IntelliJ IDEA 2026.3 (IU-263.1)", "0.6.0")
        assertTrue(body, body.contains("Reason: stack overflow"))
        assertTrue(body, body.contains("Engine: smartdiff.declarations 3"))
        assertTrue(body, body.contains("Language: Kotlin"))
        assertTrue(body, body.contains("IDE: IntelliJ IDEA 2026.3 (IU-263.1)"))
        assertTrue(body, body.contains("SMART Diff: 0.6.0"))

        val url = FallbackReport.url(FallbackReport.title("Kotlin"), body)
        assertTrue(url.startsWith("https://github.com/agadek/smart-diff/issues/new?title=Analysis%20failed"))
        assertFalse("spaces are %20, not +", url.contains("+"))
        assertEquals(body, URLDecoder.decode(url.substringAfter("&body="), Charsets.UTF_8))
    }
}
