package io.github.agadek.smartdiff.engine.declarations.psi

import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ComparisonEngine
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Evidence
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.ui.OutlineItem
import io.github.agadek.smartdiff.ui.OutlineModel
import io.github.agadek.smartdiff.ui.RefactoringsModel
import java.io.File

/**
 * Golden fixtures of code moves (relationships/08-moves-inside-declarations, Tests):
 * `<root>/<language>/<case>/{old,new}.<ext>` and `expected-outline.txt`, which lists the container tree, the refactorings
 * view's relationship rows and every code move with its moved text, `-` for the old side and `+` for the new side. With
 * `-Psmartdiff.updateGolden=true` the expected files are written; review every change.
 */
object CodeMovesFixtures {

    /** The failures of the fixtures in [root], one message per case; empty when all match. */
    fun check(root: File, engine: ComparisonEngine, languageId: String, extension: String): List<String> {
        val cases = root.listFiles { file -> file.isDirectory }.orEmpty().sortedBy { it.name }
        if (cases.isEmpty()) return listOf("no fixtures in ${root.absolutePath}")
        val update = System.getProperty("smartdiff.updateGolden").toBoolean()
        val failures = mutableListOf<String>()
        for (case in cases) {
            val old = read(File(case, "old.$extension"))
            val new = read(File(case, "new.$extension"))
            val result = engine.compare(ComparisonRequest(old, new, languageId, "${case.name}.$extension"), Cancellation.NONE)
            val actual = render(result, old, new)
            val expectedFile = File(case, "expected-outline.txt")
            val expected = if (expectedFile.isFile) read(expectedFile) else null
            if (actual == expected) continue
            if (update) {
                expectedFile.writeText(actual)
                println("GOLDEN updated ${expectedFile.path}")
            } else {
                failures += "${case.name}: expected\n${expected ?: "(no ${expectedFile.name})\n"}but was\n$actual"
            }
        }
        return failures.map { "${root.name}/$it" }
    }

    fun render(result: ComparisonResult, old: String, new: String): String = buildString {
        appendLine("status: ${result.status}")
        appendLine("summary: ${OutlineModel.summary(result, oldText = old, newText = new)}")
        appendLine("container tree:")
        fun rows(items: List<OutlineItem>, depth: Int) {
            for (item in items) {
                appendLine("  ".repeat(depth) + item.label)
                rows(item.children, depth + 1)
            }
        }
        rows(OutlineModel.build(result, old, new, formattingInline = true), 1)
        appendLine("refactorings:")
        val sections = RefactoringsModel.build(result, old, new, formattingInline = true)
        sections.first().children.forEach { appendLine("  " + it.label) }
        appendLine("code moves:")
        fun text(source: String, range: TextRange) = source.substring(range.start, range.end)
            .replace("\\", "\\\\").replace("\n", "\\n").replace("\t", "\\t")
        for (relationship in result.relationships.filter { RelationshipKind.CODE_MOVE in it.kinds }) {
            val content = relationship.evidence.filterIsInstance<Evidence.Content>().single()
            appendLine("  ${RefactoringsModel.title(relationship)}  ${relationship.confidence.name.lowercase()}")
            appendLine("    - \"${text(old, content.oldRange)}\"")
            appendLine("    + \"${text(new, content.newRange)}\"")
        }
    }

    /** Fixture texts are LF-separated like document snapshots, whatever the checkout's line ends. */
    private fun read(file: File): String = file.readText().replace("\r\n", "\n")
}
