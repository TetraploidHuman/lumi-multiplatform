package lumi.sema

import lumi.ast.*
import lumi.core.*
import lumi.diag.Span

/** 模式检查、穷尽性。 */
// ================================================================ 模式

/** 检查一个模式的结果：降级后的模式、以及绑定后的作用域。 */
internal class PatternCheck(val pattern: CorePattern, val env: Scope)

internal fun checkPattern(
    s: Sema,
    p: AstPattern,
    subject: Type,
    env: Scope,
    mutable: Boolean = false,
    boundNames: MutableSet<String> = HashSet(),
): PatternCheck = when (p) {
    is AstPatWild -> PatternCheck(CorePatWild(subject), env)
    is AstPatLiteral -> checkLiteralPattern(s, p, subject, env)
    is AstPatBind -> checkBindPattern(s, p, subject, env, mutable, boundNames)
    is AstPatCtor -> checkCtorPattern(s, p, subject, env, mutable, boundNames)
}

private fun checkLiteralPattern(s: Sema, p: AstPatLiteral, subject: Type, env: Scope): PatternCheck {
    val lit = literalOf(p.literal)
        ?: run {
            s.error("`match` 模式只支持字面量、变体、绑定与 `_`", p.span)
            return PatternCheck(CorePatWild(subject), env)
        }
    requireUnify(s, subject, literalType(lit), p.span, "模式字面量")
    return PatternCheck(CorePatLit(lit, subject), env)
}

private fun checkBindPattern(
    s: Sema,
    p: AstPatBind,
    subject: Type,
    env: Scope,
    mutable: Boolean,
    boundNames: MutableSet<String>,
): PatternCheck {
    // 裸名字：先看它是不是作用域里的无载荷变体（`None` / `Quit` / `Red`）。
    val symbol = env.lookup(p.name, s)
    if (symbol is CtorSymbol) {
        return checkCtorPattern(s, symbol, emptyList(), subject, env, p.span, mutable, boundNames)
    }
    if (!boundNames.add(p.name)) s.error("模式里重复绑定了 `${p.name}`", p.span)
    val slot = s.allocSlot()
    env.define(LocalSymbol(monoType(subject), p.name, slot, mutable))
    return PatternCheck(CorePatBind(slot, p.name, subject), env)
}

private fun checkCtorPattern(
    s: Sema,
    p: AstPatCtor,
    subject: Type,
    env: Scope,
    mutable: Boolean,
    boundNames: MutableSet<String>,
): PatternCheck {
    val symbol = env.lookup(p.name, s)
    return if (symbol is CtorSymbol) {
        checkCtorPattern(s, symbol, p.args, subject, env, p.span, mutable, boundNames)
    } else {
        s.error("`${p.name}` 不是变体构造子", p.span)
        PatternCheck(CorePatWild(subject), env)
    }
}



internal fun checkCtorPattern(
    s: Sema,
    symbol: CtorSymbol,
    args: List<AstPattern>,
    subject: Type,
    env: Scope,
    span: Span,
    mutable: Boolean = false,
    boundNames: MutableSet<String> = HashSet(),
): PatternCheck {
    val decl = s.decls[symbol.declKey]
    val v = symbol.variant
    val fieldTypes: List<Type> = if (decl != null) {
        val freshened = freshenVariant(s, decl, v)
        requireUnify(s, subject, freshened.resultType, span, "变体模式 `${v.name}`")
        freshened.fieldTypes
    } else {
        s.error("内部错误：变体模式 `${v.name}` 找不到类型声明", span)
        emptyList()
    }
    if (v.fields.size != args.size) {
        s.error("`${v.name}` 有 ${v.fields.size} 个载荷，模式里给了 ${args.size} 个", span)
    }
    val checked = checkPatternArgs(s, args, fieldTypes, env, mutable, boundNames)
    val typeName = decl?.name ?: symbol.declKey
    return PatternCheck(CorePatCtor(typeName, v.tag, v.name, checked.parts, subject), checked.env)
}

/** 一组子模式。来源比模式短时补类型变量，好让一次编译继续报后面的问题。 */
private class CheckedArgs(val parts: List<CorePattern>, val env: Scope)

