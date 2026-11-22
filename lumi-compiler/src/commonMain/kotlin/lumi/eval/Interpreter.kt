package lumi.eval

import lumi.core.*
import lumi.diag.Span
import lumi.platform.Console

/** 运行时错误。触发点立即 trap，并带上**那一刻**的调用栈（§2.4）。 */
class LumiTrap(message: String, val span: Span?, val frames: List<String>) : RuntimeException(message)

/**
 * 调用栈上的一层。
 *
 * **不预先拼成字符串**：渲染要走 `Span.toString()`，而行列号是两次二分查找。每次函数调用
 * 都算一遍纯属浪费——绝大多数调用永远不会 trap。存 `(label, span)`，真要打印时才 [render]。
 *
 * [span] 是**调用点**：`main` 调 `f`、`f` 又调 `g` 时，栈里能看到两条调用语句各自的位置，
 * 而不是三个函数声明的行号。
 */
class Frame(val label: String, val span: Span?) {
    fun render(): String = span?.let { "$label ($it)" } ?: label
    override fun toString(): String = render()
}

/**
 * 控制流信号。
 *
 * 求值成功时直接返回值（`Value?` 非空）；只有 `break` / `continue` / `return` 才产生一个
 * 信号，暂存在 [Env.pending] 里，像普通错误码一样沿着求值结果往上传，谁能处理谁取走——
 * 这正是 Lumi 里 `match` 一个 `type` 的写法，也不必跟 `try/finally` 打交道。
 *
 * 值不包信号、信号不包值：两者走不同通道，热路径上的每个表达式因此少一次分配。
 */
sealed interface Flow

class FlowReturn(val value: Value) : Flow

object FlowBreak : Flow

object FlowContinue : Flow

/**
 * 一帧的槽位表。
 *
 * 槽位号由 sema 全局分配、整体稀疏；但一帧通常只有几个槽位，线性查两张小数组比
 * 哈希表快，也不会为 Int 键装箱。长函数体超出初始容量时才扩容。
 */
class Slots {
    // 从空表开始长：零槽位的帧（如 `main`）不分配数组，多数帧只有一两个槽位。
    private var keys = IntArray(0)
    private var values: Array<Value?> = arrayOfNulls(0)
    private var size = 0

    fun get(id: Int): Value? {
        val ks = keys
        val vs = values
        for (i in 0 until size) if (ks[i] == id) return vs[i]
        return null
    }

    fun set(id: Int, value: Value) {
        val ks = keys
        val vs = values
        for (i in 0 until size) if (ks[i] == id) {
            vs[i] = value
            return
        }
        if (size == ks.size) grow()
        keys[size] = id
        values[size] = value
        size++
    }

    private fun grow() {
        val next = if (keys.isEmpty()) 4 else keys.size * 2
        keys = keys.copyOf(next)
        values = values.copyOf(next)
    }
}

/**
 * 解释器的全部状态（可变）。
 *
 * - 随求值变化的部分：[slots] / [refs]（当前帧）、[globals]（全局表，整场共享）；
 * - 整场运行不变的部分：[console]；
 * - 调用栈 [stack] 与帧无关地共享：进入闭包体只换 [slots]，不复制状态。
 *
 * 求值函数就地修改 [Env] 并返回结果；控制流信号暂存在 [pending] 里。
 * 闭包调用会新建一个帧内 [Env]（新的 [slots]/[refs]），所以调用者的槽位不会被看到，
 * 也不需要退出时把状态「还原」回去。
 */
class Env(
    val globals: MutableMap<Int, Value>,
    val console: Console,
    /** 调用栈，最内层在末尾。整场运行共享一份。 */
    val stack: ArrayList<Frame> = ArrayList(),
) : TrapSink, BuiltinHost {
    /** 当前帧的槽位。 */
    var slots: Slots = Slots()

    /** 待处理的控制流信号；正常求值结束时为 null。只在 [raise] / [takeFlow] 两处读写。 */
    var pending: Flow? = null

    /** 尚未初始化的 letrec 盒子（按槽位号）；只属于当前帧。绝大多数帧没有，用到才分配。 */
    var refs: MutableMap<Int, ValueRef>? = null

    /** 当前深度 = 用户闭包调用层数。 */
    val depth: Int get() = stack.size

    fun slot(id: Int, span: Span?): Value {
        val v = slots.get(id) ?: trap("变量尚未初始化（槽位 $id）", span)
        return if (v is ValueRef) v.value ?: trap("变量尚未初始化（槽位 $id）", span) else v
    }

    /** 写入当前帧的槽位；前向递归的盒子在这里填上。 */
    fun setSlot(id: Int, value: Value) {
        refs?.get(id)?.value = value
        slots.set(id, value)
    }

    fun addRef(id: Int, ref: ValueRef) {
        val table = refs ?: HashMap<Int, ValueRef>().also { refs = it }
        table[id] = ref
    }

    /** 记下一个控制流信号，返回 `null` 让调用者用 `?:` 往上传。 */
    fun raise(signal: Flow): Value? {
        pending = signal
        return null
    }

    /** 取走最近的信号（调用者已按信号类型处理完）。 */
    fun takeFlow(): Flow {
        val signal = checkNotNull(pending) { "控制流信号缺失：解释器不变量被破坏" }
        pending = null
        return signal
    }

    /** 出错时打印用的调用栈（最内层在前）。只在 trap 路径调用，渲染开销不落在热路径上。 */
    fun frames(): List<String> = stack.asReversed().map { it.render() }

    override fun trap(message: String, span: Span?): Nothing = throw LumiTrap(message, span, frames())

    // 内建宿主只需要「输出 / 读入 / 调闭包」三件事；Env 直接实现，省掉每次内建调用的一次包装。
    override fun writeLine(text: String) = console.writeLine(text)

    override fun write(text: String) = console.write(text)

    override fun readLine(): String? = console.readLine()

    override fun call(callee: Value, args: List<Value>, span: Span?): Value {
        val label = if (callee is ValueClosure) callee.name else "<闭包>"
        return callLumi(callee, args, span, this, label)
            ?: trap("闭包回调里出现了控制流信号", span)
    }
}

