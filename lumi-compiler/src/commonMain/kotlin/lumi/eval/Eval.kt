package lumi.eval

import lumi.core.*
import lumi.diag.Span

/** Core 树遍历求值、循环、调用、模式匹配。 */
// ================================================================ 求值

/**
 * 求值 [e]，把得到的值交给 [cont]。
 *
 * 返回 `null` 表示「求值途中出现了控制流信号（break / continue / return）」，
 * 信号暂存在 [Env.pending] 里：用 `?:` 往上传播，由最近的循环或函数调用取走。
 *
 * 值本身不再包一层 `FlowValue`——树遍历最热的路径（局部变量、算术语、调用实参）
 * 每个表达式因此少一次分配；信号则本来就不常出现，单独放一个有名字的字段可读性更好。
 */
internal inline fun evalValue(e: CoreExpr, env: Env, cont: (Value) -> Value?): Value? {
    val v = eval(e, env) ?: return null
    return cont(v)
}

internal fun eval(e: CoreExpr, env: Env): Value? = when (e) {
    is CoreLit -> literal(e.value)
    is CoreLocalGet -> env.slot(e.slot, e.span)

    is CoreLocalSet -> evalLocalSet(e, env)

    is CoreGlobalGet -> evalGlobalGet(e, env)

    is CoreBuiltinRef -> evalBuiltinRef(e, env)

    is CoreCtorRef -> ValueCtorRef(e.typeName, e.tag, e.variantName, e.arity)

    // §4.1：按创建时值拷贝；未初始化槽（自递归 / 互递归）放 ValueRef，绑定后再填。
    is CoreLambda -> evalLambda(e, env)

    is CoreCall -> evalCall(e, env)

    // 无 else 时 Core 类型为 Unit；then 仍求值以保留副作用与 break/return，再丢掉值。
    is CoreIf -> evalIf(e, env)

    is CoreMatch -> evalMatch(e, env)

    is CoreWhile -> whileLoop(e, env)

    is CoreForEach -> forEach(e, env)

    is CoreBreak -> env.raise(FlowBreak)
    is CoreContinue -> env.raise(FlowContinue)
    is CoreReturn -> evalReturn(e, env)

    is CoreLet -> evalLet(e, env)

    is CoreSeq -> evalSeq(e, env)

    is CoreConstruct -> evalList(e.fields, env)?.let { ValueData(e.typeName, e.tag, e.variantName, it) }

    is CoreFieldGet -> evalFieldGet(e, env)

    is CoreOpExpr -> evalOp(e, env)
}

/** 依次求值一串表达式；中途出现信号就原样返回 `null`。 */
internal fun evalList(exprs: List<CoreExpr>, env: Env): ArrayList<Value>? {
    val values = ArrayList<Value>(exprs.size)
    for (e in exprs) values.add(eval(e, env) ?: return null)
    return values
}


// ================================================================ eval 的各节点

private fun evalLocalSet(e: CoreLocalSet, env: Env): Value? = evalValue(e.value, env) { v ->
    env.setSlot(e.slot, v)
    ValueUnit
}

private fun evalGlobalGet(e: CoreGlobalGet, env: Env): Value? =
    env.globals[e.id] ?: env.trap("全局 `${e.name}` 在初始化之前被引用；顶层 `val` 按依赖顺序求值", e.span)

private fun evalBuiltinRef(e: CoreBuiltinRef, env: Env): Value? {
    val which = builtinFromId(e.name) ?: env.trap("未实现的内建函数 `${e.name}`", e.span)
    return ValueBuiltin(which)
}

/**
 * §4.1：按创建时值拷贝；未初始化槽（自递归 / 互递归）放 [ValueRef]，绑定后再填。
 * 槽位里若已是填好的 [ValueRef]，解开再拷，避免误共享盒子。
 */
private fun evalLambda(e: CoreLambda, env: Env): Value? {
    val captured = HashMap<Int, Value>(e.captures.size)
    for (c in e.captures) {
        val existing = env.slots.get(c.sourceSlot)
        if (existing != null) {
            captured[c.targetSlot] = when (existing) {
                is ValueRef -> existing.value ?: existing
                else -> existing
            }
        } else {
            val ref = env.refs?.get(c.sourceSlot) ?: ValueRef(null).also { env.addRef(c.sourceSlot, it) }
            captured[c.targetSlot] = ref
        }
    }
    return ValueClosure(e, captured, "<闭包>")
}

