package lumi.lex

import lumi.diag.Diags
import lumi.diag.SourceFile
import lumi.diag.Span

/**
 * 手写词法分析器的骨架：入口、游标、空白与注释、按首字符分派，以及标识符和符号。
 * 数字 / 字符串 / 字符字面量的扫描在 `ScanLiterals.kt`。
 *
 * 阶段边界上 [Cursor] 保持不可变；阶段内（空白跳过等长循环）可用局部 `var`，
 * 结束时再构造一次 [Cursor]。
 *
 * 两条值得说明的约定：
 *
 * 1. 可以只扫描源文件的一段 `[from, to)`，且产出的 [Span] 始终用**绝对偏移**。
 *    字符串插值里的 `${...}` 就是靠它做「二次词法」，让插值内的报错位置依然准确。
 * 2. 换行不产生 token，而是记在下一个 token 的 [Token.nlBefore] 上。语法层据此实现
 *    「`.` 可以另起一行续写、二元运算符不可以」这类规则，无需在文法里塞进换行符号。
 *
 * 字符级的长循环写成局部 `var` 循环，因为它们的长度由输入决定；结构性推进才用递归。
 */

private const val NUL = '\u0000'

/**
 * 扫描游标。阶段边界上不可变：进入下一阶段时产生新游标。
 *
 * [nl] 是「从上一个 token 之后到这里之间出现过换行」。注意字符串插值里的块注释也会
 * 翻转它——这是原实现的既有行为，保留以免解析结果发生变化。
 */
class Cursor(
    val source: SourceFile,
    /** 本次扫描的区间。字符串插值会重扫一个子区间，因此它未必是整个文件。 */
    val from: Int,
    val to: Int,
    val at: Int,
    val nl: Boolean,
) {
    val text: String get() = source.text

    /** 相对当前偏移取字符；越界给 NUL，让上层少写边界判断。 */
    fun charAt(offset: Int): Char {
        val i = at + offset
        return if (i >= 0 && i < to) text[i] else NUL
    }

    fun movedTo(newAt: Int): Cursor = Cursor(source, from, to, newAt, nl)

    fun withNewline(seen: Boolean): Cursor = if (seen == nl) this else Cursor(source, from, to, at, seen)

    /** 产出 token 之后换行标记要清掉。 */
    fun consumed(): Cursor = Cursor(source, from, to, at, false)

    fun span(start: Int, end: Int = at): Span = Span(source, start, end)
}

/**
 * 扫描一个小节的结果。
 * [kind] 为 `null` 表示这一节不产出 token（例如被忽略的 `;`、非法的 `!`）。
 */
class Scanned(
    val cursor: Cursor,
    val kind: TokenKind?,
    val diags: Diags,
    val intValue: Long = 0L,
    val minNegand: Boolean = false,
    val floatValue: Double = 0.0,
    val charValue: Char = ' ',
    val parts: List<StringPart> = emptyList(),
)

/** 块注释扫描结果。 */
class BlockCommentEnd(val at: Int, val sawNewline: Boolean, val diags: Diags)

// ==================================================================== 入口

/** 扫描 `[from, to)`，返回 token 序列（结尾必有 [TokenKind.EOF]）与累积的诊断。 */
fun lex(source: SourceFile, diags: Diags, from: Int = 0, to: Int = source.text.length): Pair<List<Token>, Diags> {
    var cursor = Cursor(source, from, to, from, false)
    val out = ArrayList<Token>()
    var ds = diags
    while (true) {
        val (nextCursor, nextDiags) = skipTrivia(cursor, ds)
        cursor = nextCursor
        ds = nextDiags
        if (cursor.at >= cursor.to) break
        val scanned = scanOne(cursor, ds)
        ds = scanned.diags
        val kind = scanned.kind
        if (kind == null) {
            // 这一节不产出 token（`;` 只给警告、`!` 只给错误），换行标记保持不变。
            cursor = scanned.cursor
        } else {
            out.add(scanned.token(source, cursor))
            cursor = scanned.cursor.consumed()
        }
    }
    out.add(Token(TokenKind.EOF, "", Span(source, cursor.to, cursor.to), cursor.nl))
    return out to ds
}

/**
 * 用起始游标补全 token 的公共字段：词素、跨度、换行标记。
 *
 * 换行标记取**扫描结束之后**的值：字符串插值里的块注释会把「此前出现过换行」翻起来，
 * 而原实现是在 `emit` 那一刻读这个标记的，所以缩进里那个换行算在字符串 token 头上。
 * 这是既有行为，保持不动。
 */
private fun Scanned.token(source: SourceFile, start: Cursor): Token = Token(
    kind = kind!!,
    text = source.text.substring(start.at, cursor.at),
    span = Span(source, start.at, cursor.at),
    nlBefore = cursor.nl,
    intValue = intValue,
    minNegand = minNegand,
    floatValue = floatValue,
    charValue = charValue,
    stringParts = parts,
)

// ==================================================================== 空白与注释

private fun isIdentStart(c: Char): Boolean = c == '_' || c.isLetter()

private fun isIdentPart(c: Char): Boolean = c == '_' || c.isLetterOrDigit()

