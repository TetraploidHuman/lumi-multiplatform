package lumi.parse

import lumi.ast.*
import lumi.diag.Span
import lumi.lex.Token
import lumi.lex.TokenKind

/** 模块、import、顶层绑定；`type` 体与类型注解在 [ParseType]。 */

// ==================================================================== 模块

/** 顶层一项：一次 import，或一串绑定（`type` 会解糖成多条声明）。 */
private sealed interface ModuleItem
private class ModuleImport(val decl: AstImport) : ModuleItem
private class ModuleDecls(val decls: List<AstDecl>) : ModuleItem

internal fun module(s0: PState): Pair<AstModule, PState> {
    val start = peek(s0).span
    val checked = if (at(s0, TokenKind.MODULE)) s0 else s0.error("每个 Lumi 文件都必须以 `module 名字` 开头", start)
    val (_, afterModule) = advance(checked)
    val (name, afterName) = qualifiedName(afterModule, "模块名")

    val (items, s) = collect(afterName, { at(it, TokenKind.EOF) }, ::recoverToDecl, ::moduleItem)
    val imports = ArrayList<AstImport>()
    val decls = ArrayList<AstDecl>()
    for (item in items) when (item) {
        is ModuleImport -> imports.add(item.decl)
        is ModuleDecls -> decls.addAll(item.decls)
    }
    return AstModule(name, imports, decls, start.to(peek(s).span)) to s
}

/** 模块顶层的一项；`module` / `type` 只报错（前者唯一，后者必须写成 `val`）。 */
private fun moduleItem(s: PState): Pair<ModuleItem, PState> = when {
    at(s, TokenKind.IMPORT) -> {
        val (decl, next) = importDecl(s)
        ModuleImport(decl) to next
    }
    at(s, TokenKind.MODULE) -> fail("一个文件只能有一个 `module` 声明", peek(s).span, s)
    at(s, TokenKind.TYPE) -> fail(
        "类型声明请写成 `val 名字 = type { … }`（类型定义不可变，只能是 val）",
        peek(s).span,
        s,
    )
    at(s, TokenKind.VAL) || at(s, TokenKind.VAR) -> {
        val (decls, next) = topLevelBindings(s)
        ModuleDecls(decls) to next
    }
    else -> fail("模块顶层只允许 `val` / `import`，实际看到 ${describe(peek(s))}", peek(s).span, s)
}

internal fun qualifiedName(s0: PState, what: String): Pair<String, PState> {
    val (first, s1) = expectIdent(s0, what)
    val parts = ArrayList<String>().also { it.add(first.text) }
    var s = s1
    while (at(s, TokenKind.DOT) && peek(s, 1).kind == TokenKind.IDENT) {
        val (_, afterDot) = advance(s)
        val (name, afterName) = advance(afterDot)
        parts.add(name.text)
        s = afterName
    }
    return parts.joinToString(".") to s
}

internal fun importDecl(s0: PState): Pair<AstImport, PState> {
    val (start, s1) = advance(s0) // import
    val (first, s2) = expectIdent(s1, "模块路径")
    val path = ArrayList<String>().also { it.add(first.text) }
    var s = s2
    var end = first.span
    while (at(s, TokenKind.DOT)) {
        if (peek(s, 1).kind == TokenKind.STAR) {
            val (star, afterStar) = advance(skip(s))
            return AstImport(path, start.span.to(star.span)) to afterStar
        }
        val (name, afterName) = expectIdent(skip(s), "导入路径中的名字")
        path.add(name.text)
        end = name.span
        s = afterName
    }
    fail("`import` 只支持 `import 模块.*` 的写法（§7.2）", start.span.to(end), s)
}

// ==================================================================== 声明

/**
 * 模块顶层 `val`（§4.1：`var` 仅块内；顶层仅 `val`）。
 * 右边若是 `type { … }` 则解析为类型声明；`type` 块内方法解糖为紧随其后的扩展。
 */
