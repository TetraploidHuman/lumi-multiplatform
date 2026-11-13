package lumi.lex

import lumi.diag.Diags
import lumi.diag.Span

/**
 * 数字 / 字符串 / 字符字面量的扫描。
 *
 * 入口 [lex]、游标与空白注释处理在 `Lexer.kt`；这里只做「从开引号/首位数字扫到结束」。
 */

// ==================================================================== 数字

private fun isHexDigit(c: Char): Boolean = c.isDigit() || c in 'a'..'f' || c in 'A'..'F'

/** 数字或下划线连续段之后的位置（下划线只是可读性分隔符）。 */
private fun digitEnd(text: String, from: Int, to: Int): Int {
    var i = from
    while (i < to && (text[i].isDigit() || text[i] == '_')) i++
    return i
}

/** 指数部分 `e` / `E` [+-] 数字的结束位置；不是合法指数时原样返回 [from]。 */
private fun exponentEnd(text: String, from: Int, to: Int): Int {
    if (from >= to || (text[from] != 'e' && text[from] != 'E')) return from
    var probe = from + 1
    if (probe < to && (text[probe] == '+' || text[probe] == '-')) probe++
    if (probe >= to || !text[probe].isDigit()) return from
    var at = probe
    while (at < to && (text[at].isDigit() || text[at] == '_')) at++
    return at
}

internal fun scanNumber(open: Cursor, diags: Diags): Scanned =
    if (open.charAt(0) == '0' && (open.charAt(1) == 'x' || open.charAt(1) == 'X')) {
        scanHexNumber(open, diags)
    } else {
        scanDecimalNumber(open, diags)
    }

/** 十六进制：`0xFF2563EB`（常见的颜色写法）。 */
private fun scanHexNumber(open: Cursor, diags: Diags): Scanned {
    val text = open.text
    val start = open.at
    var at = start + 2
    while (at < open.to && (isHexDigit(text[at]) || text[at] == '_')) at++
    val span = Span(open.source, start, at)
    val cursor = open.movedTo(at)
    val raw = text.substring(start, at).replace("_", "")
    val digits = raw.substring(2)
    val value = if (digits.isEmpty()) null else digits.toLongOrNull(16)
    if (value != null) return Scanned(cursor, TokenKind.INT, diags, intValue = value)
    // 有数字但解析失败 = 超出 64 位有符号范围；没有数字 = 写法本身不合法。
    val message = if (digits.isEmpty()) {
        "十六进制字面量无法解析：`$raw`"
    } else {
        "十六进制字面量超出 64 位有符号范围：`$raw`"
    }
    return Scanned(cursor, TokenKind.INT, diags.error(message, span))
}

/** 十进制：整数、小数与指数。 */
private fun scanDecimalNumber(open: Cursor, diags: Diags): Scanned {
    val text = open.text
    val to = open.to
    var at = digitEnd(text, open.at, to)
    var isFloat = false

    // 小数点：`1..10` 里的第一个点属于范围运算符，不能当作小数点吃掉。
    if (at + 1 < to && text[at] == '.' && text[at + 1] != '.' && text[at + 1].isDigit()) {
        isFloat = true
        at = digitEnd(text, at + 1, to)
    }

    val afterExponent = exponentEnd(text, at, to)
    if (afterExponent != at) {
        isFloat = true
        at = afterExponent
    }

    val raw = text.substring(open.at, at).replace("_", "")
    val span = Span(open.source, open.at, at)
    val cursor = open.movedTo(at)
    if (isFloat) {
        val value = raw.toDoubleOrNull()
        return if (value == null) {
            Scanned(cursor, TokenKind.FLOAT, diags.error("浮点字面量无法解析：`$raw`", span))
        } else {
            Scanned(cursor, TokenKind.FLOAT, diags, floatValue = value)
        }
    }
    val value = raw.toLongOrNull()
    return when {
        value != null -> Scanned(cursor, TokenKind.INT, diags, intValue = value)
        // 正数放不进 Long，但取负之后恰好是最小值。先留下，由一元 `-` 折起来。
        raw == "9223372036854775808" -> Scanned(cursor, TokenKind.INT, diags, minNegand = true)
        else -> Scanned(cursor, TokenKind.INT, diags.error("整数字面量超出 64 位有符号范围：`$raw`", span))
    }
}

