package lumi.sema

import lumi.ast.*
import lumi.core.*
import lumi.diag.Span

/** 依次对 [items] 应用 [step]（[step] 就地推进 [s]），收集结果。 */
internal fun <T, A> mapSema(
    s: Sema,
    items: List<T>,
    step: (Sema, T) -> A,
): List<A> = items.map { step(s, it) }

/** 依次检查一组表达式。 */
internal fun checkExprs(s: Sema, exprs: List<AstExpr>, env: Scope): List<CoreExpr> =
    mapSema(s, exprs) { cur, e -> checkExpr(cur, e, env) }

/**
 * 检查调用实参。[expectedParams] 与实参一一对应时，把期望类型传给闭包，
 * 让裸 `{ true }` 在单参位置定成 `(a) -> Bool` 而不是 `() -> Bool`。
 */
internal fun checkArgExprs(
    s: Sema,
    args: List<AstArg>,
    env: Scope,
    expectedParams: List<Type>? = null,
): List<CoreExpr> {
    if (expectedParams == null || expectedParams.size != args.size) {
        return checkExprs(s, args.map { it.value }, env)
    }
    return mapSema(s, args.indices.toList()) { cur, i ->
        checkExprExpected(cur, args[i].value, env, expectedParams[i])
    }
}

/**
 * 合并若干分支的类型，并把每个分支联合到结果上。
 *
 * Nothing 是底：没有期望类型时，全是 Nothing 则为 Nothing，只有一侧不是则取那一侧，
 * 否则新开一个类型变量。`if` 与 `match`（含无主体形式）共用，避免留下自由变量。
 */
internal fun joinBranches(
    s: Sema,
    branches: List<Pair<Type, Span?>>,
    expected: Type?,
    what: String,
): Type {
    val pruned = branches.map { prune(s.ty.sub, it.first) }
    val result = when {
        expected != null -> expected
        pruned.isNotEmpty() && pruned.all { it === TypeNever } -> TypeNever
        else -> {
            // 恰好一侧不是 Nothing：取那一侧；否则新开变量再联合。
            val concrete = pruned.filter { it !== TypeNever }
            val sole = concrete.singleOrNull()?.takeIf { concrete.size < pruned.size }
            sole ?: s.freshVar()
        }
    }
    for ((branchType, span) in branches) requireUnify(s, result, branchType, span, what)
    return prune(s.ty.sub, result)
}

/** 带期望类型检查表达式。闭包、`if` / `match` 分支和 `listOf` 会把期望传下去。 */
internal fun checkExprExpected(s: Sema, e: AstExpr, env: Scope, expected: Type): CoreExpr {
    val exp = prune(s.ty.sub, expected)
    return when (e) {
        is AstLambda -> checkLambda(s, e, env, exp)
        is AstIf -> checkIf(s, e, env, exp)
        is AstMatch -> checkMatch(s, e, env, exp)
        is AstCall -> {
            val callee = e.callee
            val elem = (exp as? TypeList)?.element
            if (elem != null && callee is AstNameRef && callee.name == "listOf" &&
                env.lookup("listOf", s) is BuiltinSymbol
            ) {
                checkListOf(s, e, env, elem)
            } else {
                checkExpr(s, e, env)
            }
        }
        else -> checkExpr(s, e, env)
    }
}

/** 无插值的字符串字面量文本；含插值则 null。 */
internal fun plainStringText(parts: List<AstStringPart>): String? {
    if (parts.any { it is AstStringHole }) return null
    return parts.filterIsInstance<AstStringText>().joinToString("") { it.text }
}

/**
 * 给 ADT 变体造一套新鲜类型实参，并实例化各载荷类型。
 * 构造与变体模式共用。
 */
internal class FreshenedVariant(
    val resultType: TypeAdt,
    val typeArgs: List<Type>,
    val fieldTypes: List<Type>,
)

internal fun freshenVariant(s: Sema, decl: TypeDecl, variant: VariantInfo): FreshenedVariant {
    val typeArgs = freshVars(s, decl.params.size)
    val fieldTypes = mapSema(s, variant.fields) { cur, f ->
        substituteParams(cur, f.type, decl.params, typeArgs)
    }
    return FreshenedVariant(TypeAdt(decl.key, decl.name, typeArgs), typeArgs, fieldTypes)
}

/** 已知函数类型的调用：逐参联合后产出 [CoreCall]。 */
internal fun callTyped(
    s: Sema,
    callee: CoreExpr,
    fnType: TypeFun,
    args: List<CoreExpr>,
    span: Span,
    what: String,
): CoreExpr {
    if (fnType.params.size != args.size) {
        s.error("$what 需要 ${fnType.params.size} 个参数，这里给了 ${args.size} 个", span)
        return unitExpr(span)
    }
    for (i in args.indices) requireUnify(s, fnType.params[i], args[i].type, span, "$what 的第 ${i + 1} 个参数")
    return CoreCall(callee, args, fnType.result, span)
}

/**
 * 把 [type] 收成已知形状：已是则取出；是变量则发明目标并 unify；否则报错后发明继续。
 * [matched] 成功时交出「调用方要用的那一块类型」（如 List 的元素、Option 的载荷）。
 */
private fun <A> expectShape(
    s: Sema,
    type: Type,
    span: Span?,
    what: String,
    matched: (Type) -> A?,
    invent: (Sema) -> A,
    targetOf: (A) -> Type,
): A {
    val t = prune(s.ty.sub, type)
    matched(t)?.let { return it }
    if (t is TypeVar) {
        val piece = invent(s)
        requireUnify(s, t, targetOf(piece), span, what)
        return piece
    }
    s.error(what, span)
    return invent(s)
}

/** 把类型收成 `List` 的元素类型；未知则发明，不对则报错后继续。 */
internal fun expectListElement(s: Sema, type: Type, span: Span?, what: String): Type =
    expectShape(
        s, type, span, what,
        matched = { t -> (t as? TypeList)?.element },
        invent = { it.freshVar() },
        targetOf = { TypeList(it) },
    )

/** 把类型收成 `Option` 的载荷类型。 */
internal fun expectOptionPayload(s: Sema, type: Type, span: Span?, what: String): Type =
    expectShape(
        s, type, span, what,
        matched = { t ->
            (t as? TypeAdt)?.takeIf { it.key == OPTION_KEY && it.args.isNotEmpty() }?.args?.get(0)
        },
        invent = { it.freshVar() },
        targetOf = { TypeAdt(OPTION_KEY, "Option", listOf(it)) },
    )

// ================================================================ Core 小构造（约定降级共用）

internal fun coreBoolLit(v: Boolean, span: Span? = null): CoreExpr =
    CoreLit(CoreLitBool(v), TypeBool, span)

internal fun coreStrLit(v: String, span: Span? = null): CoreExpr =
    CoreLit(CoreLitString(v), TypeString, span)
