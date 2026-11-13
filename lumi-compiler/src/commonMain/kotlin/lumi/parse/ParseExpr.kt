package lumi.parse

import lumi.ast.*
import lumi.lex.StringExpr
import lumi.lex.StringText
import lumi.lex.Token
import lumi.lex.TokenKind

/**
 * 表达式：优先级、范围、后缀链、原子与运算符分派。
 *
 * 运算符的优先级用**数据**表达（每层一张操作符表 + 一份循环），层与层的关系由函数名
 * 直接给出；后缀链（字段 / 调用 / 尾随闭包 / 中缀 `match`）合成一个循环。
 * 闭包与参数列表在 `ParseLambda.kt`。
 */
// ==================================================================== 表达式

fun expr(s: PState): Pair<AstExpr, PState> = altExpr(s)

// ---------------------------------------------------------------- 表达式优先级
//
// 从松到紧读下来就是文法：
//
//     alt  →  or  →  and  →  not  →  比较  →  范围  →  + -  →  * / %  →  -（负号）  →  后缀  →  原子
//
// 全部二元运算符都必须与左操作数同一行（LumiDESIGN §9）：
// 否则 `val a = b` 换行后的 `-c` / `and …` / `alt …` 会被误读成续写。

/** 一层左结合二元表达式。[next] 是更紧一层的解析函数。 */
private fun binaryLevel(
    s0: PState,
    ops: Map<TokenKind, AstBinaryOp>,
    next: (PState) -> Pair<AstExpr, PState>,
): Pair<AstExpr, PState> {
    val (first, s1) = next(s0)
    var left = first
    var s = s1
    while (true) {
        val t = peek(s)
        val kind = ops[t.kind] ?: break
        if (t.nlBefore) break
        val (right, afterRight) = next(skip(s))
        left = AstBinary(kind, left, right, left.span.to(right.span))
        s = afterRight
    }
    return left to s
}

/** 可重复的前缀运算符（`not not x`、`- - x`）。 */
private fun prefix(
    s0: PState,
    op: TokenKind,
    kind: AstUnaryOp,
    next: (PState) -> Pair<AstExpr, PState>,
): Pair<AstExpr, PState> {
    if (!at(s0, op)) return next(s0)
    if (kind == AstUnaryOp.NEG) foldMinInt(s0)?.let { return it }
    val start = peek(s0).span
    val (operand, s1) = prefix(skip(s0), op, kind, next)
    return AstUnary(kind, operand, start.to(operand.span)) to s1
}

/**
 * `-9223372036854775808`（可加一层括号）折成 `Int` 最小值。
 * 正数本身放不进 64 位，不能先解析再取负。
 */
private fun foldMinInt(s0: PState): Pair<AstExpr, PState>? {
    val start = peek(s0).span
    val s = skip(s0)
    val wrapped = at(s, TokenKind.LPAREN)
    val number = if (wrapped) peek(s, 1) else peek(s)
    if (number.kind != TokenKind.INT || !number.minNegand) return null
    if (wrapped && peek(s, 2).kind != TokenKind.RPAREN) return null
    val end = if (wrapped) peek(s, 2).span else number.span
    var after = s
    repeat(if (wrapped) 3 else 1) { after = skip(after) }
    return AstIntLit(Long.MIN_VALUE, start.to(end)) to after
}

private val ALT_OPS = mapOf(TokenKind.ALT to AstBinaryOp.ALT)
private val OR_OPS = mapOf(TokenKind.OR to AstBinaryOp.OR)
private val AND_OPS = mapOf(TokenKind.AND to AstBinaryOp.AND)
private val COMPARISON_OPS = mapOf(
    TokenKind.EQ to AstBinaryOp.EQ,
    TokenKind.NE to AstBinaryOp.NE,
    TokenKind.LT to AstBinaryOp.LT,
    TokenKind.LE to AstBinaryOp.LE,
    TokenKind.GT to AstBinaryOp.GT,
    TokenKind.GE to AstBinaryOp.GE,
)
private val ADDITIVE_OPS = mapOf(TokenKind.PLUS to AstBinaryOp.ADD, TokenKind.MINUS to AstBinaryOp.SUB)
private val MULTIPLICATIVE_OPS = mapOf(
    TokenKind.STAR to AstBinaryOp.MUL,
    TokenKind.SLASH to AstBinaryOp.DIV,
    TokenKind.PERCENT to AstBinaryOp.MOD,
)

private fun altExpr(s: PState): Pair<AstExpr, PState> = binaryLevel(s, ALT_OPS, ::orExpr)

private fun orExpr(s: PState): Pair<AstExpr, PState> = binaryLevel(s, OR_OPS, ::andExpr)

