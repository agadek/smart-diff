package io.github.agadek.smartdiff.relationships

import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import com.intellij.openapi.application.ApplicationManager
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.api.compareSafely
import io.github.agadek.smartdiff.engine.api.contract.NothingHidden
import io.github.agadek.smartdiff.engine.declarations.psi.DeclarationEngine
import io.github.agadek.smartdiff.ui.CrossFileFile
import io.github.agadek.smartdiff.ui.CrossFileKind
import io.github.agadek.smartdiff.ui.CrossFileMoves
import io.github.agadek.smartdiff.ui.CrossFileType
import io.github.agadek.smartdiff.ui.ItemKind
import io.github.agadek.smartdiff.ui.MoveCandidate
import io.github.agadek.smartdiff.ui.MoveKind
import io.github.agadek.smartdiff.ui.OutlineModel
import org.yaml.snakeyaml.Yaml
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Callable
import java.util.concurrent.TimeUnit

/**
 * The cross-file benchmark: labelled change sets of several files, the cross-file links and groups found among them,
 * their scores, the gate and the reports. The requirements are in `docs/specs/relationships/13-cross-file-benchmark.md`;
 * the design and the test table are in its details file.
 */
object CrossFileBenchmark {

    /** R2: the folder of each corpus that holds the cases. */
    const val FOLDER = "relationships/cross-file"

    const val DEFAULT_ROOT = "src/test/testData"

    /** R24: the checked-in baseline. */
    const val BASELINE = "src/test/testData/cross-file-baseline/report.json"

    const val DEFAULT_OUTPUT = "build/reports/smartdiff-cross-file"

    /** R22: the analysis limit of one comparison. */
    const val TIME_LIMIT_MILLIS = 5000L

    /** R12: cases per category and corpus. */
    const val MINIMUM_CASES = 3

    /** R12: the corpora held to the minimum; Scala 2 and Scala 3 are separate. */
    val CORPORA = listOf("java", "kotlin", "scala2", "scala3")

    /** R11: the categories, after RefactoringMiner's list of refactoring types. */
    val CATEGORIES = listOf(
        "move-class",
        "move-method",
        "move-and-rename-method",
        "extract-and-move-method",
        "pull-up-method",
        "push-down-method",
        "extract-superclass",
        "extract-interface",
        "extract-class",
        "same-name-elsewhere",
    )

    /** R8. */
    enum class LinkKind { MOVE, EXTRACT, PULL_UP, PUSH_DOWN }

    /** R9. */
    enum class GroupKind { EXTRACTED_CLASS, EXTRACTED_SUPERCLASS, EXTRACTED_INTERFACE }

    /**
     * One end of a link or group (R7): the file's path in the case, the container path as the outline names it, the
     * kind and the name. A labelled end with no signature matches any signature.
     */
    data class End(val file: String, val path: String, val kind: DeclarationKind, val name: String, val signature: String? = null) {
        fun matches(actual: End): Boolean =
            file == actual.file && path == actual.path && kind == actual.kind && name == actual.name &&
                (signature == null || signatureKey(signature) == signatureKey(actual.signature))

        fun key(): String = listOf(file, path, kind.name, name, signature?.let(::signatureKey) ?: "-").joinToString("|")

        /** `null`, `""` and `"()"` are one signature, and the parentheses the outline shows are optional. */
        private fun signatureKey(value: String?): String = value.orEmpty().removeSurrounding("(", ")")
    }

    data class Link(val kinds: Set<LinkKind>, val old: End, val new: End) {
        fun key(): String = "${old.key()} -> ${new.key()}"
    }

    /** A group: its kind, the new container the members went to, and the old containers they came from (R6, R16). */
    data class Group(val kind: GroupKind, val target: End, val sources: List<End>) {
        fun matches(actual: Group): Boolean =
            kind == actual.kind && target.matches(actual.target) && sourcesMatch(sources, actual.sources)

        fun key(): String = "${kind.name} ${target.key()} <- " + sources.map { it.key() }.sorted().joinToString(" + ")

        private fun sourcesMatch(expected: List<End>, actual: List<End>): Boolean {
            val left = actual.toMutableList()
            for (end in expected) {
                val index = left.indexOfFirst(end::matches)
                if (index < 0) return false
                left.removeAt(index)
            }
            return left.isEmpty()
        }
    }

