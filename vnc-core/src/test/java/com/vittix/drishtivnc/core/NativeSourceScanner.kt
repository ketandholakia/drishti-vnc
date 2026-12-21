package com.vittix.drishtivnc.core

/**
 * Comment-aware scanning helpers for the JNI contract tests.
 *
 * C comments are replaced by spaces (newlines kept) so that commented-out
 * `#define`s, JNI exports and `GetMethodID` calls cannot satisfy a contract,
 * while string and character literals — including escaped quotes and comment
 * markers inside literals — are preserved verbatim. Line boundaries are kept,
 * so anchored multiline patterns still match real preprocessor directives.
 */
internal object NativeSourceScanner {

    fun stripCComments(source: String): String {
        val out = StringBuilder(source.length)
        var i = 0
        val n = source.length
        while (i < n) {
            val c = source[i]
            when {
                c == '/' && i + 1 < n && source[i + 1] == '/' -> {
                    // Single-line comment: blank to end of line, keep the newline itself.
                    out.append("  ")
                    i += 2
                    while (i < n && source[i] != '\n') {
                        out.append(' ')
                        i++
                    }
                }
                c == '/' && i + 1 < n && source[i + 1] == '*' -> {
                    // Block comment: keep newlines so line anchors stay aligned.
                    out.append("  ")
                    i += 2
                    while (i < n && !(source[i] == '*' && i + 1 < n && source[i + 1] == '/')) {
                        out.append(if (source[i] == '\n') '\n' else ' ')
                        i++
                    }
                    if (i < n) {
                        out.append("  ")
                        i += 2
                    }
                }
                c == '"' || c == '\'' -> {
                    val quote = c
                    out.append(c)
                    i++
                    while (i < n) {
                        val ch = source[i]
                        out.append(ch)
                        i++
                        if (ch == '\\' && i < n) {
                            out.append(source[i])
                            i++
                        } else if (ch == quote || ch == '\n') {
                            break
                        }
                    }
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        return out.toString()
    }

    /** Anchored, active `#define <prefix><NAME> <value>` directives in [source]. */
    fun defines(source: String, prefix: String): List<Pair<String, Int>> {
        val pattern = Regex(
            """^[ \t]*#[ \t]*define[ \t]+${Regex.escape(prefix)}(\w+)[ \t]+(\d+)[ \t]*$""",
            RegexOption.MULTILINE,
        )
        return pattern.findAll(source).map { it.groupValues[1] to it.groupValues[2].toInt() }.toList()
    }

    /** Active `GetMethodID(env, cls, "name", "descriptor")` calls in [source]. */
    fun getMethodIds(source: String): List<Pair<String, String>> {
        val pattern = Regex("""GetMethodID\(env,\s*cls,\s*"([^"]+)",\s*"([^"]+)"\)""")
        return pattern.findAll(source).map { it.groupValues[1] to it.groupValues[2] }.toList()
    }

    fun getMethodIdCallCount(source: String): Int =
        Regex("""\bGetMethodID\s*\(""").findAll(source).count()

    /** JNI exports of `NativeVnc` declared in [source]. */
    fun nativeVncExports(source: String): Set<String> =
        Regex("""Java_com_vittix_drishtivnc_core_NativeVnc_(\w+)\s*\(""")
            .findAll(source).map { it.groupValues[1] }.toSet()
}
