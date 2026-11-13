package lumi.vm

import lumi.core.*

/**
 * 后端的**编码上限**：指令的寄存器操作数有 16 位，一个函数最多 65536 个寄存器。
 *
 * 这是编译器限制而不是用户程序错误，因此单独成类：`runVm` 会把它渲染成
 * 「无法编译：…」，而不是「运行时错误：内部错误 IllegalArgumentException」。
 */
class VmCodeLimit(message: String) : RuntimeException(message)

/** 把一个 Proto 用到的 Core slot 收成稠密寄存器，并提供可回收的临时寄存器。 */
class RegAlloc(slots: Collection<Int>) {
    private val map = LinkedHashMap<Int, Int>()
    private var nextTemp: Int

    init {
        for (slot in slots.sorted()) map[slot] = map.size
        nextTemp = map.size
    }

    /** [reg] 是否可自由覆盖（临时区）。命名寄存器不在此列。 */
    fun isScratch(reg: Int): Boolean = reg >= map.size

    fun reg(slot: Int): Int =
        map[slot] ?: error("槽位 $slot 不在本 Proto 的寄存器映射里")

    /** 租一个临时寄存器。 */
    fun temp(): Int = window(1)

    /** 租一段连续寄存器，返回起始下标（供 CALL / CONS 参数窗口）。 */
    fun window(n: Int): Int {
        if (n < 0 || nextTemp + n > REG_LIMIT) throw VmCodeLimit(limitMessage(n))
        val start = nextTemp
        nextTemp += n
        return start
    }

    fun regCount(): Int = nextTemp

    private fun limitMessage(n: Int): String = when (n) {
        1 -> "表达式过深：单个函数需要超过 $REG_LIMIT 个寄存器（16 位操作数上限）；" +
            "请把表达式拆成几条绑定"
        else ->
            "一次调用 / 构造需要 $n 个并行活跃值，超过 VM 后端单个函数 $REG_LIMIT 个寄存器的上限；" +
                "请拆成多次调用"
    }

    private companion object {
        /** 16 位寄存器操作数：合法下标 0..65535。 */
        const val REG_LIMIT = 65536
    }
}

/** 收集 [e] 直接用到的局部位；嵌套 [CoreLambda] 的体属于子 Proto，不计入。 */
internal fun collectSlots(e: CoreExpr, into: MutableSet<Int>) {
    when (e) {
        is CoreLocalGet -> into.add(e.slot)
        is CoreLocalSet -> {
            into.add(e.slot)
            collectSlots(e.value, into)
        }
        is CoreLet -> {
            into.add(e.slot)
            collectSlots(e.value, into)
            collectSlots(e.body, into)
        }
        is CoreLambda -> Unit // 子 Proto
        is CoreForEach -> {
            into.add(e.variable.slot)
            collectSlots(e.list, into)
            collectSlots(e.body, into)
        }
        is CoreMatch -> {
            collectSlots(e.subject, into)
            for (arm in e.arms) {
                collectPatSlots(arm.pattern, into)
                collectSlots(arm.body, into)
            }
        }
        else -> for (kid in children(e)) collectSlots(kid, into)
    }
}

internal fun collectPatSlots(p: CorePattern, into: MutableSet<Int>) {
    when (p) {
        is CorePatBind -> into.add(p.slot)
        is CorePatCtor -> for (a in p.args) collectPatSlots(a, into)
        is CorePatWild, is CorePatLit -> Unit
    }
}