    data class Label(
        val case: String,
        val corpus: String,
        val category: String,
        val split: RelationshipBenchmark.Split,
        val links: List<Link>,
        val groups: List<Group>,
        val notes: String? = null,
    ) {
        val id: String get() = "$corpus/$case"
    }

    /** What the run found for one case; [problems] are the R22 failures. */
    data class CaseResult(
        val label: Label,
        val links: List<Link>,
        val groups: List<Group> = emptyList(),
        val millis: Long = 0,
        val problems: List<String> = emptyList(),
    )

    class Counts(var tp: Int = 0, var fp: Int = 0, var fn: Int = 0) {
        fun add(other: Counts) { tp += other.tp; fp += other.fp; fn += other.fn }
        val precision: String get() = if (tp + fp == 0) "n/a" else format(tp.toDouble() / (tp + fp))
        val recall: String get() = if (tp + fn == 0) "n/a" else format(tp.toDouble() / (tp + fn))
    }

    /** Counts per link kind and group kind, always listing every kind so two reports line up. */
    class Metrics {
        val links: MutableMap<LinkKind, Counts> = LinkKind.entries.associateWithTo(LinkedHashMap()) { Counts() }
        val groups: MutableMap<GroupKind, Counts> = GroupKind.entries.associateWithTo(LinkedHashMap()) { Counts() }

        fun add(other: Metrics) {
            other.links.forEach { (kind, counts) -> links.getValue(kind).add(counts) }
            other.groups.forEach { (kind, counts) -> groups.getValue(kind).add(counts) }
        }
    }

    /** One case scored (R14 to R16, R18): its counts and its findings, each a line for the report. */
    class Score(val metrics: Metrics = Metrics()) {
        val wrongLinks = mutableListOf<String>()
        val wrongKinds = mutableListOf<String>()
        val wrongGroups = mutableListOf<String>()
        val missedLinks = mutableListOf<String>()
        val missedKinds = mutableListOf<String>()
        val missedGroups = mutableListOf<String>()

        /** The gate keys of R21: every wrong link, wrong kind and wrong group. */
        val wrong: List<String> get() = wrongLinks.map { "link $it" } + wrongKinds.map { "kind $it" } + wrongGroups.map { "group $it" }
    }

    class Report(
        val cases: List<CaseResult>,
        val scores: List<Score>,
        val overall: Metrics,
        val byCorpus: Map<String, Metrics>,
        val byCategory: Map<String, Metrics>,
        val bySplit: Map<String, Metrics>,
        val engineVersion: String,
        val corpusRevision: String,
        val shortfalls: List<String>,
        val failures: List<String>,
        val directory: File,
    ) {
        val wrong: List<String> get() = scores.flatMap { it.wrong }.sorted()
    }

    // --- Labels ---------------------------------------------------------------------------------------------------

    /** R5 to R9: reads a label, failing with its path on anything malformed. */
    fun parseLabel(file: File): Label {
        val root = map(file.reader().use { Yaml().load<Any?>(it) }, file, "the label")
        fun text(key: String): String = root[key]?.toString()?.takeIf { it.isNotBlank() } ?: fail(file, "has no $key")
        val corpus = text("corpus")
        if (corpus !in CORPORA) fail(file, "names an unknown corpus $corpus")
        val category = text("category")
        if (category !in CATEGORIES) fail(file, "names an unknown category $category")
        val split = when (text("split")) {
            "tuning" -> RelationshipBenchmark.Split.TUNING
            "held-out" -> RelationshipBenchmark.Split.HELD_OUT
            else -> fail(file, "has a split other than tuning or held-out")
        }
        val expected = map(root["expected"], file, "expected")
        val links = list(expected["links"], file, "expected links").map { value ->
            val link = map(value, file, "a link")
            val kinds = list(link["kinds"], file, "link kinds").map { enumOf<LinkKind>(it, file, "link kind") }.toSet()
            if (kinds.isEmpty()) fail(file, "has a link with no kinds")
            Link(kinds, end(link["old"], file), end(link["new"], file))
        }
        val groups = list(expected["groups"], file, "expected groups").map { value ->
            val group = map(value, file, "a group")
            val sources = list(group["old"], file, "old containers").map { end(it, file) }
            if (sources.isEmpty()) fail(file, "has a group with no old containers")
            Group(enumOf(group["kind"], file, "group kind"), end(group["new"], file), sources)
        }
        return Label(text("case"), corpus, category, split, links, groups, root["notes"]?.toString())
    }