// ==================================================================== 字符串

/** 字符串扫描结果：结束位置、分段、以及插值块注释可能带出的换行标记。 */
private class StringScan(val at: Int, val parts: List<StringPart>, val nl: Boolean, val diags: Diags)

internal fun scanString(open: Cursor, diags: Diags): Scanned {
    val scan = stringBody(open, diags)
    return Scanned(
        open.movedTo(scan.at).withNewline(scan.nl),
        TokenKind.STRING,
        scan.diags,
        parts = scan.parts,
    )
}

private fun stringBody(open: Cursor, diags0: Diags): StringScan {
    val start = open.at
    val text = open.text
    val to = open.to
    var at = open.at + 1
    var nl = open.nl
    var diags = diags0
    val chunk = StringBuilder()
    val parts = ArrayList<StringPart>()

    while (true) {
        if (at >= to) {
            diags = diags.error("字符串没有闭合：缺少 `\"`", Span(open.source, start, to))
            break
        }
        val c = text[at]
        when {
            c == '"' -> { at++; break }
            c == '\\' -> {
                val escape = readEscape(Cursor(open.source, open.from, to, at + 1, nl), start, diags)
                diags = escape.diags
                chunk.append(escape.value)
                at = escape.at
            }
            c == '$' && at + 1 < to && text[at + 1] == '{' -> {
                flushText(parts, chunk)
                val hole = readInterpolation(Cursor(open.source, open.from, to, at, nl), start, diags, nl)
                diags = hole.diags
                nl = hole.nl
                parts.add(StringExpr(Span(open.source, hole.exprStart, hole.exprEnd)))
                at = hole.at
            }
            else -> { chunk.append(c); at++ }
        }
    }
    flushText(parts, chunk)
    return StringScan(at, parts, nl, diags)
}

/** 把累积的一段字面量文本收成一个 [StringText]，并清空缓冲。 */
private fun flushText(parts: ArrayList<StringPart>, chunk: StringBuilder) {
    if (chunk.isNotEmpty()) {
        parts.add(StringText(chunk.toString()))
        chunk.clear()
    }
}

/** 转义序列的读取结果。 */
private class Escape(val at: Int, val value: Char, val diags: Diags)

/** 单字符转义表。`\u` 单独处理（见 [readEscape]）。 */
private val SIMPLE_ESCAPES: Map<Char, Char> = mapOf(
    'n' to '\n',
    't' to '\t',
    'r' to '\r',
    '0' to '\u0000',
    '\\' to '\\',
    '\'' to '\'',
    '"' to '"',
    '$' to '$',
)

/**
 * 读一个转义序列。调用时 [c.at] 指着**反斜杠之后**的那个字符。
 * 出错时不消费后续字符，与「尽可能继续往下扫」的错误恢复策略一致。
 */
private fun readEscape(c: Cursor, stringStart: Int, diags: Diags): Escape {
    if (c.at >= c.to) {
        return Escape(c.at, '\\', diags.error("转义序列不完整", Span(c.source, stringStart, c.to)))
    }
    val ch = c.text[c.at]
    val after = c.at + 1
    SIMPLE_ESCAPES[ch]?.let { return Escape(after, it, diags) }
    if (ch == 'u') return unicodeEscape(c, diags)
    return Escape(after, ch, diags.error("未知转义序列：`\\$ch`", Span(c.source, after - 1, after + 1)))
}

