package lumi.diag

/**
 * 跨平台的 `Double` 显示。
 *
 * Kotlin/JVM 与 Kotlin/Native 的 `Double.toString()` 采用「最短可往返 + 定点/科学计数阈值」
 * 规则；Kotlin/JS 用的是 JavaScript 的 `Number#toString`，阈值和写法都不同
 * （`1.0` 印成 `1`，`1e21` 印成 `1e+21`）。语法树与 Core 转储是共享黄金文件，
 * 所以这里统一按 JVM/Native 的格式输出：
 *
 * - `10^-3 <= |v| < 10^7` 用定点（整数部分没有小数点时补 `.0`）；
 * - 其余用科学计数：`1.0E7`、`1.2345678E7`、`1.0E-4`；
 * - `NaN` / `Infinity` / `-Infinity` / `-0.0` 按 JVM 文案。
 *
 * 数字仍来自各平台的「最短往返」表示，这里只重排小数点与指数，不做精度转换。
 */
fun formatDouble(value: Double): String = when {
    value.isNaN() -> "NaN"
    value == Double.POSITIVE_INFINITY -> "Infinity"
    value == Double.NEGATIVE_INFINITY -> "-Infinity"
    value == 0.0 -> if (1.0 / value < 0.0) "-0.0" else "0.0"
    else -> {
        val negative = value < 0.0
        val text = if (negative) (-value).toString() else value.toString()
        canonical(negative, text)
    }
}

private fun canonical(negative: Boolean, text: String): String {
    val (mantissa, exponent) = splitExponent(text)
    val dot = mantissa.indexOf('.')
    val intPart = if (dot < 0) mantissa else mantissa.substring(0, dot)
    val fracPart = if (dot < 0) "" else mantissa.substring(dot + 1)
    val raw = intPart + fracPart
    val leadingZeros = raw.indexOfFirst { it != '0' }.let { if (it < 0) raw.length else it }
    var digits = raw.substring(leadingZeros).trimEnd('0')
    if (digits.isEmpty()) digits = "0"
    val point = intPart.length + exponent - leadingZeros
    val magnitude = point - 1
    val body = if (magnitude in -3..6) fixed(digits, point) else scientific(digits, point)
    return if (negative) "-$body" else body
}

/** 拆出尾数与指数：兼容 `1.0E7`、`1e+21`、`0.001` 等写法。 */
private fun splitExponent(text: String): Pair<String, Int> {
    val e = text.indexOfFirst { it == 'e' || it == 'E' }
    if (e < 0) return text to 0
    val mantissa = text.substring(0, e)
    val exp = text.substring(e + 1).toInt()
    return mantissa to exp
}

private fun fixed(digits: String, point: Int): String = when {
    point <= 0 -> "0." + "0".repeat(-point) + digits
    point >= digits.length -> digits + "0".repeat(point - digits.length) + ".0"
    else -> digits.substring(0, point) + "." + digits.substring(point)
}

private fun scientific(digits: String, point: Int): String {
    val head = digits.substring(0, 1)
    val tail = if (digits.length == 1) "0" else digits.substring(1)
    return "$head.$tail" + "E" + (point - 1)
}
