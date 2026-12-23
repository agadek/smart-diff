package io.github.agadek.smartdiff.ui

import com.intellij.openapi.application.ApplicationInfo
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * "Report a Problem" under an `Analysis failed` message (outline/05 R15): a new GitHub issue on the plugin's repository,
 * filled in with the IDE, the plugin version, the language, the engine and the reason. It carries the reason as the
 * message shows it, on one line and at most [REASON_LIMIT] characters, and none of the file's text otherwise.
 */
internal object FallbackReport {

    const val ISSUES_URL = "https://github.com/agadek/smart-diff/issues/new"

    /** The most characters of the reason the report carries; an engine's exception message can quote source text (R15). */
    const val REASON_LIMIT = 300

    /** [reason] with its lines joined by spaces and cut to [REASON_LIMIT] characters, ending in `…` when cut. */
    fun oneLine(reason: String): String {
        val line = reason.lineSequence().map(String::trim).filter(String::isNotEmpty).joinToString(" ")
        return if (line.length <= REASON_LIMIT) line else line.take(REASON_LIMIT - 1) + "…"
    }

    fun title(language: String): String = "Analysis failed for a $language file"

    fun body(result: ComparisonResult, language: String, ide: String?, plugin: String?): String = buildString {
        appendLine("The outline showed `Analysis failed` for a $language file.")
        appendLine()
        appendLine("- Reason: ${result.fallbackReason?.let(::oneLine) ?: "none given"}")
        appendLine("- Engine: ${result.engineId.value} ${result.engineVersion}")
        appendLine("- Language: $language")
        appendLine("- IDE: ${ide ?: "unknown"}")
        appendLine("- SMART Diff: ${plugin ?: "unknown"}")
        appendLine()
        appendLine("What the change was (no code needed, a description is enough):")
    }

    fun url(result: ComparisonResult, language: String): String {
        val ide = runCatching { ApplicationInfo.getInstance().let { "${it.fullApplicationName} (${it.build.asString()})" } }.getOrNull()
        val plugin = pluginVersion()
        return url(title(language), body(result, language, ide, plugin))
    }

    /**
     * The plugin's version from its own `META-INF/plugin.xml`, which the build fills in; the platform's lookups by plugin
     * id or class are internal API.
     */
    internal fun pluginVersion(): String? = runCatching {
        FallbackReport::class.java.classLoader.getResources("META-INF/plugin.xml").asSequence()
            .map { it.readText() }
            .firstOrNull { it.contains("<id>io.github.agadek.smartdiff</id>") }
            ?.let { VERSION.find(it)?.groupValues?.get(1)?.trim() }
    }.getOrNull()

    private val VERSION = Regex("<version>([^<]+)</version>")

    fun url(title: String, body: String): String = "$ISSUES_URL?title=${encode(title)}&body=${encode(body)}"

    private fun encode(text: String): String = URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20")
}
