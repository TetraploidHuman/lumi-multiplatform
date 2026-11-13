package lumi.sema

import lumi.core.*
import lumi.diag.Span

/**
 * 类型推断引擎：变量供给、剪枝、联合、实例化、泛化与打印。
 *
 * 采用经典的 **HM + let-polymorphism + 层级（level）泛化**：
 *
 * - 类型本身不可变（见 `lumi.core.Type`），「已解出的类型」在可变替换表 [Subst] 里；
 * - 变量供给（[Ty.nextId]）与当前推断层级（[Ty.level]）就在 [Ty] 上就地推进；
 * - 每个操作拿到 [Sema] 就地改它，只返回自己的结果。
 */
class Ty(
    var sub: Subst = Subst(),
    var nextId: Int = 0,
    /** 当前推断层级。进入一个 `val` 组时抬升，出来时复原。 */
    var level: Int = 0,
) {
    /** 造一个出生层级为当前层级的新类型变量。 */
    fun fresh(): TypeVar = TypeVar(nextId++, level)
}

// ================================================================ 变量供给

/** 造一个新类型变量；出生层级就是当前推断层级。 */
fun fresh(ty: Ty): TypeVar = ty.fresh()

/**
 * 构造一个多态类型：创建 [arity] 个已泛化的变量交给 [build]。
 *
 * 内建函数与方法（`listOf`、`List.map`、`println`……）的类型用这种方式一次性写死，
 * 使用处照常走 [instantiate]。
 */
fun poly(ty: Ty, arity: Int, build: (List<TypeVar>) -> Type): TypeScheme {
    val vars = (0 until arity).map { TypeVar(ty.nextId++, GENERIC_LEVEL) }
    return TypeScheme(vars, build(vars))
}

// ================================================================ 联合

/**
 * 联合两个类型。
 *
 * 失败时记一条诊断并返回 false（调用方通常继续用原来的类型往下走，以便一次编译报出
 * 更多问题）。[what] 描述正在检查的东西，让错误信息贴近用户写法。
 */
fun unify(s: Sema, a: Type, b: Type, span: Span?, what: String = ""): Boolean {
    val sub = s.ty.sub
    val x = prune(sub, a)
    val y = prune(sub, b)
    if (x === y) return true

    // `return` / `break` / `continue` 的类型是 Nothing，与任何类型相容（不约束对方）。
    // 全是 Nothing 的分支由 joinBranches 收成 Nothing，不会留下自由变量。
    if (x === TypeNever || y === TypeNever) return true

    if (x is TypeVar) return bind(s, x, y, span, what)
    if (y is TypeVar) return bind(s, y, x, span, what)

    return when {
        x is TypeList && y is TypeList -> unify(s, x.element, y.element, span, what)
        x is TypeFun && y is TypeFun -> unifyFun(s, x, y, span, what)
        x is TypeAdt && y is TypeAdt -> unifyAdt(s, x, y, span, what)
        else -> {
            report(s, what, x, y, span, "基本类型不同")
            false
        }
    }
}

private fun unifyFun(s: Sema, x: TypeFun, y: TypeFun, span: Span?, what: String): Boolean {
    if (x.params.size != y.params.size) {
        report(s, what, x, y, span, "函数参数个数不同")
        return false
    }
    // 与经典实现一致：形参逐个联合，遇到第一处不匹配就停；返回值总是要联合。
    val paramsOk = firstMismatch(s, x.params.zip(y.params), span, what)
    val resultOk = unify(s, x.result, y.result, span, what)
    return paramsOk && resultOk
}

private fun unifyAdt(s: Sema, x: TypeAdt, y: TypeAdt, span: Span?, what: String): Boolean {
    val detail = when {
        x.key != y.key -> "名义类型不同"
        x.args.size != y.args.size -> "类型实参个数不同"
        else -> null
    }
    return if (detail != null) {
        report(s, what, x, y, span, detail)
        false
    } else {
        firstMismatch(s, x.args.zip(y.args), span, what)
    }
}

/** 联合两类型，丢掉成功与否（调用方几乎从不看）。 */
fun requireUnify(s: Sema, a: Type, b: Type, span: Span?, what: String = "") {
    unify(s, a, b, span, what)
}

/** 依次联合多对类型，**遇到第一处不匹配就停**（与原实现的短路语义一致，诊断集合因此不变）。 */
private fun firstMismatch(s: Sema, pairs: List<Pair<Type, Type>>, span: Span?, what: String): Boolean =
    firstMismatchFrom(s, pairs, 0, span, what)

private fun firstMismatchFrom(s: Sema, pairs: List<Pair<Type, Type>>, index: Int, span: Span?, what: String): Boolean {
    if (index >= pairs.size) return true
    val (a, b) = pairs[index]
    val ok = unify(s, a, b, span, what)
    return if (ok) firstMismatchFrom(s, pairs, index + 1, span, what) else false
}

private fun bind(s: Sema, v: TypeVar, t: Type, span: Span?, what: String): Boolean {
    if (levelOf(s.ty.sub, v) == GENERIC_LEVEL) {
        report(s, what, v, t, span, "泛型变量不能再被约束")
        return false
    }
    if (occurs(s, v, t)) {
        report(s, what, v, t, span, "出现循环类型（无限类型）")
        return false
    }
    adjustLevels(s, levelOf(s.ty.sub, v), t)
    s.ty.sub.withRef(v.id, t)
    return true
}

