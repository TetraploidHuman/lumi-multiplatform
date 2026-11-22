package lumi.vm

import lumi.diag.Span
import lumi.eval.BuiltinHost
import lumi.eval.Env
import lumi.eval.LumiTrap
import lumi.eval.builtin
import lumi.eval.runBinary
import lumi.eval.runUnary
import lumi.platform.Console
import lumi.eval.LUMI_MAX_DEPTH
import lumi.eval.LUMI_MAX_LOOP
import lumi.eval.*

/**
 * 执行已编译的 [VmModule]。
 *
 * 闭包值仍是 [ValueClosure]：直接 `CALL` 与内建回调都查 [VmModule.protoByLambda]
 * 跑同一套 Proto，不再树遍历用户闭包体。
 *
 * `Vm` 自己就是内建函数的宿主（[BuiltinHost]）：内建只用输出 / 报错 / 调闭包三件事，
 * 所以不必为「复用同一份实现」把全局表搬进 `Env` 再搬回来。
 */
internal class Vm(
    val module: VmModule,
    val console: Console,
) : BuiltinHost {
    val globals = HashMap<Int, Value>()
    var refs: Map<Int, ValueRef> = emptyMap()

    /**
     * 调用栈：**只存 Proto 下标与展示名**（`-1` 表示内建回调这一层）。
     *
     * 99.99% 的调用永远不会 trap，所以热路径不为行号分配任何对象：每次调用只做
     * 几次数组写与一次已有字符串的引用拷贝，行号只在 [frames] 里（**只有出错才走**）才渲染。
     */
    private val callStack = IntArray(LUMI_MAX_DEPTH + 64)
    private val callLabels = arrayOfNulls<String>(LUMI_MAX_DEPTH + 64)
    private var top: Int = 0

    /** 每一层发起调用时的 `pc`，供 [frames] 定位到调用点的那条指令。 */
    private val callPc = IntArray(LUMI_MAX_DEPTH + 64)

    var depth: Int = 0

    override fun trap(message: String, span: Span?): Nothing =
        throw LumiTrap(message, span, frames())

    /**
     * 只在出错路径调用：还原可读的调用栈（最内层在前）。
     *
     * 每层显示「函数名 + 它在源码的哪一行把内层调起来」：位置取自**调用者**帧记下的
     * `callPc`，而不是本帧自己的 pc。这样最内层不会与 `printTrap` 打印的出错位置重复，
     * 输出也与树遍历解释器逐字节一致。
     */
    fun frames(): List<String> = (top - 1 downTo 0).map { i ->
        val idx = callStack[i]
        // 入口帧固定叫 `main`：解释器那边也是这么写的，两个后端的调用栈因此逐字相同。
        val name = when {
            i == 0 -> "main"
            idx >= 0 -> callLabels[i] ?: module.protos[idx].name
            else -> "<内建回调>"
        }
        val at = if (i > 0) module.protos[callStack[i - 1]].spans.getOrNull(callPc[i - 1]) else null
        if (at != null) "$name ($at)" else name
    }

    /** 压入一层调用帧（热路径：几次数组写，不分配）。 */
    fun pushFrame(protoIdx: Int, label: String) {
        if (top < callStack.size) {
            callStack[top] = protoIdx
            callLabels[top] = label
            top++
        }
        depth++
    }

    fun popFrame() {
        if (top > 0) {
            callLabels[top - 1] = null
            top--
        }
        depth--
    }

    /** 出错时把栈顶那层的 `pc` 记下来，用于渲染调用点。仅 `CALL` 前后写，不逐指令写。 */
    fun notePc(pc: Int) {
        if (top > 0) callPc[top - 1] = pc
    }

    inline fun reg(regs: Array<Value?>, i: Int, span: Span?): Value {
        val v = regs[i] ?: trap("寄存器 $i 尚未初始化", span)
        return if (v is ValueRef) v.value ?: trap("变量尚未初始化", span) else v
    }

    /** 写入寄存器；若原是 [ValueRef] 则回填（§ 前向 / 互递归）。 */
    inline fun store(regs: Array<Value?>, i: Int, value: Value) {
        val old = regs[i]
        if (old is ValueRef) old.value = value
        regs[i] = value
    }

    override inline fun asBool(v: Value, span: Span?): Boolean =
        if (v is ValueBool) v.value else trap("期望 Bool，实际是 ${valueTypeName(v)}", span)

    /**
     * 闭包对应的 Proto 下标。
     *
     * `CLOSURE` 指令在创建闭包时就把下标存进了 [ValueClosure.protoIdx]，
     * 所以正常路径上不需要再查 `protoByLambda` 这张表——它在每次调用上都要走一遍。
     * 树遍历创建的闭包（`protoIdx == -1`）才回退到查表。
     */
    fun protoOf(clo: ValueClosure, span: Span? = null): Int {
        if (clo.protoIdx >= 0) return clo.protoIdx
        return module.protoByLambda[clo.lambda] ?: trap("闭包没有对应的字节码 Proto", span)
    }

    /**
     * 内建函数需要的**输出 / 读输入 / 调闭包**。
     *
     * 不构造 `Env`：内建只用这三件事，`globals` / `slots` / `refs` 它们从来不看。
     * 早先这里走 `toEnv()`，一次调用就要 `globals.toMap()`（全表复制）+
     * `absorbEnv` 的 `clear()` + `putAll()`，代价与程序规模成正比、与业务量无关
     * ——`list` 基准里 2.4 万次回调全在付这笔钱。
     */
    override fun writeLine(text: String) {
        console.writeLine(text)
    }

    override fun write(text: String) {
        console.write(text)
    }

    override fun readLine(): String? = console.readLine()

    override fun call(callee: Value, args: List<Value>, span: Span?): Value =
        callValue(this, callee, args, span, labelOf(callee))
}

