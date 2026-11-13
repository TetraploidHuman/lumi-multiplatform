package lumi.eval

import lumi.core.Builtin
import lumi.diag.Span
import kotlin.math.abs

/**
 * 「能抛一个带 span 与调用栈的 trap」。
 *
 * 这是原语（算术 / 比较 / 内建）对宿主唯一的要求。[Env] 直接实现它，
 * 于是原语与内建实现不必再包一层 `Env`。
 */
interface TrapSink {
    fun trap(message: String, span: Span?): Nothing
}

/**
 * 内建实现真正需要宿主提供的三件事：**输出**、**报错**、**调闭包**。
 *
 * 早先内建直接吃整张 [Env]，于是复用同一份实现时，每次调用都要把 `globals` 复制进
 * `Env` 再复制回来。而内建从来不读全局表——它只用 `console`、`trap`、以及回调用户闭包。
 * 把这个依赖面显式写出来，实现就不必为状态搬运付钱。
 *
 * [Env] 直接实现这几件事，语义仍然只有 [builtin] 里那一处定义。
 */
interface BuiltinHost : TrapSink {
    fun writeLine(text: String)

    fun write(text: String)

    fun readLine(): String?

    /** 调用一个闭包值（`List.map` 这类高阶内建的回调），返回它的值。 */
    fun call(callee: Value, args: List<Value>, span: Span?): Value

    fun asBool(v: Value, span: Span?): Boolean =
        if (v is ValueBool) v.value else trap("期望 Bool，实际是 ${valueTypeName(v)}", span)
}

/**
 * 把 [PrimitiveTrap]（溢出 / 除零）转成带 span 与调用栈的 [LumiTrap]。
 *
 * 宿主只需要「能抛 trap」（[TrapSink]），[Env] 就满足，
 * 因此一个重载就够，调用点不必自己包 `try`。
 *
 * `inline`：每次整数运算都要走一次，不内联就得为每个 `+` 分配一个捕获 `body`/`sink`/`span`
 * 的闭包对象。`crossinline` 是因为 `body()` 在 `try` 里调用，不允许非局部返回。
 */
internal inline fun <T> rt(sink: TrapSink, span: Span?, crossinline body: () -> T): T =
    try {
        body()
    } catch (t: PrimitiveTrap) {
        sink.trap(t.message ?: "", span)
    }

/**
 * 内建函数实现。
 *
 * 名字 → [Builtin] 的解析**不在这里**：调用方拿到的已经是枚举成员（见 [ValueBuiltin]），
 * 于是分派是一次整数跳转表，而不是每次调用重算一遍字符串哈希再查 Map。
 *
 * 参数提取与成组逻辑放在下面的私有函数里，分派本身保持一行一支，便于逐条核对。
 */
internal fun builtin(which: Builtin, args: List<Value>, span: Span?, host: BuiltinHost): Value =
    when (which) {
        Builtin.Println -> {
            host.writeLine(showValue(args[0]))
            ValueUnit
        }
        Builtin.Print -> {
            host.write(showValue(args[0]))
            ValueUnit
        }
        Builtin.Show -> ValueString(showValue(args[0]))
        Builtin.ReadLine -> ValueString(host.readLine() ?: "")

        Builtin.Assert -> {
            if (!host.asBool(args[0], span)) host.trap("assert 失败", span)
            ValueUnit
        }
        Builtin.Panic -> host.trap(argString(args, 0, span, host), span)

        Builtin.ListOf -> ValueList(args)
        Builtin.ListRange -> listRange(args, span, host)
        Builtin.ListLen -> ValueInt(argList(args, 0, span, host).size.toLong())
        Builtin.ListIsEmpty -> ValueBool(argList(args, 0, span, host).isEmpty())
        Builtin.ListGet -> listGet(args, span, host)
        Builtin.ListSet -> listSet(args, span, host)
        Builtin.ListFirst -> {
            val xs = argList(args, 0, span, host)
            if (xs.isEmpty()) noneValue() else someValue(xs[0])
        }
        Builtin.ListConcat -> ValueList(argList(args, 0, span, host) + argList(args, 1, span, host))
        Builtin.ListReverse -> ValueList(argList(args, 0, span, host).reversed())
        Builtin.ListMap -> ValueList(mapList(argList(args, 0, span, host), args[1], span, host))
        Builtin.ListFilter -> listFilter(args, span, host)
        Builtin.ListFold -> listFold(args, span, host)
        Builtin.ListAny -> listHolds(argList(args, 0, span, host), args[1], span, host, early = true)
        Builtin.ListAll -> listHolds(argList(args, 0, span, host), args[1], span, host, early = false)

        Builtin.StringConcat -> ValueString(args.joinToString("") { showValue(it) })
        Builtin.StringLen -> ValueInt(argString(args, 0, span, host).length.toLong())
        Builtin.StringCharAt -> stringCharAt(args, span, host)

        Builtin.IntToFloat -> ValueFloat(argInt(args, 0, span, host).toDouble())
        Builtin.IntAbs -> ValueInt(rt(host, span) { lumiAbs(argInt(args, 0, span, host)) })
        Builtin.IntToChar -> ValueChar(rt(host, span) { lumiToChar(argInt(args, 0, span, host)) })

        Builtin.FloatToInt -> ValueInt(rt(host, span) { lumiToInt(argFloat(args, 0, span, host)) })
        Builtin.FloatAbs -> ValueFloat(abs(argFloat(args, 0, span, host)))

        Builtin.CharToInt -> ValueInt(argChar(args, 0, span, host).code.toLong())

        Builtin.OptionShow -> ValueString(optionText(args[0]))
        Builtin.OptionIsSome -> ValueBool(isOptionTag(args[0], 0))
        Builtin.OptionIsNone -> ValueBool(isOptionTag(args[0], 1))
        Builtin.OptionMap -> optionMap(args, span, host)

    }

