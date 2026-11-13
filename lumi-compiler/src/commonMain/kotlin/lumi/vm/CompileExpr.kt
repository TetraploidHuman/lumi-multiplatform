package lumi.vm

import lumi.core.*
import lumi.diag.Span
import lumi.eval.ValueInt
import lumi.eval.ValueString

/** 把 [e] 的值放到寄存器 [dest]；子表达式用过的临时寄存器在返回前回收。 */
internal fun ProtoEmit.expr(e: CoreExpr, dest: Int) {
    exprBody(e, dest)
}

/**
 * 求值并丢弃结果。
 *
 * 常见形态直接走「不产出值」的路径，而不是先算出来再删指令——后者会挪动已回填的跳转目标：
 * `if … else …` 的末尾跳转是**先回填**、由外层 [exprDiscard] 再删的，删掉目标前一条会让
 * 跳转落到循环外。
 */
private fun ProtoEmit.exprDiscard(e: CoreExpr) {
    when (e) {
        // `s = s + 1` 这类语句：值就是 Unit，不必再发一条 `LOAD_UNIT`。
        is CoreLocalSet -> {
            expr(e.value, alloc.reg(e.slot))
            return
        }
        // 纯字面量（`()` 是最常见的空语句）没有副作用。
        is CoreLit -> return
        is CoreSeq -> {
            for (i in 0 until e.items.lastIndex) exprDiscard(e.items[i])
            exprDiscard(e.items.last())
            return
        }
        else -> {}
    }
    val t = alloc.temp()
    exprBody(e, t)
}

/**
 * 把一个操作数放进「可以直接读」的寄存器。
 *
 * - `CoreLocalGet` → 直接复用命名寄存器，省掉一条 `MOVE`；
 * - 其余表达式按常规求值到临时寄存器。
 */
private fun ProtoEmit.readOperand(e: CoreExpr): Int {
    if (e is CoreLocalGet) return alloc.reg(e.slot)
    val t = alloc.temp()
    expr(e, t)
    return t
}

private fun ProtoEmit.exprBody(e: CoreExpr, dest: Int) {
    when (e) {
        is CoreLit -> buf.emitBx(Op.LOADK, dest, compiler.constLit(e.value), e.span)
        is CoreLocalGet -> {
            val r = alloc.reg(e.slot)
            if (r != dest) buf.emit(Op.MOVE, dest, r, span = e.span)
        }
        is CoreLocalSet -> {
            expr(e.value, alloc.reg(e.slot))
            buf.emit(Op.LOAD_UNIT, dest, span = e.span)
        }
        is CoreGlobalGet -> buf.emitBx(Op.LOADG, dest, e.id, e.span)
        is CoreBuiltinRef -> buf.emitBx(Op.LOADB, dest, compiler.builtinIdx(e.name), e.span)
        is CoreCtorRef -> {
            val idx = compiler.ctorIdx(e.typeName, e.tag, e.variantName, e.arity)
            buf.emitBx(Op.LOAD_CTOR, dest, idx, e.span)
        }
        is CoreLambda -> compiler.emitClosure(this, e, dest, e.span)
        is CoreCall -> emitCall(e, dest)
        is CoreIf -> emitIf(e, dest)
        is CoreMatch -> emitMatch(e, dest)
        is CoreWhile -> emitWhile(e, dest)
        is CoreForEach -> emitForEach(e, dest)
        is CoreBreak -> {
            val loop = loops.lastOrNull() ?: error("`break` 无循环")
            loop.breakPatches.add(buf.emitJump(Op.JMP, span = e.span))
        }
        is CoreContinue -> {
            val loop = loops.lastOrNull() ?: error("`continue` 无循环")
            if (loop.continuePc >= 0) buf.emitBx(Op.JMP, 0, loop.continuePc, e.span)
            else loop.continuePatches.add(buf.emitJump(Op.JMP, span = e.span))
        }
        is CoreReturn -> {
            if (e.value == null) buf.emit(Op.RETURN_U, span = e.span)
            else {
                val t = alloc.temp()
                expr(e.value, t)
                buf.emit(Op.RETURN, t, span = e.span)
            }
        }
        is CoreLet -> {
            expr(e.value, alloc.reg(e.slot))
            expr(e.body, dest)
        }
        is CoreSeq -> {
            for (i in 0 until e.items.lastIndex) exprDiscard(e.items[i])
            expr(e.items.last(), dest)
        }
        is CoreConstruct -> emitConstruct(e, dest)
        is CoreFieldGet -> {
            val recv = alloc.temp()
            expr(e.receiver, recv)
            buf.emit(Op.GET_FIELD, dest, recv, e.index, e.span)
        }
        is CoreOpExpr -> emitOp(e, dest)
    }
}

