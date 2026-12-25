package io.github.agadek.smartdiff.ui

import com.intellij.openapi.application.ApplicationInfo
import io.github.agadek.smartdiff.engine.api.ApiGuard

/**
 * The list at the top of Settings | Tools | SMART Diff of the features turned off in this IDE (platform/02): its heading,
 * one line per feature with the reason, and a "Report a Problem" issue that names them.
 */
internal object TurnedOffFeatures {

    const val REPORT_PROBLEM = "Report a Problem"

    /** `1 feature is off in this IDE` or `N features are off in this IDE`, with the IDE's name and version (R1, R4). */
    fun heading(count: Int, ide: String?): String {
        val features = if (count == 1) "1 feature is off" else "$count features are off"
        return "$features in this IDE" + (ide?.let { " ($it)" } ?: "")
    }

    /** One feature's line: what it is, why it is off, and which API it needs (R2). */
    fun line(off: ApiGuard.TurnedOff): String =
        "${off.feature.displayName.replaceFirstChar { it.uppercase() }}: ${off.reason} (${off.feature.api})"

    /** The settings page's text, as HTML, or null when every feature is on (R1, R5). */
    fun html(turnedOff: List<ApiGuard.TurnedOff>, ide: String?): String? {
        if (turnedOff.isEmpty()) return null
        val lines = turnedOff.joinToString("") { "<li>${escape(line(it))}</li>" }
        return "<html><b>${escape(heading(turnedOff.size, ide))}</b><ul style='margin-top:2px;margin-left:12px'>$lines</ul>" +
            "${escape(AFTER)}</html>"
    }

    /** A new issue that lists the turned-off features, the IDE and the plugin version, and no code (R6). */
    fun reportUrl(turnedOff: List<ApiGuard.TurnedOff>, ide: String?, plugin: String?): String {
        val title = "Features turned off in ${ide ?: "the IDE"}"
        val body = buildString {
            appendLine("SMART Diff turned these features off because an API they need is not available:")
            appendLine()
            turnedOff.forEach { appendLine("- ${line(it)}") }
            appendLine()
            appendLine("- IDE: ${ide ?: "unknown"}")
            appendLine("- SMART Diff: ${plugin ?: "unknown"}")
        }
        return FallbackReport.url(title, body)
    }

    /** The running IDE's name, version and build, such as `IntelliJ IDEA 2026.3.2 (IU-263.1234.5)`. */
    fun ide(): String? = runCatching {
        ApplicationInfo.getInstance().let { "${it.fullApplicationName} (${it.build.asString()})" }
    }.getOrNull()

    /** What the rest of SMART Diff does meanwhile (R5). */
    const val AFTER = "Everything else keeps working. The features stay off until the IDE restarts."

    private fun escape(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
