package io.github.agadek.smartdiff.engine.api

/** The two sides of one file to compare. The texts are immutable snapshots, so an engine may read them on any thread. */
data class ComparisonRequest(
    val oldText: CharSequence,
    val newText: CharSequence,
    /** IntelliJ `Language.getID()`, such as `JAVA` or `kotlin`. */
    val languageId: String,
    /** A hint only; engines must not depend on it. */
    val fileName: String? = null,
    val limits: Limits = Limits.DEFAULT,
    /**
     * Other versions compared with the same old side, such as the other side of a merge (three-way merge plan §5.3). A
     * hint only: an engine with several parsers for the language may choose one from all the texts, so every comparison
     * reads the old side the same way.
     */
    val relatedTexts: List<CharSequence> = emptyList(),
    /**
     * The thresholds that turn an engine's score into a [Confidence] (relationships/02 R14), as [limits] carries the
     * analysis limits. A registry key sets it in a running IDE (R15).
     */
    val confidence: ConfidencePolicy = ConfidencePolicy.DEFAULT,
    /** Whether the declaration engine may use the structure-view fallback for a language with no dedicated provider. */
    val useStructureViewFallback: Boolean = true,
    /**
     * Whether the declaration engine looks for statements moved inside and between matched declarations
     * (relationships/08 R1). Other engines ignore it.
     */
    val detectCodeMoves: Boolean = true,
    /**
     * Whether the two texts are snippets rather than versions of one file, such as a selection against the clipboard: the
     * declaration engine then pairs the only top-level declaration of each side (outline/63 R2). Other engines ignore it.
     */
    val snippets: Boolean = false,
)

/** Analysis limits (technical specification §9.3). */
data class Limits(
    /** Size of either side, checked by the host before an engine is called. */
    val maxChars: Int,
    /** Declarations per side; an engine with more reports [Status.TOO_LARGE]. */
    val maxDeclarations: Int,
    /** Analysis time; the host cancels a comparison that takes longer. */
    val timeoutMillis: Long,
) {
    init {
        require(maxChars >= 0 && maxDeclarations >= 0 && timeoutMillis > 0) { "invalid limits: $this" }
    }

    companion object {
        val DEFAULT = Limits(maxChars = 1024 * 1024, maxDeclarations = 5_000, timeoutMillis = 5_000)
    }
}
