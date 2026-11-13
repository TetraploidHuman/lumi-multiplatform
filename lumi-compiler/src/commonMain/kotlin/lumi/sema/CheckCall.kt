package lumi.sema

import lumi.ast.*
import lumi.core.*
import lumi.diag.Span

/** 调用、构造、方法、字段访问。 */
// ---------------------------------------------------------------- 调用

internal fun checkCall(s: Sema, e: AstCall, env: Scope): CoreExpr {
    val callee = e.callee
    val named = e.args.any { it.name != null }
    // 内建函数（println / show / assert / panic …）的命名实参：先重排成位置实参，
    // 再走原有的特判路径；`listOf` 这类变长函数没有形参名，保持拒绝。
    if (named && callee is AstNameRef) rewriteBuiltinNamedArgs(s, e, callee, env)?.let { return it }
    if (callee is AstFieldAccess) return checkMethodCall(s, e, callee, env)
    if (callee is AstNameRef) return checkNamedCalleeCall(s, e, callee, env, named)
    // 非名字被调用者只能是函数值，不接受命名实参。
    if (named) {
        s.error("命名实参只能用于直接声明的函数", e.span)
        return unitExpr(e.span)
    }
    return checkIndirectCall(s, e, env, false, null, "?")
}

/** 把内建函数的命名实参改写成位置实参后重查；不适用时返回 null。 */
private fun rewriteBuiltinNamedArgs(
    s: Sema,
    e: AstCall,
    callee: AstNameRef,
    env: Scope,
): CoreExpr? {
    if (env.lookupLocal(callee.name) != null) return null
    val symbol = env.lookupGlobal(callee.name, s) as? BuiltinSymbol ?: return null
    val names = s.prelude.lookupParams(callee.name)
    if (names == null) {
        s.error("内建函数 `${callee.name}` 不支持命名实参", e.span)
        return unitExpr(e.span)
    }
    val slots = arrangeArgs(
        s, "内建函数", callee.name, e.args, names, List(names.size) { null }, e.span,
    )
    if (slots == null) return unitExpr(e.span)
    val positional = slots.filterNotNull().map { AstArg(null, it.value, it.span) }
    return checkCall(s, AstCall(callee, positional, e.span), env)
}

/** `name(...)`：按符号种类分派到构造、内建特判或普通应用。 */
private fun checkNamedCalleeCall(
    s: Sema,
    e: AstCall,
    callee: AstNameRef,
    env: Scope,
    named: Boolean,
): CoreExpr {
    // 局部名字优先，其次是模块/前奏。
    val local = env.lookupLocal(callee.name)
    return when (val symbol = local ?: env.lookupGlobal(callee.name, s)) {
        // 变体 / 积类型构造：需要命名参数重排。
        is CtorSymbol -> checkConstruction(s, symbol, e, env)
        is BuiltinSymbol -> checkBuiltinCall(s, e, callee, env, named)
        is GlobalSymbol -> checkIndirectCall(s, e, env, named, s.valueSignatures[symbol.id], callee.name)
        is LocalSymbol -> if (named) {
            s.error("函数值调用不支持命名实参；请直接调用声明的函数", e.span)
            unitExpr(e.span)
        } else {
            checkIndirectCall(s, e, env, false, null, callee.name)
        }
        null -> checkIndirectCall(s, e, env, named, null, callee.name)
    }
}

/** 内建函数调用：少数名字有专门降级，其余当普通函数值应用。 */
private fun checkBuiltinCall(
    s: Sema,
    e: AstCall,
    callee: AstNameRef,
    env: Scope,
    named: Boolean,
): CoreExpr {
    if (named) {
        s.error("内建函数 `${callee.name}` 不支持命名实参", e.span)
        return unitExpr(e.span)
    }
    return when (callee.name) {
        // `listOf(...)` 参数个数不固定。
        "listOf" -> checkListOf(s, e, env)
        // `println` / `print` 走约定 `.toString`，`show` 是结构原语。
        in PRINT_FUNCTIONS, "show" -> checkShowLike(s, callee.name, e, env)
        else -> checkIndirectCall(s, e, env, false, null, callee.name)
    }
}

