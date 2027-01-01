@file:Suppress("DEPRECATION")

package io.github.agadek.smartdiff.engine.api

/** The deprecation message of the [ChangeNode] fields that are now computed from a [Relationship] (relationships/02 R7). */
internal const val RELATIONSHIP_FIELD =
    "Read ComparisonResult.relationships instead: this field is computed from a Relationship (relationships/02 R7, R8)."

/** The engine-neutral outcome of one comparison (technical specification §5). */
data class ComparisonResult(
    val engineId: EngineId,
    val engineVersion: String,
    val status: Status,
    /** Source outside all subjects; null if unchanged. */
    val fileRegion: ChangeNode? = null,
    val changes: List<ChangeNode> = emptyList(),
    /** Source the engine could not classify. */
    val unanalyzed: List<RangePair> = emptyList(),
    /** Why the outline falls back to the native diff, or why some source was not analyzed. */
    val fallbackReason: String? = null,
    /**
     * Whether the engine threw, rather than reporting one of the specified fallbacks (rule 4 in [ComparisonEngine]).
     * Only [threw] sets it, so a reason that happens to start with the same words is not counted.
     */
    val engineThrew: Boolean = false,
    /**
     * The declarations this comparison linked, in a fixed order (relationships/02 R1, R19). Empty by default and for an
     * engine that does not detect relationships (R22). The [ChangeNode] rename, move, kind change and extraction fields
     * are computed from this list (R7, R8).
     */
    val relationships: List<Relationship> = emptyList(),
    /** A note the outline appends to the summary line, such as `structure view` for the fallback provider. */
    val analysisNote: String? = null,
) {
    /** Whether any change, the file region or an unanalyzed range would show in the outline. */
    val hasReportedChanges: Boolean
        get() = fileRegion?.isReported == true || changes.any { it.isReported } || unanalyzed.isNotEmpty()

    companion object {
        /** Prefix of the reason a comparison carries when it exceeded its time limit (§9.2 step 5). */
        const val TIMEOUT_REASON = "timed out"

        /** A failed result for a comparison over its time limit, with the reason the outline and Changes tree show. */
        fun timedOut(engine: ComparisonEngine, timeoutMillis: Long): ComparisonResult =
            failed(engine, "$TIMEOUT_REASON after ${grouped(timeoutMillis)} ms")

        /**
         * A failed result for a comparison whose engine threw; [detail] is the exception's message or error. The reason
         * keeps the engine id, and [engineThrew] marks it for the readiness check (merge/06 R32).
         */
        fun threw(engine: ComparisonEngine, detail: String): ComparisonResult =
            failed(engine, "engine ${engine.id} failed: $detail").copy(engineThrew = true)

        fun failed(engine: ComparisonEngine, reason: String): ComparisonResult =
            ComparisonResult(engine.id, engine.version, Status.FAILED, fallbackReason = reason)

        fun tooLarge(engine: ComparisonEngine, reason: String): ComparisonResult =
            ComparisonResult(engine.id, engine.version, Status.TOO_LARGE, fallbackReason = reason)

        fun unsupported(engine: ComparisonEngine, reason: String): ComparisonResult =
            ComparisonResult(engine.id, engine.version, Status.UNSUPPORTED, fallbackReason = reason)
    }
}

enum class Status {
    /** Everything was analyzed. */
    ANALYZED,

    /** Some source is unanalyzed; the rest was analyzed. */
    PARTIAL,

    /** The engine does not handle this input; native diff only. */
    UNSUPPORTED,

    /** A limit was exceeded; native diff only. */
    TOO_LARGE,

    /** The engine failed or timed out; native diff only. */
    FAILED,
}