internal fun topLevelBindings(s0: PState): Pair<List<AstDecl>, PState> {
    val (start, s1) = advance(s0) // val | var
    if (start.kind == TokenKind.VAR) {
        fail("`var` 只能写在块内；模块顶层请用 `val`（§4.1）", start.span, s1)
    }
    val (name, s2) = expectIdent(s1, "绑定名")
    // `val Point.magnitude = { … }` / `val String.greet(name) = …`：扩展函数。
    if (at(s2, TokenKind.DOT)) {
        val (decl, next) = extensionBinding(start, name, skip(s2))
        return listOf(decl) to next
    }
    // `val add(a, b) = { … }`。
    if (at(s2, TokenKind.LPAREN)) return functionBinding(start, name, s2)
    return valueBinding(start, name, s2)
}

/** `val 名字(参数…) = 右值`：右边收成带参闭包。 */
private fun functionBinding(start: Token, name: Token, s0: PState): Pair<List<AstDecl>, PState> {
    val (lambda, next) = funDefinitionBody(
        s0,
        start.span,
        "`=`（模块顶层绑定必须有初始值）",
        "类型声明写成 `val ${name.text} = type { … }`，不能带参数列表",
    )
    return listOf(AstValDecl(name.text, null, lambda, lambda.span)) to next
}

/** 普通顶层绑定；右边是 `type { … }` 时解糖成类型声明。 */
private fun valueBinding(start: Token, name: Token, s0: PState): Pair<List<AstDecl>, PState> {
    val (hint, s1) = optional(s0, TokenKind.COLON) { typeRef(it) }
    val (_, s2) = expect(s1, TokenKind.ASSIGN, "`=`（模块顶层绑定必须有初始值）")
    // `val Point = type { … }`
    if (at(s2, TokenKind.TYPE)) {
        if (hint != null) {
            fail("类型声明不能写类型注解；写成 `val ${name.text} = type { … }`", name.span, s2)
        }
        return typeDeclBody(s2, name.text, start.span)
    }
    val (value, s3) = expr(s2)
    return listOf(AstValDecl(name.text, hint, value, start.span.to(value.span))) to s3
}

/**
 * `val Recv.method = rhs` / `val Recv.method(a, b) = rhs`。
 * 解糖成 `val method = { this: Recv, a, b in … }`，并记下 [AstValDecl.receiverType]。
 */
internal fun extensionBinding(
    start: Token,
    receiver: Token,
    s0: PState,
): Pair<AstDecl, PState> {
    val (method, s1) = expectIdent(s0, "扩展方法名")
    val (params, s2) = if (at(s1, TokenKind.LPAREN)) {
        funParamList(s1)
    } else {
        emptyList<AstParam>() to s1
    }
    if (at(s2, TokenKind.COLON)) {
        fail(
            "扩展函数的类型注解请写在参数上，不要写在方法名后面",
            peek(s2).span,
            s2,
        )
    }
    rejectWhereClause(s2)
    val (_, s3) = expect(s2, TokenKind.ASSIGN, "`=`（扩展函数必须有初始值）")
    if (at(s3, TokenKind.TYPE)) {
        fail("扩展函数不能写成 `type`；类型声明是 `val ${receiver.text} = type { … }`", method.span, s3)
    }
    val (rhs, s4) = expr(s3)
    return methodDecl(method.text, receiver.text, receiver.span, params, rhs, start.span) to s4
}

/**
 * 方法解糖：`val 名字 = { this: 接收者类型, params in rhs }`，并记下 receiverType。
 * 扩展函数与 `type` 块内方法共用这一形状。
 */
internal fun methodDecl(
    name: String,
    receiverType: String,
    receiverSpan: Span,
    params: List<AstParam>,
    rhs: AstExpr,
    startSpan: Span,
): AstValDecl {
    val span = startSpan.to(rhs.span)
    val thisParam = AstParam("this", AstTypeName(receiverType, emptyList(), receiverSpan), receiverSpan)
    val lambda = funBodyLambda(listOf(thisParam) + params, rhs, span)
    return AstValDecl(name, null, lambda, span, receiverType = receiverType)
}
