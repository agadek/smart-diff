package io.github.agadek.smartdiff.generated

/**
 * The `.gitattributes` rules that mark a [generated file] (changes-tree/08 R1 to R6). Pure Kotlin with no IntelliJ API:
 * the files are read by [GeneratedFiles] and parsed here.
 *
 * Only [ATTRIBUTES] are read. A line the parser does not understand never marks a file (R6, R10).
 */
object GitAttributes {

    /** The attributes that mark a file as generated, in the order a file's source names them (R1). */
    val ATTRIBUTES = listOf("linguist-generated", "linguist-vendored", "gitlab-generated")

    /** What one line says about one attribute (R4). */
    enum class State { SET, UNSET, UNSPECIFIED }

    /** One parsed line: its pattern and the states it gives to [ATTRIBUTES] it names. */
    class Line internal constructor(internal val pattern: Pattern, val states: Map<String, State>)

    /** One attribute file: its lines, and the directory its patterns are relative to, `""` for the repository root. */
    class File(val directory: String, val lines: List<Line>)

    /** The lines of [text] that name one of [ATTRIBUTES]; lines the parser does not accept are left out (R6). */
    fun parse(text: CharSequence): List<Line> = text.lineSequence().mapNotNull(::parseLine).toList()

    private fun parseLine(raw: String): Line? {
        val line = raw.trim()
        if (line.isEmpty() || line.startsWith("#")) return null
        // R6: macro definitions, negated and quoted patterns are never read.
        if (line.startsWith("[attr]") || line.startsWith("!") || line.startsWith("\"")) return null
        val fields = line.split(' ', '\t').filter { it.isNotEmpty() }
        val pattern = Pattern.of(fields.first()) ?: return null
        val states = LinkedHashMap<String, State>()
        for (field in fields.drop(1)) {
            val (name, state) = when {
                field.startsWith("-") -> field.substring(1) to State.UNSET
                field.startsWith("!") -> field.substring(1) to State.UNSPECIFIED
                '=' in field -> {
                    val name = field.substringBefore('=')
                    name to when (field.substringAfter('=')) {
                        "true" -> State.SET
                        "false" -> State.UNSET
                        else -> State.UNSPECIFIED
                    }
                }
                else -> field to State.SET
            }
            if (name in ATTRIBUTES) states[name] = state
        }
        if (states.isEmpty()) return null
        return Line(pattern, states)
    }

    /**
     * The state of each of [ATTRIBUTES] for [path], relative to the repository root with `/` separators, from [files] in
     * rising precedence: the root's file first, deeper files after it, `.git/info/attributes` last (R3).
     */
    fun states(path: String, files: List<File>): Map<String, State> {
        val result = ATTRIBUTES.associateWithTo(LinkedHashMap()) { State.UNSPECIFIED }
        for (file in files) {
            val relative = when {
                file.directory.isEmpty() -> path
                path.startsWith(file.directory + "/") -> path.substring(file.directory.length + 1)
                else -> continue
            }
            for (line in file.lines) {
                if (!line.pattern.matches(relative)) continue
                for ((name, state) in line.states) result[name] = state
            }
        }
        return result
    }

    /** The first of [ATTRIBUTES] that is set for the states, or null (R1). */
    fun setAttribute(states: Map<String, State>): String? = ATTRIBUTES.firstOrNull { states[it] == State.SET }

    /** Whether one of [ATTRIBUTES] is unset and none is set: the user said the file is not generated (R9). */
    fun isExplicitlyNotGenerated(states: Map<String, State>): Boolean =
        setAttribute(states) == null && states.values.any { it == State.UNSET }

    /** A gitignore-style pattern without negation (R5). */
    internal class Pattern private constructor(private val regex: Regex?, private val baseNameOnly: Boolean) {

        /** Whether the pattern matches [path], relative to the attribute file's directory. */
        fun matches(path: String): Boolean {
            val regex = regex ?: return false
            return if (baseNameOnly) regex.matches(path.substringAfterLast('/')) else regex.matches(path)
        }

        companion object {
            /** The pattern of [text], or null when the parser does not accept it (R6). */
            fun of(text: String): Pattern? {
                if ('\\' in text) return null
                // A pattern ending in `/` names a directory; attributes set through it reach no file.
                if (text.endsWith("/")) return Pattern(null, baseNameOnly = false)
                val anchored = '/' in text
                val body = text.removePrefix("/")
                if (body.isEmpty()) return null
                val regex = toRegex(body) ?: return null
                return Pattern(Regex(regex), baseNameOnly = !anchored)
            }

            private fun toRegex(glob: String): String? {
                val out = StringBuilder()
                var i = 0
                while (i < glob.length) {
                    val c = glob[i]
                    when {
                        glob.startsWith("**/", i) && (i == 0 || glob[i - 1] == '/') -> {
                            out.append("(?:[^/]*/)*")
                            i += 3
                            continue
                        }
                        glob.startsWith("**", i) && (i == 0 || glob[i - 1] == '/') && i + 2 == glob.length -> {
                            out.append(".*")
                            i += 2
                            continue
                        }
                        c == '*' -> out.append("[^/]*")
                        c == '?' -> out.append("[^/]")
                        c == '[' -> {
                            val end = glob.indexOf(']', i + 2)
                            if (end < 0) return null
                            var set = glob.substring(i + 1, end)
                            val negated = set.startsWith("!") || set.startsWith("^")
                            if (negated) set = set.substring(1)
                            if (set.isEmpty()) return null
                            out.append('[')
                            if (negated) out.append('^')
                            // A `-` between two characters is a range; every other character stands for itself.
                            for (ch in set) out.append(if (ch == '-') "-" else escapeInClass(ch))
                            out.append(']')
                            i = end + 1
                            continue
                        }
                        else -> out.append(Regex.escape(c.toString()))
                    }
                    i++
                }
                return out.toString()
            }

            private fun escapeInClass(ch: Char): String = if (ch in "\\[]^&") "\\$ch" else ch.toString()
        }
    }
}
