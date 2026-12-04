package io.github.agadek.smartdiff.engine.api

/**
 * An opt-in, language-specific rule that names one kind of rewrite that keeps a value (declarations/08, ADR 0012). It
 * claims only what it names (R19) and never changes classification: a rewritten declaration stays [Content.CHANGED],
 * and the outline alone can show it as `rewrite-only`.
 */
enum class EquivalenceRule(
    /** The language the rule belongs to, as the settings page groups it. */
    val language: String,
    /** The rule's checkbox text on the settings page. */
    val displayName: String,
) {
    /** R10: an integer or floating-point literal in another base or format, with the same type and exact value. */
    JAVA_NUMERIC_LITERALS("Java", "Numeric literals in another base or format"),

    /** R11: a string or character literal with other escapes that stands for the same characters. */
    JAVA_STRING_ESCAPES("Java", "Strings and characters with other escapes"),

    /** R12: parentheses around a whole expression where they cannot change how it is grouped. */
    JAVA_REDUNDANT_PARENTHESES("Java", "Redundant parentheses"),

    /** declarations/09 R4: a Kotlin integer or floating-point literal in another base or format, same suffix and value. */
    KOTLIN_NUMERIC_LITERALS("Kotlin", "Numeric literals in another base or format"),

    /** declarations/09 R5: a Kotlin string or character literal with other escapes for the same characters. */
    KOTLIN_STRING_ESCAPES("Kotlin", "Strings and characters with other escapes"),

    /** declarations/09 R6: `${name}` written as `$name` in a string template where the braces are not needed. */
    KOTLIN_TEMPLATE_BRACES("Kotlin", "Redundant braces in string templates"),

    /** declarations/09 R7, R8: Kotlin parentheses around a whole expression where they cannot change its grouping. */
    KOTLIN_REDUNDANT_PARENTHESES("Kotlin", "Redundant parentheses"),

    /** declarations/09 R9: a Scala integer or floating-point literal in another base or format, same type and value. */
    SCALA_NUMERIC_LITERALS("Scala", "Numeric literals in another base or format"),

    /** declarations/09 R10: a plain Scala string or character literal with other escapes for the same characters. */
    SCALA_STRING_ESCAPES("Scala", "Strings and characters with other escapes"),

    /** declarations/09 R11, R12: Scala parentheses around a whole expression where they cannot change its grouping. */
    SCALA_REDUNDANT_PARENTHESES("Scala", "Redundant parentheses"),

    /** declarations/11 R4: a JavaScript Number or BigInt literal in another base or format, same type and exact value. */
    JS_NUMERIC_LITERALS("JavaScript and TypeScript", "Numeric literals in another base or format"),

    /** declarations/11 R5: a JavaScript string literal with other quotes or escapes for the same characters. */
    JS_STRING_QUOTES("JavaScript and TypeScript", "Strings with other quotes or escapes"),

    /** declarations/11 R6: a JavaScript trailing comma before `)`, `]` or `}`. */
    JS_TRAILING_COMMAS("JavaScript and TypeScript", "Trailing commas"),

    /** declarations/11 R7, R8: JavaScript parentheses around a whole expression where they cannot change its grouping. */
    JS_REDUNDANT_PARENTHESES("JavaScript and TypeScript", "Redundant parentheses"),

    /** declarations/11 R9: a Python integer, float or imaginary literal in another base or format, same type and value. */
    PYTHON_NUMERIC_LITERALS("Python", "Numeric literals in another base or format"),

    /** declarations/11 R10: a Python string or bytes literal with other quotes or escapes for the same characters. */
    PYTHON_STRING_QUOTES("Python", "Strings with other quotes or escapes"),

    /** declarations/11 R11: a Python trailing comma that does not make a tuple. */
    PYTHON_TRAILING_COMMAS("Python", "Trailing commas"),

    /** declarations/11 R12, R13: Python parentheses around a whole expression where they cannot change its grouping. */
    PYTHON_REDUNDANT_PARENTHESES("Python", "Redundant parentheses"),

    /** declarations/11 R14: a Go integer, float or imaginary literal in another base or format, same kind and value. */
    GO_NUMERIC_LITERALS("Go", "Numeric literals in another base or format"),

    /** declarations/11 R15: a Go string literal for the same bytes, or a rune literal for the same rune. */
    GO_STRING_LITERALS("Go", "Strings and runes with other escapes or quotes"),

    /** declarations/11 R16: a Go trailing comma before `)` or `}`. */
    GO_TRAILING_COMMAS("Go", "Trailing commas"),

    /** declarations/11 R17, R18: Go parentheses around a whole expression where they cannot change its grouping. */
    GO_REDUNDANT_PARENTHESES("Go", "Redundant parentheses"),

    /** declarations/11 R19: the specs of one parenthesized import block in another order. */
    GO_IMPORT_ORDER("Go", "Import order in an import block"),

    /** declarations/12 R4, R5: a Rust integer or float literal in another base or format, same suffix and exact value. */
    RUST_NUMERIC_LITERALS("Rust", "Numeric literals in another base or format"),

    /** declarations/12 R6, R7: a Rust string, character, byte or C string literal for the same characters or bytes. */
    RUST_STRING_LITERALS("Rust", "Strings and characters with other escapes or quotes"),

    /** declarations/12 R8, R9: a Rust trailing comma that does not make a one-element tuple. */
    RUST_TRAILING_COMMAS("Rust", "Trailing commas"),

    /** declarations/12 R10, R11: Rust parentheses around a whole expression where they cannot change its grouping. */
    RUST_REDUNDANT_PARENTHESES("Rust", "Redundant parentheses"),

    /** declarations/12 R12 to R14: the `use` declarations of one module scope, and a `use` brace group, in another order. */
    RUST_USE_ORDER("Rust", "Order of use declarations"),

    /** declarations/13 R4, R5: a PHP quoted string without interpolation with other quotes or escapes, for the same bytes. */
    PHP_STRING_QUOTES("PHP", "Strings with other quotes or escapes"),

    /** declarations/13 R6, R7: a PHP integer or float literal in another base or format, same kind and exact value. */
    PHP_NUMERIC_LITERALS("PHP", "Numeric literals in another base or format"),

    /** declarations/13 R8, R9: a PHP `array(…)` literal written as `[…]`. */
    PHP_ARRAY_SYNTAX("PHP", "Short array syntax"),

    /** declarations/13 R10, R11: a PHP trailing comma where PHP allows one, outside a destructuring. */
    PHP_TRAILING_COMMAS("PHP", "Trailing commas"),

    /** declarations/13 R12, R13: a PHP keyword, or `true`, `false` or `null`, in another letter case. */
    PHP_KEYWORD_CASE("PHP", "Keywords, true, false and null in another letter case"),

    /** declarations/13 R14, R15: PHP parentheses around a whole expression where they cannot change its grouping. */
    PHP_REDUNDANT_PARENTHESES("PHP", "Redundant parentheses"),

    /** declarations/13 R16 to R18: the `use` imports of one file region or namespace body, and a group, in another order. */
    PHP_USE_ORDER("PHP", "Order of use imports"),

    /** declarations/14 R12, R13: the semicolon after the last property declaration of a CSS, SCSS or Less block. */
    CSS_LAST_SEMICOLON("CSS, SCSS and Less", "Last semicolon in a block"),

    /** declarations/14 R10, R11: a stylesheet string with other quotes, and `url(x)` against `url("x")`. */
    CSS_STRING_QUOTES("CSS, SCSS and Less", "Strings with other quotes"),

    /** declarations/14 R4, R5: a hex colour in another letter case or in its short form. */
    CSS_HEX_COLORS("CSS, SCSS and Less", "Hex colours in another case or short form"),

    /** declarations/14 R6, R7: a number with or without its leading zero or trailing zeros. */
    CSS_NUMBERS("CSS, SCSS and Less", "Numbers with other zeros"),

    /** declarations/14 R8, R9: a zero length written without its unit. */
    CSS_ZERO_LENGTHS("CSS, SCSS and Less", "Zero lengths without a unit"),

    /** declarations/14 R14, R15: a property name, a known unit or `!important` in another letter case. */
    CSS_CASE("CSS, SCSS and Less", "Case of property names, units and !important"),
}
