package lumi.eval

import lumi.core.CoreOp
import lumi.core.CoreOpExpr
import lumi.diag.Span

// ============================================================ 运行时原语

/**
 * 运行时原语。
 *
 * 解释器直接调用这里的 `Long` 运算（溢出、范围、下标）；语义只写这一次，
 * 将来换执行方式时也必须保持一致。`Option` 不在这里：它和用户定义的和类型
 * 一样由执行层自行构造。
 */

class PrimitiveTrap(message: String) : RuntimeException(message)

inline fun primitiveTrap(msg: String): Nothing = throw PrimitiveTrap(msg)

// 热路径内联：去掉调用开销，仍保留 §3.3 溢出 / 除零 trap。
inline fun lumiAdd(a: Long, b: Long): Long {
    val r = a + b
    if (((a xor r) and (b xor r)) < 0L) primitiveTrap("Int 溢出：$a + $b（§3.3 溢出 trap）")
    return r
}

inline fun lumiSub(a: Long, b: Long): Long {
    val r = a - b
    if (((a xor b) and (a xor r)) < 0L) primitiveTrap("Int 溢出：$a - $b（§3.3 溢出 trap）")
    return r
}

inline fun lumiMul(a: Long, b: Long): Long {
    val r = a * b
    val overflow = when {
        a == 0L || b == 0L -> false
        a == -1L && b == Long.MIN_VALUE -> true
        b == -1L && a == Long.MIN_VALUE -> true
        else -> r / a != b
    }
    if (overflow) primitiveTrap("Int 溢出：$a * $b（§3.3 溢出 trap）")
    return r
}

inline fun lumiDiv(a: Long, b: Long): Long {
    if (b == 0L) primitiveTrap("整数除以零（§2.4）")
    if (a == Long.MIN_VALUE && b == -1L) primitiveTrap("Int 溢出：$a / $b")
    return a / b
}

inline fun lumiMod(a: Long, b: Long): Long {
    if (b == 0L) primitiveTrap("整数取模的除数为零（§2.4）")
    // 商会溢出成不可表示的 2^63；与除法同一边界，不把余数当成 0。
    if (a == Long.MIN_VALUE && b == -1L) primitiveTrap("Int 溢出：$a % $b（§3.3 溢出 trap）")
    return a % b
}

inline fun lumiNeg(a: Long): Long {
    // 用括号把操作数括起来：`-(-9223372036854775808)` 比 `--9223…` 好读。
    if (a == Long.MIN_VALUE) primitiveTrap("Int 溢出：-($a)（§3.3 溢出 trap）")
    return -a
}

fun lumiAbs(x: Long): Long {
    if (x == Long.MIN_VALUE) primitiveTrap("Int 溢出：abs($x)")
    return kotlin.math.abs(x)
}

fun lumiToInt(x: Double): Long {
    // `Long.MAX_VALUE` 不能精确放进 Double，转出来是 2^63；大于等于这个值就不再是 Int。
    // 消息里不要插值 / 拼接 Double：各平台的默认显示不同（见 diag/Format.kt），
    // 这样写出来的诊断文案在 JVM 与 Wasm 上会不一致。
    if (!x.isFinite() || x < Long.MIN_VALUE.toDouble() || x >= Long.MAX_VALUE.toDouble()) {
        primitiveTrap("Float64.toInt：超出 Int 范围")
    }
    return x.toLong()
}

fun lumiToChar(c: Long): Char {
    if (c < 0L || c > Char.MAX_VALUE.code.toLong()) primitiveTrap("Int.toChar：码点 $c 超出 Char 范围")
    return c.toInt().toChar()
}

inline fun lumiIndex(i: Long, length: Int, what: String): Int {
    if (i < 0L || i >= length.toLong()) primitiveTrap("索引越界：$what 长度为 $length，访问了下标 $i（§2.4）")
    return i.toInt()
}

/** 递归 / 循环上限；测试与解释器共用，避免两处字面量各写各的。 */
const val LUMI_MAX_DEPTH = 4096
const val LUMI_MAX_LOOP = 1_000_000L
const val LUMI_MAX_RANGE = 10_000_000L

fun lumiRange(from: Long, to: Long, inclusive: Boolean, step: Long, stepSpecified: Boolean): List<Long> {
    val s = if (!stepSpecified) {
        if (from <= to) 1L else -1L
    } else {
        if (step == 0L) primitiveTrap("范围步长不能为 0")
        step
    }
    val count = lumiRangeCount(from, to, inclusive, s)
    if (count > LUMI_MAX_RANGE) primitiveTrap("List.range 的元素过多：$count（上限 $LUMI_MAX_RANGE）")
    val out = ArrayList<Long>(count.toInt())
    var cur = from
    val up = s > 0
    while (true) {
        val toward = if (up) cur < to else cur > to
        if (!toward && !(inclusive && cur == to)) break
        out.add(cur)
        val next = cur + s
        // 溢出：正步长回绕变小，负步长回绕变大。
        if (if (up) next < cur else next > cur) break
        cur = next
    }
    return out
}

