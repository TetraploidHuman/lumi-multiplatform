package lumi.ast

import lumi.diag.formatDouble

import lumi.diag.escapeDump
import lumi.diag.escapeDumpChar

/**
 * 把语法树打印成带缩进的前缀式文本。
 *
 * 用途有二：`lumi parse` 命令让使用者直观看到前端产出的形状；测试里则作为
 * 语法层回归的稳定基准（比字符串比对源码本身更精确）。
 */

fun printAstModule(module: AstModule): String {
    val sb = StringBuilder()
    sb.append("(module ").append(module.name)
    for (imp in module.imports) {
        sb.append("\n  (import ").append(imp.qualifiedName).append(".*)")
    }
    for (decl in module.decls) {
        sb.append('\n').append(indent(decl(decl), 1))
    }
    sb.append(')')
    return sb.toString()
}

/** 逐行缩进 [level] 层；空行保持为空（不写尾随空白，转储才稳定）。 */
private fun indent(text: String, level: Int): String {
    val pad = "  ".repeat(level)
    return text.lines().joinToString("\n") { if (it.isEmpty()) it else pad + it }
}

// ====================================================================== 声明

private fun decl(d: AstDecl): String = when (d) {
    is AstValDecl -> valDecl(d)
    is AstTypeDecl -> typeDecl(d)
}

/** `(val 名字 [ : 类型]\n  表达式)`；扩展函数在名字前加接收者。 */
private fun valDecl(d: AstValDecl): String {
    val head = buildString {
        append("val ")
        if (d.receiverType != null) append(d.receiverType).append('.')
        append(d.name)
        d.typeHint?.let { append(" : ").append(typeRef(it)) }
    }
    return "($head\n${indent(expr(d.value), 1)})"
}

/** 字段与变体逐行展开；变体载荷只在有默认值时同时显示类型（保持旧转储形状）。 */
private fun typeDecl(d: AstTypeDecl): String {
    val sb = StringBuilder()
    sb.append("(type ${d.name}")
    for (f in d.fields) {
        sb.append("\n  (field ${f.name}")
        f.typeHint?.let { sb.append(" : ${typeRef(it)}") }
        f.default?.let { sb.append(" = ").append(expr(it)) }
        sb.append(')')
    }
    for (v in d.variants) {
        sb.append("\n  (variant ").append(v.name)
        for (p in v.payload) {
            sb.append(" (").append(p.name)
            // 保持旧转储形状：只有默认值需要同时显示类型。
            p.default?.let {
                p.typeHint?.let { h -> sb.append(" : ").append(typeRef(h)) }
                sb.append(" = ").append(expr(it))
            }
            sb.append(')')
        }
        sb.append(')')
    }
    sb.append(')')
    return sb.toString()
}

// ====================================================================== 语句

private fun block(b: AstBlock): String {
    if (b.stmts.isEmpty()) return "(block)"
    val sb = StringBuilder("(block")
    for (s in b.stmts) sb.append('\n').append(indent(stmt(s), 1))
    sb.append(')')
    return sb.toString()
}

private fun stmt(s: AstStmt): String = when (s) {
    is AstBindStmt -> bindStmt(s)
    is AstAssignStmt -> "(set\n${indent(expr(s.target), 1)}\n${indent(expr(s.value), 1)})"
    is AstExprStmt -> expr(s.expr)
}

private fun bindStmt(s: AstBindStmt): String {
    val keyword = if (s.mutable) "var" else "val"
    val hint = s.typeHint?.let { " : ${typeRef(it)}" } ?: ""
    return "(($keyword ${pattern(s.pattern)}$hint)\n${indent(expr(s.value), 1)})"
}

// ====================================================================== 表达式

fun expr(e: AstExpr): String = when (e) {
    is AstIntLit -> e.value.toString()
    is AstFloatLit -> formatDouble(e.value)
    is AstBoolLit -> e.value.toString()
    is AstCharLit -> "'${escapeDumpChar(e.value)}'"
    is AstStringLit -> stringLit(e)
    is AstNameRef -> e.name
    is AstLambda -> lambda(e)
    is AstCall -> call(e)
    is AstFieldAccess -> "(field ${expr(e.receiver)} ${e.name})"
    is AstIf -> ifNode(e)
    is AstMatch -> matchNode(e)
    is AstForIn -> "(for ${e.variable} in\n${indent(expr(e.iterable), 1)}\n${indent(block(e.body), 1)})"
    is AstForCond -> "(for-while\n${indent(expr(e.cond), 1)}\n${indent(block(e.body), 1)})"
    is AstRange -> rangeNode(e)
    is AstBinary -> "(${e.op.symbol}\n${indent(expr(e.left), 1)}\n${indent(expr(e.right), 1)})"
    is AstUnary -> "(${e.op.symbol}\n${indent(expr(e.operand), 1)})"
    is AstUnit -> "()"
    is AstReturn -> "(return${e.value?.let { "\n" + indent(expr(it), 1) } ?: ""})"
    is AstBreak -> "(break)"
    is AstContinue -> "(continue)"
}

