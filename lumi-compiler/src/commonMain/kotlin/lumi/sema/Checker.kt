package lumi.sema

import lumi.ast.*
import lumi.core.*
import lumi.diag.Diags

/**
 * 语义分析入口：`checkProgram`。
 *
 * 一趟遍历同时做名字解析、Hindley–Milner 推断、降到 Core IR。
 * 状态见 `Sema.kt` / `Scope`；声明各趟见 `Decl*.kt`；表达式 / 语句 / 模式 / 运算符
 * 见 `CheckExprs` / `CheckCall` / `CheckControl` / `CheckBinary` / `CheckStmts` / `CheckPatterns` / `CheckOps`。
 */
// ==================================================================== 入口

internal val PRINT_FUNCTIONS = setOf("println", "print")

/**
 * 检查一批模块，产出 Core IR。
 *
 * 有错误时返回 null（调用方只打印诊断）。整体是一串「状态进、状态出」的阶段：
 * 收名字 → 解析 import → 解析类型体 → 注册构造子 → 推断顶层绑定
 * → 把替换表 zonk 进 Core。
 */
fun checkProgram(asts: List<AstModule>, diags: Diags): Pair<CoreProgram?, Diags> {
    // 词法/语法已经失败时不必再往下走：残缺的 AST 上做类型推断，只会产生
    // 「未定义的名字」这类由语法错误派生的误导性诊断。
    if (diags.hasErrors) return null to diags
    val ty = Ty()
    val s = initialSema(buildPrelude(ty), ty, diags)
    // 先把所有模块登记好；一个模块只能有一个文件。
    for (ast in asts) {
        if (s.modules.containsKey(ast.name)) {
            s.error("模块 `${ast.name}` 在多个文件里重复声明", ast.span)
        } else {
            s.withModule(ast.name, ModuleScope(ast.name))
        }
    }
    collectNames(asts, s)
    resolveImports(asts, s)
    validateExtensionReceivers(asts, s)
    resolveTypeBodies(asts, s)
    registerConstructors(s)
    propagateConstructors(asts, s)
    checkTopLevelValues(s)
    checkEntryPoint(s)

    if (s.diags.hasErrors) return null to s.diags
    return zonkProgram(s.ty.sub, buildProgram(s)) to s.diags
}

private fun initialSema(prelude: Prelude, ty: Ty, diags: Diags): Sema = Sema(
    prelude = prelude,
    preludeTypes = mapOf(OPTION_KEY to prelude.optionDecl),
    preludeValues = buildPreludeValues(prelude),
    decls = linkedMapOf(OPTION_KEY to prelude.optionDecl),
    diags = diags,
    ty = ty,
)

/**
 * 入口检查：每个模块至多一个 `main`；整个程序恰好一个；且必须是零参函数。
 */
private fun checkEntryPoint(s: Sema) {
    val mains = s.modules.mapNotNull { (moduleName, scope) ->
        scope.ownGlobals["main"]?.let { moduleName to it }
    }
    if (mains.size > 1) {
        s.error(
            "程序里有多个 `main` 入口：${mains.joinToString("、") { it.first + ".main" }}（§2.2 要求唯一）",
            null,
        )
    }
    if (mains.size != 1) return
    val (moduleName, symbol) = mains.single()
    val mainType = prune(s.ty.sub, symbol.scheme.type)
    if (mainType is TypeFun && mainType.params.isEmpty()) return
    val span = s.globals.firstOrNull { it.id == symbol.id }?.body?.span
    s.error("`$moduleName.main` 必须是零参函数，写成 `val main = { … }`（§2.2）", span)
}

private fun buildProgram(s: Sema): CoreProgram {
    val entry = s.modules.values.firstNotNullOfOrNull { it.ownGlobals["main"] }
    return CoreProgram(
        moduleNames = s.modules.keys.toList(),
        globals = s.globals,
        // `Option` 与用户 `type` 走同一条路：放进 types，转译按普通和类型生成。
        types = listOfNotNull(s.decls[OPTION_KEY]) + s.decls.values.filter { !it.builtin },
        entryGlobal = entry?.id,
    )
}

private fun buildPreludeValues(prelude: Prelude): Map<String, ValueSymbol> = buildMap {
    for ((name, scheme) in prelude.functions) put(name, BuiltinSymbol(name, scheme))
    put("Some", CtorSymbol(OPTION_KEY, prelude.someVariant, prelude.someVariant.ctorScheme(prelude.optionDecl)))
    put("None", CtorSymbol(OPTION_KEY, prelude.noneVariant, prelude.noneVariant.ctorScheme(prelude.optionDecl)))
}