fun lumiRangeCount(start: Long, end: Long, inclusive: Boolean, step: Long): Long {
    val up = step > 0L
    if (!inclusive && (if (up) end == Long.MIN_VALUE else end == Long.MAX_VALUE)) return 0L
    val last = if (inclusive) end else if (up) end - 1L else end + 1L
    if (if (up) start > last else start < last) return 0L
    val diff = if (up) last - start else start - last
    if (diff < 0L) return Long.MAX_VALUE
    return lumiRangeLen(diff, if (up) step else -step)
}

fun lumiRangeLen(diff: Long, stepAbs: Long): Long {
    val q = diff / stepAbs
    if (q > Long.MAX_VALUE - 1L) return Long.MAX_VALUE
    val count = q + 1L
    return if (count < 0L) Long.MAX_VALUE else count
}


// ================================================================ 原语

/**
 * 有序比较。[orEqual] 为 true 时是 `<=`。
 * 必须按具体数字类型用 `<` / `<=`，不能收成 `Comparable`：那会走 `compareTo`，
 * `NaN.compareTo(NaN) == 0` 会让 `NaN <= NaN` 错误地为 true。
 */
internal fun orderedCompare(a: Value, b: Value, span: Span?, env: TrapSink, orEqual: Boolean): Boolean = when {
    a is ValueInt && b is ValueInt -> if (orEqual) a.value <= b.value else a.value < b.value
    a is ValueFloat && b is ValueFloat -> if (orEqual) a.value <= b.value else a.value < b.value
    a is ValueChar && b is ValueChar -> if (orEqual) a.value <= b.value else a.value < b.value
    a is ValueString && b is ValueString -> if (orEqual) a.value <= b.value else a.value < b.value
    else -> env.trap("${valueTypeName(a)} 不支持比较大小", span)
}

/**
 * 一元原语（`!` / `-`），操作数已求值。
 *
 * 参数是裸 [Value] 而不是 `List<Value>`：这是最热的路径，
 * 每次 `i = i + 1` 都走一遍，不该为「统一签名」多摊一个 List。
 */
fun runUnary(op: CoreOp, a: Value, span: Span?, env: TrapSink): Value = when (op) {
    CoreOp.NOT -> ValueBool(!boolean(a, span, env))
    CoreOp.NEG -> when (a) {
        is ValueInt -> ValueInt(rt(env, span) { lumiNeg(a.value) })
        is ValueFloat -> ValueFloat(-a.value)
        else -> env.trap("`-` 只能用于数字", span)
    }
    else -> error("$op 不是一元原语")
}

/** 二元原语，操作数已求值。 */
fun runBinary(op: CoreOp, a: Value, b: Value, span: Span?, env: TrapSink): Value = when (op) {
    CoreOp.ADD, CoreOp.SUB, CoreOp.MUL, CoreOp.DIV, CoreOp.MOD -> arith(op, a, b, span, env)
    CoreOp.LT -> ValueBool(orderedCompare(a, b, span, env, orEqual = false))
    CoreOp.LE -> ValueBool(orderedCompare(a, b, span, env, orEqual = true))
    CoreOp.EQ -> ValueBool(valuesEqual(a, b))
    else -> error("$op 不是二元原语")
}

internal fun evalOp(e: CoreOpExpr, env: Env): Value? = evalValue(e.args[0], env) { a ->
    when (e.op) {
        CoreOp.NOT, CoreOp.NEG -> runUnary(e.op, a, e.span, env)
        else -> evalValue(e.args[1], env) { b -> runBinary(e.op, a, b, e.span, env) }
    }
}

internal fun arith(op: CoreOp, a: Value, b: Value, span: Span?, env: TrapSink): Value =
    if (a is ValueFloat || b is ValueFloat) arithFloat(op, a, b, span, env)
    else arithInt(op, a, b, span, env)

private fun arithFloat(op: CoreOp, a: Value, b: Value, span: Span?, env: TrapSink): Value {
    val x = toDouble(a, span, env)
    val y = toDouble(b, span, env)
    return when (op) {
        CoreOp.ADD -> ValueFloat(x + y)
        CoreOp.SUB -> ValueFloat(x - y)
        CoreOp.MUL -> ValueFloat(x * y)
        CoreOp.DIV -> ValueFloat(x / y)
        CoreOp.MOD -> ValueFloat(x % y)
        else -> env.trap("浮点不支持 ${op.name}", span)
    }
}

private fun arithInt(op: CoreOp, a: Value, b: Value, span: Span?, env: TrapSink): Value {
    val x = (a as? ValueInt)?.value ?: env.trap("`${op.name}` 需要数字，这里是 ${valueTypeName(a)}", span)
    val y = (b as? ValueInt)?.value ?: env.trap("`${op.name}` 需要数字，这里是 ${valueTypeName(b)}", span)
    return ValueInt(
        rt(env, span) {
            when (op) {
                CoreOp.ADD -> lumiAdd(x, y)
                CoreOp.SUB -> lumiSub(x, y)
                CoreOp.MUL -> lumiMul(x, y)
                CoreOp.DIV -> lumiDiv(x, y)
                CoreOp.MOD -> lumiMod(x, y)
                else -> env.trap("整数不支持 ${op.name}", span)
            }
        },
    )
}

internal fun toDouble(v: Value, span: Span?, env: TrapSink): Double = when (v) {
    is ValueInt -> v.value.toDouble()
    is ValueFloat -> v.value
    else -> env.trap("需要数字，这里是 ${valueTypeName(v)}", span)
}
