package lumi.sema

import lumi.ast.*
import lumi.core.*
import lumi.diag.Span

/** 解析 `type` 体、类型注解、类型参数结算。 */
// ==================================================================== 类型体

internal fun resolveTypeBodies(asts: List<AstModule>, s: Sema) {
    for (ast in asts) {
        for (decl in ast.decls) resolveTypeBody(s, ast, decl)
    }
    settleTypeParameters(s)
}

/** 解析一个 `type` 声明；不是类型声明或已由 collectNames 拒过的直接跳过。 */
private fun resolveTypeBody(s: Sema, ast: AstModule, decl: AstDecl) {
    if (decl !is AstTypeDecl) return
    val key = "${ast.name}.${decl.name}"
    if (key !in s.decls) return // collectNames 已经拒过（内建 / 重名）
    if (decl.fields.isNotEmpty() && decl.variants.isNotEmpty()) return // parser 已报错
    // 允许空体：空积类型（方法已解糖成后续扩展声明）。
    if (decl.fields.isEmpty() && decl.variants.isEmpty()) {
        s.replaceDecl(key, emptyProductType(key, decl))
        return
    }
    val typeDecl = buildTypeBody(s, ast, decl)
    s.replaceDecl(key, typeDecl)
}

private fun emptyProductType(key: String, decl: AstTypeDecl): TypeDecl = TypeDecl(
    key = key,
    name = decl.name,
    kind = TypeKind.PRODUCT,
    fields = emptyList(),
    variants = emptyList(),
    span = decl.span,
)

/** 一个类型体解析到一半的中间结果。 */
private class TypeBody(
    val fields: List<FieldInfo> = emptyList(),
    val variants: List<VariantInfo> = emptyList(),
    val params: Map<String, TypeVar> = emptyMap(),
)

/**
 * 解析一个 `type` 体的字段与变体。
 *
 * **和类型**的未注解载荷先各拿一个新变量，再统一成同一个类型参数：
 * `val Expr = type { Lit(n); Add(l, r) }` → `Expr[a]`（不是三个参数）；
 * `val Msg = type { Move(Point); Quit }` 的载荷是已构造类型，不受影响。
 * **积类型**未注解字段则各成一参：`Point { val x; val y }` → `Point[a, b]`。
 */
internal fun buildTypeBody(s: Sema, ast: AstModule, decl: AstTypeDecl): TypeDecl {
    val ctorDefaults = LinkedHashMap<String, List<AstExpr?>>()
    val body = if (decl.variants.isEmpty()) {
        buildProductBody(s, ast, decl, ctorDefaults)
    } else {
        buildSumBody(s, ast, decl, ctorDefaults)
    }
    val kind = if (decl.variants.isEmpty()) TypeKind.PRODUCT else TypeKind.SUM
    val fieldNames = body.fields.map { it.name }
    val variantNames = body.variants.map { it.name }
    if (fieldNames.size != fieldNames.toSet().size) {
        s.error("`type ${decl.name}` 里有重复字段名", decl.span)
    }
    if (variantNames.size != variantNames.toSet().size) {
        s.error("`type ${decl.name}` 里有重复变体名", decl.span)
    }
    if (ctorDefaults.isNotEmpty()) s.ctorDefaults.putAll(ctorDefaults)
    val key = "${ast.name}.${decl.name}"
    return TypeDecl(
        key = key,
        name = decl.name,
        kind = kind,
        fields = body.fields,
        variants = body.variants,
        span = decl.span,
    )
}

/** 积类型：字段类型与构造器默认值；字段名重复也在这里报。 */
private fun buildProductBody(
    s: Sema,
    ast: AstModule,
    decl: AstTypeDecl,
    ctorDefaults: MutableMap<String, List<AstExpr?>>,
): TypeBody {
    val body = decl.fields.fold(TypeBody()) { acc, f ->
        val r = fieldType(s, ast, decl, f.name, f.typeHint, acc.params)
        TypeBody(fields = acc.fields + FieldInfo(f.name, r.type), params = r.params)
    }
    if (decl.fields.any { it.default != null }) {
        ctorDefaults["${ast.name}.${decl.name}#0"] = decl.fields.map { it.default }
    }
    return body
}