private fun checkPatternArgs(
    s: Sema,
    args: List<AstPattern>,
    types: List<Type>,
    env: Scope,
    mutable: Boolean,
    boundNames: MutableSet<String>,
): CheckedArgs {
    val parts = mutableListOf<CorePattern>()
    var bound = env
    for (i in args.indices) {
        val fieldType = if (i < types.size) types[i] else s.freshVar()
        val arg = checkPattern(s, args[i], fieldType, bound, mutable, boundNames)
        bound = arg.env
        parts += arg.pattern
    }
    return CheckedArgs(parts, bound)
}

internal fun literalOf(e: AstExpr): CoreLiteral? = when (e) {
    is AstIntLit -> CoreLitInt(e.value)
    is AstFloatLit -> CoreLitFloat(e.value)
    is AstBoolLit -> CoreLitBool(e.value)
    is AstCharLit -> CoreLitChar(e.value)
    is AstStringLit -> plainStringText(e.parts)?.let { CoreLitString(it) }
    else -> null
}

internal fun literalType(lit: CoreLiteral): Type = when (lit) {
    is CoreLitInt -> TypeInt
    is CoreLitFloat -> TypeFloat
    is CoreLitBool -> TypeBool
    is CoreLitChar -> TypeChar
    is CoreLitString -> TypeString
    CoreLitUnit -> TypeUnit
}

// ================================================================ 穷尽性

/**
 * 只检查**最外层**是否穷尽：和类型看每个变体是否都有臂、`Bool` 看 true/false、
 * 积类型看有没有对应的构造子臂、其余类型看有没有不可驳臂。
 * 载荷里的嵌套模式不在编译期展开（运行期没命中会 trap），这样检查器只需扫一遍
 * 臂、不需要模式矩阵递归。
 */
internal fun checkExhaustive(s: Sema, arms: List<CoreArm>, subject: Type, span: Span) {
    val patterns = arms.map { it.pattern }
    val missing = missingTopLevel(s, patterns, prune(s.ty.sub, subject))
    if (missing.isNotEmpty()) {
        s.error("`match` 不穷尽：还缺少 ${missing.joinToString("、")}（§4.7 要求穷尽）", span)
    }
    // 只有 `_` / 裸绑定是不可驳的；构造子臂即便覆盖了某个变体也仍然往下试。
    val redundant = (0 until arms.lastIndex).firstOrNull { i -> isIrrefutable(patterns[i]) }
    if (redundant != null) {
        s.warning("第 ${redundant + 1} 条臂已经能匹配全部情况，之后的臂永远不会被选中", span)
    }
}

private fun isIrrefutable(p: CorePattern): Boolean = p is CorePatWild || p is CorePatBind

/** 最外层还缺哪些情形：只看臂的构造子 / 字面量形状，不递归载荷。 */
private fun missingTopLevel(s: Sema, patterns: List<CorePattern>, type: Type): List<String> {
    if (patterns.any(::isIrrefutable)) return emptyList()
    return when (type) {
        TypeBool -> {
            val covered = patterns.mapNotNull { (it as? CorePatLit)?.value as? CoreLitBool }.map { it.value }.toSet()
            buildList {
                if (true !in covered) add("true")
                if (false !in covered) add("false")
            }
        }
        TypeUnit -> if (patterns.any { (it as? CorePatLit)?.value is CoreLitUnit }) emptyList() else listOf("()")
        is TypeAdt -> missingTopLevelAdt(s, patterns, type)
        else -> listOf("_")
    }
}

/** 变体 / 字段是否都有臂；载荷模式不往下看。 */
private fun missingTopLevelAdt(s: Sema, patterns: List<CorePattern>, t: TypeAdt): List<String> {
    // 声明缺失时不能假装已穷尽。
    val decl = s.decls[t.key] ?: return listOf("${t.name}(…)")
    val tags = patterns.filterIsInstance<CorePatCtor>().map { it.tag }.toSet()
    return if (decl.kind == TypeKind.PRODUCT) {
        if (0 in tags) emptyList() else listOf("${t.name}(…)")
    } else {
        decl.variants.flatMap { v ->
            if (v.tag in tags) emptyList() else listOf(if (v.fields.isEmpty()) v.name else "${v.name}(…)")
        }
    }
}