private fun ProtoEmit.emitCall(e: CoreCall, dest: Int) {
    val callee = e.callee
    val base = alloc.window(1 + e.args.size)
    expr(callee, base)
    for (i in e.args.indices) expr(e.args[i], base + 1 + i)
    buf.emit(Op.CALL, base, e.args.size, 0, e.span)
    if (base != dest) buf.emit(Op.MOVE, dest, base, span = e.span)
}

private fun ProtoEmit.emitIf(e: CoreIf, dest: Int) {
    val cond = alloc.temp()
    expr(e.cond, cond)
    val elseJump = buf.emitJump(Op.JF, cond, e.span)
    if (e.elseBranch == null) {
        // 无 else：与树遍历一致，结果恒为 Unit；假分支必须落到 LOAD_UNIT，不能跳过。
        exprDiscard(e.thenBranch)
        buf.patch(elseJump, buf.pc())
        buf.emit(Op.LOAD_UNIT, dest, span = e.span)
    } else {
        expr(e.thenBranch, dest)
        val endJump = buf.emitJump(Op.JMP, span = e.span)
        buf.patch(elseJump, buf.pc())
        expr(e.elseBranch, dest)
        buf.patch(endJump, buf.pc())
    }
}

private fun ProtoEmit.emitWhile(e: CoreWhile, dest: Int) {
    val iters = alloc.temp()
    buf.emitBx(Op.LOADK, iters, compiler.constIndex(ValueInt(0)), e.span)
    val loopStart = buf.pc()
    val labels = LoopLabels(continuePc = loopStart)
    loops.add(labels)
    buf.emit(Op.LOOP_GUARD, iters, span = e.span)
    val cond = alloc.temp()
    expr(e.cond, cond)
    val exitJump = buf.emitJump(Op.JF, cond, e.span)
    exprDiscard(e.body)
    buf.emitBx(Op.JMP, 0, loopStart, e.span)
    closeLoop(labels, exitJump, dest, e.span)
}

private fun ProtoEmit.emitForEach(e: CoreForEach, dest: Int) {
    val listR = alloc.temp()
    expr(e.list, listR)
    val idxR = alloc.temp()
    buf.emitBx(Op.LOADK, idxR, compiler.constIndex(ValueInt(0)), e.span)
    val lenR = alloc.temp()
    callBuiltin("List.len", listOf(listR), lenR, e.span)

    val labels = LoopLabels(continuePc = -1)
    loops.add(labels)
    val loopStart = buf.pc()
    val cmp = alloc.temp()
    buf.emit(Op.LT, cmp, idxR, lenR, e.span)
    val exitJump = buf.emitJump(Op.JF, cmp, e.span)

    val itemR = alloc.reg(e.variable.slot)
    callBuiltin("List.get", listOf(listR, idxR), itemR, e.span)
    exprDiscard(e.body)

    val continuePc = buf.pc()
    labels.continuePc = continuePc
    for (p in labels.continuePatches) buf.patch(p, continuePc)
    val oneR = alloc.temp()
    buf.emitBx(Op.LOADK, oneR, compiler.constIndex(ValueInt(1)), e.span)
    buf.emit(Op.ADD, idxR, idxR, oneR, e.span)
    buf.emitBx(Op.JMP, 0, loopStart, e.span)
    closeLoop(labels, exitJump, dest, e.span)
}

/** 循环收尾：回填出口与 `break` 跳转，弹出循环标签，循环表达式的结果是 Unit。 */
private fun ProtoEmit.closeLoop(labels: LoopLabels, exitJump: Int, dest: Int, span: Span?) {
    val endPc = buf.pc()
    buf.patch(exitJump, endPc)
    for (p in labels.breakPatches) buf.patch(p, endPc)
    loops.removeAt(loops.lastIndex)
    buf.emit(Op.LOAD_UNIT, dest, span = span)
}

private fun ProtoEmit.callBuiltin(name: String, argRegs: List<Int>, dest: Int, span: Span?) {
    val base = alloc.window(1 + argRegs.size)
    buf.emitBx(Op.LOADB, base, compiler.builtinIdx(name), span)
    for (i in argRegs.indices) {
        if (base + 1 + i != argRegs[i]) buf.emit(Op.MOVE, base + 1 + i, argRegs[i], span = span)
    }
    buf.emit(Op.CALL, base, argRegs.size, 0, span)
    if (base != dest) buf.emit(Op.MOVE, dest, base, span = span)
}

