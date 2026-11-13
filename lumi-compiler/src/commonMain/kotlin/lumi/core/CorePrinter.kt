package lumi.core

import lumi.diag.formatDouble

import lumi.diag.escapeDump
import lumi.diag.escapeDumpChar

/**
 * Core IR 的可读转储。
 *
 * `lumi core` 用它让「前端到底交出了什么」变得可见——既是调试工具，
 * 也是「执行层只认 Core IR」这条契约的证据。
 *
 * 转储里的类型是 **zonk 之后**的自足类型，因此这里用一张空替换表渲染。
 */
fun printCore(program: CoreProgram): String {
    val sb = StringBuilder()
    sb.append(";; modules: ").append(program.moduleNames.joinToString(", ")).append('\n')
    sb.append(";; entry: ").append(program.entryGlobal?.let { "#$it" } ?: "(无 main)").append('\n')
    if (program.types.isNotEmpty()) {
        sb.append(";; ---- types ----\n")
        for (t in program.types) sb.append(typeLine(t)).append('\n')
    }
    sb.append(";; ---- globals ----\n")
    for (g in program.globals) {
        // 每个顶层绑定共用一张名字表，使签名与体里的类型变量字母一致。
        val names = LinkedHashMap<Int, String>()
        sb.append('#').append(g.id).append(' ').append(g.name)
        sb.append(" : ").append(typeText(g.type, names)).append('\n')
        sb.append(printCoreExpr(g.body, 1, names)).append('\n')
    }
    return sb.toString().trimEnd('\n')
}

/** 渲染 zonk 之后的类型；[names] 由调用方共享，保证同一绑定内字母一致。 */
private fun typeText(t: Type, names: MutableMap<Int, String>): String = showType(NEUTRAL_SUBST, t, names)

/** 渲染 zonk 之后的类型用的空替换表。 */
private val NEUTRAL_SUBST = Subst()

private fun typeLine(t: TypeDecl): String {
    val names = LinkedHashMap<Int, String>()
    fun ty(t: Type) = typeText(t, names)
    val params = if (t.params.isEmpty()) "" else "[" + t.params.joinToString(", ") { ty(it) } + "]"
    val body = when (t.kind) {
        TypeKind.PRODUCT -> t.fields.joinToString(", ") { "${it.name}: ${ty(it.type)}" }
        TypeKind.SUM -> t.variants.joinToString(" | ") { v ->
            if (v.fields.isEmpty()) v.name
            else v.name + "(" + v.fields.joinToString(", ") { ty(it.type) } + ")"
        }
    }
    return "type ${t.name}$params = $body"
}

private fun header(e: CoreExpr, names: MutableMap<Int, String>): String {
    fun ty(t: Type) = typeText(t, names)
    return when (e) {
        is CoreLit -> "(lit ${printLiteral(e.value)})"
        is CoreLocalGet -> "(local s${e.slot} ${e.name})"
        is CoreLocalSet -> "(set-local s${e.slot}"
        is CoreGlobalGet -> "(global #${e.id} ${e.name})"
        is CoreBuiltinRef -> "(builtin ${e.name})"
        is CoreLambda -> "(lambda " + e.params.joinToString(" ") { "s${it.slot}:${it.name}" } +
            (if (e.captures.isEmpty()) "" else " captures[" +
                e.captures.joinToString(" ") {
                    "${it.name}:s${it.sourceSlot}->s${it.targetSlot}"
                } + "]")
        is CoreCall -> "(call"
        is CoreIf -> "(if"
        is CoreMatch -> "(match"
        is CoreWhile -> "(while"
        is CoreForEach -> "(for ${e.variable.name}:${ty(e.variable.type)} in"
        is CoreBreak -> "(break)"
        is CoreContinue -> "(continue)"
        is CoreReturn -> "(return"
        is CoreLet -> "(let s${e.slot}:${e.name}"
        is CoreSeq -> "(seq"
        is CoreConstruct -> "(new ${e.typeName}.${e.variantName}"
        is CoreCtorRef -> "(ctor-ref ${e.typeName}.${e.variantName} /${e.arity})"
        is CoreFieldGet -> "(field ${e.fieldName}"
        is CoreOpExpr -> "(op ${e.op.name}"
    }
}

