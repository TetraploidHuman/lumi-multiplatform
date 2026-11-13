package lumi.sema

import lumi.ast.*
import lumi.core.*

/** if / match / for / 范围。 */
// ---------------------------------------------------------------- if

internal fun checkIf(s: Sema, e: AstIf, env: Scope, expected: Type? = null): CoreExpr {
    val cond = checkExpr(s, e.cond, env)
    requireUnify(s, TypeBool, cond.type, e.cond.span, "`if` 的条件")
    // 无 else 时结果固定为 Unit；then 只求副作用，不按外层期望检查（否则 `map { if … do x }` 会把期望和 Unit 拧在一起）。
    if (e.elseIf == null && e.elseBlock == null) {
        val thenCore = checkBlock(s, e.thenBlock, env.child(), null)
        return CoreIf(cond, thenCore, null, TypeUnit, e.span)
    }
    val thenCore = checkBlock(s, e.thenBlock, env.child(), expected)
    val elseIf = e.elseIf
    val elseBlock = e.elseBlock
    val elseCore = when {
        elseIf != null -> checkIf(s, elseIf, env, expected)
        elseBlock != null -> checkBlock(s, elseBlock, env.child(), expected)
        else -> error("有 else 分支时 elseIf / elseBlock 至少有一个")
    }
    val result = joinBranches(
        s,
        listOf(thenCore.type to e.thenBlock.span, elseCore.type to e.span),
        expected,
        "`if` 的两个分支",
    )
    return CoreIf(cond, thenCore, elseCore, result, e.span)
}

// ---------------------------------------------------------------- match

internal fun checkMatch(s: Sema, e: AstMatch, env: Scope, expected: Type? = null): CoreExpr {
    val subjectExpr = e.subject ?: return checkHeadlessMatch(s, e, env, expected)
    val subject = checkExpr(s, subjectExpr, env)
    val arms = mutableListOf<CoreArm>()
    for (arm in e.arms) {
        if (arm !is AstPatternArm) continue
        val matched = checkPattern(s, arm.pattern, subject.type, env.child())
        val body = checkBlock(s, arm.body, matched.env, expected)
        arms += CoreArm(matched.pattern, body)
    }
    checkExhaustive(s, arms, subject.type, e.span)
    val out = joinBranches(
        s,
        arms.map { it.body.type to it.body.span },
        expected,
        "`match` 各臂",
    )
    return CoreMatch(subject, arms, out, e.span)
}

/** 无主体 `match { 条件 do … }`：语义等价于嵌套 `if` / `else`（§4.7）。 */
internal fun checkHeadlessMatch(
    s: Sema,
    e: AstMatch,
    env: Scope,
    expected: Type? = null,
): CoreExpr {
    val conditions = mutableListOf<CoreExpr?>()
    val bodies = mutableListOf<CoreExpr>()
    var sawFallback = false
    for (arm in e.arms) {
        if (arm !is AstConditionArm) continue
        if (sawFallback) s.warning("兜底臂 `_` 之后的臂永远不会被选中", arm.span)
        val cond: CoreExpr? = if (arm.condition != null) {
            val condition = checkExpr(s, arm.condition, env)
            requireUnify(s, TypeBool, condition.type, arm.condition.span, "`match` 臂的条件")
            condition
        } else {
            null
        }
        val body = checkBlock(s, arm.body, env.child(), expected)
        conditions += cond
        bodies += body
        if (cond == null) sawFallback = true
    }
    if (!sawFallback) {
        s.error("无主体 `match` 必须有兜底臂 `_ do …`（§4.7）", e.span)
    }
    val result = joinBranches(
        s,
        bodies.map { it.type to it.span },
        expected,
        "`match` 各臂",
    )
    val unit: CoreExpr = unitExpr(e.span)
    val lowered = bodies.indices.reversed().fold(unit) { acc, i ->
        val cond = conditions[i]
        if (cond == null) bodies[i] else CoreIf(cond, bodies[i], acc, result, e.span)
    }
    return lowered
}

// ---------------------------------------------------------------- 循环

internal fun checkForIn(s: Sema, e: AstForIn, env: Scope): CoreExpr {
    val list = checkExpr(s, e.iterable, env)
    val element = expectListElement(
        s,
        list.type,
        e.iterable.span,
        "`for x in …` 需要 `List`，这里是 ${showTy(s, list.type)}",
    )
    val slot = s.allocSlot()
    val loopEnv = env.child()
    loopEnv.define(LocalSymbol(monoType(element), e.variable, slot, mutable = false))
    val body = withLoopDepth(s) { checkBlock(it, e.body, loopEnv) }
    return CoreForEach(CoreParam(slot, e.variable, element), list, body, TypeUnit, e.span)
}

private class ForCondParts(val cond: CoreExpr, val body: CoreExpr)

internal fun checkForCond(s: Sema, e: AstForCond, env: Scope): CoreExpr {
    // 条件每次都在循环里求值，所以 `break` / `continue` 指的是这一层，不是外层。
    val parts = withLoopDepth(s) { sLoop ->
        val cond = checkExpr(sLoop, e.cond, env)
        requireUnify(sLoop, TypeBool, cond.type, e.cond.span, "`for` 的条件")
        val body = checkBlock(sLoop, e.body, env.child())
        ForCondParts(cond, body)
    }
    return CoreWhile(parts.cond, parts.body, TypeUnit, e.span)
}

// ---------------------------------------------------------------- 其它

internal fun checkRange(s: Sema, e: AstRange, env: Scope): CoreExpr {
    val start = checkExpr(s, e.start, env)
    requireUnify(s, TypeInt, start.type, e.start.span, "范围的起点")
    val end = checkExpr(s, e.end, env)
    requireUnify(s, TypeInt, end.type, e.end.span, "范围的终点")
    val stepExpr = e.step
    val step = if (stepExpr != null) {
        val stepValue = checkExpr(s, stepExpr, env)
        requireUnify(s, TypeInt, stepValue.type, stepExpr.span, "范围的步长")
        stepValue
    } else {
        // 占位；真正缺省步长由运行时按起终点决定 ±1（与显式 `step 0` 区分）。
        CoreLit(CoreLitInt(0L), TypeInt, e.span)
    }
    val inclusive = coreBoolLit(e.inclusive, e.span)
    val specified = coreBoolLit(stepExpr != null, e.span)
    val fnType = TypeFun(listOf(TypeInt, TypeInt, TypeBool, TypeInt, TypeBool), TypeList(TypeInt))
    return CoreCall(
        CoreBuiltinRef("List.range", fnType, e.span),
        listOf(start, end, inclusive, step, specified),
        TypeList(TypeInt),
        e.span,
    )
}
