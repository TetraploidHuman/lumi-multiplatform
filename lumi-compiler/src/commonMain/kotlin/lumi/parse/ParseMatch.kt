package lumi.parse

import lumi.ast.*
import lumi.diag.Span
import lumi.lex.Token
import lumi.lex.TokenKind

/** if / for / match / 模式 / do 主体。 */

// ------------------------------------------------------------------ if / for

internal fun ifExpr(s0: PState): Pair<AstIf, PState> {
    val (start, s1) = advance(s0) // if
    val (cond, s2) = expr(s1)
    val (thenBlock, s3) = doBody(s2)

    var elseIf: AstIf? = null
    var elseBlock: AstBlock? = null
    var s = s3
    if (at(s, TokenKind.ELSE)) {
        val afterElse = skip(s)
        if (at(afterElse, TokenKind.IF)) {
            val (nested, next) = ifExpr(afterElse)
            elseIf = nested
            s = next
        } else {
            val (blockNode, next) = body(afterElse)
            elseBlock = blockNode
            s = next
        }
    }
    val end = elseIf?.span ?: elseBlock?.span ?: thenBlock.span
    return AstIf(cond, thenBlock, elseIf, elseBlock, start.span.to(end)) to s
}

internal fun forExpr(s0: PState): Pair<AstExpr, PState> {
    val (start, s1) = advance(s0) // for
    // `for x in xs do …` 与 `for 条件 do …` 靠前瞻 `IDENT in` 区分。
    if (at(s1, TokenKind.IDENT) && peek(s1, 1).kind == TokenKind.IN) {
        val (variable, s2) = advance(s1)
        val (iterable, s3) = expr(skip(s2))
        val (body, s4) = doBody(s3)
        return AstForIn(variable.text, iterable, body, start.span.to(body.span)) to s4
    }
    val (cond, s2) = expr(s1)
    val (body, s3) = doBody(s2)
    return AstForCond(cond, body, start.span.to(body.span)) to s3
}

// ------------------------------------------------------------------ match

/** 解析 `match { 臂… }`；开头的 `match` 已被消费。[subject] 为 null 表示无主体形式。 */
internal fun matchExpr(subject: AstExpr?, startSpan: Span, s0: PState): Pair<AstExpr, PState> {
    if (subject == null && !at(s0, TokenKind.LBRACE)) {
        // 常见误写是 `match x { … }`；直接报「期望 `{`」看不出该怎么改。
        fail(
            "`match` 后面直接跟 `{`；带主体写成 `值 match { … }`（`match` 是中缀，且与主体同一行）",
            peek(s0).span,
            s0,
        )
    }
    val (_, s1) = expect(s0, TokenKind.LBRACE, "`{`")
    val (arms, s) = collect(
        s1,
        { at(it, TokenKind.RBRACE) || at(it, TokenKind.EOF) },
        ::recoverToBrace,
    ) { st ->
        val (arm, afterArm) = matchArm(subject, st)
        arm to matchToken(afterArm, TokenKind.COMMA).second
    }
    val (end, after) = expect(s, TokenKind.RBRACE, "`}`")
    return AstMatch(subject, arms, startSpan.to(end.span)) to after
}

/** 一个 `match` 臂：无主体形式是条件臂（`_` 表示默认），有主体形式是模式臂。 */
private fun matchArm(subject: AstExpr?, s: PState): Pair<AstArm, PState> {
    val start = peek(s).span
    return if (subject == null) {
        if (at(s, TokenKind.UNDERSCORE)) {
            val (body, after) = doBody(skip(s))
            AstConditionArm(null, body, start.to(body.span)) to after
        } else {
            val (cond, afterCond) = expr(s)
            val (body, after) = doBody(afterCond)
            AstConditionArm(cond, body, start.to(body.span)) to after
        }
    } else {
        val (pattern, afterPattern) = pattern(s)
        val (body, after) = doBody(afterPattern)
        AstPatternArm(pattern, body, start.to(body.span)) to after
    }
}

/**
 * `do` 后面的主体：`match` 臂、`if`、`for` 共用。
 * `else` 直接跟主体，不再写 `do`（见 [body]）。
 */