/** 和类型：每个变体的载荷、构造器默认值，最后把未注解载荷统一成同一个类型参数。 */
private fun buildSumBody(
    s: Sema,
    ast: AstModule,
    decl: AstTypeDecl,
    ctorDefaults: MutableMap<String, List<AstExpr?>>,
): TypeBody {
    val (body, bare) = decl.variants.fold(TypeBody() to emptyList<TypeVar>()) { (acc, bare), v ->
        val variant = buildVariant(s, acc.params, ast, decl, v)
        val tag = acc.variants.size
        if (v.payload.any { it.default != null }) {
            ctorDefaults["${ast.name}.${decl.name}#$tag"] = v.payload.map { it.default }
        }
        val updated = TypeBody(
            variants = acc.variants + VariantInfo(v.name, tag, variant.payload),
            params = variant.params,
        )
        updated to (bare + variant.bare)
    }
    // 未注解载荷按首次出现顺序统一到同一个类型变量。
    if (bare.size >= 2) {
        for (v in bare.drop(1)) {
            requireUnify(s, bare[0], v, decl.span, "和类型 `${decl.name}` 的未注解载荷")
        }
    }
    return TypeBody(variants = body.variants, params = body.params)
}

/** 单个变体的解析结果：载荷、隐式参数表、未注解载荷带来的裸类型变量。 */
private class VariantState(
    val params: Map<String, TypeVar>,
    val payload: List<FieldInfo> = emptyList(),
    val bare: List<TypeVar> = emptyList(),
    val seen: Set<String> = emptySet(),
)

private fun buildVariant(
    s: Sema,
    params0: Map<String, TypeVar>,
    ast: AstModule,
    decl: AstTypeDecl,
    v: AstVariantDecl,
): VariantState = v.payload.fold(VariantState(params0)) { acc, p ->
    if (p.name in acc.seen) {
        s.error("变体 `${v.name}` 里有重复载荷名 `${p.name}`", p.span)
    }
    val r = fieldType(s, ast, decl, p.name, p.typeHint, acc.params)
    val bare = if (p.typeHint == null) {
        (prune(s.ty.sub, r.type) as? TypeVar)?.let { acc.bare + it } ?: acc.bare
    } else {
        acc.bare
    }
    VariantState(r.params, acc.payload + FieldInfo(p.name, r.type), bare, acc.seen + p.name)
}

/** 一个字段/载荷的类型：有注解按注解走，没有就造一个新变量。 */
internal fun fieldType(
    s: Sema,
    ast: AstModule,
    decl: AstTypeDecl,
    name: String,
    hint: AstTypeRef?,
    params: Map<String, TypeVar>,
): ResolvedType {
    if (hint == null) return ResolvedType(s.freshVar(), params)
    return resolveTypeRef(s, hint, decl.name, ast.name, params)
}


/**
 * 类型参数是隐式的：取字段与载荷里剩下的自由类型变量，按首次出现顺序。
 *
 * 递归或前向引用在解析时还不知道对方的参数个数，先按「零参数」占位，这里再迭代到
 * 不动点把类型实参补齐，例如 `val Rose = type { Node(value, children: List[Rose]) }`
 * 会补成 `Rose[a]`，而 `val IntTree = type { Node(IntTree, Int) }` 保持单态。
 */
internal fun settleTypeParameters(s: Sema) {
    // 省略的类型实参每轮只沿引用补一跳。链有多长就要多少轮，停在固定轮数会把更长的链留成零实参。
    val limit = s.decls.size + 2
    val (decls, stable) = settleRounds(s, s.decls, limit)
    // 类型参数从此不可再被约束。
    for (d in decls.values) markGenericVars(s.ty, d.params)
    // 声明表换成定稿后的版本（键集合不变，就地更新值保持原来的顺序）。
    for (key in s.decls.keys.toList()) {
        val d = decls[key] ?: continue
        s.replaceDecl(key, d)
    }
    if (!stable) s.error("隐式类型参数在 $limit 轮后仍未稳定", null)
    // 模块作用域里的类型名也要指向定稿后的声明（导入进来的同样要换）。
    s.withAllScopes { scope ->
        for (name in scope.types.keys.toList()) {
            val td = scope.types.getValue(name)
            decls[td.key]?.let { scope.types[name] = it }
        }
    }
}

/**
 * 迭代到不动点。每轮先重新算每个类型的隐式参数，再给省略实参的引用补参数；
 * 返回「是否稳定」而不是靠循环外的 `changed` 变量。
 */
