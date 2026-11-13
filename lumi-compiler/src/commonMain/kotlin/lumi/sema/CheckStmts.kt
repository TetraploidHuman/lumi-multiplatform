package lumi.sema

import lumi.ast.*
import lumi.core.*
import lumi.diag.Span

/** 块、绑定、赋值：语句层的检查与降级。 */
// ==================================================================== 块

internal fun unitExpr(span: Span?): CoreLit = CoreLit(CoreLitUnit, TypeUnit, span)

internal fun checkBlock(s: Sema, block: AstBlock, env: Scope, expected: Type? = null): CoreExpr =
    blockFrom(s, block.stmts, 0, env, block.span, expected)

internal fun blockFrom(
    s: Sema,
    stmts: List<AstStmt>,
    index: Int,
    env: Scope,
    span: Span,
    expected: Type?,
): CoreExpr {
    if (index >= stmts.size) return unitExpr(span)
    val st = stmts[index]
    // 不可变单名 `val` 可能和后面的绑定互相引用，要先收成一组。其余语句与 [checkStmtThen] 相同。
    if (st is AstBindStmt) {
        if (st.mutable || st.pattern !is AstPatBind) {
            return checkBind(s, st, env) { sema, nextEnv ->
                blockFrom(sema, stmts, index + 1, nextEnv, span, expected)
            }
        }
        return scheduleBinds(s, stmts, index, env, span, expected)
    }
    return checkStmtThen(s, stmts, index, env, expected) { sema, nextEnv ->
        blockFrom(sema, stmts, index + 1, nextEnv, span, expected)
    }
}

internal fun checkBind(s: Sema, st: AstBindStmt, env: Scope, rest: (Sema, Scope) -> CoreExpr): CoreExpr {
    if (st.pattern is AstPatWild) return checkDiscardedBind(s, st, env, rest)
    val name = (st.pattern as? AstPatBind)?.name
    if (name == null) {
        s.error("`val` / `var` 左边只能是名字或 `_`", st.pattern.span)
        return rest(s, env)
    }
    val slot = s.allocSlot()
    // 自递归只适用于「值本身是闭包」：`val f = { n in f(n - 1) }`。
    // `val f = id({ … f … })` 里名字虽只出现在内层闭包，但 RHS 不是闭包，
    // 运行时无法在求值前填好自引用（§4.1）。
    val selfRecursive = !st.mutable && st.value is AstLambda && onlyInsideClosures(st.value, name)
    return if (selfRecursive) {
        checkSelfRecursiveBind(s, st, name, slot, env, rest)
    } else {
        checkPlainBind(s, st, name, slot, env, rest)
    }
}

/** 自递归绑定：与顶层、互递归组同一协议（先抬层级再占位，函数体里引用得到自己）。 */
private fun checkSelfRecursiveBind(
    s: Sema,
    st: AstBindStmt,
    name: String,
    slot: Int,
    env: Scope,
    rest: (Sema, Scope) -> CoreExpr,
): CoreExpr {
    val baseEnv = env.child()
    val results = inferRecursiveGroup(
        s,
        listOf(RecItem(st.value, st.typeHint, st.span, env.module, "`$name` 的类型注解", "递归绑定 `$name`")),
    ) { _, monos ->
        baseEnv.define(LocalSymbol(monoType(monos[0]), name, slot, mutable = false))
        listOf(baseEnv)
    }
    val result = results[0]
    baseEnv.define(LocalSymbol(result.scheme, name, slot, mutable = false))
    val body = rest(s, baseEnv)
    return CoreLet(slot, name, result.core, body, body.type, st.span)
}

