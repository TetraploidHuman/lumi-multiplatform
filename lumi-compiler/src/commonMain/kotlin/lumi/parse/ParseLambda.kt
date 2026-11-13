package lumi.parse

import lumi.ast.AstExpr
import lumi.ast.AstLambda
import lumi.ast.AstParam
import lumi.diag.Span
import lumi.lex.TokenKind

/**
 * 闭包与参数列表：`funParamList` 的形状、`funBodyLambda` 的收口、
 * 函数定义形 `val f(a) = …`、以及 `{ x in … }` 的试探。
 */

/** `val f(a, b) = …` 左边的参数列表。调用时 [s0] 必须停在 `(`。 */
internal fun funParamList(s0: PState): Pair<List<AstParam>, PState> {
    val (_, s1) = expect(s0, TokenKind.LPAREN, "`(`")
    val (params, afterParams) = commaSeparated(s1, TokenKind.RPAREN, ::funParam)
    val (_, after) = expect(afterParams, TokenKind.RPAREN, "`)`")
    return params to after
}

private fun funParam(s: PState): Pair<AstParam, PState> {
    val pStart = peek(s).span
    val (name, afterName) = expectIdent(s, "参数名")
    val (hint, afterHint) = optional(afterName, TokenKind.COLON) { typeRef(it) }
    val (default, afterDefault) = paramDefault(afterHint)
    return AstParam(
        name.text,
        hint,
        pStart.to(default?.span ?: hint?.span ?: name.span),
        default,
    ) to afterDefault
}

/** 形参默认值：`x: Int = 1` / `f: (Int) -> Int = { x in x }`。 */
private fun paramDefault(s: PState): Pair<AstExpr?, PState> {
    if (!at(s, TokenKind.ASSIGN)) return null to s
    val (value, after) = expr(skip(s))
    return value to after
}

/**
 * 把「名字后参数」右边收成闭包。
 *
 * - `val f(a) = { a + 1 }`：右边是无 `in` 的块，取其体挂上左边参数；
 * - `val f(a) = a + 1`：右边是普通表达式，包成单语句块；
 * - `val f(a) = { x in x }`：右边已是带参闭包，整颗当作返回值包进外层。
 */
internal fun funBodyLambda(
    params: List<AstParam>,
    rhs: AstExpr,
    span: Span,
): AstLambda {
    // 右边无参块（含 `implicitIt` 标记的 `{ … }`）都是函数体，不是「返回短闭包」。
    // `implicitIt` 只对真正的短闭包实参有意义；形式 A 解糖必须剥掉它，否则
    // `val f(x) = { x }` / `val String.toString = { this }` 会多包一层零参闭包。
    if (rhs is AstLambda && rhs.params.isEmpty()) {
        return AstLambda(params, rhs.body, implicitIt = false, span = span)
    }
    return AstLambda(params, singletonBlock(rhs), implicitIt = false, span = span)
}

/**
 * `val 名字(参数…) = 右值` 的函数定义形（模块顶层与块内同形，§4.4）。
 *
 * 调用时 [s0] 停在 `名字` 与 `(` 之间；返回包好函数体的 lambda。
 * [assignHint] / [typeKeywordError] 由调用方给出，两处各自的报错文案因此保持不变。
 */
internal fun funDefinitionBody(
    s0: PState,
    start: Span,
    assignHint: String,
    typeKeywordError: String,
): Pair<AstLambda, PState> {
    val (params, s1) = funParamList(s0)
    if (at(s1, TokenKind.COLON)) {
        fail(
            "参数写在名字后时，类型注解请写在参数上（`val f(a: Int) = …`），不要写在 `)` 后面",
            peek(s1).span,
            s1,
        )
    }
    rejectWhereClause(s1)
    val (_, s2) = expect(s1, TokenKind.ASSIGN, assignHint)
    if (at(s2, TokenKind.TYPE)) fail(typeKeywordError, peek(s2).span, s2)
    val (rhs, s3) = expr(s2)
    return funBodyLambda(params, rhs, start.to(rhs.span)) to s3
}

internal fun rejectWhereClause(s: PState) {
    if (at(s, TokenKind.WHERE)) {
        fail(
            "`where` 方法约束已移除；请把所需行为作为函数参数显式传入",
            peek(s).span,
            s,
        )
    }
}

internal fun lambdaExpr(s0: PState): Pair<AstLambda, PState> {
    val (open, s1) = expect(s0, TokenKind.LBRACE, "`{`")
    val (params, s2) = tryParams(s1)
    val (body, s3) = blockBody(open.span, s2)
    // 没有参数列表的块，可能是零参闭包，也可能是单参短闭包。
    // 元数由 sema 决定：自由 `it`，或期望类型恰好是一元函数。这里只做标记。
    val node = AstLambda(params, body, implicitIt = params.isEmpty(), span = open.span.to(body.span))
    return node to s3
}

/**
 * 试探 `{ 参数列表 in` 是否存在。
 *
 * `{ x }` 既可能是零参块、也可能是「只有一个绑定语句的块」，因此必须前瞻 `in`。
 * 试探期间产生的诊断会被整份丢弃（回退到 [s0]），失败则位置与诊断一起完整回退。
 */
private fun tryParams(s0: PState): Pair<List<AstParam>, PState> {
    if (!at(s0, TokenKind.IDENT)) return emptyList<AstParam>() to s0
    return try {
        val (params, afterParams) = commaSeparated(s0, TokenKind.IN, ::funParam)
        if (!at(afterParams, TokenKind.IN)) return emptyList<AstParam>() to s0
        params to skip(afterParams)
    } catch (b: ParseBailout) {
        emptyList<AstParam>() to s0
    }
}
