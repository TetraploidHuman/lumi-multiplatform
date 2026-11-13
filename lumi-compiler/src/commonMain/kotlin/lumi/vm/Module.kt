package lumi.vm

import lumi.core.Builtin
import lumi.core.CoreLambda
import lumi.diag.Span
import lumi.eval.Value
import lumi.eval.ValueBuiltin

/**
 * 一条捕获：从创建帧的 [sourceReg]（对应 Core [sourceSlot]）拷到闭包快照的
 * [targetSlot]（及被调帧的 [targetReg]）。
 */
class VmCapture(
    val sourceReg: Int,
    val sourceSlot: Int,
    val targetSlot: Int,
    val targetReg: Int,
)

/** ADT 构造信息（CONS / LOAD_CTOR / CHECK_CTOR 共用）。 */
class CtorInfo(
    val typeName: String,
    val tag: Int,
    val variantName: String,
    val arity: Int,
)

/**
 * 一个可调用的代码体（闭包或顶层 init chunk）。
 *
 * [lambda] 非空时用于构造 [ValueClosure]（内建高阶函数仍走树遍历回调）。
 */
class Proto(
    val index: Int,
    val name: String,
    val lambda: CoreLambda?,
    val regCount: Int,
    val paramRegs: IntArray,
    val captures: List<VmCapture>,
    val code: LongArray,
    val spans: Array<Span?>,
)

/**
 * 一次编译产物：只读。执行器持有可变的全局表与帧，不改这里。
 *
 * [protoByLambda]：闭包对象 → Proto 下标，供 VM 的 CALL 走字节码。
 */
class VmModule(
    val protos: List<Proto>,
    val constants: List<Value>,
    val builtins: List<Builtin>,
    /** 与 [builtins] 一一对应的**共享**内建值：`LOADB` 直接取，不再每次分配。 */
    val builtinValues: List<ValueBuiltin> = builtins.map { ValueBuiltin(it) },
    val ctors: List<CtorInfo>,
    val protoByLambda: Map<CoreLambda, Int>,
    /** 按依赖序：(globalId, initProtoIndex) */
    val inits: List<Pair<Int, Int>>,
    val entryGlobal: Int?,
    val globalNames: Map<Int, String>,
)
