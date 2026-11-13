package lumi.parse

import lumi.ast.AstBoolLit
import lumi.ast.AstCharLit
import lumi.ast.AstExpr
import lumi.ast.AstFloatLit
import lumi.ast.AstIntLit
import lumi.diag.Span
import lumi.lex.Token
import lumi.lex.TokenKind

/** 词法游标、期望检查、逗号列表、错误恢复。 */

// ==================================================================== 基础工具

/** 返回 `pos + offset` 处的 token，越界时钳制（`offset` 可以为负）。 */
fun peek(s: PState, offset: Int = 0): Token = s.tokens[(s.pos + offset).coerceIn(0, s.tokens.size - 1)]

fun at(s: PState, kind: TokenKind): Boolean = peek(s).kind == kind

internal fun atIdent(s: PState, text: String): Boolean = peek(s).kind == TokenKind.IDENT && peek(s).text == text

/** 消费当前 token。停在最后一个 token（EOF）上不再前进，与旧语义一致。 */
fun advance(s: PState): Pair<Token, PState> {
    val t = s.tokens[s.pos]
    val next = if (s.pos < s.tokens.size - 1) s.pos + 1 else s.pos
    return t to s.copy(pos = next)
}

/** 消费当前 token，只要新状态（token 本身用不上时）。 */
fun skip(s: PState): PState = advance(s).second

/** 匹配则消费；返回是否匹配与新状态。 */
fun matchToken(s: PState, kind: TokenKind): Pair<Boolean, PState> =
    if (at(s, kind)) true to skip(s) else false to s

fun expect(s: PState, kind: TokenKind, what: String): Pair<Token, PState> {
    if (at(s, kind)) return advance(s)
    failExpected(what, s)
}

/** [expect] 只要新状态。 */
fun expectKind(s: PState, kind: TokenKind, what: String): PState = expect(s, kind, what).second

fun expectIdent(s: PState, what: String): Pair<Token, PState> {
    if (at(s, TokenKind.IDENT)) return advance(s)
    failExpected(what, s)
}

/** 「期望 X，实际看到 Y」的统一报错，[expect] 与 [expectIdent] 共用。 */
private fun failExpected(what: String, s: PState): Nothing =
    fail("期望 $what，实际看到 ${describe(peek(s))}", peek(s).span, s)

fun describe(t: Token): String = when (t.kind) {
    TokenKind.EOF -> "文件结尾"
    TokenKind.IDENT -> "标识符 `${t.text}`"
    TokenKind.INT, TokenKind.FLOAT -> "数字 `${t.text}`"
    TokenKind.STRING -> "字符串字面量"
    TokenKind.CHAR -> "字符字面量"
    else -> "`${t.text}`"
}

fun fail(message: String, span: Span, s: PState): Nothing {
    throw ParseBailout(s.error(message, span))
}

/** 可选前缀：匹配到 [kind] 就接着解析 [body]，否则原样返回 null。 */
internal fun <A> optional(s: PState, kind: TokenKind, body: (PState) -> Pair<A, PState>): Pair<A?, PState> {
    if (!at(s, kind)) return null to s
    return body(skip(s))
}

/**
 * 逗号分隔列表，直到看见 [close]（不消费它）。空列表合法。
 * 与 `binaryLevel` 一样：一份循环骨架，多处文法共用。
 */
internal fun <A> commaSeparated(
    s0: PState,
    close: TokenKind,
    item: (PState) -> Pair<A, PState>,
): Pair<List<A>, PState> {
    if (at(s0, close)) return emptyList<A>() to s0
    val items = ArrayList<A>()
    var s = s0
    while (true) {
        val (element, next) = item(s)
        items.add(element)
        s = next
        if (!at(s, TokenKind.COMMA)) break
        s = skip(s)
    }
    return items to s
}

/** 字面量 token → 表达式；不是字面量则 null。最小值的正数形式不是合法字面量。 */
internal fun literalExpr(t: Token): AstExpr? = when {
    t.kind == TokenKind.INT && t.minNegand -> null
    t.kind == TokenKind.INT -> AstIntLit(t.intValue, t.span)
    t.kind == TokenKind.FLOAT -> AstFloatLit(t.floatValue, t.span)
    t.kind == TokenKind.CHAR -> AstCharLit(t.charValue, t.span)
    t.kind == TokenKind.TRUE -> AstBoolLit(true, t.span)
    t.kind == TokenKind.FALSE -> AstBoolLit(false, t.span)
    else -> null
}

// ---------------------------------------------------------------- 错误恢复

/**
 * 反复用 [item] 收集一项，直到 [done] 成立；单项失败就交给 [recover] 同步到下一处再继续。
 * 「模块顶层 / type 体 / 语句块 / match 臂」四处共用这一套「累积 + 恢复」骨架。
 */
internal fun <A> collect(
    s0: PState,
    done: (PState) -> Boolean,
    recover: (ParseBailout) -> PState,
    item: (PState) -> Pair<A, PState>,
): Pair<List<A>, PState> {
    val items = ArrayList<A>()
    var s = s0
    while (!done(s)) {
        try {
            val (value, next) = item(s)
            items.add(value)
            s = next
        } catch (b: ParseBailout) {
            s = recover(b)
        }
    }
    return items to s
}

/**
 * 跳到下一个「像声明开头」的位置：行首的 `val` / `var` / `import`。
 * 不把 `module` 当作同步点：一个文件只能有一个 module，停在第二个 `module` 上会与
 * 顶层循环互相踢皮球导致死循环。
 */
internal fun synchronizeToDecl(s0: PState): PState {
    var s = s0
    while (!at(s, TokenKind.EOF)) {
        if (at(s, TokenKind.RBRACE)) { s = skip(s); continue }
        if (atDeclStart(s)) return s
        s = skip(s)
    }
    return s
}

/** 行首的 `val` / `var` / `import` 视为声明边界。 */
private fun atDeclStart(s: PState): Boolean =
    peek(s).nlBefore && (at(s, TokenKind.VAL) || at(s, TokenKind.VAR) || at(s, TokenKind.IMPORT))

/** 跳到当前 `}` 之前（不消费它），供块 / 类型体 / match 臂内部恢复使用。 */
internal fun synchronizeToBrace(s0: PState): PState {
    var s = s0
    while (!at(s, TokenKind.EOF) && !at(s, TokenKind.RBRACE)) s = skip(s)
    return s
}

/**
 * 顶层恢复：先消费至少一个 token（避免在同一位置反复 bailout），再跳到下一处声明。
 */
internal fun recoverToDecl(b: ParseBailout): PState =
    synchronizeToDecl(if (at(b.state, TokenKind.EOF)) b.state else skip(b.state))

/** 块级恢复：跳到当前 `}` 之前（不消费它），供块 / 类型体 / match 臂共用。 */
internal fun recoverToBrace(b: ParseBailout): PState = synchronizeToBrace(b.state)