// ================================================================ 参数提取
// 越界与类型错误统一走 `host.trap`，文案与旧的局部取参函数逐字一致。

private fun argString(args: List<Value>, i: Int, span: Span?, host: BuiltinHost): String =
    (args.getOrNull(i) as? ValueString)?.value ?: host.trap("参数 $i 应为 String", span)

private fun argInt(args: List<Value>, i: Int, span: Span?, host: BuiltinHost): Long =
    (args.getOrNull(i) as? ValueInt)?.value ?: host.trap("参数 $i 应为 Int", span)

private fun argFloat(args: List<Value>, i: Int, span: Span?, host: BuiltinHost): Double =
    (args.getOrNull(i) as? ValueFloat)?.value ?: host.trap("参数 $i 应为 Float64", span)

private fun argBool(args: List<Value>, i: Int, span: Span?, host: BuiltinHost): Boolean =
    (args.getOrNull(i) as? ValueBool)?.value ?: host.trap("参数 $i 应为 Bool", span)

private fun argChar(args: List<Value>, i: Int, span: Span?, host: BuiltinHost): Char =
    (args.getOrNull(i) as? ValueChar)?.value ?: host.trap("参数 $i 应为 Char", span)

private fun argList(args: List<Value>, i: Int, span: Span?, host: BuiltinHost): List<Value> =
    (args.getOrNull(i) as? ValueList)?.items ?: host.trap("参数 $i 应为 List", span)

// ================================================================ 成组逻辑

private fun listRange(args: List<Value>, span: Span?, host: BuiltinHost): Value {
    val xs = rt(host, span) {
        lumiRange(
            argInt(args, 0, span, host),
            argInt(args, 1, span, host),
            argBool(args, 2, span, host),
            argInt(args, 3, span, host),
            argBool(args, 4, span, host),
        )
    }
    return ValueList(xs.map { ValueInt(it) })
}

private fun listGet(args: List<Value>, span: Span?, host: BuiltinHost): Value {
    val xs = argList(args, 0, span, host)
    val i = asIndex(argInt(args, 1, span, host), xs.size, "List", span, host)
    return xs[i]
}

private fun listSet(args: List<Value>, span: Span?, host: BuiltinHost): Value {
    val xs = argList(args, 0, span, host)
    val i = asIndex(argInt(args, 1, span, host), xs.size, "List", span, host)
    val copy = xs.toMutableList()
    copy[i] = args[2]
    return ValueList(copy)
}

private fun stringCharAt(args: List<Value>, span: Span?, host: BuiltinHost): Value {
    val s = argString(args, 0, span, host)
    val i = asIndex(argInt(args, 1, span, host), s.length, "字符串", span, host)
    return ValueChar(s[i])
}

private fun listFilter(args: List<Value>, span: Span?, host: BuiltinHost): Value {
    val f = args[1]
    return ValueList(
        foldList(argList(args, 0, span, host), host, ArrayList<Value>()) { acc, item, h ->
            val kept = h.call(f, listOf(item), span)
            if (h.asBool(kept, span)) acc.add(item)
            acc
        },
    )
}

private fun listFold(args: List<Value>, span: Span?, host: BuiltinHost): Value =
    foldList(argList(args, 0, span, host), host, args[1]) { a, item, h ->
        h.call(args[2], listOf(a, item), span)
    }

private fun optionMap(args: List<Value>, span: Span?, host: BuiltinHost): Value {
    val o = args[0] as? ValueData
    return if (o != null && o.typeName == "Option" && o.tag == 0) {
        someValue(host.call(args[1], listOf(o.fields[0]), span))
    } else {
        noneValue()
    }
}

// ================================================================ 公共小工具

/** [early] 为 true 时是 `any`（碰到 true 就停），否则是 `all`（碰到 false 就停）。 */
internal fun listHolds(items: List<Value>, pred: Value, span: Span?, host: BuiltinHost, early: Boolean): Value {
    for (item in items) {
        val tested = host.call(pred, listOf(item), span)
        if (host.asBool(tested, span) == early) return ValueBool(early)
    }
    return ValueBool(!early)
}

internal fun optionText(v: Value): String {
    val data = v as? ValueData
    if (data == null || data.typeName != "Option") return showValue(v)
    return when (data.tag) {
        0 -> "Some(${showValue(data.fields[0])})"
        1 -> "None"
        else -> showValue(v)
    }
}

/** 必须是 `Option` 且 tag 对上；其它 ADT 的 tag 0/1 不算 Some/None。 */
internal fun isOptionTag(v: Value, tag: Int): Boolean =
    v is ValueData && v.typeName == "Option" && v.tag == tag

internal fun someValue(v: Value) = ValueData("Option", 0, "Some", listOf(v))

internal fun noneValue() = ValueData("Option", 1, "None", emptyList())

/** 把语言里的 `Int` 下标收成宿主 `Int`；越界或超出宿主数组下标范围都 trap。 */
internal fun asIndex(i: Long, length: Int, what: String, span: Span?, host: BuiltinHost): Int =
    rt(host, span) { lumiIndex(i, length, what) }