internal fun runModule(module: VmModule, console: Console) {
    val vm = Vm(module, console)
    try {
        for ((gid, protoIdx) in module.inits) {
            val value = execProto(vm, protoIdx, emptyList(), emptyMap(), module.globalNames[gid] ?: "<global>")
            vm.globals[gid] = value
        }
        val main = entryClosure(module.entryGlobal, vm.globals, vm)
        callValue(vm, main, emptyList(), null, "main")
    } catch (trap: LumiTrap) {
        throw trap
    } catch (failure: Throwable) {
        // 与树遍历解释器一致：宿主级失败也带上调用栈，便于定位。
        throw LumiTrap(internalErrorMessage(failure), null, vm.frames())
    }
}

/**
 * 执行一个 Proto，返回 RETURN 的值。
 * [captured]：Core targetSlot → 值（与 [ValueClosure.captured] 相同）。
 *
 * `args` 与 `argBase` 二选一：`CALL` 直接传「实参已在寄存器窗口里」的形式
 * （[argRegs] + [argBase]），省掉一次 `List<Value>` 打包；其它入口（顶层 chunk、
 * 内建回调）仍按 `List` 给。
 */
internal fun execProto(
    vm: Vm,
    protoIdx: Int,
    args: List<Value>,
    captured: Map<Int, Value>,
    label: String,
    span: Span? = null,
    argRegs: Array<Value?>? = null,
    argBase: Int = 0,
    argCount: Int = 0,
): Value {
    val proto = vm.module.protos[protoIdx]
    val given = if (argRegs != null) argCount else args.size
    if (given != proto.paramRegs.size) {
        vm.trap("函数需要 ${proto.paramRegs.size} 个参数，实际给了 $given 个", span)
    }
    val regs = arrayOfNulls<Value>(proto.regCount)
    for (cap in proto.captures) {
        val v = captured[cap.targetSlot]
            ?: vm.refs[cap.targetSlot]
            ?: vm.trap("捕获槽 ${cap.targetSlot} 尚未初始化", span)
        regs[cap.targetReg] = v
    }
    if (argRegs != null) {
        for (i in proto.paramRegs.indices) regs[proto.paramRegs[i]] = argRegs[argBase + i]
    } else {
        for (i in args.indices) regs[proto.paramRegs[i]] = args[i]
    }
    return interpret(vm, proto, regs, label, span)
}