private fun settleRounds(s: Sema, initial: Map<String, TypeDecl>, limit: Int): Pair<Map<String, TypeDecl>, Boolean> {
    tailrec fun go(decls: Map<String, TypeDecl>, executed: Int): Pair<Map<String, TypeDecl>, Boolean> {
        // 1) 定参数：字段与载荷里剩下的自由变量，按首次出现顺序。
        val (withParams, paramsChanged) = decls.entries.fold(emptyMap<String, TypeDecl>() to false) { (acc, changed), (key, d) ->
            val params = declFreeVars(s.ty.sub, d)
            val updated = if (params.map { it.id } != d.params.map { it.id }) d.copy(params = params) else d
            (acc + (key to updated)) to (changed || updated !== d)
        }
        // 2) 给「省略类型实参」的引用补上被引用类型自己的参数。
        val (padded, fieldsChanged) = withParams.entries.fold(emptyMap<String, TypeDecl>() to false) { (acc, changed), (key, d) ->
            val nd = padDecl(s.ty.sub, d, withParams)
            (acc + (key to nd)) to (changed || declFieldsChanged(d, nd))
        }
        return when {
            !(paramsChanged || fieldsChanged) -> padded to true
            executed + 1 >= limit -> padded to false
            else -> go(padded, executed + 1)
        }
    }
    return go(initial, 0)
}

internal fun declFreeVars(sub: Subst, d: TypeDecl): List<TypeVar> {
    val types = d.fields.map { it.type } + d.variants.flatMap { v -> v.fields.map { it.type } }
    return freeVarsInTypes(sub, types)
}

internal fun declFieldsChanged(before: TypeDecl, after: TypeDecl): Boolean =
    typesChanged(before.fields, after.fields) ||
        before.variants.indices.any { typesChanged(before.variants[it].fields, after.variants[it].fields) }

internal fun typesChanged(before: List<FieldInfo>, after: List<FieldInfo>): Boolean =
    before.indices.any { before[it].type !== after[it].type }

internal fun padDecl(sub: Subst, d: TypeDecl, table: Map<String, TypeDecl>): TypeDecl = d.copy(
    fields = d.fields.map { FieldInfo(it.name, padType(sub, it.type, table)) },
    variants = d.variants.map { v ->
        VariantInfo(v.name, v.tag, v.fields.map { FieldInfo(it.name, padType(sub, it.type, table)) })
    },
)

/** 给「省略类型实参」的引用补上被引用类型自己的参数。 */
internal fun padType(sub: Subst, t: Type, table: Map<String, TypeDecl>): Type = when (val p = prune(sub, t)) {
    is TypeAdt -> padAdt(sub, p, table)
    is TypeVar -> p
    else -> {
        val kids = typeChildren(p)
        if (kids.isEmpty()) p else padChildren(sub, p, kids, table)
    }
}

private fun padAdt(sub: Subst, p: TypeAdt, table: Map<String, TypeDecl>): Type {
    val args = p.args.map { padType(sub, it, table) }
    val referenced = table[p.key]
    return when {
        args.isEmpty() && referenced != null && referenced.params.isNotEmpty() -> TypeAdt(p.key, p.name, referenced.params)
        args.indices.all { args[it] === p.args[it] } -> p
        else -> TypeAdt(p.key, p.name, args)
    }
}

/** 递归补子类型；一个都没变时保留原对象，避免无谓的树重建。 */
private fun padChildren(sub: Subst, t: Type, kids: List<Type>, table: Map<String, TypeDecl>): Type {
    val padded = kids.map { padType(sub, it, table) }
    return if (padded.indices.all { padded[it] === kids[it] }) t else rebuildType(t, padded)
}

/** 解析一个类型注解的结果：类型与隐式类型参数表。 */
internal class ResolvedType(val type: Type, val params: Map<String, TypeVar>)

private class TypeRefBatch(val types: List<Type>, val params: Map<String, TypeVar>)

