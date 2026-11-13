package lumi.sema

import lumi.ast.*
import lumi.core.*

/** 收集各模块顶层名字（类型、值），做冲突检查。 */
// ==================================================================== 收集名字

internal fun collectNames(asts: List<AstModule>, s: Sema) {
    for (ast in asts) {
        for (decl in ast.decls) collectDecl(s, ast, decl)
    }
}

private fun collectDecl(s: Sema, ast: AstModule, decl: AstDecl) {
    when (decl) {
        is AstTypeDecl -> collectTypeDecl(s, ast, decl)
        is AstValDecl -> collectValueDecl(s, ast, decl)
    }
}

private fun collectTypeDecl(s: Sema, ast: AstModule, decl: AstTypeDecl) {
    if (decl.name in s.prelude.builtinTypeNames) {
        s.error("`${decl.name}` 是内建类型，不能重新声明", decl.span)
        return
    }
    if (s.modules[ast.name]?.types?.containsKey(decl.name) == true) {
        s.error("模块 ${ast.name} 里重复声明了类型 `${decl.name}`", decl.span)
        return
    }
    val td = TypeDecl("${ast.name}.${decl.name}", decl.name, span = decl.span)
    s.withDecl(td, ast.name)
    s.withScope(ast.name) { it.withType(decl.name, td) }
}

private fun collectValueDecl(s: Sema, ast: AstModule, decl: AstValDecl) {
    val receiver = decl.receiverType
    val valueKey = if (receiver != null) "$receiver.${decl.name}" else decl.name
    val scope = s.modules[ast.name]
    if (scope != null && scope.ownGlobals.containsKey(valueKey)) {
        s.error("模块 ${ast.name} 里重复定义了 `$valueKey`", decl.span)
        return
    }
    if (receiver != null) {
        if (s.prelude.lookupMethod(receiver, decl.name) != null) {
            s.error("不能覆盖内建方法 `$receiver.${decl.name}`", decl.span)
            return
        }
        if (scope != null && scope.methods.containsKey("$receiver.${decl.name}")) {
            s.error("模块 ${ast.name} 里重复定义了扩展 `$receiver.${decl.name}`", decl.span)
            return
        }
    }
    // 真正的单态占位变量在 checkTopLevelValues 里按组创建（那里才知道谁和谁互相递归）；
    // 这里先放一个占位类型。
    val v = s.freshVar()
    val symbol = GlobalSymbol(monoType(v), s.nextGlobal, "${ast.name}.$valueKey")
    val params = (decl.value as? AstLambda)?.takeUnless { it.implicitIt }?.params.orEmpty()
    val signature = if (params.isEmpty()) {
        null
    } else {
        Signature(params.map { it.name }, params.map { it.default }, ast.name)
    }
    s.nextGlobal += 1
    s.withScope(ast.name) { mod ->
        mod.withOwn(valueKey, symbol)
        if (receiver != null) mod.withMethod(receiver, decl.name, symbol)
    }
    s.pendingValues.add(PendingValue(ast.name, decl, symbol))
    if (signature != null) s.valueSignatures[symbol.id] = signature
}

/**
 * import 解析完后，确认每个扩展的接收者类型在本模块可见。
 * （本模块自有类型在 [collectNames] 时已齐；导入类型此时才进表。）
 */
internal fun validateExtensionReceivers(asts: List<AstModule>, s: Sema) {
    for (ast in asts) {
        for (decl in ast.decls) checkExtensionReceiver(s, ast, decl)
    }
}

private fun checkExtensionReceiver(s: Sema, ast: AstModule, decl: AstDecl) {
    if (decl !is AstValDecl) return
    val receiver = decl.receiverType ?: return
    val known = receiver in s.prelude.builtinTypeNames ||
        s.modules[ast.name]?.types?.containsKey(receiver) == true ||
        s.preludeTypes.containsKey(receiver)
    if (!known) s.error("未知类型 `$receiver`（扩展函数的接收者）", decl.span)
}