/** `show(x)` 是结构原语；`println` / 插值才走约定 `.toString`。 */
private fun checkShowLike(s: Sema, name: String, e: AstCall, env: Scope): CoreExpr {
    if (e.args.size != 1) {
        s.error("`$name` 需要 1 个参数", e.span)
        return unitExpr(e.span)
    }
    val value = checkExpr(s, e.args[0].value, env)
    if (name == "show") return structuralShowCore(s, value, e.span)
    val shown = showCore(s, value, e.span, env.module)
    val fnType = TypeFun(listOf(TypeString), TypeUnit)
    return CoreCall(CoreBuiltinRef(name, fnType, e.span), listOf(shown), TypeUnit, e.span)
}

/**
 * 普通函数调用：先检查被调用者，再按签名补齐命名实参/默认值，否则走标准应用规则。
 */
private fun checkIndirectCall(
    s: Sema,
    e: AstCall,
    env: Scope,
    named: Boolean,
    signature: Signature?,
    label: String,
): CoreExpr {
    val fn = checkExpr(s, e.callee, env)
    val fnType = prune(s.ty.sub, fn.type) as? TypeFun

    // 有签名且（用了命名实参 或 函数声明了默认值）时，由 sema 补齐/重排实参。
    if (signature != null && (named || signature.defaults.any { it != null })) {
        return applySignatureCall(s, e, env, fn, fnType, signature, label)
    }
    if (named) {
        s.error(
            "函数值调用不支持命名实参；请直接调用声明的函数",
            e.span,
        )
        return unitExpr(e.span)
    }
    val expectedArgs = fnType?.params?.takeIf { it.size == e.args.size }
    val args = checkArgExprs(s, e.args, env, expectedArgs)
    return applyFunction(s, fn, args, e.span)
}

/** 声明过的函数：按 [Signature] 重排实参并补默认值。 */
private fun applySignatureCall(
    s: Sema,
    e: AstCall,
    env: Scope,
    fn: CoreExpr,
    fnType: TypeFun?,
    sig: Signature,
    label: String,
): CoreExpr {
    val fnParams = fnType?.params
    if (fnParams == null) {
        s.error("`$label` 不是函数，不能使用命名实参或默认值", e.span)
        return unitExpr(e.span)
    }
    if (sig.names.size != fnParams.size) {
        s.error(
            "函数 `$label` 的签名和类型参数个数不一致",
            e.span,
        )
        return unitExpr(e.span)
    }
    val coreArgs = checkSlots(s, "函数", label, e.args, env, fnParams, sig, e.span)
        ?: return unitExpr(e.span)
    return applyFunction(s, fn, coreArgs, e.span)
}

/**
 * 按形参名把实参排进槽位；缺省位置留给默认值。
 *
 * `f(b = 2, a = 1)` 与 `f(1, 2)` 在 Core 里完全一样，执行层不需要知道名字。
 * 直接声明的函数、内建方法、扩展方法共用这一份重排逻辑。
 */
private fun arrangeArgs(
    s: Sema,
    kind: String,
    label: String,
    args: List<AstArg>,
    names: List<String>,
    defaults: List<AstExpr?>,
    span: Span,
): List<AstArg?>? {
    if (names.isEmpty()) {
        s.error("$kind `$label` 没有形参，不能使用命名实参或默认值", span)
        return null
    }
    val slots = arrayOfNulls<AstArg>(names.size)
    var failed = false
    fun fail(message: String, at: Span) {
        s.error(message, at)
        failed = true
    }
    var next = 0
    for (arg in args) {
        val name = arg.name
        if (arg.trailing) {
            // 尾随闭包按 Kotlin 语义绑定到最后一个形参；前面的位置实参仍从左往右填。
            // `names` 为空的情形已在函数开头报错返回，这里不必再判。
            val index = slots.lastIndex
            if (slots[index] != null) {
                fail("$kind `$label` 的最后一个形参已被占用，不能再接受尾随闭包", arg.span)
            } else {
                slots[index] = arg
            }
        } else if (name != null) {
            val index = names.indexOf(name)
            when {
                index < 0 -> fail("$kind `$label` 没有名为 `$name` 的形参", arg.span)
                slots[index] != null -> fail("形参 `$name` 被重复赋值", arg.span)
                else -> slots[index] = arg
            }
        } else {
            while (next < slots.size && slots[next] != null) next++
            if (next >= slots.size) {
                fail("$kind `$label` 的实参太多（只有 ${slots.size} 个形参）", arg.span)
            } else {
                slots[next] = arg
                next++
            }
        }
    }
    val missing = names.indices.filter { slots[it] == null && defaults.getOrNull(it) == null }
    if (missing.isNotEmpty()) {
        val shown = missing.joinToString("、") { "`${names[it]}`" }
        fail("$kind `$label` 缺少实参：$shown", span)
    }
    return if (failed) null else slots.toList()
}

