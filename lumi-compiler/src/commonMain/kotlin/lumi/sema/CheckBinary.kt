package lumi.sema

import lumi.ast.*
import lumi.core.*
import lumi.diag.Span

/** 二元运算符与 `alt`。 */
// ---------------------------------------------------------------- 运算符

internal fun checkBinary(s: Sema, e: AstBinary, env: Scope): CoreExpr {
    val left = checkExpr(s, e.left, env)
    return when (e.op) {
        // `and` / `or` 短路：降级成 `if`，只求值需要的一侧。
        AstBinaryOp.AND, AstBinaryOp.OR -> checkShortCircuit(s, e, left, env)
        AstBinaryOp.ALT -> checkAlt(s, e, left, env)
        else -> {
            val right = checkExpr(s, e.right, env)
            lowerBinary(s, e.op, left, right, e.span, env.module)
        }
    }
}

private fun checkShortCircuit(s: Sema, e: AstBinary, left: CoreExpr, env: Scope): CoreExpr {
    requireUnify(s, TypeBool, left.type, e.left.span, "`${e.op.symbol}` 的左侧")
    val right = checkExpr(s, e.right, env)
    requireUnify(s, TypeBool, right.type, e.right.span, "`${e.op.symbol}` 的右侧")
    val short = coreBoolLit(e.op == AstBinaryOp.OR, e.span)
    return if (e.op == AstBinaryOp.AND) CoreIf(left, right, short, TypeBool, e.span)
    else CoreIf(left, short, right, TypeBool, e.span)
}

/**
 * 非短路二元运算的降级表：内建相等 / 比较 / 算术的对偶与取反都写成数据。
 * `and` / `or` / `alt` 有自己的控制流，不进这张表。
 */
private sealed interface BinaryLower

private class EqLower(val symbol: String, val negate: Boolean = false) : BinaryLower

private class CompareLower(val op: CoreOp, val symbol: String, val swap: Boolean = false) : BinaryLower

private class ArithLower(val op: CoreOp, val symbol: String) : BinaryLower

private val BINARY_LOWER: Map<AstBinaryOp, BinaryLower> = mapOf(
    AstBinaryOp.ADD to ArithLower(CoreOp.ADD, "+"),
    AstBinaryOp.MUL to ArithLower(CoreOp.MUL, "*"),
    AstBinaryOp.SUB to ArithLower(CoreOp.SUB, "-"),
    AstBinaryOp.DIV to ArithLower(CoreOp.DIV, "/"),
    AstBinaryOp.MOD to ArithLower(CoreOp.MOD, "%"),
    AstBinaryOp.EQ to EqLower("=="),
    AstBinaryOp.NE to EqLower("!=", negate = true),
    // `>` 仍是对调后的 `<`（对 NaN 仍为 false）。
    // `<=` / `>=` 必须发独立原语：若写成 `not (b < a)`，NaN 会得到 true（IEEE 要求 false）。
    AstBinaryOp.LT to CompareLower(CoreOp.LT, "<"),
    AstBinaryOp.GT to CompareLower(CoreOp.LT, ">", swap = true),
    AstBinaryOp.LE to CompareLower(CoreOp.LE, "<="),
    AstBinaryOp.GE to CompareLower(CoreOp.LE, ">=", swap = true),
)

private fun lowerBinary(
    s: Sema,
    op: AstBinaryOp,
    left: CoreExpr,
    right: CoreExpr,
    span: Span,
    module: String,
): CoreExpr {
    val rule = BINARY_LOWER.getValue(op)
    val (a, b) = if (rule is CompareLower && rule.swap) right to left else left to right
    val core = when (rule) {
        is EqLower -> equalityOp(s, a, b, span, rule.symbol, module)
        is CompareLower -> compareOp(s, rule.op, a, b, span, rule.symbol)
        is ArithLower -> arithOp(s, rule.op, a, b, span, rule.symbol)
    }
    return if (rule is EqLower && rule.negate) notCore(core, span) else core
}

/** `lhs alt rhs`：`Some(v)` 得 `v`，`None` 才求值右边。 */
internal fun checkAlt(s: Sema, e: AstBinary, left: CoreExpr, env: Scope): CoreExpr {
    val result = s.freshVar()
    val payload = expectOptionPayload(
        s,
        left.type,
        e.left.span,
        "`alt` 左边必须是 `Option`，这里是 ${showTy(s, left.type)}",
    )
    requireUnify(s, result, payload, e.left.span, "`alt` 的左侧")
    val right = checkExpr(s, e.right, env)
    requireUnify(s, result, right.type, e.span, "`alt` 的右侧")
    val slot = s.allocSlot()
    val someType = TypeAdt(OPTION_KEY, "Option", listOf(payload))
    return CoreMatch(
        left,
        listOf(
            CoreArm(CorePatCtor("Option", 0, "Some", listOf(CorePatBind(slot, "value", payload)), someType), CoreLocalGet(slot, "value", payload, e.span)),
            CoreArm(CorePatCtor("Option", 1, "None", emptyList(), someType), right),
        ),
        result,
        e.span,
    )
}