private fun evalCall(e: CoreCall, env: Env): Value? = evalValue(e.callee, env) { calleeValue ->
    val args = evalList(e.args, env) ?: return@evalValue null
    // 深度只计用户闭包：内建与构造子不占 Lumi 调用栈。
    callLumi(calleeValue, args, e.span, env, labelOf(e.callee))
}

private fun evalIf(e: CoreIf, env: Env): Value? = evalValue(e.cond, env) { condValue ->
    if (boolean(condValue, e.cond.span, env)) {
        val thenValue = eval(e.thenBranch, env)
        if (e.elseBranch == null && thenValue != null) ValueUnit else thenValue
    } else {
        val elseBranch = e.elseBranch
        if (elseBranch == null) ValueUnit else eval(elseBranch, env)
    }
}

private fun evalReturn(e: CoreReturn, env: Env): Value? = when (val v = e.value) {
    null -> env.raise(FlowReturn(ValueUnit))
    else -> evalValue(v, env) { value -> env.raise(FlowReturn(value)) }
}

private fun evalLet(e: CoreLet, env: Env): Value? = evalValue(e.value, env) { v ->
    env.setSlot(e.slot, v)
    eval(e.body, env)
}

private fun evalSeq(e: CoreSeq, env: Env): Value? {
    var last: Value? = ValueUnit
    for (item in e.items) {
        last = eval(item, env) ?: return null
    }
    return last
}

private fun evalFieldGet(e: CoreFieldGet, env: Env): Value? = evalValue(e.receiver, env) { receiver ->
    val data = receiver as? ValueData
        ?: env.trap("这里不是积类型，取不到字段 `${e.fieldName}`", e.span)
    data.fields.getOrNull(e.index)
        ?: env.trap("字段 `${e.fieldName}` 越界", e.span)
}

// ================================================================ 控制流

internal fun whileLoop(e: CoreWhile, env: Env): Value? {
    var iters = 0L
    while (true) {
        if (iters >= LUMI_MAX_LOOP) {
            env.trap("循环次数过多（可能是无限循环；上限 $LUMI_MAX_LOOP）", e.span)
        }
        iters++
        val condValue = eval(e.cond, env)
        if (condValue == null) {
            // 条件里的 break / continue 属于这一层循环，不能穿到外层。
            when (val signal = env.takeFlow()) {
                FlowBreak -> return ValueUnit
                FlowContinue -> continue
                else -> return env.raise(signal)
            }
        }
        if (!boolean(condValue, e.cond.span, env)) return ValueUnit
        val bodyValue = eval(e.body, env)
        if (bodyValue == null) {
            when (val signal = env.takeFlow()) {
                FlowBreak -> return ValueUnit
                FlowContinue -> continue
                else -> return env.raise(signal)
            }
        }
    }
}

internal fun forEach(e: CoreForEach, env: Env): Value? {
    val listValue = eval(e.list, env)
    if (listValue == null) return null
    val items = (listValue as? ValueList)?.items ?: env.trap("`for x in …` 需要 `List`", e.span)
    for (item in items) {
        env.setSlot(e.variable.slot, item)
        val bodyValue = eval(e.body, env)
        if (bodyValue == null) {
            when (val signal = env.takeFlow()) {
                FlowBreak -> return ValueUnit
                FlowContinue -> continue
                else -> return env.raise(signal)
            }
        }
    }
    return ValueUnit
}

internal fun evalMatch(e: CoreMatch, env: Env): Value? = evalValue(e.subject, env) { value ->
    for (arm in e.arms) {
        // 没有绑定的模式（`0` / `_` / 无参构造子）不必为一次试探分配一张表。
        if (!hasBind(arm.pattern)) {
            if (matchPattern(arm.pattern, value, null)) return@evalValue eval(arm.body, env)
            continue
        }
        val binds = HashMap<Int, Value>()
        if (matchPattern(arm.pattern, value, binds)) {
            for ((slot, bound) in binds) env.setSlot(slot, bound)
            return@evalValue eval(arm.body, env)
        }
    }
    // 穷尽性由 sema 层保证，走到这里说明编译器有 bug。
    env.trap("`match` 没有匹配任何臂（嵌套模式没覆盖到）", e.span)
}

// ================================================================ 值与调用

/** 字面量 → 运行时值。 */
fun literalValue(v: CoreLiteral): Value = literal(v)