/**
 * 按槽位逐个检查实参：给到的按对应形参类型检查，缺的用声明处的默认值补。
 * 直接声明的函数与扩展方法共用这一份逻辑；构造子的载荷规则不同，另走一条路。
 */
private fun lowerSlots(
    s: Sema,
    env: Scope,
    slots: List<AstArg?>,
    expected: List<Type>,
    defaults: List<AstExpr?>,
    declModule: String?,
    span: Span,
    missing: (Int) -> String,
): List<CoreExpr>? {
    val args = ArrayList<CoreExpr>(expected.size)
    for (i in expected.indices) {
        val given = slots[i]
        val core = if (given != null) {
            checkExprExpected(s, given.value, env, expected[i])
        } else {
            val default = defaults.getOrNull(i)
            if (default == null) {
                s.error(missing(i), span)
                return null
            }
            val module = declModule
            if (module == null) {
                s.error(missing(i), span)
                return null
            }
            checkExprExpected(s, default, Scope(null, module), expected[i])
        }
        args += core
    }
    return args
}

/**
 * 按签名把调用实参变成 Core 实参：先按名字/位置排进槽位，再逐参检查并补默认值。
 *
 * 直接声明的函数、内建方法与用户扩展共用这一条路；构造子的载荷规则不同，另走一条。
 */
private fun checkSlots(
    s: Sema,
    kind: String,
    label: String,
    args: List<AstArg>,
    env: Scope,
    expected: List<Type>,
    sig: Signature,
    span: Span,
): List<CoreExpr>? {
    val slots = arrangeArgs(s, kind, label, args, sig.names, sig.defaults, span) ?: return null
    return lowerSlots(s, env, slots, expected, sig.defaults, sig.module, span) {
        "$kind `$label` 缺少实参：`${sig.names[it]}`"
    }
}

internal fun checkListOf(
    s: Sema,
    e: AstCall,
    env: Scope,
    elementExpected: Type? = null,
): CoreExpr {
    val elements = if (elementExpected != null && e.args.isNotEmpty()) {
        checkArgExprs(s, e.args, env, List(e.args.size) { elementExpected })
    } else {
        checkArgExprs(s, e.args, env)
    }
    val elementType = s.freshVar()
    for (c in elements) {
        requireUnify(s, elementType, c.type, e.span, "`listOf` 的元素")
    }
    val fnType = TypeFun(elements.map { elementType }, TypeList(elementType))
    return CoreCall(CoreBuiltinRef("List.of", fnType, e.span), elements, TypeList(elementType), e.span)
}

/** 构造积类型或和类型的值，支持命名参数、位置参数与声明处的默认值。 */
internal fun checkConstruction(s: Sema, symbol: CtorSymbol, e: AstCall, env: Scope): CoreExpr {
    val decl = s.decls[symbol.declKey]
    if (decl == null) {
        s.error("内部错误：构造子 `${symbol.variant.name}` 找不到类型声明", e.span)
        return unitExpr(e.span)
    }
    val v = symbol.variant
    val freshened = freshenVariant(s, decl, v)
    val fieldTypes = freshened.fieldTypes
    val defaults = s.ctorDefaults["${decl.key}#${v.tag}"] ?: List(fieldTypes.size) { null }
    val declModule = s.declModule[decl.key]

    val anyNamed = e.args.any { it.name != null }
    val allNamed = e.args.all { it.name != null }
    if (anyNamed && !allNamed) {
        s.error("构造 `${v.name}` 时不能混用命名参数与位置参数", e.span)
    }

    val slots = checkCtorArgs(s, e, env, v, fieldTypes, allNamed)
    val fields = fillCtorFields(s, e, v, fieldTypes, defaults, declModule, slots)
    return CoreConstruct(decl.name, v.tag, v.name, fields, freshened.resultType, e.span)
}