private fun printCoreExpr(e: CoreExpr, depth: Int, names: MutableMap<Int, String>): String {
    val pad = "  ".repeat(depth)
    if (e is CoreMatch) {
        val sb = StringBuilder(pad).append("(match : ").append(typeText(e.type, names)).append('\n')
        sb.append(pad).append("  ").append(printCoreExpr(e.subject, depth + 1, names)).append('\n')
        for (arm in e.arms) {
            sb.append(pad).append("  ").append(printCorePattern(arm.pattern)).append(" =>\n")
            sb.append(printCoreExpr(arm.body, depth + 2, names)).append('\n')
        }
        return sb.append(pad).append(')').toString()
    }
    val kids = children(e)
    if (kids.isEmpty()) return "$pad${header(e, names)}"
    val sb = StringBuilder(pad).append(header(e, names)).append(" : ").append(typeText(e.type, names))
    for (c in kids) sb.append('\n').append(printCoreExpr(c, depth + 1, names))
    return sb.append(')').toString()
}

private fun printCorePattern(p: CorePattern): String = when (p) {
    is CorePatWild -> "_"
    is CorePatBind -> "${p.name}@s${p.slot}"
    is CorePatLit -> printLiteral(p.value)
    is CorePatCtor -> if (p.args.isEmpty()) p.variantName
    else p.variantName + "(" + p.args.joinToString(", ") { printCorePattern(it) } + ")"
}

private fun printLiteral(v: CoreLiteral): String = when (v) {
    is CoreLitInt -> v.value.toString()
    is CoreLitFloat -> formatDouble(v.value)
    is CoreLitBool -> v.value.toString()
    is CoreLitChar -> "'${escapeDumpChar(v.value)}'"
    is CoreLitString -> "\"${escapeDump(v.value)}\""
    CoreLitUnit -> "()"
}


// ============================================================ 类型渲染

/**
 * 类型的渲染。
 *
 * 独立于推断引擎，好让任何一层（Core 转储、错误信息）都能直接用。
 * 未解出的变量按**首次遇到**的顺序命名为 `a`、`b`、……。
 * 同一声明 / 同一顶层绑定内应共用一张 [names] 表，否则每个子类型都会从 `a` 重新起名
 * （例如 `Point[a, a] = x: a, y: a` 其实是两个不同参数）。
 */
fun showType(sub: Subst, t: Type): String = showType(sub, t, LinkedHashMap())

fun showType(sub: Subst, t: Type, names: MutableMap<Int, String>): String =
    renderType(sub, t, names)

private fun renderType(sub: Subst, t: Type, names: MutableMap<Int, String>): String {
    val p = prune(sub, t)
    return when (p) {
        is TypeVar -> names.getOrPut(p.id) { varName(names.size) }
        is TypeList -> "List<${renderType(sub, p.element, names)}>"
        is TypeFun -> "(" + p.params.joinToString(", ") { renderType(sub, it, names) } + ") -> " +
            renderType(sub, p.result, names)
        is TypeAdt -> if (p.args.isEmpty()) p.name
        else p.name + "<" + p.args.joinToString(", ") { renderType(sub, it, names) } + ">"
        else -> primitiveTypeName(p) ?: "?"
    }
}

/** 无类型参数的基本类型的显示名；其它类型返回 null。 */
internal fun primitiveTypeName(t: Type): String? = when (t) {
    TypeInt -> "Int"
    TypeFloat -> "Float64"
    TypeBool -> "Bool"
    TypeChar -> "Char"
    TypeString -> "String"
    TypeUnit -> "Unit"
    TypeNever -> "Nothing"
    else -> null
}

private fun varName(index: Int): String {
    val letter = 'a' + (index % 26)
    val round = index / 26
    return if (round == 0) letter.toString() else "$letter$round"
}