/** 非递归绑定：检查右边，泛化（`var` 只做单态绑定）后继续。 */
private fun checkPlainBind(
    s: Sema,
    st: AstBindStmt,
    name: String,
    slot: Int,
    env: Scope,
    rest: (Sema, Scope) -> CoreExpr,
): CoreExpr {
    val checked = checkRhs(s, st.value, st.typeHint, env, env.module, st.span, "`$name` 的类型注解")
    val valueType = checked.hint ?: checked.core.type
    // `var` 会被换绑，泛化它不健全，因此只做单态绑定。
    val scheme = if (st.mutable) {
        monoType(valueType)
    } else {
        generalize(s, checked.core.type)
    }
    val nextEnv = env.child()
    nextEnv.define(LocalSymbol(scheme, name, slot, st.mutable))
    val body = rest(s, nextEnv)
    return CoreLet(slot, name, checked.core, body, body.type, st.span)
}

/** 非递归绑定的右边。递归组走 [inferRecursiveGroup]，不经过这里。 */
private class CheckedRhs(val core: CoreExpr, val hint: Type?)

/** 抬高一层再检查右边；有类型注解时先解析，并把它当作期望类型。 */
private fun checkRhs(
    s: Sema,
    value: AstExpr,
    typeHint: AstTypeRef?,
    env: Scope,
    module: String,
    span: Span,
    hintWhat: String,
): CheckedRhs {
    val outer = s.ty.level
    s.withTypeLevel(outer + 1)
    val hinted = typeHint?.let { resolveTypeRef(s, it, null, module, emptyMap()) }
    val core = if (hinted != null) {
        checkExprExpected(s, value, env, hinted.type)
    } else {
        checkExpr(s, value, env)
    }
    s.withTypeLevel(outer)
    if (hinted != null) requireUnify(s, hinted.type, core.type, span, hintWhat)
    return CheckedRhs(core, hinted?.type)
}

/**
 * 块内不可变单名 `val`：与顶层一样按依赖成组。
 * 中间可以夹 `var` / 表达式。组员先占位进环境，再按**源码顺序**检查 RHS 与中间语句
 * （中间的 `var` 对后续组员可见），Core 同样按源码顺序嵌套。
 */
private fun scheduleBinds(
    s: Sema,
    stmts: List<AstStmt>,
    index: Int,
    env: Scope,
    span: Span,
    expected: Type?,
): CoreExpr {
    val pending = LinkedHashSet<Int>()
    for (i in index until stmts.size) {
        val st = stmts[i] as? AstBindStmt ?: continue
        if (!st.mutable && st.pattern is AstPatBind) pending.add(i)
    }
    return advanceBinds(s, stmts, index, pending, env, span, expected)
}

private fun advanceBinds(
    s: Sema,
    stmts: List<AstStmt>,
    index: Int,
    pending: MutableSet<Int>,
    env: Scope,
    span: Span,
    expected: Type?,
): CoreExpr {
    if (index >= stmts.size) return unitExpr(span)
    pending.removeAll { it < index }

    if (index !in pending) {
        return checkStmtThen(s, stmts, index, env, expected) { sema, nextEnv ->
            advanceBinds(sema, stmts, index + 1, pending, nextEnv, span, expected)
        }
    }

    val pendingNames = pending.associate { bindName(stmts[it] as AstBindStmt) to it }
    fun deps(i: Int): Set<String> {
        val st = stmts[i] as AstBindStmt
        return namesInsideClosuresOnly(st.value).intersect(pendingNames.keys)
    }
    val ready = pending.filter { i ->
        val own = bindName(stmts[i] as AstBindStmt)
        deps(i).none { it != own }
    }.toSet()

    if (index in ready) {
        pending.remove(index)
        return checkBind(s, stmts[index] as AstBindStmt, env) { sema, nextEnv ->
            advanceBinds(sema, stmts, index + 1, pending, nextEnv, span, expected)
        }
    }

    val groupIdx = pendingClosure(index, pending, pendingNames, stmts).sorted()
    pending.removeAll(groupIdx.toSet())
    return checkRecursiveRegion(s, stmts, groupIdx, pending, env, span, expected)
}

/** 调度阶段的绑定都是单名 `val`。 */
private fun bindName(st: AstBindStmt) = (st.pattern as AstPatBind).name

