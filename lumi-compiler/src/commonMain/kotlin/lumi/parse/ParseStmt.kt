package lumi.parse

import lumi.ast.*
import lumi.diag.Span
import lumi.lex.TokenKind

/** 块与语句（含绑定 / 赋值）。 */

// ==================================================================== 语句与块

internal fun block(s0: PState): Pair<AstBlock, PState> {
    val (open, s1) = expect(s0, TokenKind.LBRACE, "`{`")
    return blockBody(open.span, s1)
}

internal fun blockBody(openBrace: Span, s0: PState): Pair<AstBlock, PState> {
    val (stmts, s) = collect(
        s0,
        { at(it, TokenKind.RBRACE) || at(it, TokenKind.EOF) },
        ::recoverToBrace,
        ::stmt,
    )
    val (end, after) = expect(s, TokenKind.RBRACE, "`}`")
    return AstBlock(stmts, openBrace.to(end.span)) to after
}

/** 把单个表达式包成一个块（`match` 臂的单表达式体）。 */
internal fun singletonBlock(e: AstExpr): AstBlock = AstBlock(listOf(AstExprStmt(e, e.span)), e.span)

internal fun stmt(s0: PState): Pair<AstStmt, PState> {
    val start = peek(s0).span
    if (at(s0, TokenKind.VAL) || at(s0, TokenKind.VAR)) return bindingStmt(s0, start)
    val (target, s1) = expr(s0)
    if (!at(s1, TokenKind.ASSIGN)) return AstExprStmt(target, target.span) to s1
    return assignStmt(target, s1, start)
}

/** `val` / `var` 语句：函数定义形、普通绑定。 */
private fun bindingStmt(s0: PState, start: Span): Pair<AstStmt, PState> {
    val (keyword, s1) = advance(s0) // val | var
    val mutable = keyword.kind == TokenKind.VAR
    // 扩展函数只能写在模块顶层。
    if (at(s1, TokenKind.IDENT) && peek(s1, 1).kind == TokenKind.DOT) {
        fail("扩展函数只能写在模块顶层：`val 类型.名字 = { … }`", peek(s1).span, s1)
    }
    // `val add(a, b) = { … }`（与顶层同形；`val (x, y) = p` 仍走下面的拆解）
    if (at(s1, TokenKind.IDENT) && peek(s1, 1).kind == TokenKind.LPAREN) {
        val (name, s2) = advance(s1)
        val (lambda, next) = funDefinitionBody(
            s2,
            start,
            "`=`（`val` / `var` 声明必须有初始值）",
            "类型声明只能写在模块顶层：`val 名字 = type { … }`",
        )
        val node = AstBindStmt(mutable, AstPatBind(name.text, name.span), null, lambda, start.to(lambda.span))
        return node to next
    }
    val (pattern, s2) = bindingPattern(s1)
    val (hint, s3) = optional(s2, TokenKind.COLON) { typeRef(it) }
    val (_, s4) = expect(s3, TokenKind.ASSIGN, "`=`（`val` / `var` 声明必须有初始值）")
    if (at(s4, TokenKind.TYPE)) fail(typeInBlockMessage(mutable), peek(s4).span, s4)
    val (value, s5) = expr(s4)
    return AstBindStmt(mutable, pattern, hint, value, start.to(value.span)) to s5
}

/** 块内把 `type` 写在绑定右边时的报错文案（`var` 与 `val` 各一句）。 */
private fun typeInBlockMessage(mutable: Boolean): String =
    if (mutable) {
        "类型定义不可变，必须用 `val`，不能写 `var`；且类型声明只能在模块顶层"
    } else {
        "类型声明只能写在模块顶层：`val 名字 = type { … }`"
    }

/** `target = value`：只有 `var` 名字或字段可以当左值。 */
private fun assignStmt(target: AstExpr, s0: PState, start: Span): Pair<AstStmt, PState> {
    val afterAssign = skip(s0)
    if (target !is AstNameRef && target !is AstFieldAccess) {
        fail("只有 `var` 名字或字段可以出现在 `=` 左边", target.span, afterAssign)
    }
    val (value, next) = expr(afterAssign)
    return AstAssignStmt(target, value, start.to(value.span)) to next
}

/** `val` / `var` 左边的形状：单名或 `_`（丢弃）。 */
internal fun bindingPattern(s0: PState): Pair<AstPattern, PState> {
    val start = peek(s0).span
    // `val _ = 副作用()`：只求值不绑定。
    if (at(s0, TokenKind.UNDERSCORE)) return AstPatWild(start) to skip(s0)
    if (at(s0, TokenKind.LPAREN)) {
        fail(
            "解构绑定已移除：`val (…) = …` 不再支持；请写 `val 名字 = …`，多值时定义积类型并按字段访问",
            start,
            s0,
        )
    }
    val (name, s1) = expectIdent(s0, "绑定名")
    return AstPatBind(name.text, name.span) to s1
}
