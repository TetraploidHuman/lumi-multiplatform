package lumi.sema

import lumi.ast.*

/**
 * 语法树上的自由变量与调用位扫描。
 *
 * 有四处关键用途，共用一次遍历（[Walk]）：
 *
 * - 判断 `val f = { n in … f … }` 里的 `f` 是不是自引用。只有**值是闭包**且名字只在
 *   闭包体里出现时，才需要先分配槽位再求值；`val f = id({ … f … })` 不算。
 *   否则 `val x = 1; val x = x + 1` 里的第二个 `x` 会错误地指回自己。
 * - 判断裸块是零参还是单参：自由 `it`，或（在 sema 里）期望类型恰好一元。
 * - 顶层绑定的依赖分析（决定推断分组）：自由名字、调用位方法名、是否用 `==` / `println`。
 *
 * 因此 [Walk] 同时记「全部自由名字」与「不在任何闭包内部」的那些，两者的差正好用来
 * 区分「在函数体里引用自己」（自递归）与「在初始化表达式里引用外层同名绑定」。
 */
private class Walk {
    /** 全部自由名字。 */
    val free = LinkedHashSet<String>()

    /** 不在任何闭包内部的自由名字。 */
    val top = LinkedHashSet<String>()

    /** 调用位上的方法短名（`recv.foo(...)` → `"foo"`），供顶层依赖分析挂扩展。 */
    val methodCalls = LinkedHashSet<String>()

    /** 是否出现 `==` / `!=`（会解析到 `.eq`）。 */
    var usesEquality = false

    /** 是否出现 `println` / `print` / 插值（走 `.toString`；内建 `show` 除外）。 */
    var usesDisplay = false

    fun addName(name: String, closureDepth: Int) {
        free.add(name)
        if (closureDepth == 0) top.add(name)
    }
}

/** 单个表达式的自由名字（顶层绑定的依赖分析用）。 */
fun freeNamesOfExpr(e: AstExpr): Set<String> = walkExpr(e).free

/** 调用位上的方法短名（`recv.foo(...)` → `"foo"`），供顶层依赖分析挂扩展。 */
fun methodCallNamesOfExpr(e: AstExpr): Set<String> = walkExpr(e).methodCalls

/** `==` / `!=` 会解析到 `.eq`。 */
fun usesEqualityOp(e: AstExpr): Boolean = walkExpr(e).usesEquality

/** `println` / `print` / 插值走 `.toString`（内建 `show` 除外）。 */
fun usesDisplay(e: AstExpr): Boolean = walkExpr(e).usesDisplay

/** 块内自由出现的名字。 */
fun freeNamesOf(block: AstBlock): Set<String> = walkBlock(block).free

/** 块内是否自由使用隐式参数 `it`。 */
fun usesImplicitIt(block: AstBlock): Boolean = "it" in freeNamesOf(block)

/**
 * [name] 是否只在闭包体里自由出现。
 *
 * `val f = { n in f(n - 1) }` 里的 `f` 只在闭包内部，绑定先于求值生效；
 * `val x = x + 1` 里的 `x` 写在初始化表达式顶层，指的是外层同名绑定。
 */
fun onlyInsideClosures(e: AstExpr, name: String): Boolean = name in namesInsideClosuresOnly(e)

/** 只出现在闭包内部的自由名字。互递归分组用：顶层出现的名字指外层，不算组内依赖。 */
fun namesInsideClosuresOnly(e: AstExpr): Set<String> {
    val walk = walkExpr(e)
    return walk.free - walk.top
}

// ------------------------------------------------------------ 实现

private fun walkExpr(e: AstExpr): Walk = Walk().also { collectExpr(e, HashSet(), it, 0) }

private fun walkBlock(b: AstBlock): Walk = Walk().also { collectBlock(b, HashSet(), it, 0) }

private fun collectBlock(b: AstBlock, bound: MutableSet<String>, out: Walk, closureDepth: Int) {
    val scope = HashSet(bound)
    b.stmts.forEach { collectStmt(it, scope, out, closureDepth) }
}