/** 逐个检查构造实参并按名字/位置放进槽位；错误就地累积。 */
private fun checkCtorArgs(
    s: Sema,
    e: AstCall,
    env: Scope,
    v: VariantInfo,
    fieldTypes: List<Type>,
    allNamed: Boolean,
): Array<CoreExpr?> {
    val slots = arrayOfNulls<CoreExpr>(fieldTypes.size)
    for ((i, arg) in e.args.withIndex()) {
        // 零载荷构造子没有「最后一个载荷」可绑；静默丢弃整块用户代码比报错更糟。
        if (arg.trailing && fieldTypes.isEmpty()) {
            s.error("`${v.name}` 没有载荷，不能接受尾随闭包", arg.span)
        } else {
            val index = ctorArgIndex(s, v, arg, i, fieldTypes.size, allNamed)
            val argCore = if (index in fieldTypes.indices) {
                checkExprExpected(s, arg.value, env, fieldTypes[index])
            } else {
                checkExpr(s, arg.value, env)
            }
            if (index in slots.indices) {
                val duplicate = slots[index] != null
                slots[index] = argCore
                if (duplicate) s.error("载荷 `${v.fields[index].name}` 被重复赋值", arg.span)
            } else if (index >= fieldTypes.size) {
                s.error("`${v.name}` 只接受 ${fieldTypes.size} 个载荷，这里给了 ${e.args.size} 个", arg.span)
            }
        }
    }
    return slots
}

/** 实参该落到哪个载荷槽位；命名模式下未知名字返回 -1 并报错。 */
private fun ctorArgIndex(
    s: Sema,
    v: VariantInfo,
    arg: AstArg,
    position: Int,
    fieldCount: Int,
    allNamed: Boolean,
): Int {
    if (!allNamed) {
        // 尾随闭包（构造器最后一个载荷是函数时才可能出现）绑定到最后一个载荷。
        return if (arg.trailing) fieldCount - 1 else position
    }
    val at = v.fields.indexOfFirst { it.name == arg.name }
    return if (at < 0) {
        s.error("`${v.name}` 没有名为 `${arg.name}` 的载荷", arg.span)
        -1
    } else {
        at
    }
}

/** 补齐未给出的载荷（用声明处默认值），产出 Core 载荷列表。 */
private fun fillCtorFields(
    s: Sema,
    e: AstCall,
    v: VariantInfo,
    fieldTypes: List<Type>,
    defaults: List<AstExpr?>,
    declModule: String?,
    slots: Array<CoreExpr?>,
): List<CoreExpr> {
    val fields = ArrayList<CoreExpr>(fieldTypes.size)
    for (i in fieldTypes.indices) {
        val given = slots[i]
        if (given != null) {
            requireUnify(s, fieldTypes[i], given.type, e.span, "载荷 `${v.fields[i].name}`")
            fields += given
        } else {
            val default = defaults.getOrNull(i)
            if (default != null && declModule != null) {
                fields += checkExprExpected(s, default, Scope(null, declModule), fieldTypes[i])
            } else {
                fields += unitExpr(e.span)
                s.error("构造 `${v.name}` 缺少载荷 `${v.fields[i].name}`", e.span)
            }
        }
    }
    return fields
}

/**
 * 普通函数调用。
 *
 * 走标准的应用规则（Algorithm W）：把被调用者的类型与 `(实参类型…) -> 新变量` 联合。
 * 这样 `val compose = { f, g in { x in f(g(x)) } }` 里没有任何类型注解的 `f` / `g`
 * 也能被推成函数类型；如果被调用者的类型已经确定而不是函数，[unify] 会给出
 * 「期望函数、这里是 Int」这样的错误。
 */
internal fun applyFunction(s: Sema, fn: CoreExpr, args: List<CoreExpr>, span: Span): CoreExpr {
    val result = s.freshVar()
    requireUnify(s, fn.type, TypeFun(args.map { it.type }, result), span, "函数调用")
    return CoreCall(fn, args, prune(s.ty.sub, result), span)
}


/**
 * `recv.name(args)`：内建 → 积字段函数 → 用户扩展 → 约定方法软默认。
 * 内建 / 软默认降成 [CoreBuiltinRef]；扩展降成 [CoreGlobalGet]。
 */
