package lumi.parse

import lumi.ast.*
import lumi.diag.Span
import lumi.lex.Token
import lumi.lex.TokenKind

/** `val 名字 = type { … }` 的成员解析，以及类型注解。 */

// ==================================================================== type 体

/**
 * 解析 `type { 字段 / 变体 / 方法… }`，名字已由外层 `val 名字 =` 提供。
 * 方法解糖为 `val Type.method = { this: Type, … in … }`，紧跟在 [AstTypeDecl] 之后返回。
 */
internal fun typeDeclBody(
    s0: PState,
    name: String,
    startSpan: Span,
): Pair<List<AstDecl>, PState> {
    val (_, s1) = advance(s0) // type
    val (_, s2) = expect(s1, TokenKind.LBRACE, "`{`（`type` 后面）")
    val (members, s3) = typeMembers(s2, name)
    val (end, afterEnd) = expect(s3, TokenKind.RBRACE, "`}`")
    val span = startSpan.to(end.span)
    val after = checkTypeMembers(members, span, afterEnd)
    val decls = ArrayList<AstDecl>(1 + members.methods.size)
    decls.add(AstTypeDecl(name, members.fields, members.variants, span))
    decls.addAll(members.methods)
    return decls to after
}

/** `type` 体里收集到的成员。 */
private class TypeMembers(
    val fields: List<AstFieldDecl>,
    val variants: List<AstVariantDecl>,
    val methods: List<AstValDecl>,
)

/** 收集 `{ … }` 内的全部成员，单项出错就同步到下一个 `}` 之前。 */
private fun typeMembers(s0: PState, typeName: String): Pair<TypeMembers, PState> {
    val (members, s) = collect(
        s0,
        { at(it, TokenKind.RBRACE) || at(it, TokenKind.EOF) },
        ::recoverToBrace,
    ) { st -> typeMember(st, typeName) }
    val fields = ArrayList<AstFieldDecl>()
    val variants = ArrayList<AstVariantDecl>()
    val methods = ArrayList<AstValDecl>()
    for (member in members) when (member) {
        is TypeMemberField -> fields.add(member.decl)
        is TypeMemberMethod -> methods.add(member.decl)
        is TypeMemberVariant -> variants.add(member.decl)
    }
    return TypeMembers(fields, variants, methods) to s
}

/** `type` 体里的一项：`val` 成员（字段或方法），或裸变体。 */
private sealed interface TypeMember
private class TypeMemberField(val decl: AstFieldDecl) : TypeMember
private class TypeMemberMethod(val decl: AstValDecl) : TypeMember
private class TypeMemberVariant(val decl: AstVariantDecl) : TypeMember

private fun typeMember(s0: PState, typeName: String): Pair<TypeMember, PState> {
    if (at(s0, TokenKind.VAL)) return typeMemberVal(s0, typeName)
    val (variant, next) = variantDecl(s0)
    return TypeMemberVariant(variant) to matchToken(next, TokenKind.COMMA).second
}

/**
 * `type` 块里的 `val`：无 `=` 为字段；有 `=` 或名字后参数列表为方法（解糖成扩展）。
 */
private fun typeMemberVal(s0: PState, typeName: String): Pair<TypeMember, PState> {
    val (valToken, s1) = advance(s0) // val
    val (member, s2) = expectIdent(s1, "字段名或方法名")
    // `val scale(k) = { … }`
    if (at(s2, TokenKind.LPAREN)) return methodMember(member, s2, valToken, typeName)
    val (hint, s3) = optional(s2, TokenKind.COLON) { typeRef(it) }
    if (at(s3, TokenKind.ASSIGN)) return assignedMember(member, hint, s3, valToken, typeName)
    // 字段：`val x` / `val x: Int`
    val field = AstFieldDecl(member.text, hint, valToken.span.to(hint?.span ?: member.span))
    return TypeMemberField(field) to matchToken(s3, TokenKind.COMMA).second
}

/** `val 名字(参数…) = 体`：解糖成扩展方法。 */
private fun methodMember(
    member: Token,
    s0: PState,
    valToken: Token,
    typeName: String,
): Pair<TypeMember, PState> {
    val (params, s1) = funParamList(s0)
    rejectWhereClause(s1)
    if (at(s1, TokenKind.COLON)) {
        fail(
            "方法的类型注解请写在参数上，不要写在 `)` 后面",
            peek(s1).span,
            s1,
        )
    }
    val afterAssign = expectKind(s1, TokenKind.ASSIGN, "`=`（方法必须有函数体）")
    val (rhs, next) = expr(afterAssign)
    val decl = methodDecl(member.text, typeName, member.span, params, rhs, valToken.span)
    return TypeMemberMethod(decl) to matchToken(next, TokenKind.COMMA).second
}