private fun andExpr(s: PState): Pair<AstExpr, PState> = binaryLevel(s, AND_OPS, ::notExpr)

private fun notExpr(s: PState): Pair<AstExpr, PState> = prefix(s, TokenKind.NOT, AstUnaryOp.NOT, ::comparison)

private fun comparison(s: PState): Pair<AstExpr, PState> = binaryLevel(s, COMPARISON_OPS, ::range)

private fun additive(s: PState): Pair<AstExpr, PState> = binaryLevel(s, ADDITIVE_OPS, ::multiplicative)

private fun multiplicative(s: PState): Pair<AstExpr, PState> = binaryLevel(s, MULTIPLICATIVE_OPS, ::unary)

private fun unary(s: PState): Pair<AstExpr, PState> = prefix(s, TokenKind.MINUS, AstUnaryOp.NEG, ::postfix)

/** `a .. b`、`a ..< b`，可跟 `step` 后缀。非结合，所以不走 [binaryLevel]。 */
private fun range(s0: PState): Pair<AstExpr, PState> {
    val (startExpr, afterStart) = additive(s0)
    val opTok = peek(afterStart)
    if (opTok.kind != TokenKind.DOTDOT && opTok.kind != TokenKind.DOTDOTLT) return startExpr to afterStart
    // 与 `+` / `and` 一样：运算符必须与左操作数同一行（§9）。
    if (opTok.nlBefore) return startExpr to afterStart

    val (rangeTok, afterOp) = advance(afterStart)
    val inclusive = rangeTok.kind == TokenKind.DOTDOT
    val (end, s1) = additive(afterOp)
    var span = startExpr.span.to(end.span)
    var s = s1
    var step: AstExpr? = null
    // `step` 也必须与范围同一行，否则下一行的 `step` 语句会被吞掉。
    if (atIdent(s, "step") && !peek(s).nlBefore) {
        val (stepExpr, afterStep) = additive(skip(s))
        step = stepExpr
        span = span.to(stepExpr.span)
        s = afterStep
    }
    return AstRange(startExpr, end, inclusive, step, span) to s
}

// ---------------------------------------------------------------- 后缀

/** 后缀链：字段 / 调用 / 尾随闭包 / 中缀 `match`，可任意串联。 */
private fun postfix(s0: PState): Pair<AstExpr, PState> {
    val (first, s1) = primary(s0)
    var e = first
    var s = s1
    while (true) {
        val t = peek(s)
        val stepped: Pair<AstExpr, PState> = when {
            // 字段访问 / 方法调用。`.` 允许另起一行，链式调用因此可以竖着写。
            t.kind == TokenKind.DOT -> fieldAccess(e, s)
            // 调用括号也必须与调用者同一行：否则
            //     val y = f
            //     (1 + 2)
            // 会被当成 `f(1 + 2)`，而不是两条语句。
            t.kind == TokenKind.LPAREN && !t.nlBefore -> callArgs(e, s)
            t.kind == TokenKind.LBRACE && s.trailingClosure && !t.nlBefore -> trailingClosure(e, s)
            // 中缀 match 必须和主体同行；另起一行的 match 是无主体形式。
            t.kind == TokenKind.MATCH && !t.nlBefore -> matchExpr(e, e.span, skip(s))
            else -> return e to s
        }
        e = stepped.first
        s = stepped.second
    }
}

/** `.名字`，后接 `(` 时再收成方法调用。`.` 允许另起一行。 */
private fun fieldAccess(receiver: AstExpr, s: PState): Pair<AstExpr, PState> {
    val (_, afterDot) = advance(s)
    val (name, afterName) = expectIdent(afterDot, "字段名或方法名")
    val access = AstFieldAccess(receiver, name.text, receiver.span.to(name.span))
    if (at(afterName, TokenKind.LPAREN)) return callArgs(access, afterName)
    return access to afterName
}

/**
 * 尾随闭包：语法糖，等价于把闭包写成最后一个实参。
 * 必须与调用**同一行**——否则
 *     val f = call()
 *     { … }
 * 里的块会被误当成参数，而它其实是下一条语句（一个零参闭包）。
 */
private fun trailingClosure(callee: AstExpr, s: PState): Pair<AstExpr, PState> {
    val (lambda, afterLambda) = lambdaExpr(s)
    val arg = AstArg(null, lambda, lambda.span, trailing = true)
    val call = if (callee is AstCall) {
        AstCall(callee.callee, callee.args + arg, callee.span.to(lambda.span))
    } else {
        AstCall(callee, listOf(arg), callee.span.to(lambda.span))
    }
    return call to afterLambda
}

