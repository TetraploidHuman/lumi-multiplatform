package lumi.sema

import lumi.ast.*
import lumi.core.*
import lumi.diag.Span

/** 顶层 `val`：依赖分组、推断与降级。 */
// ==================================================================== 顶层绑定

/**
 * 顶层绑定的推断顺序由**依赖关系**决定，而不是源码顺序。
 *
 * 互相递归的一小撮绑定必须放在同一组里当单态处理（这是 HM 的标准限制），但
 * 彼此独立的绑定必须各自成组、各自泛化——否则
 * `val same = { a, b in a == b }` 会被 `main` 里的第一次调用固定成 `Int`。
 *
 * 做法很直白：反复挑出「依赖都已处理完」的绑定成组，剩下的就是环。
 */
internal fun checkTopLevelValues(s: Sema) {
    val bySymbol = s.pendingValues.associateBy { it.symbol }
    val dependencies = s.pendingValues.associate { it.symbol to dependenciesOf(s, it) }
    fun go(remaining: List<GlobalSymbol>) {
        if (remaining.isEmpty()) return
        val ready = remaining.filter { symbol -> dependencies[symbol].orEmpty().none { it in remaining } }
        if (ready.isNotEmpty()) {
            checkValueGroup(s, ready.map { bySymbol.getValue(it) })
            go(remaining.filter { it !in ready })
            return
        }
        // 只取出一个环，不要把环外还依赖环的绑定（如 main）一锅端。
        val cycleSyms = oneValueCycle(remaining, dependencies)
        val cycle = cycleSyms.map { bySymbol.getValue(it) }
        if (cycle.any { it.decl.value !is AstLambda }) {
            for (p in cycle) {
                s.error("顶层绑定 `${p.decl.name}` 参与了初始化环；非函数的绑定不能循环依赖", p.decl.span)
            }
        }
        checkValueGroup(s, cycle)
        go(remaining.filter { it !in cycleSyms })
    }
    go(s.pendingValues.map { it.symbol })
}

/** 在仍待处理的顶层绑定里找一个依赖环（源码出现顺序）。 */
private fun oneValueCycle(
    remaining: List<GlobalSymbol>,
    dependencies: Map<GlobalSymbol, Set<GlobalSymbol>>,
): List<GlobalSymbol> {
    val rem = remaining.toSet()
    val visiting = LinkedHashSet<GlobalSymbol>()
    val visited = HashSet<GlobalSymbol>()
    fun walk(sym: GlobalSymbol): List<GlobalSymbol>? {
        if (sym !in rem || sym in visited) return null
        if (sym in visiting) return visiting.dropWhile { it != sym }
        visiting.add(sym)
        val found = dependencies[sym].orEmpty().asSequence()
            .filter { it in rem }
            .mapNotNull { walk(it) }
            .firstOrNull()
        visiting.remove(sym)
        visited.add(sym)
        return found
    }
    return remaining.firstNotNullOfOrNull { walk(it) } ?: remaining
}

/** 每个顶层绑定直接引用了哪些同程序顶层绑定（自由名字 ∩ 模块可见的全局）。 */
internal fun dependenciesOf(s: Sema, p: PendingValue): Set<GlobalSymbol> {
    val scope = s.modules[p.module] ?: return emptySet()
    val out = LinkedHashSet<GlobalSymbol>()
    freeNamesOfExpr(p.decl.value).mapNotNullTo(out) { scope.values[it] as? GlobalSymbol }
    // `p.magnitude()` 不产生自由名字 `magnitude`；按调用位方法名挂上扩展依赖，
    // 避免与 `main` 同组推断时把多态扩展钉死。
    val methods = buildSet {
        addAll(methodCallNamesOfExpr(p.decl.value))
        if (usesEqualityOp(p.decl.value)) add("eq")
        if (usesDisplay(p.decl.value)) add("toString")
    }
    scope.methods.forEach { (key, sym) ->
        if (key.substringAfter('.') in methods && sym.id != p.symbol.id) out.add(sym)
    }
    return out
}

internal fun checkValueGroup(s: Sema, group: List<PendingValue>) {
    val items = group.map { p ->
        val convExpected = conventionMethodExpected(s, p)
        RecItem(
            p.decl.value,
            p.decl.typeHint,
            p.decl.span,
            p.module,
            "顶层绑定 `${p.decl.name}` 的类型注解",
            "顶层绑定 `${p.decl.name}`",
            expected = convExpected,
        )
    }
    // 每个绑定检查右边时用一份全新的帧栈（与旧实现把 `frames` 整个换掉等价）。
    val results = inferRecursiveGroup(
        s,
        items,
        prepareCheck = { it.frames.clear(); it.frames.add(Frame()) },
    ) { sema, monos ->
        for (i in group.indices) {
            val p = group[i]
            sema.publishGlobal(GlobalSymbol(monoType(monos[i]), p.symbol.id, p.symbol.qualifiedName))
        }
        group.map { Scope(null, it.module) }
    }
    val finalized = ArrayList<GlobalSymbol>(group.size)
    for (i in group.indices) {
        val p = group[i]
        val symbol = GlobalSymbol(results[i].scheme, p.symbol.id, p.symbol.qualifiedName)
        s.publishGlobal(symbol)
        finalized.add(symbol)
    }
    for (i in group.indices) {
        val symbol = finalized[i]
        val core = results[i].core
        s.globals.add(CoreGlobal(symbol.id, symbol.qualifiedName, core, core.type))
    }
}