/** 当前绑定尚未就绪：把它与仍待处理的依赖（环或前向引用）收成一组。 */
private fun pendingClosure(
    start: Int,
    pending: Set<Int>,
    pendingNames: Map<String, Int>,
    stmts: List<AstStmt>,
): Set<Int> {
    val out = LinkedHashSet<Int>()
    fun need(i: Int) {
        if (i !in pending || i in out) return
        out.add(i)
        val st = stmts[i] as AstBindStmt
        val own = bindName(st)
        for (d in namesInsideClosuresOnly(st.value)) {
            if (d != own) pendingNames[d]?.let { need(it) }
        }
    }
    need(start)
    return out
}

/** 递归组预分配的结果：名字、槽位、单态占位、注解类型与占位后的作用域。 */
private class RegionPreparation(
    val names: List<String>,
    val slots: List<Int>,
    val monos: List<TypeVar>,
    val hints: List<Type?>,
    val groupEnv: Scope,
    val outer: Int,
)

/** 抬高组内层级，为每个组员分配槽位、占位并解析类型注解。 */
private fun prepareRecursiveGroup(s: Sema, group: List<AstBindStmt>, module: String, env: Scope): RegionPreparation {
    val outer = s.ty.level
    s.withTypeLevel(outer + 1)
    val names = ArrayList<String>(group.size)
    val slots = ArrayList<Int>(group.size)
    val monos = ArrayList<TypeVar>(group.size)
    val hints = ArrayList<Type?>(group.size)
    for (st in group) {
        val name = bindName(st)
        names.add(name)
        val slot = s.allocSlot()
        slots.add(slot)
        val resolved = st.typeHint?.let { resolveTypeRef(s, it, null, module, emptyMap()) }
        val hintType = resolved?.type?.let { prune(s.ty.sub, it) }
        hints.add(hintType)
        val mono = s.freshVar()
        if (hintType != null) requireUnify(s, mono, hintType, st.span, "`$name` 的类型注解")
        predeclareFunctionType(s, mono, st.value, hintType)
        monos.add(mono)
    }
    val groupEnv = env.child()
    for (i in names.indices) {
        groupEnv.define(LocalSymbol(monoType(monos[i]), names[i], slots[i], mutable = false))
    }
    return RegionPreparation(names, slots, monos, hints, groupEnv, outer)
}

/**
 * 前向 / 互递归区间：[groupIdx] 为组员下标（已排序）。
 * 先为组员分配槽位与单态占位，再按源码顺序检查中间语句与各 RHS，最后泛化并拼 Core。
 */
private fun checkRecursiveRegion(
    s: Sema,
    stmts: List<AstStmt>,
    groupIdx: List<Int>,
    pending: MutableSet<Int>,
    env: Scope,
    span: Span,
    expected: Type?,
): CoreExpr {
    val group = groupIdx.map { stmts[it] as AstBindStmt }
    val preparedAt = groupIdx.withIndex().associate { (gi, stmtIndex) -> stmtIndex to gi }
    val first = groupIdx.first()
    val last = groupIdx.last()
    val prep = prepareRecursiveGroup(s, group, env.module, env)
    val names = prep.names
    val slots = prep.slots
    val monos = prep.monos
    val hints = prep.hints
    val outer = prep.outer

    fun regionWalk(sIn: Sema, i: Int, cur: Scope): CoreExpr {
        if (i > last) {
            sIn.withTypeLevel(outer)
            var envOut = cur
            for (gi in group.indices) {
                val scheme = generalizeAbove(sIn, monos[gi], outer)
                envOut.define(LocalSymbol(scheme, names[gi], slots[gi], mutable = false))
            }
            return advanceBinds(sIn, stmts, i, pending, envOut, span, expected)
        }
        val gi = preparedAt[i]
        if (gi != null) {
            val st = group[gi]
            val expect = hints[gi]
            val core = if (expect != null) {
                checkExprExpected(sIn, st.value, cur, expect)
            } else {
                checkExpr(sIn, st.value, cur)
            }
            requireUnify(sIn, monos[gi], core.type, st.span, "递归绑定 `${names[gi]}`")
            val body = regionWalk(sIn, i + 1, cur)
            return CoreLet(slots[gi], names[gi], core, body, body.type, st.span)
        }
        return checkStmtThen(sIn, stmts, i, cur, expected) { sema, env2 ->
            regionWalk(sema, i + 1, env2)
        }
    }
    return regionWalk(s, first, prep.groupEnv)
}

