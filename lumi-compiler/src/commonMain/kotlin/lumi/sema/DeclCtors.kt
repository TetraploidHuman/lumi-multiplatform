package lumi.sema

import lumi.ast.*
import lumi.core.*

/** 把类型声明登记成可调用的构造子符号。 */
// ==================================================================== 构造子

internal fun registerConstructors(s: Sema) {
    for ((key, decl) in s.decls.entries) {
        val module = s.declModule[key] ?: continue
        for (v in decl.allCtors) registerCtor(s, key, decl, module, v)
    }
}

private fun registerCtor(s: Sema, key: String, decl: TypeDecl, module: String, v: VariantInfo) {
    if (v.name == decl.name && decl.kind == TypeKind.SUM) {
        s.error("变体名 `${v.name}` 与类型名同名，会有歧义", decl.span)
        return
    }
    val scope = s.modules[module] ?: return
    if (scope.values.containsKey(v.name)) {
        s.error("`${v.name}` 与模块 ${scope.name} 里已有的名字冲突", decl.span)
        return
    }
    scope.withValue(v.name, CtorSymbol(key, v, v.ctorScheme(decl)))
}
