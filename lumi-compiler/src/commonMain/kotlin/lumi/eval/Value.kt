package lumi.eval

import lumi.diag.formatDouble

import lumi.core.Builtin
import lumi.core.CoreLambda

/**
 * Lumi 的运行时值。
 *
 * 值语义是这门语言的可观测契约（§2.1）：`==` 就是结构相等，`List.set` 产生新列表，
 * 积类型「更新」靠重新构造。
 *
 * 可变例外只有两处：
 * - [ValueClosure.captured]：§4.1 按创建时值拷贝的快照；每次调用再起帧，不写回这份表；
 * - [ValueRef]：仅前向 / 互递归「尚未初始化」的盒子，不是 `var` 共享格子。
 *
 * 形状与 Lumi 的 `type` 一一对应；运行时值本身无成员，显示由 [showValue] / 约定方法 `toString` 负责。
 */
sealed interface Value

class ValueInt(val value: Long) : Value

class ValueFloat(val value: Double) : Value

class ValueBool(val value: Boolean) : Value

class ValueChar(val value: Char) : Value

class ValueString(val value: String) : Value

object ValueUnit : Value

class ValueList(val items: List<Value>) : Value

/** 积类型与和类型的统一表示：[tag] 为 0 的积类型，或变体序号。 */
class ValueData(
    val typeName: String,
    val tag: Int,
    val variantName: String,
    val fields: List<Value>,
) : Value

/** 闭包：[captured] 是 §4.1 按创建时值拷贝进来的外层变量。 */
class ValueClosure(
    val lambda: CoreLambda,
    val captured: Map<Int, Value>,
    val name: String,
    /**
     * 字节码后端在 `CLOSURE` 时就知道的 Proto 下标，省掉每次调用一次查找。
     * 树遍历创建的闭包为 -1（它不查 Proto）。
     */
    val protoIdx: Int = -1,
) : Value

/**
 * 内建函数值。
 *
 * 身份是**枚举成员**而不是名字：名字解析是编译期的事，运行期只需要一个可比较 / 可分派的
 * 整数身份。早先这里存 `String`，于是每次调用都要重算一遍字符串哈希再查
 * `Map<String, Builtin>`。
 *
 * 同一个内建在整个程序里只有一个实例，调用时不需要分配。
 */
class ValueBuiltin(val which: Builtin) : Value {
    val name: String get() = which.id
}

/** 带载荷的构造子当作一等函数使用（`xs.map(Some)`）。 */
class ValueCtorRef(val typeName: String, val tag: Int, val variantName: String, val arity: Int) : Value

/** 前向递归槽位：闭包创建时尚无值，绑定完成后再填。 */
class ValueRef(var value: Value?) : Value

// ==================================================================== 值的结构操作

/**
 * 值的结构操作：相等、显示、类型名。
 *
 * 放在 eval 包而不是解释器里，是因为这些语义只该写一次，
 * 将来换执行方式时也必须保持一致——它们是「可观测语义契约」的落点。
 */

/** §2.1：结构相等；浮点遵循 IEEE 754，因此 NaN 与自身不等。 */
fun valuesEqual(a: Value, b: Value): Boolean {
    val av = if (a is ValueRef) a.value ?: return false else a
    val bv = if (b is ValueRef) b.value ?: return false else b
    return valuesEqualBody(av, bv)
}

private fun valuesEqualBody(a: Value, b: Value): Boolean = when {
    a is ValueInt && b is ValueInt -> a.value == b.value
    a is ValueFloat && b is ValueFloat -> a.value == b.value
    a is ValueBool && b is ValueBool -> a.value == b.value
    a is ValueChar && b is ValueChar -> a.value == b.value
    a is ValueString && b is ValueString -> a.value == b.value
    a is ValueList && b is ValueList -> sameItems(a.items, b.items)
    a is ValueData && b is ValueData ->
        a.typeName == b.typeName && a.tag == b.tag && sameItems(a.fields, b.fields)
    a is ValueUnit && b is ValueUnit -> true
    // 函数没有结构，只能按引用比较。
    else -> a === b
}

private fun sameItems(a: List<Value>, b: List<Value>): Boolean =
    a.size == b.size && a.indices.all { valuesEqual(a[it], b[it]) }

/** 用户可见的显示形式；`println`、插值、`show` 都走这里。 */
fun showValue(v: Value): String = when (v) {
    is ValueRef -> v.value?.let { showValue(it) } ?: "<未初始化>"
    is ValueInt -> v.value.toString()
    is ValueFloat -> formatDouble(v.value)
    is ValueBool -> v.value.toString()
    is ValueChar -> v.value.toString()
    is ValueString -> v.value
    is ValueList -> v.items.joinToString(", ", "[", "]") { showValue(it) }
    is ValueData -> {
        // 积类型：变体名 == 类型名；和类型：用变体名（不能仅凭 tag==0 判断，否则首个无载荷变体会显示成类型名）。
        val head = if (v.variantName == v.typeName) v.typeName else v.variantName
        if (v.fields.isEmpty()) head else head + "(" + v.fields.joinToString(", ") { showValue(it) } + ")"
    }
    is ValueClosure, is ValueBuiltin, is ValueCtorRef -> "<函数>"
    ValueUnit -> "()"
}

/** 值的运行时类型名，用于错误信息。 */
fun valueTypeName(v: Value): String = when (v) {
    is ValueRef -> v.value?.let { valueTypeName(it) } ?: "?"
    is ValueInt -> "Int"
    is ValueFloat -> "Float64"
    is ValueBool -> "Bool"
    is ValueChar -> "Char"
    is ValueString -> "String"
    is ValueList -> "List"
    is ValueData -> v.typeName
    is ValueClosure, is ValueBuiltin, is ValueCtorRef -> "Fn"
    ValueUnit -> "Unit"
}
