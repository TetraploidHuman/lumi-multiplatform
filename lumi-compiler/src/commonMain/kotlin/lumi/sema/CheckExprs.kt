package lumi.sema

import lumi.ast.*
import lumi.core.*
import lumi.diag.Span

/** 表达式检查与降到 Core。 */
// ==================================================================== 表达式

internal fun checkExpr(s: Sema, e: AstExpr, env: Scope): CoreExpr = when (e) {
    is AstIntLit -> CoreLit(CoreLitInt(e.value), TypeInt, e.span)
    is AstFloatLit -> CoreLit(CoreLitFloat(e.value), TypeFloat, e.span)
    is AstBoolLit -> CoreLit(CoreLitBool(e.value), TypeBool, e.span)
    is AstCharLit -> CoreLit(CoreLitChar(e.value), TypeChar, e.span)
    is AstStringLit -> checkString(s, e, env)
    is AstNameRef -> checkName(s, e, env)
    is AstLambda -> checkLambda(s, e, env)
    is AstCall -> checkCall(s, e, env)
    is AstFieldAccess -> checkFieldAccess(s, e, env)
    is AstIf -> checkIf(s, e, env)
    is AstMatch -> checkMatch(s, e, env)
    is AstForIn -> checkForIn(s, e, env)
    is AstForCond -> checkForCond(s, e, env)
    is AstRange -> checkRange(s, e, env)
    is AstBinary -> checkBinary(s, e, env)
    is AstUnary -> checkUnary(s, e, env)
    is AstUnit -> unitExpr(e.span)
    is AstReturn -> checkReturn(s, e, env)
    is AstBreak ->
        if (inLoop(s)) {
            CoreBreak(e.span)
        } else {
            s.error("`break` 只能出现在 `for` 循环里", e.span)
            CoreBreak(e.span)
        }
    is AstContinue ->
        if (inLoop(s)) {
            CoreContinue(e.span)
        } else {
            s.error("`continue` 只能出现在 `for` 循环里", e.span)
            CoreContinue(e.span)
        }
}

/** `return expr`：把值并回当前函数的返回值变量。 */
private fun checkReturn(s: Sema, e: AstReturn, env: Scope): CoreExpr {
    val resultVar = s.frames.firstOrNull()?.resultVar
        ?: run {
            s.error("`return` 不在函数体内", e.span)
            return CoreReturn(null, e.span)
        }
    if (e.value == null) {
        // 裸 `return` 等价于 `return ()`，必须把返回类型钉成 Unit。
        requireUnify(s, resultVar, TypeUnit, e.span, "`return`")
        return CoreReturn(null, e.span)
    }
    val returned = checkExprExpected(s, e.value, env, resultVar)
    requireUnify(s, resultVar, returned.type, e.span, "`return` 的值")
    return CoreReturn(returned, e.span)
}

internal fun checkString(s: Sema, e: AstStringLit, env: Scope): CoreExpr {
    plainStringText(e.parts)?.let { return CoreLit(CoreLitString(it), TypeString, e.span) }
    val pieces = e.parts.map { part ->
        when (part) {
            is AstStringText -> if (part.text.isEmpty()) {
                null
            } else {
                CoreLit(CoreLitString(part.text), TypeString, e.span)
            }
            is AstStringHole -> {
                val value = checkExpr(s, part.expr, env)
                showCore(s, value, e.span, env.module)
            }
        }
    }.filterNotNull()
    if (pieces.size == 1) return pieces[0]
    // 某一段是 `return` / `break` / `continue` 时整段插值不会完成，类型是 Nothing。
    val never = pieces.any { prune(s.ty.sub, it.type) === TypeNever }
    val result = if (never) TypeNever else TypeString
    val fnType = TypeFun(List(pieces.size) { TypeString }, result)
    return CoreCall(CoreBuiltinRef("String.concat", fnType, e.span), pieces, result, e.span)
}

internal fun checkName(s: Sema, e: AstNameRef, env: Scope): CoreExpr {
    val symbol = env.lookup(e.name, s)
        ?: run {
            s.error("未定义的名字 `${e.name}`", e.span)
            return CoreLit(CoreLitUnit, TypeUnit, e.span)
        }
    return when (symbol) {
        is CtorSymbol -> ctorValue(s, symbol, e.span)
        is LocalSymbol -> {
            val type = instantiate(s, symbol.scheme)
            val slot = resolveSlot(s, symbol)
            CoreLocalGet(slot, symbol.name, type, e.span)
        }
        is GlobalSymbol -> {
            val type = instantiate(s, symbol.scheme)
            CoreGlobalGet(symbol.id, symbol.qualifiedName, type, e.span)
        }
        is BuiltinSymbol -> {
            val type = instantiate(s, symbol.scheme)
            // 前奏名 `listOf` 的运行时名字是 `List.of`，与直接调用同一条。
            val runtime = if (symbol.name == "listOf") "List.of" else symbol.name
            CoreBuiltinRef(runtime, type, e.span)
        }
    }
}