/** One changed (or, for navigation, unchanged) subject and its nested subjects. */
data class ChangeNode(
    val subject: Subject,
    /** Null when the subject is absent on the old side. */
    val oldRange: TextRange?,
    /** Null when the subject is absent on the new side. */
    val newRange: TextRange?,
    val presence: Presence,
    /** Only for [Presence.MATCHED]. */
    val moved: Boolean = false,
    /** Only for [Presence.MATCHED]. */
    val signatureChanged: Boolean = false,
    val content: Content = Content.UNCHANGED,
    /** Only for [Presence.UNCERTAIN]: the subjects on the other side it may correspond to. */
    val candidates: List<Candidate> = emptyList(),
    /** Optional fine-grained changed spans; empty if the engine has none. */
    val details: List<RangePair> = emptyList(),
    val children: List<ChangeNode> = emptyList(),
    /**
     * Only for [Presence.MATCHED]: the subject on the old side when the engine paired two subjects with different names
     * because their content is similar. Such a rename candidate may be wrong, so the outline always shows it.
     *
     * Computed from a [Relationship] of kind [RelationshipKind.RENAME] (relationships/02 R7, R8).
     */
    @get:Deprecated(RELATIONSHIP_FIELD, ReplaceWith("relationships"))
    val renamedFrom: Subject? = null,
    /**
     * Only for [Presence.MATCHED]: the kind on the old side when the declaration changed kind, such as a trait turned
     * into a class. Such a node always has [signatureChanged] set.
     *
     * Computed from a [Relationship] of kind [RelationshipKind.KIND_CHANGE] (relationships/02 R7, R8).
     */
    @get:Deprecated(RELATIONSHIP_FIELD, ReplaceWith("relationships"))
    val kindChangedFrom: DeclarationKind? = null,
    /**
     * Only for [Presence.ADDED]: the old-side code this subject was extracted from, most of its body first. A link adds
     * information and is never a match (ADR 0003).
     *
     * Computed from a [Relationship] of kind [RelationshipKind.EXTRACT] (relationships/02 R7, R8).
     */
    @get:Deprecated(RELATIONSHIP_FIELD, ReplaceWith("relationships"))
    val extractedFrom: List<Origin> = emptyList(),
    /** Only for [Presence.MATCHED]: the added subjects that code removed from this one was extracted to. */
    @get:Deprecated(RELATIONSHIP_FIELD, ReplaceWith("relationships"))
    val extractedTo: List<Subject> = emptyList(),
    /**
     * Only for [Presence.REMOVED]: the changed declarations that this declaration's code was inlined into, most of its
     * body first. A link adds information and is never a match (relationships/05 R6, R9).
     *
     * Computed from a [Relationship] of kind [RelationshipKind.INLINE] (relationships/02 R7, R8, R35).
     */
    @get:Deprecated(RELATIONSHIP_FIELD, ReplaceWith("relationships"))
    val inlinedInto: List<Inlined> = emptyList(),
    /**
     * Only for [Presence.MATCHED]: the removed declarations whose code this subject took, most of the body first
     * (relationships/05 R7, R10).
     *
     * Computed from a [Relationship] of kind [RelationshipKind.INLINE] (relationships/02 R7, R8, R36).
     */
    @get:Deprecated(RELATIONSHIP_FIELD, ReplaceWith("relationships"))
    val inlinedFrom: List<Inlined> = emptyList(),
    /**
     * Only for [Presence.MATCHED] with [Content.CHANGED]: the own source is the same on both sides once comments are
     * left out and whitespace is compared as for [Content.FORMATTING_ONLY]. The outline shows it as `comment-only` only
     * when the user turns that option on (outline/11 R3); the content stays [Content.CHANGED] (declarations/02 R6).
     */
    val commentOnly: Boolean = false,
    /**
     * Only for [Presence.MATCHED] with [Content.CHANGED]: the smallest set of [EquivalenceRule]s that make the own source
     * the same on both sides, with whitespace compared as for [Content.FORMATTING_ONLY]; empty when the node is not
     * rewrite-only under any set of rules. The outline shows it as `rewrite-only` only when the user turns that option on
     * and enables every rule of the set (declarations/08 R4, R7); the content stays [Content.CHANGED].
     */
    val rewriteRules: Set<EquivalenceRule> = emptySet(),
    /**
     * Only for [Presence.MATCHED] with [Content.CHANGED] or [Content.FORMATTING_ONLY], and the file region: each run of
     * tokens the token comparison found different, old and new side; empty when the node is formatting-only or not
     * compared by tokens (declarations/10 R2, R9, R10). A run that only removes tokens has `new = null`, one that only
     * adds tokens has `old = null`. Every range lies inside the node's own range on its side, outside its children's.
     * Runs come in old-side order, then new-side order for runs without an old side.
     */
    val changedRuns: List<RangePair> = emptyList(),
    /**
     * The changed runs as the SMART Diff viewer and the outline's selection highlight them: compared word by word inside
     * comments and strings, without whitespace at their edges (declarations/10 R26 to R30). Set whenever
     * [comparedByTokens] is; everything else reads [changedRuns] (R31).
     */
    val highlightedRuns: List<RangePair> = emptyList(),
    /**
     * Whether the token comparison ran for this node, so a formatting-only node, whose native changes lose their word
     * highlights, can be told from a node over the limits, which keeps them (declarations/10 R12, R13).
     */
    val comparedByTokens: Boolean = false,
    /**
     * Only for [Presence.MATCHED]: the code moved into this declaration, from itself or from another matched declaration,
     * in new-side order (relationships/08 R12). Computed from the [RelationshipKind.CODE_MOVE] relationships whose target
     * this is; a code move never changes the node's other fields (R19).
     */
    val codeMoves: List<CodeMove> = emptyList(),
    /**
     * Only for [Presence.MATCHED]: the other declarations that code moved out of this one went to, in new-side order
     * (relationships/08 R13). A move inside this declaration is not listed.
     */
    val codeMovedTo: List<Subject> = emptyList(),
    /**
     * Only for [Presence.ADDED] methods and functions: the new-side range of the body, inside the braces of a block body
     * or the whole expression of an expression body, so code extracted from another file is compared without the
     * declaration's header (relationships/10 R3); null when the engine does not know it.
     */
    val body: TextRange? = null,
    /**
     * Only for [Presence.MATCHED] with [signatureChanged]: the old side's signature as the subject shows it, so the
     * outline can show what changed (outline/22 R2); null when it is the same or not known.
     */
    val oldSignature: String? = null,
    /**
     * Only for the file region: when its change is import-only (outline/25 R17), the import blocks that hold a changed
     * part, each as a pair with the old block as [RangePair.old] and the new block as [RangePair.new], one pair per
     * block and side; empty when the change is not import-only or the engine reports no imports (R20, R28).
     */
    val importOnlyBlocks: List<RangePair> = emptyList(),
    /**
     * For a class, interface, trait or object: the supertypes its declaration names on the old side, as simple names
     * without package, type arguments or constructor arguments, in source order; null on a side without the declaration
     * or when the provider does not record supertypes (relationships/14 R1, R10).
     */
    val oldSupertypes: List<String>? = null,
    /** As [oldSupertypes], on the new side. */
    val newSupertypes: List<String>? = null,
) {
    /** Whether this node is a change by itself, not only because of its children. */
    val isChangedItself: Boolean
        get() = presence != Presence.MATCHED || moved || signatureChanged || renamedFrom != null || content != Content.UNCHANGED

    /** Whether the outline shows this node: it is a change itself, or a child is reported. */
    val isReported: Boolean
        get() = isChangedItself || children.any { it.isReported }
}