/** 跳过空白与注释。换行只记在游标上，不产生 token。 */
private fun skipTrivia(start: Cursor, diags: Diags): Pair<Cursor, Diags> {
    var at = start.at
    var nl = start.nl
    var ds = diags
    val text = start.text
    val to = start.to
    while (true) {
        if (at >= to) return Cursor(start.source, start.from, to, at, nl) to ds
        val c = text[at]
        when {
            c == '\n' -> { at++; nl = true }
            // `\uFEFF`：文件开头的 UTF-8 BOM（Windows 编辑器默认会写）。当作空白跳过，
            // 否则 `无法识别的字符：` 会把「用记事本存的源文件」挡在门外。
            c == ' ' || c == '\t' || c == '\r' || c == '\uFEFF' -> at++
            c == '/' && at + 1 < to && text[at + 1] == '/' -> at = lineCommentEnd(text, at, to)
            c == '/' && at + 1 < to && text[at + 1] == '*' -> {
                val comment = blockCommentEnd(Cursor(start.source, start.from, to, at, nl), ds)
                ds = comment.diags
                at = comment.at
                nl = nl || comment.sawNewline
            }
            else -> return Cursor(start.source, start.from, to, at, nl) to ds
        }
    }
}

/** 行注释的结束位置（换行符本身或文件末尾）。 */
private fun lineCommentEnd(text: String, at: Int, to: Int): Int {
    var i = at
    while (i < to && text[i] != '\n') i++
    return i
}

/**
 * 块注释允许嵌套：`/* a /* b */ c */`。
 * 没有闭合时报错并停在末尾。
 */
internal fun blockCommentEnd(open: Cursor, diags: Diags): BlockCommentEnd {
    val text = open.text
    val to = open.to
    var at = open.at + 2
    var depth = 1
    var nl = false
    while (at < to && depth > 0) {
        when {
            text[at] == '/' && at + 1 < to && text[at + 1] == '*' -> { depth++; at += 2 }
            text[at] == '*' && at + 1 < to && text[at + 1] == '/' -> { depth--; at += 2 }
            text[at] == '\n' -> { nl = true; at++ }
            else -> at++
        }
    }
    if (depth > 0) {
        val err = diags.error("多行注释没有闭合：缺少 `*/`", Span(open.source, open.at, to))
        return BlockCommentEnd(to, nl, err)
    }
    return BlockCommentEnd(at, nl, diags)
}

// ==================================================================== 分派

/** 按首字符分派到具体扫描函数。调用时游标停在非空白处。 */
private fun scanOne(c: Cursor, diags: Diags): Scanned = when {
    c.charAt(0) == '_' && !isIdentPart(c.charAt(1)) -> Scanned(c.movedTo(c.at + 1), TokenKind.UNDERSCORE, diags)
    isIdentStart(c.charAt(0)) -> scanIdent(c, diags)
    c.charAt(0).isDigit() -> scanNumber(c, diags)
    c.charAt(0) == '"' -> scanString(c, diags)
    c.charAt(0) == '\'' -> scanChar(c, diags)
    else -> scanSymbol(c, diags)
}

// ==================================================================== 标识符

private fun scanIdent(open: Cursor, diags: Diags): Scanned {
    var at = open.at
    while (at < open.to && isIdentPart(open.text[at])) at++
    val word = open.text.substring(open.at, at)
    return Scanned(open.movedTo(at), KEYWORDS[word] ?: TokenKind.IDENT, diags)
}

// ==================================================================== 符号

private fun scanSymbol(open: Cursor, diags: Diags): Scanned {
    val c = open.charAt(0)
    val one = open.movedTo(open.at + 1)
    val two = open.movedTo(open.at + 2)
    return when (c) {
        '(' -> Scanned(one, TokenKind.LPAREN, diags)
        ')' -> Scanned(one, TokenKind.RPAREN, diags)
        '{' -> Scanned(one, TokenKind.LBRACE, diags)
        '}' -> Scanned(one, TokenKind.RBRACE, diags)
        '[' -> Scanned(one, TokenKind.LBRACKET, diags)
        ']' -> Scanned(one, TokenKind.RBRACKET, diags)
        ',' -> Scanned(one, TokenKind.COMMA, diags)
        ':' -> Scanned(one, TokenKind.COLON, diags)
        ';' -> Scanned(one, null, diags.warning("Lumi 不使用 `;` 分隔语句，已忽略", open.span(open.at, open.at + 1)))
        '.' -> when {
            open.charAt(1) == '.' && open.charAt(2) == '<' -> Scanned(open.movedTo(open.at + 3), TokenKind.DOTDOTLT, diags)
            open.charAt(1) == '.' -> Scanned(two, TokenKind.DOTDOT, diags)
            else -> Scanned(one, TokenKind.DOT, diags)
        }
        '+' -> Scanned(one, TokenKind.PLUS, diags)
        '-' -> if (open.charAt(1) == '>') Scanned(two, TokenKind.ARROW, diags) else Scanned(one, TokenKind.MINUS, diags)
        '*' -> Scanned(one, TokenKind.STAR, diags)
        '/' -> Scanned(one, TokenKind.SLASH, diags)
        '%' -> Scanned(one, TokenKind.PERCENT, diags)
        '=' -> if (open.charAt(1) == '=') Scanned(two, TokenKind.EQ, diags) else Scanned(one, TokenKind.ASSIGN, diags)
        '!' -> if (open.charAt(1) == '=') {
            Scanned(two, TokenKind.NE, diags)
        } else {
            Scanned(one, null, diags.error("Lumi 用 `not` 表示逻辑非，没有 `!` 运算符", open.span(open.at, open.at + 1)))
        }
        '<' -> if (open.charAt(1) == '=') Scanned(two, TokenKind.LE, diags) else Scanned(one, TokenKind.LT, diags)
        '>' -> if (open.charAt(1) == '=') Scanned(two, TokenKind.GE, diags) else Scanned(one, TokenKind.GT, diags)
        else -> Scanned(one, null, diags.error("无法识别的字符：`$c`", open.span(open.at, open.at + 1)))
    }
}
