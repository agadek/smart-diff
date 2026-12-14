package io.github.agadek.smartdiff.ui.changes

import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.Confidence
import io.github.agadek.smartdiff.engine.api.Evidence
import io.github.agadek.smartdiff.engine.api.Relationship
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.ui.CrossFileMoves
import io.github.agadek.smartdiff.ui.MoveCandidate
import io.github.agadek.smartdiff.ui.OutlineModel
import io.github.agadek.smartdiff.ui.RefactoringsModel

/**
 * Pure Markdown formatter for the refactorings of listed files, for a commit message or a pull request description
 * (changes-tree/11 R6 to R15, R19, R20). It reads the relationships and cross-file candidates the summaries already
 * hold, so it never compares a file.
 */
object RefactoringsMarkdown {
    const val MAX_BULLETS = 200

    /** One listed file, in list order: its path from the project directory, its relationships and its candidates. */
    class FileEntry(
        val path: String,
        val relationships: List<Relationship> = emptyList(),
        val candidates: List<MoveCandidate> = emptyList(),
    )

    /** The formatted text and the bullet counts the actions report and tests check. */
    data class Output(val text: String, val bullets: Int, val omittedBullets: Int)

    /** The relationship kinds a bullet names, in the order their verbs are joined (R6, R11). */
    private val KINDS = listOf(
        RelationshipKind.RENAME, RelationshipKind.MOVE, RelationshipKind.KIND_CHANGE, RelationshipKind.EXTRACT, RelationshipKind.INLINE,
    )

    /**
     * Formats [files] in their order. With [crossFile], cross-file moves and extractions between the listed files are
     * matched from their candidates and listed once, under the first of their two files (R12, R13, R15, R17).
     */
    fun format(files: List<FileEntry>, crossFile: Boolean, cancellation: Cancellation = Cancellation.NONE): Output {
        // One bullet before its text: which file it is under, where it sorts there, and how it is written.
        class Bullet(val file: Int, val order: Int, val start: Int, val usedFiles: List<Int>, val text: (FileNames) -> String)

        val bullets = mutableListOf<Bullet>()
        files.forEachIndexed { index, file ->
            file.relationships
                .filter(::listed)
                .sortedBy { it.new.first().range.start }
                .forEach { relationship ->
                    bullets += Bullet(index, 0, relationship.new.first().range.start, listOf(index)) { names ->
                        phrase(relationship) + " in " + SummaryMarkdown.code(names.of(index)) + suffix(relationship)
                    }
                }
        }
        if (crossFile && files.count { it.candidates.isNotEmpty() } >= 2) {
            val candidates = files.map { it.candidates }
            val pairs = CrossFileMoves.match(candidates)
            val extractions = CrossFileMoves.matchExtractions(candidates, pairs, cancellation)
            for (pair in pairs) {
                val added = candidates[pair.addedFile][pair.addedIndex]
                val name = SummaryMarkdown.code(OutlineModel.name(added.subject))
                bullets += Bullet(minOf(pair.removedFile, pair.addedFile), 1, added.range.start, listOf(pair.removedFile, pair.addedFile)) { names ->
                    "Move $name from ${SummaryMarkdown.code(names.of(pair.removedFile))} to ${SummaryMarkdown.code(names.of(pair.addedFile))}"
                }
            }
            for (extraction in extractions) {
                val target = candidates[extraction.targetFile][extraction.targetIndex]
                val source = candidates[extraction.sourceFile][extraction.sourceIndex]
                bullets += Bullet(minOf(extraction.sourceFile, extraction.targetFile), 1, target.range.start, listOf(extraction.sourceFile, extraction.targetFile)) { names ->
                    "Extract ${SummaryMarkdown.code(OutlineModel.name(target.subject))} in ${SummaryMarkdown.code(names.of(extraction.targetFile))}" +
                        " from ${SummaryMarkdown.code(OutlineModel.name(source.subject))} in ${SummaryMarkdown.code(names.of(extraction.sourceFile))}"
                }
            }
        }
        if (bullets.isEmpty()) return Output("", 0, 0)
        // R15: files in list order; in a file its own refactorings first, then the cross-file ones, each by position.
        val sorted = bullets.sortedWith(compareBy({ it.file }, { it.order }, { it.start }))
        val written = sorted.take(MAX_BULLETS)
        val names = FileNames(files, written.flatMapTo(HashSet()) { it.usedFiles })
        val lines = written.mapTo(mutableListOf()) { "- " + it.text(names) }
        val omitted = sorted.size - written.size
        if (omitted > 0) lines += "- _$omitted more ${if (omitted == 1) "refactoring" else "refactorings"} left out._"
        return Output(lines.joinToString("\n"), written.size, omitted)
    }