    private fun end(value: Any?, file: File): End {
        val end = map(value, file, "an end")
        fun text(key: String): String = end[key]?.toString() ?: fail(file, "has an end with no $key")
        return End(
            text("file"), text("path"), enumOf(end["kind"], file, "declaration kind"), text("name"),
            end["signature"]?.toString(),
        )
    }

    private inline fun <reified T : Enum<T>> enumOf(value: Any?, file: File, what: String): T =
        enumValues<T>().firstOrNull { it.name == value?.toString() } ?: fail(file, "has an unknown $what $value")

    private fun map(value: Any?, file: File, what: String): Map<String, Any?> =
        @Suppress("UNCHECKED_CAST")
        (value as? Map<String, Any?>) ?: fail(file, "has no map for $what")

    /** R5, R6: a list is always written, `[]` when empty, so a missing or mistyped one is not read as empty. */
    private fun list(value: Any?, file: File, what: String): List<Any?> =
        value as? List<Any?> ?: fail(file, "has no list for $what")

    private fun fail(file: File, message: String): Nothing = throw IllegalArgumentException("label ${file.path} $message")

    /** R2: every case folder under [root], by corpus and name. */
    fun caseFolders(root: File = File(DEFAULT_ROOT)): List<File> = CORPORA.flatMap { corpus ->
        File(root, "$corpus/$FOLDER").listFiles { file -> file.isDirectory }.orEmpty().sortedBy { it.name }
    }

    /** The corpus of a case folder: the folder above `relationships/cross-file`. */
    private fun corpusOf(folder: File): String = folder.parentFile.parentFile.parentFile.name

    // --- Running ------------------------------------------------------------------------------------------------

    /**
     * Runs every case under [root] (R1), scores it, writes the reports to [output] (R19) and returns the report with
     * the gate failures (R21 to R23). [corpora] narrows the run, as the R25 check does.
     */
    fun run(
        root: File = File(DEFAULT_ROOT),
        output: File = File(DEFAULT_OUTPUT),
        baseline: File = File(BASELINE),
        corpora: List<String> = CORPORA,
    ): Report {
        val engine = DeclarationEngine(null)
        val folders = caseFolders(root).filter { corpusOf(it) in corpora }
        val cases = folders.map { runCase(engine, it) }
        val scores = cases.map(::score)
        val overall = Metrics()
        val byCorpus = sortedMapOf<String, Metrics>()
        val byCategory = sortedMapOf<String, Metrics>()
        val bySplit = sortedMapOf<String, Metrics>()
        cases.zip(scores).forEach { (case, score) ->
            overall.add(score.metrics)
            byCorpus.getOrPut(case.label.corpus, ::Metrics).add(score.metrics)
            byCategory.getOrPut(case.label.category, ::Metrics).add(score.metrics)
            bySplit.getOrPut(splitName(case.label.split), ::Metrics).add(score.metrics)
        }
        val shortfalls = shortfalls(cases.map { it.label }, corpora)
        val wrong = scores.flatMap { it.wrong }
        val failures = cases.flatMap { it.problems } + shortfalls + gateFailures(wrong, baseline)
        val report = Report(
            cases, scores, overall, byCorpus, byCategory, bySplit, engine.version, corpusRevision(folders, root),
            shortfalls, failures, output,
        )
        write(report)
        return report
    }

    private fun splitName(split: RelationshipBenchmark.Split): String = if (split == RelationshipBenchmark.Split.TUNING) "tuning" else "held-out"

