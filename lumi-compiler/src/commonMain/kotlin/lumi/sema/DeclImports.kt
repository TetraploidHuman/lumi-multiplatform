package lumi.sema

import lumi.ast.*

/**
 * `import 模块.*`：把目标模块的类型、值、扩展方法全部并进本模块。
 *
 * 教学核心只保留这一种导入形式（§7.2）。模块都很小，「一次只拿几个名字」的机制
 * 省不下多少书写，却要多两条解析路径、一条「导入后才发现名字不存在」的校验趟。
 * 前奏模块（`lumi.io` 等）本来就是隐式打开的，不用搬。
 */
// ==================================================================== 导入

internal fun resolveImports(asts: List<AstModule>, s: Sema) {
    for (ast in asts) {
        for (imp in ast.imports) importAll(s, ast, imp)
    }
}

/** 目标模块；前奏与「找不到」都返回 null（前者不用搬，后者已报错）。 */
private fun targetModule(s: Sema, imp: AstImport): ModuleScope? {
    val name = imp.qualifiedName
    if (s.prelude.modules.containsKey(name)) return null
    return s.modules[name]
}

private fun importAll(s: Sema, ast: AstModule, imp: AstImport) {
    val name = imp.qualifiedName
    if (s.prelude.modules.containsKey(name)) return
    val target = s.modules[name]
    if (target == null) {
        s.error("找不到模块 `$name`", imp.span)
        return
    }
    val scope = s.modules[ast.name] ?: return
    // 类型与值共用同一个名字空间，两个循环的判重也必须一致：只查一半的话，
    // 本地 `val Foo = …` 会被 `import X.*` 的类型 `Foo` 悄悄盖掉。
    for ((n, decl) in target.types) {
        if (n in scope.types || n in scope.values) s.error(importClash(n, target.name), imp.span)
        else scope.withType(n, decl)
    }
    for ((n, value) in target.values) {
        if (n in scope.types || n in scope.values) s.error(importClash(n, target.name), imp.span)
        else scope.withValue(n, value)
    }
    // 扩展方法是独立名字空间（键为 `类型.方法` 或单段名），不与上面共用。
    for ((n, method) in target.methods) {
        if (n in scope.methods) s.error(importClash(n, target.name), imp.span)
        else scope.methods[n] = method
    }
}

private fun importClash(name: String, module: String): String =
    "`$name` 已在本模块中定义或导入，不能再经 `import $module.*` 引入"

// ==================================================================== 构造子

/**
 * 把别的模块的变体构造子补进导入方的作用域。
 *
 * 构造子要等 `type` 体解析完（类型参数定型）才存在，因此它比普通名字晚一步，
 * 需要单独再走一趟 import。
 */
internal fun propagateConstructors(asts: List<AstModule>, s: Sema) {
    for (ast in asts) {
        for (imp in ast.imports) propagateConstructorsOf(s, ast, imp)
    }
}

private fun propagateConstructorsOf(s: Sema, ast: AstModule, imp: AstImport) {
    val target = targetModule(s, imp) ?: return
    val scope = s.modules[ast.name] ?: return
    for ((name, value) in target.values.entries) {
        if (value !is CtorSymbol) continue
        val existing = scope.values[name]
        when {
            existing == null -> scope.withValue(name, value)
            existing === value -> {}
            else -> s.error(importClash(name, target.name), imp.span)
        }
    }
}