/**
 * 一组递归绑定的占位协议。分组算法仍由调用方决定。
 *
 * 占位变量生在抬高后的层级上，检查完相对进入前的层级泛化，于是函数参数能被泛化。
 * 全部占位先经 [install] 放进作用域，再检查任何右边。
 */
internal class RecItem(
    val value: AstExpr,
    val typeHint: AstTypeRef?,
    val span: Span,
    val module: String,
    val hintWhat: String,
    val unifyWhat: String,
    /** 无显式注解时的期望类型（如约定方法 `eq` → `(Self, Self) -> Bool`）。 */
    val expected: Type? = null,
)

/**
 * 手写约定方法：把 `eq(other)` 的 `other` 钉成与 `this` 同型，避免必须写 `other: T` 或 match。
 * `toString` 同理钉成 `(Self) -> String`。
 *
 * 只在解糖后形参数量已对齐时施加（`this` + 用户形参）；柯里化
 * `val eq = { other in … }` 仍交给调用位报「不要写成柯里化」。
 */
internal fun conventionMethodExpected(s: Sema, p: PendingValue): Type? {
    val recv = p.decl.receiverType ?: return null
    if (!isConventionMethod(p.decl.name)) return null
    val lambda = p.decl.value as? AstLambda ?: return null
    val need = if (p.decl.name == "eq") 2 else 1
    if (lambda.params.size != need) return null
    // 期望类型要生在**组内层级**上：inferRecursiveGroup 随后会把层级抬到 outer+1，
    // 只有出生层级高于 outer 的变量才会被泛化。否则用户定义的泛型约定方法
    // （`val Map.eq(other: Map)`）会被第一次调用钉死成单态。
    val outerLevel = s.ty.level
    s.withTypeLevel(outerLevel + 1)
    val hint = resolveTypeRef(
        s,
        AstTypeName(recv, emptyList(), p.decl.span),
        null,
        p.module,
        emptyMap(),
    )
    val self = prune(s.ty.sub, hint.type)
    val expected = when (p.decl.name) {
        "eq" -> TypeFun(listOf(self, self), TypeBool)
        else -> TypeFun(listOf(self), TypeString)
    }
    s.withTypeLevel(outerLevel)
    return expected
}

internal class RecResult(val core: CoreExpr, val scheme: TypeScheme)

internal fun inferRecursiveGroup(
    s: Sema,
    items: List<RecItem>,
    prepareCheck: (Sema) -> Unit = {},
    install: (Sema, List<TypeVar>) -> List<Scope>,
): List<RecResult> {
    val outer = s.ty.level
    s.withTypeLevel(outer + 1)
    // 每个绑定：解析注解、造占位、按注解/约定钉住、预声明语法闭包。
    val monos = ArrayList<TypeVar>(items.size)
    val hints = ArrayList<Type?>(items.size)
    for (item in items) {
        val resolved = item.typeHint?.let { resolveTypeRef(s, it, null, item.module, emptyMap()) }
        val hintType = resolved?.type?.let { prune(s.ty.sub, it) }
        val mono = s.freshVar()
        if (hintType != null) requireUnify(s, mono, hintType, item.span, item.hintWhat)
        // 约定方法期望类型也参与预声明元数（`eq` 二元），并钉住占位。
        val pre = hintType ?: item.expected
        if (hintType == null && item.expected != null) {
            requireUnify(s, mono, item.expected, item.span, item.unifyWhat)
        }
        predeclareFunctionType(s, mono, item.value, pre)
        monos.add(mono)
        hints.add(hintType)
    }
    val scopes = install(s, monos)
    // 逐个检查右边，并把结果类型并回占位。
    val cores = ArrayList<CoreExpr>(items.size)
    for (i in items.indices) {
        val item = items[i]
        val expect = hints[i] ?: item.expected
        prepareCheck(s)
        val core = if (expect != null) {
            checkExprExpected(s, item.value, scopes[i], expect)
        } else {
            checkExpr(s, item.value, scopes[i])
        }
        requireUnify(s, monos[i], core.type, item.span, item.unifyWhat)
        cores.add(core)
    }
    // 相对进入前的层级泛化：占位生在 outer+1，于是函数参数也能被泛化。
    s.withTypeLevel(outer)
    val out = ArrayList<RecResult>(items.size)
    for (i in items.indices) {
        val base = generalizeAbove(s, monos[i], outer)
        out.add(RecResult(cores[i], base))
    }
    return out
}

/**
 * 递归绑定的关键一步：如果右边**语法上就是闭包**，先把绑定类型定成对应元数的函数。
 *
 * 否则函数体里引用自己时，那个类型变量还没被联合成函数，`fib(n - 1)` 这类写法会
 * 报「这里不是函数」。这与 OCaml 处理 `let rec f = fun x -> …` 的做法一致。
 */
internal fun predeclareFunctionType(s: Sema, mono: TypeVar, value: AstExpr, expected: Type? = null) {
    val lambda = value as? AstLambda ?: return
    val arity = implicitParamCount(lambda, expected?.let { prune(s.ty.sub, it) })
    val params = freshVars(s, arity)
    val result = s.freshVar()
    requireUnify(s, mono, TypeFun(params, result), value.span, "递归绑定的函数类型")
}