    /** R2 to R4: compares every file of the case and finds the links among them as a change set does. */
    private fun runCase(engine: DeclarationEngine, directory: File): CaseResult {
        val labelFile = File(directory, "label.yaml")
        require(labelFile.isFile) { "case ${directory.path} has no label.yaml" }
        val label = parseLabel(labelFile)
        val corpus = corpusOf(directory)
        require(label.corpus == corpus) { "label ${labelFile.path} names corpus ${label.corpus} in the $corpus folder" }
        require(label.case == directory.name) { "label ${labelFile.path} names case ${label.case} in the ${directory.name} folder" }
        val oldRoot = File(directory, "old")
        val newRoot = File(directory, "new")
        val paths = (relativeFiles(oldRoot) + relativeFiles(newRoot)).toSortedSet().toList()
        require(paths.isNotEmpty()) { "case ${directory.path} has no files" }
        val problems = mutableListOf<String>()
        var millis = 0L
        val types = MutableList(paths.size) { emptyList<CrossFileType>() }
        val candidates = paths.mapIndexed { index, path ->
            val old = File(oldRoot, path).takeIf { it.isFile }?.readText()?.replace("\r\n", "\n").orEmpty()
            val new = File(newRoot, path).takeIf { it.isFile }?.readText()?.replace("\r\n", "\n").orEmpty()
            val request = ComparisonRequest(old, new, languageIdFor(path), File(path).name, detectCodeMoves = false)
            val started = System.nanoTime()
            val result = try {
                onPooledThread { compareSafely(engine, request, Cancellation.NONE) }
            } catch (e: Exception) {
                problems += "case threw in ${label.id} $path: ${e.message}"
                return@mapIndexed null
            }
            val elapsed = (System.nanoTime() - started) / 1_000_000
            millis += elapsed
            if (elapsed > TIME_LIMIT_MILLIS) problems += "file over the $TIME_LIMIT_MILLIS ms limit: ${label.id} $path"
            val analyzed = result.status == Status.ANALYZED || result.status == Status.PARTIAL
            if (!analyzed) return@mapIndexed null
            NothingHidden.violation(old, new, result)?.let { problems += "nothing-hidden violation in ${label.id} $path: $it" }
            val scanned = CrossFileMoves.scan(OutlineModel.build(result, old, new, formattingInline = false), old, new)
            types[index] = scanned.types
            scanned.candidates
        }
        val files = paths.map { CrossFileFile(File(it).name, it) }
        val pairs = CrossFileMoves.match(candidates, types)
        val extractions = CrossFileMoves.matchExtractions(candidates, pairs)
        val links = CrossFileMoves.chainLinks(files, candidates, pairs, extractions).map { link ->
            // relationships/14: a pull up or push down is a move of that kind too.
            val kinds = when {
                link.kind == CrossFileKind.EXTRACT -> setOf(LinkKind.EXTRACT)
                link.moveKind == MoveKind.PULL_UP -> setOf(LinkKind.MOVE, LinkKind.PULL_UP)
                link.moveKind == MoveKind.PUSH_DOWN -> setOf(LinkKind.MOVE, LinkKind.PUSH_DOWN)
                else -> setOf(LinkKind.MOVE)
            }
            Link(kinds, endOf(paths[link.removedFile], link.removedEnd), endOf(paths[link.addedFile], link.addedEnd))
        }
        // relationships/15: each group's kind, target and sources.
        val groups = CrossFileMoves.matchGroups(files, candidates, types, pairs).map { group ->
            val kind = when (group.kind) {
                CrossFileKind.EXTRACTED_SUPERCLASS -> GroupKind.EXTRACTED_SUPERCLASS
                CrossFileKind.EXTRACTED_INTERFACE -> GroupKind.EXTRACTED_INTERFACE
                else -> GroupKind.EXTRACTED_CLASS
            }
            val target = endOf(paths[group.targetFile], candidates[group.targetFile]!![group.targetIndex])
            Group(kind, target, group.sources.map { endOf(paths[it.file], CrossFileMoves.typeCandidate(types[it.file][it.index])) })
        }
        return CaseResult(label, links, groups, millis, problems)
    }

    /** The end of [candidate] in [file]: its container path is its outline path without groups and without itself. */
    fun endOf(file: String, candidate: MoveCandidate): End {
        val containers = candidate.path.steps.dropLast(1).filter { it.kind == ItemKind.CHANGE }
        val subject = candidate.subject
        return End(file, containers.joinToString(" / ") { it.title }, subject.kind, subject.name, subject.signature)
    }

    private fun relativeFiles(root: File): List<String> =
        if (!root.isDirectory) emptyList() else root.walkTopDown().filter { it.isFile }.map { it.relativeTo(root).invariantSeparatorsPath }.toList()

    private fun languageIdFor(path: String): String = when {
        path.endsWith(".java") -> "JAVA"
        path.endsWith(".kt") -> "kotlin"
        path.endsWith(".scala") -> "Scala"
        else -> throw IllegalArgumentException("no language for $path")
    }