/** `\uXXXX`：需要恰好 4 位十六进制数字。 */
private fun unicodeEscape(c: Cursor, diags: Diags): Escape {
    val after = c.at + 1
    val hex = c.text.substring(after, minOf(after + 4, c.to))
    val code = if (after + 4 <= c.to) hex.toIntOrNull(16) else null
    return if (code != null) {
        Escape(after + 4, code.toChar(), diags)
    } else {
        Escape(after, 'u', diags.error("`\\u` 转义需要 4 位十六进制数字", Span(c.source, after - 1, after + 1)))
    }
}

/** 插值扫描结果。 */
private class Interpolation(
    val at: Int,
    val exprStart: Int,
    val exprEnd: Int,
    val nl: Boolean,
    val diags: Diags,
)

/**
 * 读取 `${ ... }`，返回内部表达式的绝对跨度。
 *
 * 扫描时用花括号计数，并跳过嵌套的字符串 / 字符 / 注释，因此
 * `"${ f("}") }"` 这类写法也能正确闭合。
 */
private fun readInterpolation(dollar: Cursor, stringStart: Int, diags0: Diags, nl0: Boolean): Interpolation {
    val text = dollar.text
    val to = dollar.to
    var at = dollar.at + 2 // ${ 之后
    val exprStart = at
    var depth = 1
    var nl = nl0
    var diags = diags0
    while (at < to && depth > 0) {
        val c = text[at]
        when {
            c == '{' -> { depth++; at++ }
            c == '}' -> { depth--; if (depth > 0) at++ }
            c == '"' -> at = nestedQuoteEnd(dollar.movedTo(at), '"')
            c == '\'' -> at = nestedQuoteEnd(dollar.movedTo(at), '\'')
            c == '/' && at + 1 < to && text[at + 1] == '/' -> { while (at < to && text[at] != '\n') at++ }
            c == '/' && at + 1 < to && text[at + 1] == '*' -> {
                val comment = blockCommentEnd(dollar.movedTo(at), diags)
                at = comment.at
                nl = nl || comment.sawNewline
                diags = comment.diags
            }
            else -> at++
        }
    }
    if (depth > 0) {
        val err = diags.error("字符串插值没有闭合：缺少 `}`", Span(dollar.source, stringStart, to))
        return Interpolation(to, exprStart, to, nl, err)
    }
    return Interpolation(at + 1, exprStart, at, nl, diags)
}

/** 跳过嵌套的字符串或字符字面量，返回闭合引号之后的位置。 */
private fun nestedQuoteEnd(c: Cursor, quote: Char): Int {
    var at = c.at + 1
    while (at < c.to) {
        val ch = c.text[at]
        if (ch == '\\') { at += 2; continue }
        at++
        if (ch == quote) return at
    }
    return at
}

// ==================================================================== 字符

internal fun scanChar(open: Cursor, diags0: Diags): Scanned {
    val start = open.at
    val to = open.to
    var at = open.at + 1
    var diags = diags0
    if (at >= to) {
        diags = diags.error("字符字面量没有闭合", Span(open.source, start, to))
        return Scanned(open.movedTo(at), TokenKind.CHAR, diags, charValue = ' ')
    }
    if (open.text[at] == '\'') {
        // `''`：闭合引号被当成内容时，会误报「只能包含一个字符」。
        diags = diags.error("字符字面量不能为空", Span(open.source, start, at + 1))
        return Scanned(open.movedTo(at + 1), TokenKind.CHAR, diags, charValue = ' ')
    }
    var value: Char
    if (open.text[at] == '\\') {
        val escape = readEscape(Cursor(open.source, open.from, to, at + 1, open.nl), start, diags)
        diags = escape.diags
        value = escape.value
        at = escape.at
    } else {
        value = open.text[at]
        at++
    }
    if (at >= to || open.text[at] != '\'') {
        diags = diags.error("字符字面量只能包含一个字符", Span(open.source, start, at))
    } else {
        at++
    }
    return Scanned(open.movedTo(at), TokenKind.CHAR, diags, charValue = value)
}