private fun ProtoEmit.emitMatch(e: CoreMatch, dest: Int) {
    val sub = alloc.temp()
    expr(e.subject, sub)
    val endPatches = ArrayList<Int>()
    for (arm in e.arms) {
        val failPatches = ArrayList<Int>()
        emitPattern(arm.pattern, sub, failPatches)
        expr(arm.body, dest)
        endPatches.add(buf.emitJump(Op.JMP, span = e.span))
        val failPc = buf.pc()
        for (p in failPatches) buf.patch(p, failPc)
    }
    val msg = compiler.constIndex(ValueString("`match` 没有匹配任何臂（嵌套模式没覆盖到）"))
    val base = alloc.window(2)
    buf.emitBx(Op.LOADB, base, compiler.builtinIdx("panic"), e.span)
    buf.emitBx(Op.LOADK, base + 1, msg, e.span)
    buf.emit(Op.CALL, base, 1, 0, e.span)
    val endPc = buf.pc()
    for (p in endPatches) buf.patch(p, endPc)
}

/** 匹配成功则落入；失败则跳到 [failPatches] 稍后回填的位置。 */
private fun ProtoEmit.emitPattern(p: CorePattern, subject: Int, failPatches: ArrayList<Int>) {
    when (p) {
        is CorePatWild -> Unit
        is CorePatBind -> {
            val r = alloc.reg(p.slot)
            if (r != subject) buf.emit(Op.MOVE, r, subject)
        }
        is CorePatLit -> {
            val lit = alloc.temp()
            buf.emitBx(Op.LOADK, lit, compiler.constLit(p.value))
            val ok = alloc.temp()
            buf.emit(Op.EQ, ok, subject, lit)
            failPatches.add(buf.emitJump(Op.JF, ok))
        }
        is CorePatCtor -> {
            val ok = alloc.temp()
            val ctor = compiler.ctorIdx(p.typeName, p.tag, p.variantName, p.args.size)
            buf.emit(Op.CHECK_CTOR, ok, subject, ctor)
            failPatches.add(buf.emitJump(Op.JF, ok))
            for (i in p.args.indices) {
                val field = alloc.temp()
                buf.emit(Op.GET_FIELD, field, subject, i)
                emitPattern(p.args[i], field, failPatches)
            }
        }

    }
}

private fun ProtoEmit.emitConstruct(e: CoreConstruct, dest: Int) {
    val n = e.fields.size
    val base = alloc.window(1 + n)
    for (i in e.fields.indices) expr(e.fields[i], base + 1 + i)
    val ctor = compiler.ctorIdx(e.typeName, e.tag, e.variantName, n)
    buf.emit(Op.CONS, base, ctor, n, e.span)
    if (base != dest) buf.emit(Op.MOVE, dest, base, span = e.span)
}



/**
 * 原语运算。
 *
 * 两个操作数都走 [readOperand]：局部变量直接引用命名寄存器，
 * 于是 `s = s + i` 只发一条 `ADD`（过去是 `MOVE` + `MOVE` + `ADD`）。
 *
 * 当 [dest] 是**临时寄存器**时左操作数就地求值：临时寄存器不可能被
 * `CoreLocalGet` / `CoreLocalSet` 读到，所以 `a + b + c + …` 这类左结合长链
 * 每层只多占 1 个寄存器，而不是 2 个。命名寄存器（`x = y + 1` 的 `x`）不能就地算——
 * 那会把右操作数读到的 `x` 提前换成新值。
 */
private fun ProtoEmit.emitOp(e: CoreOpExpr, dest: Int) {
    val inPlace = alloc.isScratch(dest)
    when (e.op) {
        CoreOp.NOT, CoreOp.NEG -> {
            val a = readOperand(e.args[0])
            buf.emit(opcodeOf(e.op), dest, a, 0, e.span)
        }
        else -> {
            val op = opcodeOf(e.op)
            if (inPlace && e.args[0] !is CoreLocalGet && e.args[0] !is CoreLit) {
                expr(e.args[0], dest)
                val b = readOperand(e.args[1])
                buf.emit(op, dest, dest, b, e.span)
            } else {
                val a = readOperand(e.args[0])
                val b = readOperand(e.args[1])
                buf.emit(op, dest, a, b, e.span)
            }
        }
    }
}