/**
 * ============================ 树遍历解释器 ============================
 *
 * 它最直白：Core IR 的每个节点对应一小段直接求值逻辑，语义一目了然，
 * 也没有「指令编错了」这类间接错误。
 */

/** 执行整个程序；返回进程退出码（0 表示成功）。 */
fun runProgram(program: CoreProgram, console: Console): Int {
    val env = Env(HashMap(), console)
    return try {
        // 顶层绑定按依赖顺序求值（sema 产出的 globals 列表顺序），与类型推断分组一致。
        // 相互递归的闭包只在调用时查全局表，初始化时不必对方已求值完毕。
        for (g in program.globals) bindGlobal(g, env)
        runEntry(env, program)
        0
    } catch (trap: LumiTrap) {
        report(trap, env, console)
        1
    } catch (failure: Throwable) {
        // 不是 Lumi trap 的失败基本都是宿主层面的（最典型的是把宿主栈打满）。
        // 这里给一句可读的话，而不是把宿主的崩溃转储糊到用户脸上。
        // 注意不用 `StackOverflowError`：它不在 Kotlin 公共子集里。
        report(LumiTrap(internalErrorMessage(failure), null, env.frames()), env, console)
        1
    }
}

/** 求值一个顶层绑定，并把结果并入全局表。 */
private fun bindGlobal(g: CoreGlobal, env: Env) {
    val value = eval(g.body, env) ?: env.trap("顶层绑定的求值产生了控制流信号", null)
    env.globals[g.id] = value
}

/**
 * 从全局表里取出并校验入口 `main`（两个执行器共用这一份文案与规则）。
 *
 * 返回的闭包保证是零参函数；不满足时通过 [trap] 立即中止。
 */
internal fun entryClosure(entryId: Int?, globals: Map<Int, Value>, trap: TrapSink): ValueClosure {
    val entry = entryId ?: trap.trap("程序里没有 `val main = { … }` 入口（§2.2）", null)
    val main = globals[entry] ?: trap.trap("`main` 尚未初始化", null)
    if (main !is ValueClosure || main.lambda.params.isNotEmpty()) {
        trap.trap("`main` 必须是零参函数，写成 `val main = { … }`（§2.2）", null)
    }
    return main
}

internal fun runEntry(env: Env, program: CoreProgram) {
    val main = entryClosure(program.entryGlobal, env.globals, env)
    env.stack.add(Frame("main", null))
    try {
        apply(main, emptyList(), null, env)
    } finally {
        env.stack.removeAt(env.stack.size - 1)
    }
}

/** 宿主级失败的统一渲染（树遍历与 VM 共用），避免两边文案漂移。 */
internal fun internalErrorMessage(failure: Throwable): String {
    val kind = failure::class.simpleName ?: "未知错误"
    val message = failure.message.orEmpty()
    // Kotlin/JVM 用 StackOverflowError；Kotlin/Wasm 的深递归先撞上
    // JavaScript 引擎的栈上限（RangeError，`simpleName` 拿不到），文案统一成同一句。
    return if (kind == "StackOverflowError" || message.contains("Maximum call stack size exceeded")) {
        "调用栈过深（可能是无限递归）"
    } else {
        "内部错误 $kind" + (failure.message?.let { "：$it" } ?: "")
    }
}

/** 错误信息里最多打印多少层调用栈。 */
const val TRACE_LIMIT = 20

internal fun report(trap: LumiTrap, env: Env, console: Console) {
    // 从内到外打印（[frames] 最内层在前）；层数过多时只保留最内层的若干层。
    printTrap(console, trap, if (trap.frames.isNotEmpty()) trap.frames else env.frames())
}

/** 运行时错误打印：错误消息、出错位置、调用栈（最多 [TRACE_LIMIT] 层）。 */
internal fun printTrap(console: Console, trap: LumiTrap, frames: List<String>) {
    console.errorLine("运行时错误: ${trap.message}")
    if (trap.span != null) console.errorLine("  在 ${trap.span}")
    frames.take(TRACE_LIMIT).forEach { console.errorLine("  在 $it") }
    if (frames.size > TRACE_LIMIT) {
        console.errorLine("  …（调用栈共 ${frames.size} 层，只显示最内层 $TRACE_LIMIT 层）")
    }
}

internal fun labelOf(callee: CoreExpr): String = when (callee) {
    is CoreGlobalGet -> callee.name
    is CoreBuiltinRef -> callee.name
    is CoreLocalGet -> callee.name
    is CoreLambda -> "<闭包>"
    else -> "<调用>"
}