/** `val 名字 = …`：带注解是字段默认值，不带注解是零参方法。 */
private fun assignedMember(
    member: Token,
    hint: AstTypeRef?,
    s0: PState,
    valToken: Token,
    typeName: String,
): Pair<TypeMember, PState> {
    if (hint != null) {
        // 字段默认值：`val x: Int = 0`。没有注解的 `val x = 0` 是方法，不能当默认值。
        val (default, next) = expr(skip(s0))
        val field = AstFieldDecl(member.text, hint, valToken.span.to(default.span), default)
        return TypeMemberField(field) to matchToken(next, TokenKind.COMMA).second
    }
    val afterAssign = expectKind(s0, TokenKind.ASSIGN, "`=`")
    rejectWhereClause(afterAssign)
    val (rhs, next) = expr(afterAssign)
    val decl = methodDecl(member.text, typeName, member.span, emptyList(), rhs, valToken.span)
    return TypeMemberMethod(decl) to matchToken(next, TokenKind.COMMA).second
}

/** `Name` 或 `Name(field, …)`：和类型的一个变体，载荷可带类型注解与默认值。 */
private fun variantDecl(s0: PState): Pair<AstVariantDecl, PState> {
    val start = peek(s0).span
    val (name, afterName) = expectIdent(s0, "变体名")
    if (!at(afterName, TokenKind.LPAREN)) {
        return AstVariantDecl(name.text, emptyList(), start.to(name.span)) to afterName
    }
    val (payload, afterPayload) = commaSeparated(skip(afterName), TokenKind.RPAREN, ::payloadField)
    val (close, after) = expect(afterPayload, TokenKind.RPAREN, "`)`")
    return AstVariantDecl(name.text, payload, start.to(close.span)) to after
}

private fun payloadField(s: PState): Pair<AstFieldDecl, PState> {
    val start = peek(s).span
    val (name, afterName) = expectIdent(s, "载荷名")
    val (hint, afterHint) = optional(afterName, TokenKind.COLON) { typeRef(it) }
    if (!at(afterHint, TokenKind.ASSIGN)) {
        return AstFieldDecl(name.text, hint, start.to(hint?.span ?: name.span)) to afterHint
    }
    if (hint == null) {
        fail("载荷默认值需要显式类型注解，例如 `value: Int = 0`", peek(afterHint).span, afterHint)
    }
    val (default, afterDefault) = expr(skip(afterHint))
    return AstFieldDecl(name.text, hint, start.to(default.span), default) to afterDefault
}

// ==================================================================== 类型注解

internal fun typeRef(s0: PState): Pair<AstTypeRef, PState> {
    val start = peek(s0).span
    if (at(s0, TokenKind.LPAREN)) {
        val (elements, afterElements) = commaSeparated(skip(s0), TokenKind.RPAREN, ::typeRef)
        val (end, after) = expect(afterElements, TokenKind.RPAREN, "`)`")
        if (at(after, TokenKind.ARROW)) {
            val (result, afterResult) = typeRef(skip(after))
            return AstTypeFun(elements, result, start.to(result.span)) to afterResult
        }
        return when (elements.size) {
            // `()` 是 Unit 类型；`(T)` 只是分组。
            0 -> AstTypeName("Unit", emptyList(), start.to(end.span)) to after
            1 -> elements[0] to after
            else -> fail(
                "类型元组已移除：`(A, B)` 只用于函数类型的参数列表，例如 `(A, B) -> C`",
                start,
                after,
            )
        }
    }

    val (name, s1) = expectIdent(s0, "类型名")
    if (at(s1, TokenKind.LBRACKET)) {
        fail(
            "泛型类型实参请写成 `Name<...>`，不再使用 `Name[...]`",
            peek(s1).span,
            s1,
        )
    }
    val (args, endSpan, after) = typeArgs(s1, name.span)
    return typeRefAfter(AstTypeName(name.text, args, start.to(endSpan)), after, start)
}

/** 名字后的可选 `<...>`：返回实参、结尾跨度与新状态。 */
private fun typeArgs(s: PState, noArgsEnd: Span): Triple<List<AstTypeRef>, Span, PState> {
    if (!at(s, TokenKind.LT)) return Triple(emptyList(), noArgsEnd, s)
    val (args, afterArgs) = commaSeparated(skip(s), TokenKind.GT, ::typeRef)
    val (close, after) = expect(afterArgs, TokenKind.GT, "`>`")
    return Triple(args, close.span, after)
}

/** 可选的 `-> 结果`：把节点收成函数类型注解。 */
private fun typeRefAfter(node: AstTypeRef, s: PState, start: Span): Pair<AstTypeRef, PState> {
    if (!at(s, TokenKind.ARROW)) return node to s
    val (result, afterResult) = typeRef(skip(s))
    return AstTypeFun(listOf(node), result, start.to(result.span)) to afterResult
}

/** 字段与变体不能混用：积类型与和类型是两种东西（§4.9）。方法可挂在任一种上。 */
private fun checkTypeMembers(members: TypeMembers, span: Span, s0: PState): PState {
    var s = s0
    if (members.fields.isNotEmpty() && members.variants.isNotEmpty()) {
        s = s.error("同一个 `type` 里不能既写字段又写变体：字段是积类型，变体是和类型", span)
    }
    val fieldNames = members.fields.map { it.name }.toSet()
    val variantNames = members.variants.map { it.name }.toSet()
    for (m in members.methods) {
        if (m.name in fieldNames) {
            s = s.error("`${m.name}` 既是字段又是方法；请换一个名字", m.span)
        }
        if (m.name in variantNames) {
            s = s.error("`${m.name}` 既是变体又是方法；请换一个名字", m.span)
        }
    }
    return s
}