internal fun checkMethodCall(s: Sema, e: AstCall, callee: AstFieldAccess, env: Scope): CoreExpr {
    val receiver = checkExpr(s, callee.receiver, env)
    return checkMethodCallOn(s, e, callee.name, receiver, env, callee.span)
}

/** 接收者与它的内建方法匹配结果。 */
private class ReceiverMatch(val type: Type, val name: String?, val builtin: TypeScheme?)

/** 已知接收者 Core 表达式的方法调用。 */
internal fun checkMethodCallOn(
    s: Sema,
    e: AstCall,
    name: String,
    receiver: CoreExpr,
    env: Scope,
    span: Span,
): CoreExpr {
    val named = e.args.any { it.name != null }
    val match = matchBuiltinMethod(s, name, receiver, span)
    val receiverType = match.type
    match.builtin?.let { scheme ->
        val names = match.name?.let { s.prelude.lookupParams("$it.$name") } ?: emptyList()
        return applyMethodScheme(
            s, e, name, env, receiver, scheme, Signature(names, emptyList(), null),
            calleeCore = { fnInst, at -> CoreBuiltinRef("${match.name ?: "?"}.$name", fnInst, at) },
        )
    }

    // 用户积类型：`box.f(x)` 在字段是函数时表示取出再调用（优先于同名扩展）。
    val adt = receiverType as? TypeAdt
    val decl = adt?.let { s.declOf(it) }
    val index = decl?.fieldIndex?.get(name)
    if (adt != null && decl != null && index != null && decl.kind == TypeKind.PRODUCT) {
        return checkProductFieldCall(s, e, name, receiver, env, span, adt, decl, index, match.name, named)
    }

    val ext = match.name?.let { lookupExtension(s, env.module, it, name) }
    if (ext != null) return applyExtensionCall(s, e, name, env, receiver, ext)

    // 约定方法软默认在接收者推断后应用；泛型函数需要显式传入回调。
    if (named && isConventionMethod(name)) {
        s.error("约定方法 `$name` 不支持命名实参", e.span)
        return unitExpr(e.span)
    }
    if (isConventionMethod(name) && receiverType !is TypeVar) {
        val fn = resolveConventionMethod(s, env.module, receiver.type, name, e.span)
        if (fn != null) {
            val fnType = prune(s.ty.sub, fn.type) as? TypeFun
            if (fnType != null) {
                val args = checkArgExprs(s, e.args, env, fnType.params.drop(1))
                return callTyped(
                    s, fn, fnType, listOf(receiver) + args, e.span, "方法 `$name`",
                )
            }
        }
        // 没有用户方法：软默认就是结构原语（与 `==` / `println` 的兜底一致）。
        if (name == "eq") {
            if (e.args.size != 1) {
                s.error(
                    "约定方法 `eq` 需要 1 个参数（写成 `eq(other)`）", e.span,
                )
                return unitExpr(e.span)
            }
            val arg = checkExpr(s, e.args[0].value, env)
            requireUnify(s, receiver.type, arg.type, e.span, "约定方法 `eq` 的实参")
            return CoreOpExpr(CoreOp.EQ, listOf(receiver, arg), TypeBool, e.span)
        }
        val fnType = TypeFun(listOf(receiver.type), TypeString)
        return callTyped(
            s, CoreBuiltinRef(Builtin.Show.id, fnType, e.span), fnType,
            listOf(receiver), e.span, "方法 `toString`",
        )
    }

    methodMissing(s, name, receiver, receiverType, e.span)
    return unitExpr(e.span)
}

/**
 * 查接收者的内建方法。
 *
 * 接收者还没定下来时（典型情形：递归函数的返回值上继续链式调用），
 * 如果这个方法名只属于一个内建接收者，就用它反推出接收者的形状。
 * 名字有歧义（如 `len` 同时属于 List 与 String）时不猜，直接报错要求注解。
 */