internal fun literal(v: CoreLiteral): Value = when (v) {
    is CoreLitInt -> ValueInt(v.value)
    is CoreLitFloat -> ValueFloat(v.value)
    is CoreLitBool -> ValueBool(v.value)
    is CoreLitChar -> ValueChar(v.value)
    is CoreLitString -> ValueString(v.value)
    CoreLitUnit -> ValueUnit
}

internal fun boolean(v: Value, span: Span?, env: TrapSink): Boolean = when (v) {
    is ValueBool -> v.value
    else -> env.trap("期望 Bool，实际是 ${valueTypeName(v)}", span)
}

/**
 * 带着宿主折叠列表（内建高阶函数共用）。
 *
 * 只传 [BuiltinHost]：内建不读解释器状态，循环里不必为「签名统一」每步搬一次 `Env`。
 */
internal fun <A> foldList(
    xs: List<Value>,
    host: BuiltinHost,
    init: A,
    step: (A, Value, BuiltinHost) -> A,
): A = xs.fold(init) { acc, item -> step(acc, item, host) }

internal fun mapList(xs: List<Value>, f: Value, span: Span?, host: BuiltinHost): List<Value> =
    xs.map { host.call(f, listOf(it), span) }

// ================================================================ 调用

internal fun apply(callee: Value, args: List<Value>, span: Span?, env: Env): Value? = when (callee) {
    is ValueClosure -> {
        val lambda = callee.lambda
        requireArity(env, span, "函数", lambda.params.size, args.size)
        // 被调用者有自己的帧：槽位只含创建时捕获的值与实参；全局表与调用栈共享。
        val frame = Env(env.globals, env.console, env.stack)
        for ((slot, value) in callee.captured) frame.slots.set(slot, value)
        lambda.params.forEachIndexed { i, p -> frame.slots.set(p.slot, args[i]) }
        val bodyValue = eval(lambda.body, frame)
        // `return` 在这里收住；break / continue 不该跨过函数边界（sema 已保证）。
        // 信号记在**被调用者帧**上（body 的求值用的是 frame），所以从 frame 取。
        if (bodyValue != null) {
            bodyValue
        } else {
            when (val signal = frame.takeFlow()) {
                is FlowReturn -> signal.value
                else -> env.raise(signal)
            }
        }
    }
    is ValueBuiltin -> {
        // 内建只需要「输出 / 报错 / 调闭包」三件事，`Env` 本身就是这个宿主。
        builtin(callee.which, args, span, env)
    }
    is ValueCtorRef -> {
        requireArity(env, span, "构造子 `${callee.variantName}`", callee.arity, args.size)
        ValueData(callee.typeName, callee.tag, callee.variantName, args)
    }
    else -> env.trap("这里不是函数，而是 ${valueTypeName(callee)}", span)
}

fun requireArity(env: Env, span: Span?, what: String, need: Int, got: Int) {
    if (got != need) env.trap("$what 需要 $need 个参数，实际给了 $got 个", span)
}

/**
 * 发起一次 Lumi 调用。仅 [ValueClosure] 抬高深度；内建 / 构造子不计深度。
 */
internal fun callLumi(
    callee: Value,
    args: List<Value>,
    span: Span?,
    env: Env,
    label: String,
): Value? {
    if (callee !is ValueClosure) {
        return apply(callee, args, span, env)
    }
    if (env.depth >= LUMI_MAX_DEPTH) env.trap("调用栈过深（可能是无限递归）", span)
    env.stack.add(Frame(label, span))
    try {
        return apply(callee, args, span, env)
    } finally {
        env.stack.removeAt(env.stack.size - 1)
    }
}

// ================================================================ 模式匹配

/** 这个模式里有没有 `val` 绑定；没有就可以拿 `null` 当绑定表，免去一次分配。 */
internal fun hasBind(p: CorePattern): Boolean = when (p) {
    is CorePatBind -> true
    is CorePatCtor -> p.args.any { hasBind(it) }
    else -> false
}

internal fun matchPattern(p: CorePattern, v: Value, binds: MutableMap<Int, Value>?): Boolean = when (p) {
    is CorePatWild -> true
    is CorePatBind -> {
        binds?.put(p.slot, v)
        true
    }
    is CorePatLit -> valuesEqual(literal(p.value), v)
    is CorePatCtor -> v is ValueData && v.tag == p.tag && v.typeName == p.typeName && matchAll(p.args, v.fields, binds)
}

internal fun matchAll(ps: List<CorePattern>, vs: List<Value>, binds: MutableMap<Int, Value>?): Boolean =
    ps.size == vs.size && ps.indices.all { matchPattern(ps[it], vs[it], binds) }