/** 变体名当值用：无载荷直接构造，有载荷生成一个可调用的构造子值。 */
internal fun ctorValue(s: Sema, symbol: CtorSymbol, span: Span): CoreExpr {
    val type = instantiate(s, symbol.scheme)
    val name = s.decls[symbol.declKey]?.name ?: symbol.declKey
    val v = symbol.variant
    if (v.fields.isEmpty()) return CoreConstruct(name, v.tag, v.name, emptyList(), type, span)
    return CoreCtorRef(name, v.tag, v.name, v.fields.size, type, span)
}

// ---------------------------------------------------------------- 闭包

/**
 * 检查一个闭包。
 *
 * [expected] 是调用位置推过来的期望类型：裸块在期望「恰好一个参数的函数」时，
 * 即使体里没用 `it`，也按单参处理（于是 `xs.any { true }` 合法，不必写 `{ it in true }`）。
 */
internal fun checkLambda(
    s: Sema,
    e: AstLambda,
    env: Scope,
    expected: Type? = null,
): CoreExpr {
    val expectedPruned = expected?.let { prune(s.ty.sub, it) }
    val expectedFn = expectedPruned as? TypeFun
    val params: List<AstParam> = when {
        !e.implicitIt -> e.params
        implicitParamCount(e, expectedFn) == 1 -> listOf(AstParam("it", null, e.span))
        else -> emptyList()
    }
    val resultVar = s.freshVar()
    s.frames.add(0, Frame(resultVar = resultVar))
    if (expectedFn != null) requireUnify(s, resultVar, expectedFn.result, e.span, "闭包的返回值")

    val seenParamNames = HashSet<String>()
    val bodyEnv = env.child()
    val coreParams = mutableListOf<CoreParam>()
    for ((i, p) in params.withIndex()) {
        if (!seenParamNames.add(p.name)) s.error("闭包参数名 `${p.name}` 重复", p.span)
        // 先分槽位再定类型：槽位号是按分配顺序发的，顺序错了转储就会变。
        val slot = s.allocSlot()
        val t = paramType(s, p, expectedFn, i, env.module)
        bodyEnv.define(LocalSymbol(monoType(t), p.name, slot, mutable = false))
        coreParams += CoreParam(slot, p.name, t)
    }

    // 把期望返回类型推进块里，让末尾的 if/match 等能按期望检查。
    val body = checkBlock(s, e.body, bodyEnv, resultVar)
    requireUnify(s, resultVar, body.type, e.span, "闭包的返回值")

    // 捕获表是 HashMap；输出顺序必须 **跨平台确定**，否则同一程序在 JVM / Native
    // 上会打出不同的 Core（黄金转储无法共享）。按「来源槽位 → 目标槽位」排序：
    // 稳定、可读，且与帧内槽位编号的直觉一致。
    val captures = s.frames.first().captures.values
        .sortedWith(compareBy({ it.fromSlot }, { it.targetSlot }))
        .map { cap -> CoreCapture(cap.name, cap.fromSlot, cap.targetSlot) }
    // 弹出本帧；外层帧在这次检查里新增的捕获要保留下来。
    s.frames.removeAt(0)

    return CoreLambda(coreParams, body, captures, TypeFun(coreParams.map { it.type }, resultVar), e.span)
}

/** 闭包形参类型：有注解按注解、期望函数类型里已有就用，否则新变量。 */
private fun paramType(s: Sema, p: AstParam, expectedFn: TypeFun?, i: Int, module: String): Type {
    if (p.typeHint != null) {
        val hint = resolveTypeRef(s, p.typeHint, null, module, emptyMap())
        return hint.type
    }
    // 期望类型里已有形参类型（如 `List[Box].map` 的 `Box -> b`）时直接用，避免再开新鲜变量后无法解字段。
    if (expectedFn != null && i < expectedFn.params.size) return expectedFn.params[i]
    return s.freshVar()
}

/** 裸块的参数个数：显式列表、自由 `it`、或期望恰好一元。 */
internal fun implicitParamCount(lambda: AstLambda, expected: Type?): Int = when {
    !lambda.implicitIt -> lambda.params.size
    usesImplicitIt(lambda.body) -> 1
    expected is TypeFun && expected.params.size == 1 -> 1
    else -> 0
}


// ---------------------------------------------------------------- 一元

internal fun checkUnary(s: Sema, e: AstUnary, env: Scope): CoreExpr {
    val operand = checkExpr(s, e.operand, env)
    return when (e.op) {
        AstUnaryOp.NOT -> {
            requireUnify(s, TypeBool, operand.type, e.span, "`not` 的操作数")
            CoreOpExpr(CoreOp.NOT, listOf(operand), TypeBool, e.span)
        }
        AstUnaryOp.NEG -> {
            when (val t = prune(s.ty.sub, operand.type)) {
                TypeInt, TypeFloat, TypeNever ->
                    CoreOpExpr(CoreOp.NEG, listOf(operand), t, e.span)
                is TypeVar -> {
                    // 未约束时默认 Int（与二元算术一致），不能泛化成 `forall a. a -> a`。
                    requireUnify(s, t, TypeInt, e.span, "`-` 的操作数")
                    CoreOpExpr(CoreOp.NEG, listOf(operand), TypeInt, e.span)
                }
                else -> {
                    s.error(
                        "`-` 只能用于数字，这里是 ${showTy(s, operand.type)}",
                        e.span,
                    )
                    CoreOpExpr(CoreOp.NEG, listOf(operand), TypeInt, e.span)
                }
            }
        }
    }
}



