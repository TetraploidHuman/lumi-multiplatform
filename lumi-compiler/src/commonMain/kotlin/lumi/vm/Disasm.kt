package lumi.vm

import lumi.diag.escapeDump
import lumi.diag.escapeDumpChar
import lumi.eval.Value
import lumi.eval.ValueChar
import lumi.eval.ValueString
import lumi.eval.showValue

/**
 * 常量在反汇编里的文本形式。
 *
 * [showValue] 是给用户看的（字符串原样输出），但反汇编是**转储**：
 * 换行、控制字符必须转义，否则一行指令会被拆开、NUL 还会让 shell 截断输出。
 */
private fun disasmValue(v: Value): String = when (v) {
    is ValueString -> "\"" + escapeDump(v.value) + "\""
    is ValueChar -> "'" + escapeDumpChar(v.value) + "'"
    else -> showValue(v)
}

/** 把 [VmModule] 打成可读字节码文本（调试用）。 */
fun disassemble(module: VmModule): String = buildString {
    appendLine(";; constants (${module.constants.size})")
    module.constants.forEachIndexed { i, c -> appendLine("  K$i = ${disasmValue(c)}") }
    appendLine(";; builtins (${module.builtins.size})")
    module.builtins.forEachIndexed { i, b -> appendLine("  B$i = ${b.id}") }
    appendLine(";; ctors (${module.ctors.size})")
    module.ctors.forEachIndexed { i, c ->
        appendLine("  C$i = ${c.typeName}.${c.variantName}#${c.tag}/${c.arity}")
    }
    appendLine(";; inits")
    for ((gid, p) in module.inits) {
        appendLine("  global ${module.globalNames[gid] ?: gid} <- proto $p")
    }
    appendLine()
    for (proto in module.protos) {
        appendLine("proto ${proto.index} ${proto.name} regs=${proto.regCount} params=${proto.paramRegs.toList()}")
        if (proto.captures.isNotEmpty()) {
            appendLine(
                "  captures: " + proto.captures.joinToString {
                    "r${it.sourceReg}(s${it.sourceSlot})->r${it.targetReg}(s${it.targetSlot})"
                },
            )
        }
        for (pc in proto.code.indices) {
            appendLine("  ${pc.toString().padStart(4)}  ${formatIns(module, proto.code[pc])}")
        }
        appendLine()
    }
}

private fun formatIns(module: VmModule, ins: Long): String {
    val op = unpackOp(ins)
    val a = unpackA(ins)
    val b = unpackB(ins)
    val c = unpackC(ins)
    val bx = unpackBx(ins)
    val name = Op.name(op).padEnd(10)
    return when (op) {
        Op.MOVE -> "$name R$a R$b"
        Op.LOADK -> "$name R$a K$bx ; ${disasmValue(module.constants[bx])}"
        Op.LOADG -> "$name R$a G$bx ; ${module.globalNames[bx] ?: "?"}"
        Op.LOADB -> "$name R$a B$bx ; ${module.builtins[bx].id}"
        Op.LOAD_CTOR -> "$name R$a C$bx"
        Op.LOAD_UNIT -> "$name R$a"
        Op.ADD, Op.SUB, Op.MUL, Op.DIV, Op.MOD,
        Op.LT, Op.LE, Op.EQ,
        -> "$name R$a R$b R$c"
        Op.NEG, Op.NOT -> "$name R$a R$b"
        Op.JMP -> "$name -> $bx"
        Op.JT, Op.JF -> "$name R$a -> $bx"
        Op.LOOP_GUARD -> "$name R$a"
        Op.CALL -> "$name R$a nargs=$b"
        Op.RETURN -> "$name R$a"
        Op.RETURN_U -> name.trimEnd()
        Op.CLOSURE -> "$name R$a proto=$bx"
        Op.CONS -> "$name R$a C$b n=$c"
        Op.GET_FIELD -> "$name R$a R$b [$c]"
        Op.CHECK_CTOR -> "$name R$a R$b C$c"
        else -> "$name A=$a B=$b C=$c Bx=$bx"
    }
}