private fun callArgs(callee: AstExpr, s0: PState): Pair<AstExpr, PState> {
    val (_, s1) = expect(s0, TokenKind.LPAREN, "`(`")
    val (args, afterArgs) = commaSeparated(s1, TokenKind.RPAREN, ::callArg)
    val (end, after) = expect(afterArgs, TokenKind.RPAREN, "`)`")
    return AstCall(callee, args, callee.span.to(end.span)) to after
}

private fun callArg(s: PState): Pair<AstArg, PState> {
    val start = peek(s).span
    if (at(s, TokenKind.IDENT) && peek(s, 1).kind == TokenKind.ASSIGN) {
        val (name, afterName) = advance(s)
        val (value, afterValue) = expr(skip(afterName))
        return AstArg(name.text, value, start.to(value.span)) to afterValue
    }
    val (value, afterValue) = expr(s)
    return AstArg(null, value, value.span) to afterValue
}

// ---------------------------------------------------------------- 原子

private fun primary(s0: PState): Pair<AstExpr, PState> {
    val t = peek(s0)
    rejectBareMin(t, s0)
    literalExpr(t)?.let { return it to skip(s0) }
    return when (t.kind) {
        TokenKind.STRING -> stringLit(t, skip(s0))
        TokenKind.IDENT -> AstNameRef(t.text, t.span) to skip(s0)
        TokenKind.THIS -> AstNameRef("this", t.span) to skip(s0)
        TokenKind.LPAREN -> parenExpr(s0)
        TokenKind.LBRACE -> lambdaExpr(s0)
        TokenKind.IF -> ifExpr(s0)
        TokenKind.FOR -> forExpr(s0)
        TokenKind.MATCH -> matchExpr(null, t.span, skip(s0))
        TokenKind.RETURN -> returnExpr(t, s0)
        TokenKind.BREAK -> AstBreak(t.span) to skip(s0)
        TokenKind.CONTINUE -> AstContinue(t.span) to skip(s0)
        // `_` 只在模式里合法（`match` 臂、`val (a, _)` 左边）。
        TokenKind.UNDERSCORE -> fail(
            "`_` 只能出现在模式里（`match` 臂、`val (a, _)` 这类左边），不能当表达式或形参名",
            t.span,
            s0,
        )
        else -> fail("期望表达式，实际看到 ${describe(t)}", t.span, s0)
    }
}

/** `return` 与可选的返回值；裸 `return` 不把下一行语句当成返回值。 */
private fun returnExpr(t: Token, s0: PState): Pair<AstExpr, PState> {
    val afterReturn = skip(s0)
    if (!atExprStart(afterReturn)) return AstReturn(null, t.span) to afterReturn
    val (value, after) = expr(afterReturn)
    return AstReturn(value, t.span.to(value.span)) to after
}

/** `return` 后面是否还跟着一个表达式（而不是块 / 分支 / 语句的结尾）。 */
private fun atExprStart(s: PState): Boolean {
    val t = peek(s)
    return when (t.kind) {
        TokenKind.RBRACE, TokenKind.RPAREN, TokenKind.RBRACKET, TokenKind.COMMA,
        TokenKind.EOF, TokenKind.DO, TokenKind.ELSE,
        -> false
        // 换行即语句边界：裸 `return` 不能吃掉下一行的语句。
        else -> !t.nlBefore
    }
}

internal fun stringLit(t: Token, s0: PState): Pair<AstExpr, PState> {
    val parts = ArrayList<AstStringPart>()
    var s = s0
    for (part in t.stringParts) {
        when (part) {
            is StringText -> parts.add(AstStringText(part.text))
            is StringExpr -> {
                // 插值：独立词法 + 独立语法分析；扫描区间带绝对偏移，报错位置仍然准确。
                val (hole, next) = parseExpressionIn(t.span.source, part.span, s.diags)
                s = s.copy(diags = next)
                hole?.let { parts.add(AstStringHole(it)) }
            }
        }
    }
    return AstStringLit(parts, t.span) to s
}

private fun parenExpr(s0: PState): Pair<AstExpr, PState> {
    val (open, s1) = expect(s0, TokenKind.LPAREN, "`(`")
    val start = open.span
    if (at(s1, TokenKind.RPAREN)) {
        // `()` 是 Unit 字面量。
        val (close, after) = advance(s1)
        return AstUnit(start.to(close.span)) to after
    }

    val (first, s2) = expr(s1)
    if (at(s2, TokenKind.COMMA)) {
        fail(
            "元组已移除：`(a, b)` 不再支持；多值请定义积类型 `val Pair = type { val a: …; val b: … }` 并按字段名构造",
            peek(s2).span,
            s2,
        )
    }
    val (_, after) = expect(s2, TokenKind.RPAREN, "`)`")
    return first to after
}