private fun interpret(
    vm: Vm,
    proto: Proto,
    regs: Array<Value?>,
    label: String,
    callSpan: Span?,
): Value {
    var pc = 0
    val code = proto.code
    while (pc < code.size) {
        val ins = code[pc]
        // spans 与 code 由 CodeBuf 同步追加，长度必然相同；`getOrNull` 只是白付一次边界检查。
        val span = proto.spans[pc] ?: callSpan
        val op = unpackOp(ins)
        val a = unpackA(ins)
        val b = unpackB(ins)
        val c = unpackC(ins)
        val bx = unpackBx(ins)
        when (op) {
            Op.MOVE -> vm.store(regs, a, vm.reg(regs, b, span))
            Op.LOADK -> vm.store(regs, a, vm.module.constants[bx])
            Op.LOADG -> vm.store(
                regs, a,
                vm.globals[bx]
                    ?: vm.trap("全局 `${vm.module.globalNames[bx] ?: bx}` 在初始化之前被引用", span),
            )
            Op.LOADB -> vm.store(regs, a, vm.module.builtinValues[bx])
            Op.LOAD_CTOR -> {
                val ct = vm.module.ctors[bx]
                vm.store(regs, a, ValueCtorRef(ct.typeName, ct.tag, ct.variantName, ct.arity))
            }
            Op.LOAD_UNIT -> vm.store(regs, a, ValueUnit)

            Op.ADD, Op.SUB, Op.MUL, Op.DIV, Op.MOD,
            Op.LT, Op.LE, Op.EQ,
            -> vm.store(
                regs, a,
                runBinary(
                    coreOpOf(op),
                    vm.reg(regs, b, span),
                    vm.reg(regs, c, span),
                    span,
                    vm,
                ),
            )
            Op.NEG, Op.NOT ->
                vm.store(regs, a, runUnary(coreOpOf(op), vm.reg(regs, b, span), span, vm))

            Op.JMP -> {
                pc = bx
                continue
            }
            Op.JT -> {
                if (vm.asBool(vm.reg(regs, a, span), span)) {
                    pc = bx
                    continue
                }
            }
            Op.JF -> {
                if (!vm.asBool(vm.reg(regs, a, span), span)) {
                    pc = bx
                    continue
                }
            }
            Op.LOOP_GUARD -> {
                val cur = vm.reg(regs, a, span)
                val n = (cur as? ValueInt)?.value
                    ?: vm.trap("LOOP_GUARD 需要 Int 计数器", span)
                if (n >= LUMI_MAX_LOOP) {
                    vm.trap("循环次数过多（可能是无限循环；上限 $LUMI_MAX_LOOP）", span)
                }
                // 计数器是编译器内部临时寄存器，用户代码读不到，因此不必走 [Vm.store] 的
                // ValueRef 回填；直接写 Array 省掉每轮一次函数调用。
                regs[a] = ValueInt(n + 1)
            }

            Op.CALL -> execCall(vm, regs, a, b, span, pc)
            Op.RETURN -> return vm.reg(regs, a, span)
            Op.RETURN_U -> return ValueUnit

            Op.CLOSURE -> execClosure(vm, regs, a, bx, span)

            Op.CONS, Op.GET_FIELD, Op.CHECK_CTOR ->
                execDataOp(vm, regs, op, a, b, c, span)

            else -> vm.trap("未知指令 ${Op.name(op)}", span)
        }
        pc += 1
    }
    vm.trap("落到函数末尾却没有 RETURN（$label）", callSpan)
}

/**
 * 执行 CALL：实参本来就在 `R[a+1..a+b]` 上排好了（CALL 的 ABI），直接交给被调帧，
 * 一次 `List<Value>` 都不建。
 */
private fun execCall(vm: Vm, regs: Array<Value?>, a: Int, argc: Int, span: Span?, pc: Int) {
    val callee = vm.reg(regs, a, span)
    vm.notePc(pc)
    val result = callValue(vm, callee, emptyList(), argc, regs, a + 1, span, labelOf(callee))
    vm.store(regs, a, result)
}

/** 执行 CLOSURE：按创建帧的槽位拷一份值（未初始化槽走 [ValueRef] 盒子）。 */
private fun execClosure(vm: Vm, regs: Array<Value?>, a: Int, protoIdx: Int, span: Span?) {
    val child = vm.module.protos[protoIdx]
    val lam = child.lambda ?: vm.trap("CLOSURE 目标不是闭包 Proto", span)
    val captured = HashMap<Int, Value>()
    for (cap in child.captures) captured[cap.targetSlot] = captureAt(vm, regs, cap, span)
    // 闭包自己的名字就是它所属绑定的名字（Proto 名已按此约定生成）。
    vm.store(regs, a, ValueClosure(lam, captured, child.name, protoIdx))
}