private fun matchBuiltinMethod(s: Sema, name: String, receiver: CoreExpr, span: Span): ReceiverMatch {
    val type = prune(s.ty.sub, receiver.type)
    val recvName = preludeReceiverName(s, type)
    recvName?.let { s.prelude.lookupMethod(it, name) }?.let { scheme ->
        return ReceiverMatch(type, recvName, scheme)
    }
    if (type !is TypeVar) return ReceiverMatch(type, recvName, null)
    val owners = s.prelude.ownersOf(name)
    if (owners.size != 1) return ReceiverMatch(type, recvName, null)
    val candidate = s.prelude.lookupMethod(owners[0], name) ?: return ReceiverMatch(type, recvName, null)
    val candidateType = instantiate(s, candidate)
    val candidateFn = prune(s.ty.sub, candidateType) as? TypeFun
    if (candidateFn == null || candidateFn.params.isEmpty()) return ReceiverMatch(type, recvName, null)
    requireUnify(s, type, candidateFn.params[0], span, "方法 `$name` 的接收者")
    return ReceiverMatch(prune(s.ty.sub, receiver.type), owners[0], candidate)
}

/** 积类型的字段是函数：取出字段再按普通函数调用。 */
private fun checkProductFieldCall(
    s: Sema,
    e: AstCall,
    name: String,
    receiver: CoreExpr,
    env: Scope,
    span: Span,
    adt: TypeAdt,
    decl: TypeDecl,
    index: Int,
    receiverName: String?,
    named: Boolean,
): CoreExpr {
    val fieldType = substituteParams(s, decl.fields[index].type, decl.params, adt.args)
    val prunedField = prune(s.ty.sub, fieldType)
    if (prunedField !is TypeFun && prunedField !is TypeVar) {
        // 字段不是函数时，允许同名用户扩展（扩展可充当字段的 setter）。
        val ext = receiverName?.let { lookupExtension(s, env.module, it, name) }
        if (ext != null) return applyExtensionCall(s, e, name, env, receiver, ext)
        s.error(
            "`$name` 是字段而不是方法；去掉括号写成 `….$name`",
            e.span,
        )
        return unitExpr(e.span)
    }
    if (named) {
        s.error(
            "函数值调用不支持命名实参；请直接调用声明的函数",
            e.span,
        )
        return unitExpr(e.span)
    }
    val field = CoreFieldGet(receiver, name, index, fieldType, span)
    val expectedParams = (prunedField as? TypeFun)?.params
    val args = checkArgExprs(s, e.args, env, expectedParams)
    return applyFunction(s, field, args, e.span)
}

/** 模块可见的用户扩展：`Point.magnitude` → [GlobalSymbol]。 */
internal fun lookupExtension(s: Sema, module: String, receiver: String, name: String): GlobalSymbol? =
    s.modules[module]?.methods?.get("$receiver.$name")

/** 用户扩展的方法调用收尾。 */
private fun applyExtensionCall(
    s: Sema,
    e: AstCall,
    name: String,
    env: Scope,
    receiver: CoreExpr,
    ext: GlobalSymbol,
): CoreExpr {
    val raw = s.valueSignatures[ext.id]
    val sig = raw?.let { Signature(it.names.drop(1), it.defaults.drop(1), it.module) }
        ?: Signature(emptyList(), emptyList(), null)
    return applyMethodScheme(
        s, e, name, env, receiver, ext.scheme, sig,
        calleeCore = { fnInst, at -> CoreGlobalGet(ext.id, ext.qualifiedName, fnInst, at) },
    )
}

/** 方法查不到时的诊断：类型变量还是具体类型分两种提示。 */
private fun methodMissing(s: Sema, name: String, receiver: CoreExpr, receiverType: Type, span: Span) {
    when {
        receiverType is TypeVar -> s.error(
            "无法确定 `${showTy(s, receiver.type)}` 上的方法 `$name`：" +
                "可以加类型注解，或改用 `match` / 运算符（`==` / `<`）/ `show`",
            span,
        )
        else -> s.error("类型 ${showTy(s, receiver.type)} 没有方法 `$name`", span)
    }
}

/**
 * 内建 / 扩展共用的方法调用收尾：对齐接收者、检查实参、发出调用。
 *
 * [sig] 的形参不含接收者；只有扩展方法可能有默认值。
 */
