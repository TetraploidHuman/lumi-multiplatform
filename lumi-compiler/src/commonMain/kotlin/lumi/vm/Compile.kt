package lumi.vm

import lumi.core.*
import lumi.diag.Span
import lumi.eval.literalValue
import lumi.eval.*

/** Core → [VmModule]。 */
fun compile(program: CoreProgram): VmModule {
    val c = Compiler()
    // 先编译全部顶层绑定，protos/constants 等表才是完整的。
    val inits = program.globals.map { g -> g.id to c.compileChunk(g.name, g.body) }
    return VmModule(
        protos = c.protos.toList(),
        constants = c.constants.toList(),
        builtins = c.builtins.toList(),
        ctors = c.ctors.toList(),
        protoByLambda = c.protoByLambda.toMap(),
        inits = inits,
        entryGlobal = program.entryGlobal,
        globalNames = program.globals.associate { it.id to it.name },
    )
}

internal class Compiler {
    val constants = ArrayList<Value>()
    private val constKeys = HashMap<String, Int>()
    val builtins = ArrayList<Builtin>()
    private val builtinIndex = HashMap<String, Int>()
    val ctors = ArrayList<CtorInfo>()
    private val ctorIndex = HashMap<String, Int>()
    val protos = ArrayList<Proto>()
    val protoByLambda = HashMap<CoreLambda, Int>()

    fun constIndex(v: Value): Int {
        val key = constKey(v)
        constKeys[key]?.let { return it }
        val i = constants.size
        if (i > 0xFFFF) throw VmCodeLimit("常量表过大（上限 65536 项）")
        constants.add(v)
        constKeys[key] = i
        return i
    }

    fun constLit(lit: CoreLiteral): Int = constIndex(literalValue(lit))

    fun builtinIdx(name: String): Int {
        builtinIndex[name]?.let { return it }
        val which = builtinFromId(name) ?: error("未登记的内建函数 `$name`")
        val i = builtins.size
        if (i > 0xFFFF) throw VmCodeLimit("内建表过大（上限 65536 项）")
        builtins.add(which)
        builtinIndex[name] = i
        return i
    }

    fun ctorIdx(typeName: String, tag: Int, variantName: String, arity: Int): Int {
        val key = "$typeName#$tag#$variantName#$arity"
        ctorIndex[key]?.let { return it }
        val i = ctors.size
        // CONS / CHECK_CTOR 把下标放在 8-bit 操作数里。
        if (i > 255) throw VmCodeLimit("构造子表过大（当前指令编码上限 255）")
        ctors.add(CtorInfo(typeName, tag, variantName, arity))
        ctorIndex[key] = i
        return i
    }

    /** 顶层绑定 / 任意表达式 chunk：零参，结果 RETURN。 */
    fun compileChunk(name: String, body: CoreExpr): Int {
        val slots = HashSet<Int>()
        collectSlots(body, slots)
        return emitProto(name, lambda = null, body = body, span = body.span, slots = slots)
    }

    fun compileLambda(lam: CoreLambda, name: String): Int {
        protoByLambda[lam]?.let { return it }
        val slots = HashSet<Int>()
        for (p in lam.params) slots.add(p.slot)
        for (cap in lam.captures) slots.add(cap.targetSlot)
        collectSlots(lam.body, slots)
        val idx = emitProto(name, lam, lam.body, lam.span, slots)
        protoByLambda[lam] = idx
        return idx
    }

    /**
     * 一个 Proto 的公共骨架：建寄存器映射、发函数体、补 RETURN。
     *
     * [slots] 必须已含参数与捕获的 target slot；寄存器编号只由排序后的 slot 集合决定，
     * 因此与调用方是不是闭包无关。
     */
    private fun emitProto(
        name: String,
        lambda: CoreLambda?,
        body: CoreExpr,
        span: Span?,
        slots: Set<Int>,
    ): Int {
        val alloc = RegAlloc(slots)
        val params = lambda?.params ?: emptyList()
        val paramRegs = IntArray(params.size) { alloc.reg(params[it].slot) }
        // captures 的 sourceReg 在创建点才知道；这里先留 -1，由 emitClosure 用父帧补上。
        val captures: List<VmCapture> = lambda?.captures?.map { cap ->
            VmCapture(
                sourceReg = -1,
                sourceSlot = cap.sourceSlot,
                targetSlot = cap.targetSlot,
                targetReg = alloc.reg(cap.targetSlot),
            )
        } ?: emptyList()
        val buf = CodeBuf()
        val emit = ProtoEmit(this, alloc, buf, name)
        val dest = alloc.temp()
        emit.expr(body, dest)
        buf.emit(Op.RETURN, dest, span = span)
        return finishProto(name, lambda, alloc, paramRegs, captures, buf)
    }