/** 解析类型注解。用户类型名可以省略类型实参；未知名字在 `type` 块里是隐式类型参数。 */
internal fun resolveTypeRef(
    s: Sema,
    ref: AstTypeRef,
    owner: String?,
    module: String,
    params: Map<String, TypeVar>,
): ResolvedType = when (ref) {
    is AstTypeFun -> {
        val paramsResolved = resolveTypeRefList(s, ref.params, owner, module, params)
        val resultResolved = resolveTypeRef(
            s, ref.result, owner, module, paramsResolved.params,
        )
        ResolvedType(
            TypeFun(paramsResolved.types, resultResolved.type),
            resultResolved.params,
        )
    }
    is AstTypeName -> resolveTypeName(s, ref, owner, module, params)
}

/** `AstTypeName` 的解析：内建、用户类型、隐式类型参数。 */
private fun resolveTypeName(
    s: Sema,
    ref: AstTypeName,
    owner: String?,
    module: String,
    params: Map<String, TypeVar>,
): ResolvedType {
    val batch = resolveTypeRefList(s, ref.args, owner, module, params)
    val builtin = builtinType(s, ref.name, batch.types, ref.span)
    if (builtin != null) return ResolvedType(builtin, batch.params)
    val decl = s.modules[module]?.types?.get(ref.name) ?: s.preludeTypes[ref.name]
    return when {
        decl != null -> resolveNamedType(s, ref, decl, batch, owner == null)
        owner != null -> resolveImplicitParam(s, ref, owner, batch)
        else -> {
            val v = s.freshVar()
            s.error("未知类型 `${ref.name}`", ref.span)
            ResolvedType(v, batch.params)
        }
    }
}

/** 已声明的用户类型（含前奏类型）：检查实参个数、必要时补新鲜变量。 */
private fun resolveNamedType(
    s: Sema,
    ref: AstTypeName,
    decl: TypeDecl,
    batch: TypeRefBatch,
    inValue: Boolean,
): ResolvedType {
    // 值注解里的裸 `Point`：按声明的参数个数造新变量，再和右边联合。
    // 类型体里的裸名字留给 settle 的 padType（那时参数可能还没定稿）。
    if (inValue && batch.types.isEmpty() && decl.params.isNotEmpty()) {
        val vars = freshVars(s, decl.params.size)
        return ResolvedType(TypeAdt(decl.key, decl.name, vars), batch.params)
    }
    if (batch.types.isNotEmpty() && batch.types.size != decl.params.size && (inValue || decl.params.isNotEmpty())) {
        s.error("类型 `${decl.name}` 需要 ${decl.params.size} 个类型实参，这里给了 ${batch.types.size} 个", ref.span)
        return ResolvedType(TypeAdt(decl.key, decl.name, batch.types), batch.params)
    }
    return ResolvedType(TypeAdt(decl.key, decl.name, batch.types), batch.params)
}

/** 类型体里未出现过的新名字：隐式引入一个类型参数。 */
private fun resolveImplicitParam(s: Sema, ref: AstTypeName, owner: String, batch: TypeRefBatch): ResolvedType {
    val existing = batch.params[ref.name]
    if (existing != null) return ResolvedType(existing, batch.params)
    val v = s.freshVar()
    s.note("`$owner` 隐式引入类型参数 `${ref.name}`", ref.span)
    return ResolvedType(v, batch.params + (ref.name to v))
}

/** 连续解析一组类型注解。 */
private fun resolveTypeRefList(
    s: Sema,
    refs: List<AstTypeRef>,
    owner: String?,
    module: String,
    params0: Map<String, TypeVar>,
): TypeRefBatch =
    refs.fold(TypeRefBatch(emptyList(), params0)) { acc, ref ->
        val r = resolveTypeRef(s, ref, owner, module, acc.params)
        TypeRefBatch(acc.types + r.type, r.params)
    }

internal fun builtinType(s: Sema, name: String, args: List<Type>, span: Span): Type? = when (name) {
    "Int" -> TypeInt
    "Float64" -> TypeFloat
    "Bool" -> TypeBool
    "Char" -> TypeChar
    "String" -> TypeString
    "Unit" -> TypeUnit
    "List" -> when (args.size) {
        // 值注解 / 扩展接收者里的裸 `List`：与 ADT 一样补一个新鲜元素类型。
        0 -> TypeList(s.freshVar())
        1 -> TypeList(args[0])
        else -> {
            val v = s.freshVar()
            val t = TypeList(args.getOrElse(0) { v })
            s.error("`List` 需要 1 个类型实参，这里给了 ${args.size} 个", span)
            t
        }
    }
    else -> null
}
