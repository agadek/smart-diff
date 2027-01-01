package io.github.agadek.smartdiff.engine.declarations.psi

/** The supertype names a provider records for a class, interface, trait or object (relationships/14 R1). */
internal object Supertypes {

    /**
     * The simple name of a supertype as written: without its package, its type arguments and its constructor
     * arguments, so `com.acme.Base<T>()` and `acme.Base[T](1)` are `Base`; null when nothing is left.
     */
    fun simpleName(written: String): String? {
        val end = written.indexOfFirst { it == '<' || it == '[' || it == '(' }.let { if (it < 0) written.length else it }
        return written.substring(0, end).substringAfterLast('.').trim().takeIf { it.isNotEmpty() }
    }

    /** The simple names of [written], in order, without the ones that leave nothing. */
    fun of(written: List<String>): List<String> = written.mapNotNull(::simpleName)
}