enum class Presence { MATCHED, ADDED, REMOVED, UNCERTAIN }

enum class Content { UNCHANGED, FORMATTING_ONLY, CHANGED, UNANALYZED }

/** What a change node is about. */
sealed interface Subject {
    /**
     * [signature] is the parameter list as the user reads it, null for declarations without one; [receiver] is the
     * receiver type of an extension, shown before the name.
     */
    data class Declaration(val kind: DeclarationKind, val name: String, val signature: String?, val receiver: String? = null) : Subject

    /** For engines without declarations, such as a line or token engine. */
    data class Region(val description: String) : Subject
}

/** Shared declaration labels, so every engine names declarations the same way. */
enum class DeclarationKind {
    CLASS, INTERFACE, ENUM, RECORD, ANNOTATION_TYPE, OBJECT, CONSTRUCTOR, METHOD, FUNCTION, FIELD, PROPERTY,
    ENUM_CONSTANT, TYPE_ALIAS, INITIALIZER, TRAIT, GIVEN, EXTENSION,
    KEY,
    TAG,
    SECTION,
    ITEM,
    VARIABLE,
    STRUCT, UNION, VARIANT, IMPL, MODULE, CONSTANT, STATIC, MACRO,
    PROTOCOL, ACTOR, DESTRUCTOR, SUBSCRIPT,
    NAMESPACE, DELEGATE, OPERATOR, INDEXER, EVENT,
    TYPE,
    RULE, AT_RULE, MIXIN,
    TABLE, VIEW, COLUMN, INDEX, SEQUENCE, PROCEDURE, TRIGGER, SCHEMA;

    /** The label shown in the outline and in declaration paths (languages/05-rust-details §4, languages/18-css-details §4). */
    fun label(): String = when (this) {
        CONSTANT -> "const"
        AT_RULE -> "at-rule"
        else -> name.lowercase().replace('_', ' ')
    }
}

/** A possible counterpart of an uncertain node; [range] is on the side where the node is absent. */
data class Candidate(val subject: Subject, val range: TextRange)

/** Code on the old side that an added subject was extracted from. */
data class Origin(
    val subject: Subject,
    /** The old-side range of the source declaration, which identifies its node; a subject is not unique in a file. */
    val declarationRange: TextRange,
    /** The old-side range of the extracted code, inside [declarationRange]. */
    val range: TextRange,
)

/**
 * One end of an inlining as a change node shows it: the other declaration, and the inlined code's ranges on both
 * sides. [declarationRange] identifies the other declaration's node; a subject is not unique in a file.
 */
data class Inlined(
    val subject: Subject,
    val declarationRange: TextRange,
    /** The inlined code's range on the old side, inside the removed declaration. */
    val oldRange: TextRange,
    /** The inlined code's range on the new side, inside the target. */
    val newRange: TextRange,
)

/**
 * Statements moved into a declaration (relationships/08): [source] is the declaration they were removed from, which is
 * the target itself for a move inside one declaration, and [sourceRange] its old-side range, which identifies its node.
 * [oldRange] and [newRange] are the moved statements on each side. [content] compares them under the language's
 * whitespace policy, and [changedRuns] are the tokens that differ, for highlighting (R11, R14, R15).
 */
data class CodeMove(
    val source: Subject,
    val sourceRange: TextRange,
    val oldRange: TextRange,
    val newRange: TextRange,
    val content: Content,
    val changedRuns: List<RangePair> = emptyList(),
)

/** A span on the old side, the new side, or both; null where it has no extent on that side. */
data class RangePair(val old: TextRange?, val new: TextRange?) {
    init {
        require(old != null || new != null) { "a range pair needs at least one side" }
    }
}

/** Offsets `[start, end)` into one side's text. */
data class TextRange(val start: Int, val end: Int) {
    init {
        require(start in 0..end) { "invalid range [$start, $end)" }
    }

    val length: Int get() = end - start

    operator fun contains(offset: Int): Boolean = offset in start until end

    override fun toString(): String = "[$start, $end)"
}