internal fun doBody(s0: PState): Pair<AstBlock, PState> {
    val afterDo = expectKind(s0, TokenKind.DO, "`do`")
    return body(afterDo)
}

/**
 * 写 `{` 时是块，否则是单条语句（支持单行无括号）。
 *
 * 单条语句也要走 [stmt] 而不是只走表达式：`for i in xs do n = n + i` 与
 * `if c do val x = 1 else …` 都是合法的单语句体，只解析表达式会把 `=`
 * 当成「多余内容」而报错。
 */
internal fun body(s0: PState): Pair<AstBlock, PState> {
    if (at(s0, TokenKind.LBRACE)) return block(s0)
    val (statement, after) = stmt(s0)
    return AstBlock(listOf(statement), statement.span) to after
}

/** 裸的 `9223372036854775808` 不是合法字面量；只有前面有 `-` 才行。 */
internal fun rejectBareMin(t: Token, s: PState) {
    if (t.kind == TokenKind.INT && t.minNegand) {
        fail("整数字面量超出 64 位有符号范围：`${t.text}`", t.span, s)
    }
}

// ------------------------------------------------------------------ 模式

internal fun pattern(s0: PState): Pair<AstPattern, PState> {
    val t = peek(s0)
    val start = t.span
    rejectBareMin(t, s0)
    literalExpr(t)?.let { return AstPatLiteral(it, start) to skip(s0) }
    return when (t.kind) {
        TokenKind.UNDERSCORE -> AstPatWild(start) to skip(s0)
        TokenKind.STRING -> {
            val (literal, after) = stringLit(t, skip(s0))
            AstPatLiteral(literal, start) to after
        }
        TokenKind.MINUS -> negativePattern(t, s0)
        TokenKind.LPAREN -> parenPattern(s0)
        TokenKind.IDENT -> ctorOrBindPattern(t, s0)
        else -> fail("期望模式，实际看到 ${describe(t)}", start, s0)
    }
}

/** `-数字` 模式；最小值字面量在这里单独折起来。 */
private fun negativePattern(minus: Token, s0: PState): Pair<AstPattern, PState> {
    val number = peek(s0, 1)
    val after = skip(skip(s0))
    val span = minus.span.to(number.span)
    val literal = when (number.kind) {
        TokenKind.INT -> if (number.minNegand) {
            AstIntLit(Long.MIN_VALUE, span)
        } else {
            AstIntLit(-number.intValue, span)
        }
        TokenKind.FLOAT -> AstFloatLit(-number.floatValue, span)
        else -> fail("`-` 模式后面必须是数字字面量", number.span, after)
    }
    return AstPatLiteral(literal, span) to after
}

/** `(p)` 只是分组；元组模式已移除。 */
private fun parenPattern(s0: PState): Pair<AstPattern, PState> {
    val (_, s1) = expect(s0, TokenKind.LPAREN, "`(`")
    if (at(s1, TokenKind.RPAREN)) fail("模式 `()` 不再支持", peek(s1).span, s1)
    val (inner, s2) = pattern(s1)
    if (at(s2, TokenKind.COMMA)) {
        fail(
            "元组模式已移除：`(a, b)` 不再支持；请拆成多个绑定，或定义积类型后按字段访问",
            peek(s2).span,
            s2,
        )
    }
    val (_, after) = expect(s2, TokenKind.RPAREN, "`)`")
    return inner to after
}

/**
 * 裸名字或 `Name(args)` 变体模式。
 * 无实参的裸名字既可能是变体也可能是绑定；sema 层按作用域判定，这里先记为绑定。
 */
private fun ctorOrBindPattern(name: Token, s0: PState): Pair<AstPattern, PState> {
    val start = name.span
    val opened = skip(s0)
    if (!at(opened, TokenKind.LPAREN)) return AstPatBind(name.text, start) to opened
    val (args, afterArgs) = commaSeparated(skip(opened), TokenKind.RPAREN, ::pattern)
    val (close, after) = expect(afterArgs, TokenKind.RPAREN, "`)`")
    val span = start.to(close.span)
    val node = if (args.isEmpty()) AstPatBind(name.text, span) else AstPatCtor(name.text, args, span)
    return node to after
}