    /**
     * 在父帧发出 CLOSURE：先确保子 Proto 存在，再按父 [RegAlloc] 填好 sourceReg。
     *
     * 子 Proto 沿用父帧的名字：Proto 名字就是**顶层绑定的名字**（`Demo.square`），
     * 调用栈因此显示 `Demo.square`，而不是 `Demo.square.<闭包>.<闭包>` 这种按嵌套层数
     * 越叠越长的后缀。嵌套闭包属于同一个绑定，报错时看到绑定名就够定位了。
     */
    fun emitClosure(parent: ProtoEmit, lam: CoreLambda, dest: Int, span: Span?) {
        val protoIdx = compileLambda(lam, parent.name)
        val child = protos[protoIdx]
        val fixed = child.captures.mapIndexed { i, cap ->
            val srcSlot = lam.captures[i].sourceSlot
            VmCapture(
                sourceReg = parent.alloc.reg(srcSlot),
                sourceSlot = srcSlot,
                targetSlot = cap.targetSlot,
                targetReg = cap.targetReg,
            )
        }
        protos[protoIdx] = child.withCaptures(fixed)
        parent.buf.emitBx(Op.CLOSURE, dest, protoIdx, span)
    }

    private fun finishProto(
        name: String,
        lambda: CoreLambda?,
        alloc: RegAlloc,
        paramRegs: IntArray,
        captures: List<VmCapture>,
        buf: CodeBuf,
    ): Int {
        val idx = protos.size
        protos.add(
            Proto(
                index = idx,
                name = name,
                lambda = lambda,
                regCount = alloc.regCount(),
                paramRegs = paramRegs,
                captures = captures,
                code = buf.code.toLongArray(),
                spans = buf.spans.toTypedArray(),
            ),
        )
        return idx
    }
}

/** 同一 Proto 换一份捕获表（`sourceReg` 只有父帧看得见，创建闭包时才补）。 */
private fun Proto.withCaptures(captures: List<VmCapture>): Proto =
    Proto(index, name, lambda, regCount, paramRegs, captures, code, spans)

/** 常量表去重键；函数值不进池（闭包用 CLOSURE 指令）。 */
private fun constKey(v: Value): String = when (v) {
    is ValueInt -> "i:${v.value}"
    is ValueFloat -> "f:${v.value.toBits()}"
    is ValueBool -> "b:${v.value}"
    is ValueChar -> "c:${v.value.code}"
    is ValueString -> "s:${v.value}"
    ValueUnit -> "u"
    else -> "x:${v.hashCode()}"
}

internal class CodeBuf {
    val code = ArrayList<Long>()
    val spans = ArrayList<Span?>()

    fun pc(): Int = code.size

    fun emit(op: Int, a: Int = 0, b: Int = 0, c: Int = 0, span: Span? = null) {
        code.add(packABC(op, a, b, c))
        spans.add(span)
    }

    fun emitBx(op: Int, a: Int, bx: Int, span: Span? = null) {
        code.add(packABx(op, a, bx))
        spans.add(span)
    }

    /**
     * 发一条跳转占位指令，返回指令下标；目标由 [patch] 回填成绝对 PC。
     */
    fun emitJump(op: Int, a: Int = 0, span: Span? = null): Int {
        val at = code.size
        code.add(packABx(op, a, 0))
        spans.add(span)
        return at
    }

    fun patch(at: Int, targetPc: Int) {
        val ins = code[at]
        val op = unpackOp(ins)
        val a = unpackA(ins)
        code[at] = packABx(op, a, targetPc)
    }
}

internal class LoopLabels(
    var continuePc: Int,
    val breakPatches: ArrayList<Int> = ArrayList(),
    val continuePatches: ArrayList<Int> = ArrayList(),
)

internal class ProtoEmit(
    val compiler: Compiler,
    val alloc: RegAlloc,
    val buf: CodeBuf,
    val name: String,
    val loops: ArrayList<LoopLabels> = ArrayList(),
)