    // --- Scoring ------------------------------------------------------------------------------------------------

    /** R14 to R16: each reported link claims the first unclaimed labelled link whose two ends match it. */
    fun score(case: CaseResult): Score {
        val score = Score()
        val label = case.label
        val claimed = BooleanArray(label.links.size)
        for (actual in case.links) {
            val index = label.links.indices.firstOrNull {
                !claimed[it] && label.links[it].old.matches(actual.old) && label.links[it].new.matches(actual.new)
            }
            if (index == null) {
                score.wrongLinks += "${label.id}: ${actual.key()} ${actual.kinds.sorted()}"
                actual.kinds.forEach { score.metrics.links.getValue(it).fp++ }
                continue
            }
            claimed[index] = true
            val expected = label.links[index]
            for (kind in LinkKind.entries) {
                val counts = score.metrics.links.getValue(kind)
                when {
                    kind in actual.kinds && kind in expected.kinds -> counts.tp++
                    kind in actual.kinds -> { counts.fp++; score.wrongKinds += "${label.id}: $kind on ${actual.key()}" }
                    kind in expected.kinds -> { counts.fn++; score.missedKinds += "${label.id}: $kind on ${expected.key()}" }
                }
            }
        }
        label.links.forEachIndexed { index, expected ->
            if (claimed[index]) return@forEachIndexed
            score.missedLinks += "${label.id}: ${expected.key()} ${expected.kinds.sorted()}"
            expected.kinds.forEach { score.metrics.links.getValue(it).fn++ }
        }
        val groupClaimed = BooleanArray(label.groups.size)
        for (actual in case.groups) {
            val index = label.groups.indices.firstOrNull { !groupClaimed[it] && label.groups[it].matches(actual) }
            if (index == null) {
                score.wrongGroups += "${label.id}: ${actual.key()}"
                score.metrics.groups.getValue(actual.kind).fp++
            } else {
                groupClaimed[index] = true
                score.metrics.groups.getValue(actual.kind).tp++
            }
        }
        label.groups.forEachIndexed { index, expected ->
            if (groupClaimed[index]) return@forEachIndexed
            score.missedGroups += "${label.id}: ${expected.key()}"
            score.metrics.groups.getValue(expected.kind).fn++
        }
        return score
    }

    /** R12, R23: every category and corpus below the minimum. */
    fun shortfalls(labels: List<Label>, corpora: List<String> = CORPORA, minimum: Int = MINIMUM_CASES): List<String> {
        val counts = labels.groupingBy { it.corpus to it.category }.eachCount()
        return corpora.flatMap { corpus ->
            CATEGORIES.mapNotNull { category ->
                val count = counts[corpus to category] ?: 0
                if (count < minimum) "$corpus $category has $count cases, fewer than $minimum" else null
            }
        }
    }

    /** R21: every wrong link, kind and group the baseline does not have; a missing baseline is a failure too. */
    fun gateFailures(wrong: List<String>, baseline: File): List<String> {
        if (!baseline.isFile) return listOf("baseline not found: ${baseline.path}")
        val known = readWrong(baseline)
        return wrong.filter { it !in known }.sorted().map { "new wrong $it" }
    }

    fun readWrong(baseline: File): Set<String> {
        val root = JsonParser.parseString(baseline.readText()).asJsonObject
        return root.getAsJsonArray("wrong")?.map { it.asString }?.toSet().orEmpty()
    }

