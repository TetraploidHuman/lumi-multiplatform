package lumi.sema

import lumi.core.*
import lumi.diag.Span

/** 内建运算符与 `show`：比较 / 算术走原语；`==` / 显示优先约定方法。 */
// ================================================================ 运算符

internal fun notCore(value: CoreExpr, span: Span): CoreExpr = CoreOpExpr(CoreOp.NOT, listOf(value), TypeBool, span)

/** `Int` / `Float64` 是算术的底子；`Nothing` 跟着走，因为它不会真的求值。 */
private val NUMERIC: Set<Type> = setOf(TypeInt, TypeFloat, TypeNever)

/** `<` 等有序比较：数字、字符、字符串。 */
private val ORDERABLE: Set<Type> = NUMERIC + TypeChar + TypeString

/**
 * `==` / `!=`：两侧统一类型后，优先用户 `.eq` 扩展；
 * 否则结构相等（`CoreOpExpr(EQ)`）。
 */
internal fun equalityOp(
    s: Sema,
    a: CoreExpr,
    b: CoreExpr,
    span: Span,
    symbol: String = "==",
    module: String,
): CoreExpr {
    requireUnify(s, a.type, b.type, span, "`$symbol` 两侧")
    callConvention(s, module, a, "eq", listOf(b), TypeBool, span)?.let { return it }
    return CoreOpExpr(CoreOp.EQ, listOf(a, b), TypeBool, span)
}

/** 操作数仍是变量时，先把两侧统一到 `Int`（数字默认）。 */
private fun defaultToInt(s: Sema, a: CoreExpr, b: CoreExpr, span: Span, symbol: String): Type {
    val numeric = s.freshVar()
    requireUnify(s, numeric, TypeInt, span, "`$symbol` 的操作数")
    requireUnify(s, a.type, numeric, span, "`$symbol` 两侧")
    requireUnify(s, b.type, numeric, span, "`$symbol` 两侧")
    return numeric
}

/**
 * 比较与算术共用的操作数。
 * 两侧都还是变量才默认 `Int`；一侧已是 `Float64` / `String` 时让另一侧跟过去。
 * 返回联合之后的操作数类型。结果类型和报错由调用方决定。
 */
private fun operandType(s: Sema, a: CoreExpr, b: CoreExpr, span: Span, symbol: String): Type {
    val left = prune(s.ty.sub, a.type)
    val right = prune(s.ty.sub, b.type)
    val raw = if (left is TypeVar && right is TypeVar) {
        defaultToInt(s, a, b, span, symbol)
    } else {
        requireUnify(s, a.type, b.type, span, "`$symbol` 两侧")
        a.type
    }
    return prune(s.ty.sub, raw)
}

/**
 * `<` / `<=`（以及由对调得到的 `>` / `>=`）：只对有序内建类型有效。
 * [op] 为 `LT` 或 `LE`；不要用 `not (b < a)` 模拟 `<=`，否则 NaN 会错。
 */
internal fun compareOp(
    s: Sema,
    op: CoreOp,
    a: CoreExpr,
    b: CoreExpr,
    span: Span,
    symbol: String,
): CoreExpr {
    val operand = operandType(s, a, b, span, symbol)
    if (operand !in ORDERABLE) s.error("类型 ${showTy(s, a.type)} 不支持比较大小", span)
    return CoreOpExpr(op, listOf(a, b), TypeBool, span)
}

/**
 * `+` / `-` / `*` / `/` / `%`。
 *
 * 数字类型走算术；**`String + String` 是字符串拼接**（降级成 `String.concat` 内建）。
 * 这样 `"a" + b` 与插值 `"a${b}"` 等价，写起来更顺手。
 */
internal fun arithOp(s: Sema, op: CoreOp, a: CoreExpr, b: CoreExpr, span: Span, symbol: String): CoreExpr {
    val operand = operandType(s, a, b, span, symbol)
    if (operand == TypeString && symbol == "+") {
        // 降级成已有的 String.concat 内建，执行层直接认得它。
        val fnType = TypeFun(listOf(TypeString, TypeString), TypeString)
        return CoreCall(CoreBuiltinRef("String.concat", fnType, span), listOf(a, b), TypeString, span)
    }
    return if (operand in NUMERIC) {
        CoreOpExpr(op, listOf(a, b), operand, span)
    } else {
        s.error(
            "类型 ${showTy(s, a.type)} 不支持 `$symbol`",
            span,
        )
        CoreOpExpr(op, listOf(a, b), TypeInt, span)
    }
}

/**
 * `println` / 插值：优先用户 `.toString` 扩展；否则结构原语 `show`。
 *
 * 注意：内建名字 `show(...)` **不**走 `.toString`，否则 `val Int.toString = { show(this) }`
 * 会无限递归；`show` 是结构显示的逃生舱。
 */