fun occurs(s: Sema, v: TypeVar, t: Type): Boolean = when (val p = prune(s.ty.sub, t)) {
    is TypeVar -> p.id == v.id
    else -> typeChildren(p).any { occurs(s, v, it) }
}

/** 把 [t] 中层级高于 [target] 的变量降到 [target]，阻止变量「逃逸」出它的作用域。 */
fun adjustLevels(s: Sema, target: Int, t: Type) {
    when (val p = prune(s.ty.sub, t)) {
        is TypeVar -> {
            val lv = levelOf(s.ty.sub, p)
            if (lv > target && lv != GENERIC_LEVEL) s.ty.sub.withLevel(p.id, target)
        }
        else -> for (child in typeChildren(p)) adjustLevels(s, target, child)
    }
}

// ================================================================ 泛化与实例化

/** 把当前层级之上新产生的变量泛化掉，返回带全称量化的类型。 */
fun generalize(s: Sema, t: Type): TypeScheme =
    generalizeIf(s, t) { v -> levelOf(s.ty.sub, v) > s.ty.level }

/** 在**指定层级之上**泛化：用于递归组，先在最外层推断完再统一泛化。 */
fun generalizeAbove(s: Sema, t: Type, outerLevel: Int): TypeScheme =
    generalizeIf(s, t) { v -> levelOf(s.ty.sub, v) > outerLevel }

private fun generalizeIf(s: Sema, t: Type, shouldGeneralize: (TypeVar) -> Boolean): TypeScheme {
    val vars = freeVars(s.ty.sub, t, shouldGeneralize)
    for (v in vars) s.ty.sub.withLevel(v.id, GENERIC_LEVEL)
    return TypeScheme(vars, t)
}

/** 把 [vars] 标记为不可再被约束的全称变量（ADT 的类型参数）。 */
fun markGenericVars(ty: Ty, vars: List<TypeVar>) {
    for (v in vars) {
        val p = prune(ty.sub, v)
        if (p is TypeVar) ty.sub.withLevel(p.id, GENERIC_LEVEL)
    }
}

/** 把全称变量换成当前层级的新变量。 */
fun instantiate(s: Sema, scheme: TypeScheme): Type {
    if (scheme.vars.isEmpty()) return scheme.type
    val bound = LinkedHashSet<Int>()
    for (v in scheme.vars) {
        val p = prune(s.ty.sub, v)
        if (p is TypeVar) bound.add(p.id)
    }
    if (bound.isEmpty()) return scheme.type
    // 先给每个全称变量造一个新变量，再整棵树替换：mapType 保持在类型树上做纯计算。
    // `show` 约束跟着全称变量的实例走，避免 `shower(函数)` 绕过检查。
    val mapping = HashMap<Int, TypeVar>()
    for (id in bound) mapping[id] = s.freshVar()
    return mapType(s.ty.sub, scheme.type) { tv -> mapping[tv.id] ?: tv }
}

/** 用 [args] 逐位替换 [params]，用于把 ADT 声明的字段类型实例化到具体类型。 */
fun substituteParams(s: Sema, t: Type, params: List<TypeVar>, args: List<Type>): Type {
    if (params.isEmpty()) return t
    val sub = s.ty.sub
    val mapping = HashMap<Int, Type>()
    for (i in params.indices) {
        val p = prune(sub, params[i])
        if (p is TypeVar && i < args.size) mapping[p.id] = args[i]
    }
    if (mapping.isEmpty()) return t
    return mapType(sub, t) { tv -> mapping[tv.id] ?: tv }
}

/** 按首次出现顺序收集类型里所有（剪枝后的）变量。 */
fun freeVars(sub: Subst, t: Type, filter: (TypeVar) -> Boolean = { true }): List<TypeVar> {
    val out = LinkedHashSet<TypeVar>()
    collectFreeVars(sub, t, out, filter)
    return out.toList()
}

/** 按首次出现顺序收集一串类型里的自由变量（ADT 的隐式类型参数就是这么定的）。 */
fun freeVarsInTypes(sub: Subst, types: List<Type>): List<TypeVar> {
    val out = LinkedHashSet<TypeVar>()
    types.forEach { collectFreeVars(sub, it, out) { true } }
    return out.toList()
}

private fun collectFreeVars(sub: Subst, t: Type, out: MutableSet<TypeVar>, filter: (TypeVar) -> Boolean) {
    when (val p = prune(sub, t)) {
        is TypeVar -> if (filter(p)) out.add(p)
        else -> for (child in typeChildren(p)) collectFreeVars(sub, child, out, filter)
    }
}

// ================================================================ 诊断

/** 报一条「期望 / 实际」类型的错误。 */
fun report(s: Sema, what: String, expected: Type, actual: Type, span: Span?, detail: String) {
    val subject = if (what.isEmpty()) "类型不匹配" else what
    s.error("$subject：期望 ${showType(s.ty.sub, expected)}，但这里是 ${showType(s.ty.sub, actual)}（$detail）", span)
}

/** 把类型渲染成用户可读文本，未解出的变量依次命名为 `a`、`b`、…… */
fun showTy(s: Sema, t: Type): String = showType(s.ty.sub, t)