private fun collectStmt(s: AstStmt, bound: MutableSet<String>, out: Walk, closureDepth: Int) {
    when (s) {
        is AstBindStmt -> {
            collectExpr(s.value, bound, out, closureDepth)
            // 绑定在求值之后才可见（自引用由 Checker 单独处理）。
            patternBinders(s.pattern, bound)
        }
        is AstAssignStmt -> {
            collectExpr(s.target, bound, out, closureDepth)
            collectExpr(s.value, bound, out, closureDepth)
        }
        is AstExprStmt -> collectExpr(s.expr, bound, out, closureDepth)
    }
}

private fun patternBinders(p: AstPattern, bound: MutableSet<String>) {
    when (p) {
        is AstPatBind -> bound.add(p.name)
        is AstPatCtor -> p.args.forEach { patternBinders(it, bound) }
        is AstPatWild, is AstPatLiteral -> {}
    }
}

private fun collectExpr(e: AstExpr, bound: MutableSet<String>, out: Walk, closureDepth: Int) {
    when (e) {
        is AstNameRef -> if (e.name !in bound) out.addName(e.name, closureDepth)
        is AstIntLit, is AstFloatLit, is AstBoolLit, is AstCharLit, is AstUnit -> {}
        is AstStringLit -> e.parts.forEach {
            if (it is AstStringHole) {
                out.usesDisplay = true
                collectExpr(it.expr, bound, out, closureDepth)
            }
        }
        is AstLambda -> {
            // 默认值属于声明作用域，不把形参名加进 bound：默认值不能引用其他形参。
            e.params.forEach { p -> p.default?.let { collectExpr(it, bound, out, closureDepth) } }
            val scope = HashSet(bound)
            // 隐式参数 `it`：在内层裸块里 `it` 永远指内层，因此这里把它当作绑定，
            // 外层扫描就不会误把内层的 `it` 算成自己的自由变量。
            if (e.implicitIt) scope.add("it")
            e.params.forEach { scope.add(it.name) }
            collectBlock(e.body, scope, out, closureDepth + 1)
        }
        is AstCall -> {
            when (val callee = e.callee) {
                is AstFieldAccess -> out.methodCalls.add(callee.name)
                is AstNameRef -> if (callee.name in PRINT_FUNCTIONS) out.usesDisplay = true
                else -> {}
            }
            collectExpr(e.callee, bound, out, closureDepth)
            e.args.forEach { collectExpr(it.value, bound, out, closureDepth) }
        }
        is AstFieldAccess -> collectExpr(e.receiver, bound, out, closureDepth)
        is AstIf -> {
            collectExpr(e.cond, bound, out, closureDepth)
            collectBlock(e.thenBlock, bound, out, closureDepth)
            e.elseIf?.let { collectExpr(it, bound, out, closureDepth) }
            e.elseBlock?.let { collectBlock(it, bound, out, closureDepth) }
        }
        is AstMatch -> {
            e.subject?.let { collectExpr(it, bound, out, closureDepth) }
            for (arm in e.arms) {
                val scope = HashSet(bound)
                val body = when (arm) {
                    is AstPatternArm -> {
                        patternBinders(arm.pattern, scope)
                        arm.body
                    }
                    is AstConditionArm -> {
                        arm.condition?.let { collectExpr(it, bound, out, closureDepth) }
                        arm.body
                    }
                }
                collectBlock(body, scope, out, closureDepth)
            }
        }
        is AstForIn -> {
            collectExpr(e.iterable, bound, out, closureDepth)
            val scope = HashSet(bound)
            scope.add(e.variable)
            collectBlock(e.body, scope, out, closureDepth)
        }
        is AstForCond -> {
            collectExpr(e.cond, bound, out, closureDepth)
            collectBlock(e.body, bound, out, closureDepth)
        }
        is AstRange -> {
            collectExpr(e.start, bound, out, closureDepth)
            collectExpr(e.end, bound, out, closureDepth)
            e.step?.let { collectExpr(it, bound, out, closureDepth) }
        }
        is AstBinary -> {
            if (e.op == AstBinaryOp.EQ || e.op == AstBinaryOp.NE) out.usesEquality = true
            collectExpr(e.left, bound, out, closureDepth)
            collectExpr(e.right, bound, out, closureDepth)
        }
        is AstUnary -> collectExpr(e.operand, bound, out, closureDepth)
        is AstReturn -> e.value?.let { collectExpr(it, bound, out, closureDepth) }
        is AstBreak, is AstContinue -> {}
    }
}