private fun applyMethodScheme(
    s: Sema,
    e: AstCall,
    name: String,
    env: Scope,
    receiver: CoreExpr,
    scheme: TypeScheme,
    sig: Signature,
    calleeCore: (Type, Span?) -> CoreExpr,
): CoreExpr {
    val fnInst = instantiate(s, scheme)
    val fnType = prune(s.ty.sub, fnInst) as? TypeFun
    if (fnType == null) {
        s.error("方法 `$name` 的类型不是函数", e.span)
        return unitExpr(e.span)
    }
    requireUnify(s, fnType.params[0], receiver.type, e.span, "方法 `$name` 的接收者")
    val argCount = fnType.params.size - 1
    val named = e.args.any { it.name != null }
    if (named || sig.defaults.any { it != null }) {
        return callSchemeWithSlots(s, e, name, env, receiver, fnInst, fnType, sig, argCount, calleeCore)
    }
    if (argCount != e.args.size) {
        s.error(
            "方法 `$name` 需要 $argCount 个参数，这里给了 ${e.args.size} 个",
            e.span,
        )
        return unitExpr(e.span)
    }
    val args = checkArgExprs(s, e.args, env, fnType.params.drop(1))
    return callTyped(
        s,
        calleeCore(fnInst, e.span),
        fnType,
        listOf(receiver) + args,
        e.span,
        "方法 `$name`",
    )
}

/** 命名实参 / 默认值路径：重排槽位后逐参检查并补默认值。 */
private fun callSchemeWithSlots(
    s: Sema,
    e: AstCall,
    name: String,
    env: Scope,
    receiver: CoreExpr,
    fnInst: Type,
    fnType: TypeFun,
    sig: Signature,
    argCount: Int,
    calleeCore: (Type, Span?) -> CoreExpr,
): CoreExpr {
    if (sig.names.isEmpty()) {
        s.error("方法 `$name` 没有形参，不能使用命名实参或默认值", e.span)
        return unitExpr(e.span)
    }
    if (sig.names.size != argCount) {
        s.error("方法 `$name` 的签名和类型参数个数不一致", e.span)
        return unitExpr(e.span)
    }
    val args = checkSlots(s, "方法", name, e.args, env, fnType.params.drop(1), sig, e.span)
        ?: return unitExpr(e.span)
    return callTyped(
        s, calleeCore(fnInst, e.span), fnType, listOf(receiver) + args, e.span, "方法 `$name`",
    )
}

/** 类型对应的「接收者名」，用于查方法表：`List`、`String`、`Option`、`Point`…… */
internal fun preludeReceiverName(s: Sema, type: Type): String? = when (val t = prune(s.ty.sub, type)) {
    is TypeList -> "List"
    is TypeAdt -> t.name
    // 函数没有内建方法；返回 null 就是「查不到」。
    is TypeFun, is TypeVar -> null
    else -> primitiveTypeName(t)
}

// ---------------------------------------------------------------- 字段

internal fun checkFieldAccess(s: Sema, e: AstFieldAccess, env: Scope): CoreExpr {
    val receiver = checkExpr(s, e.receiver, env)
    return when (val t = prune(s.ty.sub, receiver.type)) {
        is TypeAdt -> fieldOnAdt(s, receiver, e, t)
        is TypeVar -> {
            s.error(
                "字段访问需要已知的类型，这里还是类型变量 ${showTy(s, receiver.type)}；可以加一条类型注解",
                e.span,
            )
            unitExpr(e.span)
        }
        else -> {
            s.error(
                "类型 ${showTy(s, receiver.type)} 没有字段 `${e.name}`",
                e.span,
            )
            unitExpr(e.span)
        }
    }
}

/** 积类型取字段；和类型 / 未知类型给出各自的提示。 */
private fun fieldOnAdt(s: Sema, receiver: CoreExpr, e: AstFieldAccess, t: TypeAdt): CoreExpr {
    val decl = s.decls[t.key]
    val index = decl?.fieldIndex?.get(e.name)
    if (decl != null && index != null && decl.kind == TypeKind.PRODUCT) {
        // 字段类型是相对 `type` 声明的参数写的（`Point[a, b].x : a`），
        // 取字段时必须换成这次实际用到的类型实参。
        val fieldType = substituteParams(s, decl.fields[index].type, decl.params, t.args)
        return CoreFieldGet(receiver, e.name, index, fieldType, e.span)
    }
    if (decl != null && decl.kind == TypeKind.SUM) {
        s.error("`${decl.name}` 是和类型，没有字段 `${e.name}`；请用 `match` 取出载荷（§4.9）", e.span)
    } else {
        s.error("类型 `${t.name}` 没有字段 `${e.name}`", e.span)
    }
    return unitExpr(e.span)
}