/** 处理非「待调度 val」的一条语句，再继续。 */
private fun checkStmtThen(
    s: Sema,
    stmts: List<AstStmt>,
    index: Int,
    env: Scope,
    expected: Type?,
    cont: (Sema, Scope) -> CoreExpr,
): CoreExpr {
    return when (val st = stmts[index]) {
        is AstBindStmt -> checkBind(s, st, env, cont)
        is AstAssignStmt -> {
            val assignment = checkAssign(s, st, env)
            val rest = cont(s, env)
            CoreSeq(listOf(assignment, rest), rest.type, st.span)
        }
        is AstExprStmt -> {
            val last = index == stmts.size - 1
            val core = if (last && expected != null) {
                checkExprExpected(s, st.expr, env, expected)
            } else {
                checkExpr(s, st.expr, env)
            }
            if (last) return core
            val rest = cont(s, env)
            // 跳出之后的代码不可达，但仍检查：诊断跟着状态走，不能因为结果用不上就丢掉。
            if (core.type === TypeNever) return core
            CoreSeq(listOf(core, rest), rest.type, st.span)
        }
    }
}

/**
 * `val _ = 副作用()`：求值后丢弃。
 *
 * 类型注解照常生效（`val _: Int = f()` 会检查 RHS 是 Int）；不引入名字，因此后续语句
 * 看不到任何新绑定。`var _ = …` 报错——丢弃的绑定没有可赋值的对象。
 */
private fun checkDiscardedBind(
    s: Sema,
    st: AstBindStmt,
    env: Scope,
    rest: (Sema, Scope) -> CoreExpr,
): CoreExpr {
    if (st.mutable) {
        s.error("`var _` 没有可赋值的名字；只丢弃结果请用 `val _ = …`", st.pattern.span)
        return rest(s, env)
    }
    val checked = checkRhs(s, st.value, st.typeHint, env, env.module, st.span, "`_` 的类型注解")
    if (checked.hint != null) {
        requireUnify(s, checked.hint, checked.core.type, st.span, "`_` 的类型注解")
    }
    val body = rest(s, env)
    return CoreSeq(listOf(checked.core, body), body.type, st.span)
}

internal fun checkAssign(s: Sema, st: AstAssignStmt, env: Scope): CoreExpr {
    if (st.target is AstFieldAccess) {
        s.error(
            "Lumi 的字段不能直接赋值：请重新构造整个值，例如 `Point(x = 新值, y = p.y)`（§4.9）",
            st.span,
        )
        return unitExpr(st.span)
    }
    val name = (st.target as? AstNameRef)?.name
    if (name == null) {
        s.error("`=` 左边必须是名字", st.span)
        return unitExpr(st.span)
    }
    val symbol = env.lookup(name, s)
    if (symbol !is LocalSymbol) {
        s.error(
            "`$name` 不可换绑：只有块内的 `var` 能被赋值（§4.1）",
            st.span,
        )
        return unitExpr(st.span)
    }
    if (!symbol.mutable) {
        s.error(
            "`$name` 是 `val`，不可换绑；需要换绑请声明为 `var`（§4.1）",
            st.span,
        )
        return unitExpr(st.span)
    }
    val expected = prune(s.ty.sub, symbol.scheme.type)
    val value = checkExprExpected(s, st.value, env, expected)
    requireUnify(s, symbol.scheme.type, value.type, st.span, "给 `$name` 赋值")
    // 跨帧时落到本帧捕获槽：§4.1 改的是按创建时值拷贝，读写须同一目标槽。
    val slot = resolveSlot(s, symbol)
    return CoreLocalSet(slot, value, st.span)
}
