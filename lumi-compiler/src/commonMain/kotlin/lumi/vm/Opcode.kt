package lumi.vm

import lumi.core.CoreOp

/**
 * 寄存器机指令编码。
 *
 * 一律 64-bit：`OP:8 | A:16 | B:16 | C:16`；需要大常量/跳转时用 `A + Bx(32)`
 * （B∥C 合成无符号 32-bit）。跳转目标为**绝对 PC**（指令下标）。
 *
 * 算术 / 比较只有一套**通用**指令：编译期不按类型选 opcode，运行时按值分派
 * （`ADD` 同时服务 Int / Float / String 的 `+`，`LT` 同时服务 Int / Float / Char / String）。
 *
 * **编号保持连续 0..26**（无空洞）。编号连续只为了**便于阅读与核对**，不是性能要求
 * （K/N 对 `when` 的分派是二分查找，紧凑与稀疏编号的差异在噪声内）。
 * 下面的分组顺序同时照顾局部性：最常用的在前。
 */
object Op {
    // ---- 数据搬运 ----
    const val MOVE = 0
    const val LOADK = 1
    const val LOADG = 2
    const val LOADB = 3
    const val LOAD_CTOR = 4
    const val LOAD_UNIT = 5

    // ---- 通用算术 / 比较（编译期类型未定，运行时判断）----
    const val ADD = 6
    const val SUB = 7
    const val MUL = 8
    const val DIV = 9
    const val MOD = 10
    const val NEG = 11
    const val NOT = 12
    const val LT = 13
    const val LE = 14
    const val EQ = 15

    // ---- 控制流 ----
    const val JMP = 16
    const val JT = 17
    const val JF = 18
    /** R[A] 为循环计数：若已 ≥ LUMI_MAX_LOOP 则 trap，否则自增（对齐树遍历 while）。 */
    const val LOOP_GUARD = 19

    // ---- 调用 ----
    const val CALL = 20
    const val RETURN = 21
    const val RETURN_U = 22

    // ---- 闭包 / 数据 ----
    const val CLOSURE = 23
    const val CONS = 24
    const val GET_FIELD = 25
    const val CHECK_CTOR = 26

    fun name(op: Int): String = when (op) {
        MOVE -> "MOVE"
        LOADK -> "LOADK"
        LOADG -> "LOADG"
        LOADB -> "LOADB"
        LOAD_CTOR -> "LOAD_CTOR"
        LOAD_UNIT -> "LOAD_UNIT"
        ADD -> "ADD"
        SUB -> "SUB"
        MUL -> "MUL"
        DIV -> "DIV"
        MOD -> "MOD"
        NEG -> "NEG"
        NOT -> "NOT"
        LT -> "LT"
        LE -> "LE"
        EQ -> "EQ"
        JMP -> "JMP"
        JT -> "JT"
        JF -> "JF"
        LOOP_GUARD -> "LOOP_GUARD"
        CALL -> "CALL"
        RETURN -> "RETURN"
        RETURN_U -> "RETURN_U"
        CLOSURE -> "CLOSURE"
        CONS -> "CONS"
        GET_FIELD -> "GET_FIELD"
        CHECK_CTOR -> "CHECK_CTOR"
        else -> "OP_$op"
    }
}

/**
 * 原语运算 → 通用 opcode（与 [coreOpOf] 互逆）。
 *
 * 算术 / 比较只有一套指令，编译期**不**按结果类型挑 I/F/C/S 变体：
 * 运行时由 `runBinary` / `runUnary` 按值分派。
 */
internal fun opcodeOf(op: CoreOp): Int = when (op) {
    CoreOp.ADD -> Op.ADD
    CoreOp.SUB -> Op.SUB
    CoreOp.MUL -> Op.MUL
    CoreOp.DIV -> Op.DIV
    CoreOp.MOD -> Op.MOD
    CoreOp.NEG -> Op.NEG
    CoreOp.NOT -> Op.NOT
    CoreOp.LT -> Op.LT
    CoreOp.LE -> Op.LE
    CoreOp.EQ -> Op.EQ
}

/**
 * opcode → 原语运算。**显式穷举**，不依赖编号顺序或偏移。
 *
 * 早先这里是 `CORE_OP_OF[op - Op.ADD]`（一张偏移表），隐含要求
 * `ADD..EQ` 连续且 `NEG`/`NOT` 紧邻；一旦重排 `Op` 编号就会静默算错
 * （实际踩到过「NEG 不是二元运算」）。显式 `when` 把这个隐式耦合去掉了。
 */
internal fun coreOpOf(op: Int): CoreOp = when (op) {
    Op.ADD -> CoreOp.ADD
    Op.SUB -> CoreOp.SUB
    Op.MUL -> CoreOp.MUL
    Op.DIV -> CoreOp.DIV
    Op.MOD -> CoreOp.MOD
    Op.NEG -> CoreOp.NEG
    Op.NOT -> CoreOp.NOT
    Op.LT -> CoreOp.LT
    Op.LE -> CoreOp.LE
    Op.EQ -> CoreOp.EQ
    else -> error("${Op.name(op)} 不是通用原语")
}

internal fun packABC(op: Int, a: Int, b: Int, c: Int): Long {
    require(op in 0..255 && a in 0..0xFFFF && b in 0..0xFFFF && c in 0..0xFFFF) {
        "操作数越界 op=$op a=$a b=$b c=$c"
    }
    return (op.toLong() shl 48) or (a.toLong() shl 32) or (b.toLong() shl 16) or c.toLong()
}

internal fun packABx(op: Int, a: Int, bx: Int): Long {
    require(op in 0..255 && a in 0..0xFFFF && bx >= 0) {
        "操作数越界 op=$op a=$a bx=$bx"
    }
    return (op.toLong() shl 48) or (a.toLong() shl 32) or (bx.toLong() and 0xFFFFFFFFL)
}

internal fun unpackOp(ins: Long): Int = ((ins ushr 48) and 0xFF).toInt()
internal fun unpackA(ins: Long): Int = ((ins ushr 32) and 0xFFFF).toInt()
internal fun unpackB(ins: Long): Int = ((ins ushr 16) and 0xFFFF).toInt()
internal fun unpackC(ins: Long): Int = (ins and 0xFFFF).toInt()
internal fun unpackBx(ins: Long): Int = (ins and 0xFFFFFFFFL).toInt()