/** 数据类指令：只读写寄存器，不碰调用栈。 */
private fun execDataOp(vm: Vm, regs: Array<Value?>, op: Int, a: Int, b: Int, c: Int, span: Span?) {
    when (op) {
        Op.CONS -> {
            val ct = vm.module.ctors[b]
            val fields = List(c) { vm.reg(regs, a + 1 + it, span) }
            vm.store(regs, a, ValueData(ct.typeName, ct.tag, ct.variantName, fields))
        }
        Op.GET_FIELD -> {
            val data = vm.reg(regs, b, span) as? ValueData
                ?: vm.trap("这里不是积类型/和类型，取不到字段", span)
            vm.store(regs, a, data.fields.getOrNull(c) ?: vm.trap("字段下标 $c 越界", span))
        }

        Op.CHECK_CTOR -> {
            val v = vm.reg(regs, b, span)
            val ct = vm.module.ctors[c]
            val ok = v is ValueData && v.tag == ct.tag && v.typeName == ct.typeName
            vm.store(regs, a, ValueBool(ok))
        }

    }
}

/** 与树遍历解释器创建闭包时相同的捕获协议。 */
private fun captureAt(vm: Vm, regs: Array<Value?>, cap: VmCapture, span: Span?): Value {
    val existing = regs[cap.sourceReg]
    if (existing != null) {
        return when (existing) {
            is ValueRef -> existing.value ?: existing
            else -> existing
        }
    }
    val ref = vm.refs[cap.sourceSlot] ?: ValueRef(null).also {
        vm.refs = vm.refs + (cap.sourceSlot to it)
    }
    regs[cap.sourceReg] = ref
    return ref
}

internal fun callValue(
    vm: Vm,
    callee: Value,
    args: List<Value>,
    span: Span?,
    label: String,
): Value = callValue(vm, callee, args, 0, null, 0, span, label)

/**
 * [callValue] 的「实参在寄存器窗口里」形态：`CALL A B` 直接把它交给被调帧，
 * 一次 `List<Value>` 都不建。
 *
 * [argCount] 是实参个数（`CALL` 的 B 操作数）；[argRegs] / [argBase] 非空时忽略 [args]。
 */
internal fun callValue(
    vm: Vm,
    callee: Value,
    args: List<Value>,
    argCount: Int,
    argRegs: Array<Value?>?,
    argBase: Int,
    span: Span?,
    label: String,
): Value = when (callee) {
    is ValueClosure -> {
        if (vm.depth >= LUMI_MAX_DEPTH) vm.trap("调用栈过深（可能是无限递归）", span)
        val protoIdx = vm.protoOf(callee, span)
        vm.pushFrame(protoIdx, label)
        try {
            execProto(vm, protoIdx, args, callee.captured, label, span, argRegs, argBase, argCount)
        } finally {
            vm.popFrame()
        }
    }
    is ValueBuiltin -> {
        val argv = if (argRegs != null) materialize(vm, argRegs, argBase, argCount) else args
        builtin(callee.which, argv, span, vm)
    }
    is ValueCtorRef -> {
        val argv = if (argRegs != null) materialize(vm, argRegs, argBase, argCount) else args
        if (argv.size != callee.arity) {
            vm.trap(
                "构造子 `${callee.variantName}` 需要 ${callee.arity} 个参数，实际给了 ${argv.size} 个",
                span,
            )
        }
        ValueData(callee.typeName, callee.tag, callee.variantName, argv)
    }
    else -> vm.trap("这里不是函数，而是 ${valueTypeName(callee)}", span)
}

/** 内建 / 构造子需要 `List<Value>`；只有这两条「非用户函数」的路径会付这次打包。 */
private fun materialize(vm: Vm, regs: Array<Value?>, base: Int, count: Int): List<Value> {
    val out = ArrayList<Value>(count)
    for (i in 0 until count) out.add(vm.reg(regs, base + i, null))
    return out
}

private fun labelOf(callee: Value): String = when (callee) {
    is ValueClosure -> callee.name
    is ValueBuiltin -> callee.name
    is ValueCtorRef -> callee.variantName
    else -> "<调用>"
}
