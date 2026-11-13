package lumi.diag

/**
 * 转储 / 源码字面量转义：控制字符写成 `\uXXXX`，避免黄金文件里出现裸 NUL。
 */
fun escapeDump(s: String): String = buildString {
    for (c in s) append(escapeDumpChar(c))
}

fun escapeDumpChar(c: Char): String = when (c) {
    '\\' -> "\\\\"
    '"' -> "\\\""
    '\'' -> "\\'"
    '\n' -> "\\n"
    '\r' -> "\\r"
    '\t' -> "\\t"
    else -> if (c.code < 0x20 || c.code == 0x7f) {
        "\\u" + c.code.toString(16).padStart(4, '0')
    } else {
        c.toString()
    }
}