    /** R20: a hash of every file of every case run, in path order. */
    fun corpusRevision(folders: List<File>, root: File = File(DEFAULT_ROOT)): String {
        val digest = MessageDigest.getInstance("SHA-256")
        for (folder in folders.sortedBy { it.relativeTo(root).invariantSeparatorsPath }) {
            val files = folder.walkTopDown().filter { it.isFile }.sortedBy { it.relativeTo(root).invariantSeparatorsPath }
            for (file in files) {
                digest.update(file.relativeTo(root).invariantSeparatorsPath.toByteArray())
                digest.update(file.readBytes())
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }.take(12)
    }

    // --- Reports ------------------------------------------------------------------------------------------------

    /** R17 to R19: `report.md` and `report.json`. */
    fun write(report: Report) {
        report.directory.mkdirs()
        File(report.directory, "report.md").writeText(markdown(report))
        val gson = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()
        File(report.directory, "report.json").writeText(gson.toJson(json(report)) + "\n")
    }

    fun markdown(report: Report): String = buildString {
        val times = report.cases.map { it.millis }.sorted()
        appendLine("# Cross-file benchmark")
        appendLine()
        appendLine("- Engine version: ${report.engineVersion}")
        appendLine("- Corpus revision: ${report.corpusRevision}")
        appendLine("- Cases: ${report.cases.size}")
        appendLine("- Median and slowest case: ${median(times)} ms, ${times.lastOrNull() ?: 0} ms")
        appendLine()
        table("Overall", mapOf("all" to report.overall))
        table("By corpus", report.byCorpus)
        table("By split", report.bySplit)
        table("By category", report.byCategory)
        section("Wrong links", report.scores.flatMap { it.wrongLinks })
        section("Wrong kinds", report.scores.flatMap { it.wrongKinds })
        section("Wrong groups", report.scores.flatMap { it.wrongGroups })
        section("Missed links", report.scores.flatMap { it.missedLinks })
        section("Missed kinds", report.scores.flatMap { it.missedKinds })
        section("Missed groups", report.scores.flatMap { it.missedGroups })
        section("Failures", report.failures)
    }

    private fun StringBuilder.table(title: String, rows: Map<String, Metrics>) {
        appendLine("## $title")
        appendLine()
        appendLine("| Row | Kind | TP | FP | FN | Precision | Recall |")
        appendLine("| --- | --- | --- | --- | --- | --- | --- |")
        for ((row, metrics) in rows) {
            for ((kind, counts) in metrics.links) appendLine("| $row | $kind | ${counts.tp} | ${counts.fp} | ${counts.fn} | ${counts.precision} | ${counts.recall} |")
            for ((kind, counts) in metrics.groups) appendLine("| $row | $kind | ${counts.tp} | ${counts.fp} | ${counts.fn} | ${counts.precision} | ${counts.recall} |")
        }
        appendLine()
    }

    private fun StringBuilder.section(title: String, lines: List<String>) {
        appendLine("## $title")
        appendLine()
        if (lines.isEmpty()) appendLine("None.") else lines.forEach { appendLine("- $it") }
        appendLine()
    }

    private fun json(report: Report): Map<String, Any> {
        val times = report.cases.map { it.millis }.sorted()
        return linkedMapOf(
            "engineVersion" to report.engineVersion,
            "corpusRevision" to report.corpusRevision,
            "cases" to report.cases.size,
            "medianMillis" to median(times),
            "slowestMillis" to (times.lastOrNull() ?: 0L),
            "overall" to metricsJson(report.overall),
            "byCorpus" to report.byCorpus.mapValues { metricsJson(it.value) },
            "bySplit" to report.bySplit.mapValues { metricsJson(it.value) },
            "byCategory" to report.byCategory.mapValues { metricsJson(it.value) },
            "wrong" to report.wrong,
            "wrongLinks" to report.scores.flatMap { it.wrongLinks },
            "wrongKinds" to report.scores.flatMap { it.wrongKinds },
            "wrongGroups" to report.scores.flatMap { it.wrongGroups },
            "missedLinks" to report.scores.flatMap { it.missedLinks },
            "missedKinds" to report.scores.flatMap { it.missedKinds },
            "missedGroups" to report.scores.flatMap { it.missedGroups },
            "shortfalls" to report.shortfalls,
            "failures" to report.failures,
        )
    }

    private fun metricsJson(metrics: Metrics): Map<String, Any> {
        fun counts(counts: Counts) = linkedMapOf<String, Any>(
            "tp" to counts.tp, "fp" to counts.fp, "fn" to counts.fn, "precision" to counts.precision, "recall" to counts.recall,
        )
        val all = LinkedHashMap<String, Any>()
        metrics.links.forEach { (kind, value) -> all[kind.name] = counts(value) }
        metrics.groups.forEach { (kind, value) -> all[kind.name] = counts(value) }
        return all
    }

    private fun median(values: List<Long>): Long = if (values.isEmpty()) 0 else values[(values.size - 1) / 2]

    private fun format(value: Double): String = "%.3f".format(java.util.Locale.ROOT, value)

    private fun <T> onPooledThread(task: () -> T): T =
        ApplicationManager.getApplication().executeOnPooledThread(Callable { task() }).get(10, TimeUnit.MINUTES)
}
