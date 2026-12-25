package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.ApiGuard
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The list of turned-off features on the settings page (platform/02). */
class TurnedOffFeaturesTest {

    private val off = listOf(
        ApiGuard.TurnedOff(GuardedFeature.GIT_LOG_COLUMN, "a method it calls is missing"),
        ApiGuard.TurnedOff(GuardedFeature.CSS_PROVIDER, "a class it needs was not found"),
    )

    // platform/02-turned-off-features R1, R4, R5
    @Test
    fun `the list names the IDE, each feature and its reason, and says the rest works`() {
        val html = TurnedOffFeatures.html(off, "IntelliJ IDEA 2026.3.2 (IU-263.1)") ?: error("no list")

        assertTrue(html, html.contains("2 features are off in this IDE (IntelliJ IDEA 2026.3.2 (IU-263.1))"))
        assertTrue(html, html.contains("The SMART Diff column of the Git log: a method it calls is missing (the Git log's experimental column API)"))
        assertTrue(html, html.contains("The CSS, SCSS and Less declaration provider: a class it needs was not found"))
        assertTrue(html, html.contains(TurnedOffFeatures.AFTER))
        assertEquals("1 feature is off in this IDE", TurnedOffFeatures.heading(1, null))
    }

    // platform/02-turned-off-features R1
    @Test
    fun `nothing is shown while every feature is on`() {
        assertNull(TurnedOffFeatures.html(emptyList(), "IntelliJ IDEA"))
    }

    // platform/02-turned-off-features R6
    @Test
    fun `the report lists the features, the IDE and the version`() {
        val url = TurnedOffFeatures.reportUrl(off, "IntelliJ IDEA 2026.3.2", "0.7.0")
        val decoded = URLDecoder.decode(url, StandardCharsets.UTF_8)

        assertTrue(url, url.startsWith(FallbackReport.ISSUES_URL))
        assertTrue(decoded, decoded.contains("title=Features turned off in IntelliJ IDEA 2026.3.2"))
        assertTrue(decoded, decoded.contains("- The SMART Diff column of the Git log: a method it calls is missing"))
        assertTrue(decoded, decoded.contains("- SMART Diff: 0.7.0"))
    }
}