/** `(str "文本" 插值表达式…)`：文本段按转义规则原样打印。 */
private fun stringLit(e: AstStringLit): String = buildString {
    append("(str")
    for (p in e.parts) {
        when (p) {
            is AstStringText -> append(" \"").append(escapeDump(p.text)).append('"')
            is AstStringHole -> append(' ').append(expr(p.expr))
        }
    }
    append(')')
}

/** `(lambda 参数…\n  体)`；无参数列表的块只写 `(lambda`。 */
private fun lambda(e: AstLambda): String {
    val head = if (e.implicitIt) {
        "(lambda"
    } else {
        "(lambda " + e.params.joinToString(" ") { p ->
            p.name + (p.typeHint?.let { h -> ":${typeRef(h)}" } ?: "") +
                (p.default?.let { d -> " = ${expr(d)}" } ?: "")
        }
    }
    return "$head\n${indent(block(e.body), 1)})"
}

/** `(call\n  被调\n  实参…)`；命名实参与普通实参同一形状（`名字 = 值`）。 */
private fun call(e: AstCall): String {
    val sb = StringBuilder("(call\n").append(indent(expr(e.callee), 1))
    for (a in e.args) {
        sb.append('\n').append(indent((a.name?.let { "$it = " } ?: "") + expr(a.value), 1))
    }
    sb.append(')')
    return sb.toString()
}

/** `(if\n  条件\n  then\n  else if / else)`；两个 else 分支至多一个非空。 */
private fun ifNode(e: AstIf): String {
    val sb = StringBuilder("(if\n").append(indent(expr(e.cond), 1))
    sb.append('\n').append(indent(block(e.thenBlock), 1))
    if (e.elseIf != null) {
        sb.append('\n').append(indent(expr(e.elseIf), 1))
    } else if (e.elseBlock != null) {
        sb.append('\n').append(indent(block(e.elseBlock), 1))
    }
    sb.append(')')
    return sb.toString()
}

/** `(match [主体]\n  (模式 do\n    体)…)`；无主体形式打印条件臂。 */
private fun matchNode(e: AstMatch): String {
    val sb = StringBuilder("(match")
    if (e.subject != null) sb.append('\n').append(indent(expr(e.subject), 1))
    for (arm in e.arms) sb.append('\n').append(indent(arm(arm), 1))
    sb.append(')')
    return sb.toString()
}

private fun arm(arm: AstArm): String = when (arm) {
    is AstPatternArm -> "(${pattern(arm.pattern)} do\n${indent(block(arm.body), 1)})"
    is AstConditionArm -> "(${arm.condition?.let { expr(it) } ?: "_"} do\n${indent(block(arm.body), 1)})"
}

/** `(range..\n  start\n  end[ \n  step])`。 */
private fun rangeNode(e: AstRange): String {
    val step = e.step?.let { "\n" + indent(expr(it), 1) } ?: ""
    return "(range${if (e.inclusive) ".." else "..<"}\n${indent(expr(e.start), 1)}\n${indent(expr(e.end), 1)}$step)"
}

// ====================================================================== 模式与类型

fun pattern(p: AstPattern): String = when (p) {
    is AstPatWild -> "_"
    is AstPatBind -> p.name
    is AstPatLiteral -> expr(p.literal)
    is AstPatCtor -> "(${p.name}${p.args.joinToString("") { " " + pattern(it) }})"
}

fun typeRef(t: AstTypeRef): String = when (t) {
    is AstTypeName -> if (t.args.isEmpty()) t.name else "${t.name}<${t.args.joinToString(", ") { typeRef(it) }}>"
    is AstTypeFun -> "(${t.params.joinToString(", ") { typeRef(it) }}) -> ${typeRef(t.result)}"
}