    /** Whether a file's relationship gets a bullet: not low confidence, and not only a code move (R6, R7). */
    private fun listed(relationship: Relationship): Boolean =
        relationship.confidence != Confidence.LOW && relationship.kinds.any { it in KINDS }

    /** The verbs and names of [relationship], such as ``Rename `total` to `sum` `` (R10, R11). */
    internal fun phrase(relationship: Relationship): String {
        val kinds = KINDS.filter { it in relationship.kinds }
        val oldName = RefactoringsModel.name(relationship.old.first().subject)
        val newName = RefactoringsModel.name(relationship.new.first().subject)
        val old = SummaryMarkdown.code(oldName)
        val new = SummaryMarkdown.code(newName)
        val same = oldName == newName
        val base = when (kinds.singleOrNull()) {
            RelationshipKind.RENAME -> "Rename $old to $new"
            RelationshipKind.MOVE -> if (same) "Move $new" else "Move $old to $new"
            RelationshipKind.KIND_CHANGE -> kindChange(relationship, old, new, same)
            RelationshipKind.EXTRACT -> "Extract $new from $old"
            RelationshipKind.INLINE -> "Inline $old into $new"
            else -> kinds.joinToString(" and ") { verb(it) }.replaceFirstChar { it.uppercaseChar() } + " " + if (same) new else "$old to $new"
        }
        val more = (relationship.old.size - 1) + (relationship.new.size - 1)
        return base + if (more > 0) " +$more more" else ""
    }

    private fun kindChange(relationship: Relationship, old: String, new: String, same: Boolean): String {
        val oldKind = (relationship.old.first().subject as? Subject.Declaration)?.kind?.let(OutlineModel::kindName)
        val newKind = (relationship.new.first().subject as? Subject.Declaration)?.kind?.let(OutlineModel::kindName)
        return when {
            !same -> "Change kind of $old to $new"
            oldKind == null || newKind == null || oldKind == newKind -> "Change kind of $new"
            else -> "Change kind of $new from ${SummaryMarkdown.plain(oldKind)} to ${SummaryMarkdown.plain(newKind)}"
        }
    }

    private fun verb(kind: RelationshipKind): String = when (kind) {
        RelationshipKind.RENAME -> "rename"
        RelationshipKind.MOVE -> "move"
        RelationshipKind.KIND_CHANGE -> "change kind of"
        RelationshipKind.EXTRACT -> "extract"
        RelationshipKind.INLINE -> "inline"
        RelationshipKind.CODE_MOVE -> "move code of"
    }

    /** ` (candidate)`, ` (12 usages)`, ` (candidate, 1 usage)` or nothing (R8, R9). */
    private fun suffix(relationship: Relationship): String {
        val usages = relationship.evidence.count { it is Evidence.Reference }
        val parts = listOfNotNull(
            "candidate".takeIf { relationship.confidence == Confidence.MEDIUM },
            usages.takeIf { it > 0 }?.let { if (it == 1) "1 usage" else "$it usages" },
        )
        return if (parts.isEmpty()) "" else parts.joinToString(", ", " (", ")")
    }

    /** A file's name, or its path when another file that a bullet names has the same name (R14). */
    class FileNames(private val files: List<FileEntry>, used: Set<Int>) {
        private val clashing: Set<String> =
            used.map { nameOf(files[it].path) }.groupingBy { it }.eachCount().filterValues { it > 1 }.keys

        fun of(file: Int): String {
            val name = nameOf(files[file].path)
            return if (name in clashing) files[file].path else name
        }

        private fun nameOf(path: String): String = path.substringAfterLast('/')
    }
}