internal fun showCore(s: Sema, value: CoreExpr, span: Span, module: String): CoreExpr {
    if (prune(s.ty.sub, value.type) === TypeNever) return value
    callConvention(s, module, value, "toString", emptyList(), TypeString, span)?.let { return it }
    return emitStructuralShow(value, span)
}

/** 内建 `show(...)`：始终结构显示（不查用户 `.toString`）。 */
internal fun structuralShowCore(s: Sema, value: CoreExpr, span: Span): CoreExpr {
    if (prune(s.ty.sub, value.type) === TypeNever) return value
    return emitStructuralShow(value, span)
}

private fun emitStructuralShow(value: CoreExpr, span: Span): CoreExpr =
    structuralShowExpr(value, span)

/** 结构 `show` 调用节点（检查期与约定降级共用）。 */
internal fun structuralShowExpr(value: CoreExpr, span: Span?): CoreExpr = CoreCall(
    CoreBuiltinRef("show", TypeFun(listOf(value.type), TypeString), span),
    listOf(value),
    TypeString,
    span,
)

/** 约定方法调用：用户扩展。 */
private fun callConvention(
    s: Sema,
    module: String,
    receiver: CoreExpr,
    method: String,
    extraArgs: List<CoreExpr>,
    result: Type,
    span: Span,
): CoreExpr? {
    val recv = prune(s.ty.sub, receiver.type)
    if (recv is TypeVar) return null
    val receiverName = preludeReceiverName(s, recv) ?: return null
    val ext = lookupExtension(s, module, receiverName, method) ?: return null
    return callExtensionConvention(s, ext, receiver, method, extraArgs, result, span, receiverName)
}

/** 扩展约定方法调用。 */
internal fun callExtensionConvention(
    s: Sema,
    ext: GlobalSymbol,
    receiver: CoreExpr,
    method: String,
    extraArgs: List<CoreExpr>,
    result: Type,
    span: Span,
    receiverName: String = "?",
): CoreExpr {
    val fnType = instantiate(s, ext.scheme)
    val fn = prune(s.ty.sub, fnType) as? TypeFun
        ?: run {
            s.error(
                "约定方法 `$receiverName.$method` 的类型不是函数",
                span,
            )
            return unitExpr(span)
        }
    val needed = 1 + extraArgs.size
    if (fn.params.size != needed) {
        val userArgs = fn.params.size - 1
        val dummy = if (method == "eq") coreBoolLit(false, span) else coreStrLit("", span)
        s.error(
            "约定方法 `$receiverName.$method` 需要 ${extraArgs.size} 个参数（写成 `" +
                (if (method == "eq") "eq(other)" else "toString") +
                "`），这里是 $userArgs 个；不要写成柯里化 `val eq = { other in … }`",
            span,
        )
        return dummy
    }
    requireUnify(s, fn.params[0], receiver.type, span, "方法 `$method` 的接收者")
    for (i in extraArgs.indices) {
        requireUnify(s, fn.params[i + 1], extraArgs[i].type, span, "方法 `$method` 的参数")
    }
    requireUnify(s, fn.result, result, span, "方法 `$method` 的结果")
    val resultTy = prune(s.ty.sub, fn.result)
    return CoreCall(
        CoreGlobalGet(ext.id, ext.qualifiedName, prune(s.ty.sub, fnType), span),
        listOf(receiver) + extraArgs,
        resultTy,
        span,
    )
}

/** `.eq` / `.toString` 是相等与显示降级使用的约定方法。 */
internal fun isConventionMethod(name: String): Boolean = name == "eq" || name == "toString"

/**
 * 把约定方法解析成用户扩展；没有用户方法时返回 null，由调用位降级成结构原语。
 */
internal fun resolveConventionMethod(
    s: Sema,
    module: String,
    recvTy0: Type,
    method: String,
    span: Span?,
): CoreExpr? {
    if (!isConventionMethod(method)) return null
    val recv = prune(s.ty.sub, recvTy0)
    if (recv is TypeVar) return null
    val receiverName = preludeReceiverName(s, recv) ?: return null
    val ext = lookupExtension(s, module, receiverName, method) ?: return null
    val fnInst = instantiate(s, ext.scheme)
    val fnType = prune(s.ty.sub, fnInst) as? TypeFun
    if (fnType == null || fnType.params.isEmpty()) return null
    requireUnify(s, fnType.params[0], recv, span, "方法 `$method` 的接收者")
    return CoreGlobalGet(ext.id, ext.qualifiedName, prune(s.ty.sub, fnInst), span)
}
