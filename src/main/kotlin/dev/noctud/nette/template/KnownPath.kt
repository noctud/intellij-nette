package dev.noctud.nette.template

/**
 * What can be told of a file path that PHP code builds, without running the code. [text] is the whole
 * path when [complete], otherwise only how the path ends: `$this->dir . '/menu.latte'` ends with `/menu.latte`.
 */
data class KnownPath(val text: String, val complete: Boolean) {

    /** The path PHP's `.` makes of the two. Nothing before [other] is known when its own start is not. */
    operator fun plus(other: KnownPath): KnownPath {
        if (!other.complete) return other
        if (text.length + other.text.length > MAX_LENGTH) return UNKNOWN
        return KnownPath(text + other.text, complete)
    }

    /** The directory above, as PHP's dirname() gives it. */
    fun parent(): KnownPath {
        if (text.isEmpty()) return this

        val trimmed = text.trimEnd('/', '\\')
        val slash = trimmed.lastIndexOfAny(SEPARATORS)
        return when {
            !complete -> if (slash < 0) UNKNOWN else KnownPath(trimmed.substring(0, slash), false)
            slash > 0 -> KnownPath(trimmed.substring(0, slash), true)
            slash == 0 || trimmed.isEmpty() -> KnownPath(text.substring(0, 1), true)
            else -> KnownPath(".", true)
        }
    }

    companion object {
        val UNKNOWN = KnownPath("", false)

        /** Longer than any file path, so code that keeps joining a path to itself stops growing it. */
        private const val MAX_LENGTH = 4096

        private val SEPARATORS = charArrayOf('/', '\\')
    }
}
