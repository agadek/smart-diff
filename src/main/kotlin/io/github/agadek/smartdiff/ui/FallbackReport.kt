package io.github.agadek.smartdiff.ui

import com.intellij.ide.plugins.PluginManagerCore
import com.intellij.openapi.application.ApplicationInfo
import com.intellij.openapi.extensions.PluginId
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * "Report a Problem" under an `Analysis failed` message (outline/05 R15): a new GitHub issue on the plugin's repository,
 * filled in with the IDE, the plugin version, the language, the engine and the reason. It never carries the file's code.
 */
internal object FallbackReport {

    const val ISSUES_URL = "https://github.com/agadek/smart-diff/issues/new"

    fun title(language: String): String = "Analysis failed for a $language file"

    fun body(result: ComparisonResult, language: String, ide: String?, plugin: String?): String = buildString {
        appendLine("The outline showed `Analysis failed` for a $language file.")
        appendLine()
        appendLine("- Reason: ${result.fallbackReason ?: "none given"}")
        appendLine("- Engine: ${result.engineId.value} ${result.engineVersion}")
        appendLine("- Language: $language")
        appendLine("- IDE: ${ide ?: "unknown"}")
        appendLine("- SMART Diff: ${plugin ?: "unknown"}")
        appendLine()
        appendLine("What the change was (no code needed, a description is enough):")
    }

    fun url(result: ComparisonResult, language: String): String {
        val ide = runCatching { ApplicationInfo.getInstance().let { "${it.fullApplicationName} (${it.build.asString()})" } }.getOrNull()
        val plugin = runCatching { PluginManagerCore.getPlugin(PluginId.getId(PLUGIN_ID))?.version }.getOrNull()
        return url(title(language), body(result, language, ide, plugin))
    }

    fun url(title: String, body: String): String = "$ISSUES_URL?title=${encode(title)}&body=${encode(body)}"

    private fun encode(text: String): String = URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20")

    private const val PLUGIN_ID = "io.github.agadek.smartdiff"
}
