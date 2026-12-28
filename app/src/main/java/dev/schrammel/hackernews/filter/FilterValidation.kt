package dev.schrammel.hackernews.filter

import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

/** Returns false instead of letting a malformed stored or entered pattern crash filtering. */
fun isValidRegex(value: String): Boolean = try {
    Pattern.compile(value)
    true
} catch (_: PatternSyntaxException) {
    false
}
