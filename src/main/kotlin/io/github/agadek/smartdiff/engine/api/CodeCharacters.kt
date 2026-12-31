package io.github.agadek.smartdiff.engine.api

/**
 * Whitespace and word characters as the changed runs read them (declarations/10 R27), shared with the joined word
 * highlights of the SMART Diff viewer (outline/62 R1).
 */
object CodeCharacters {

    /** Unicode whitespace, no-break spaces included. */
    fun isSpace(codePoint: Int): Boolean = Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint)

    /** Letters, digits, `_` and combining marks. */
    fun isWordCharacter(codePoint: Int): Boolean = codePoint == '_'.code || Character.isLetterOrDigit(codePoint) ||
        Character.getType(codePoint).let { it == Character.NON_SPACING_MARK.toInt() || it == Character.COMBINING_SPACING_MARK.toInt() }
}
