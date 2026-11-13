package lumi.ast

import lumi.diag.Span

/**
 * 语法树（未做任何名字解析与类型化的「源码形状」）。
 *
 * 这一层刻意保持贴近源文本：运算符还是运算符、`for` 还是 `for`、`.` 链还是 `.` 链。
 * 所有「是什么意思」的决定（运算符解析、`for` 展开、类型）都发生在
 * 后续的 sema 层，最终沉降为 Core IR。
 */
sealed interface AstNode {
    val span: Span
}

// ====================================================================== 模块

class AstModule(
    val name: String,
    val imports: List<AstImport>,
    val decls: List<AstDecl>,
    override val span: Span,
) : AstNode

class AstImport(
    /** 模块路径，例如 `lumi.io` -> ["lumi","io"]。只支持 `import 模块.*`。 */
    val module: List<String>,
    override val span: Span,
) : AstNode {
    val qualifiedName: String get() = module.joinToString(".")
}

// ====================================================================== 声明

sealed interface AstDecl : AstNode

/**
 * 类型声明：`val 名字 = type { … }`。
 * 类型定义不可变，因此只能是 `val`（与 §4.1「顶层仅 `val`」一致）。
 * 块内写 `val` 字段则为积，写变体则为和。
 */
class AstTypeDecl(
    val name: String,
    val fields: List<AstFieldDecl>,
    val variants: List<AstVariantDecl>,
    override val span: Span,
) : AstDecl

/**
 * 模块顶层的 `val` 绑定（§4.1：`var` 仅块内；顶层仅 `val`；块内 `var` 见 [AstBindStmt]）。
 *
 * 同一模块内互相递归可见。若右边是 `type { … }`，则解析为 [AstTypeDecl]。
 */
class AstValDecl(
    val name: String,
    val typeHint: AstTypeRef?,
    val value: AstExpr,
    override val span: Span,
    /**
     * 非空表示扩展函数：`val Point.magnitude = { … }` / `val String.greet(name) = …`。
     * [name] 是方法短名；[value] 已解糖成以 `this` 为第一形参的闭包。
     */
    val receiverType: String? = null,
) : AstDecl

/** 积类型字段：`val x` 或 `val x: Int`；带默认值时是 `val x: Int = 0`。 */
class AstFieldDecl(
    val name: String,
    val typeHint: AstTypeRef?,
    override val span: Span,
    /**
     * 构造器默认值；`null` 表示必填。
     *
     * 因为 `val x = 0` 在 `type` 块里已经是方法，字段默认值必须带类型注解。
     */
    val default: AstExpr? = null,
) : AstNode

/** 和类型变体：`None` 或 `Some(value)`，载荷可带类型注解。 */
class AstVariantDecl(
    val name: String,
    val payload: List<AstFieldDecl>,
    override val span: Span,
) : AstNode

// ====================================================================== 语句

sealed interface AstStmt : AstNode

/**
 * `val` / `var` 绑定（§4.1：`var` 仅块内；顶层仅 `val`）。
 *
 * [pattern] 只可能是单名（[AstPatBind]）或 `_`（[AstPatWild]）；
 * 元组与解构绑定已移除。
 */
class AstBindStmt(
    val mutable: Boolean,
    val pattern: AstPattern,
    val typeHint: AstTypeRef?,
    val value: AstExpr,
    override val span: Span,
) : AstStmt

/** 对 `var` 的换绑：`n = n + 1`。 */
class AstAssignStmt(
    val target: AstExpr,
    val value: AstExpr,
    override val span: Span,
) : AstStmt

class AstExprStmt(val expr: AstExpr, override val span: Span) : AstStmt

/**
 * 花括号块。
 *
 * Lumi 里块**就是**函数体：块的求值结果是最后一条**表达式**语句的值；若最后一条是
 * 声明、或块为空，则结果是 `Unit`。
 */
class AstBlock(val stmts: List<AstStmt>, override val span: Span) : AstNode {
    /** 处于返回位置的表达式；为 null 表示该块求值为 Unit。 */
    val tail: AstExpr? get() = (stmts.lastOrNull() as? AstExprStmt)?.expr
}

// ====================================================================== 模式

sealed interface AstPattern : AstNode

class AstPatWild(override val span: Span) : AstPattern

class AstPatBind(val name: String, override val span: Span) : AstPattern

class AstPatLiteral(val literal: AstExpr, override val span: Span) : AstPattern

class AstPatCtor(val name: String, val args: List<AstPattern>, override val span: Span) : AstPattern

// ====================================================================== 表达式

sealed interface AstExpr : AstNode

class AstIntLit(val value: Long, override val span: Span) : AstExpr
class AstFloatLit(val value: Double, override val span: Span) : AstExpr
class AstBoolLit(val value: Boolean, override val span: Span) : AstExpr
class AstCharLit(val value: Char, override val span: Span) : AstExpr

class AstStringLit(val parts: List<AstStringPart>, override val span: Span) : AstExpr

sealed interface AstStringPart
class AstStringText(val text: String) : AstStringPart
class AstStringHole(val expr: AstExpr) : AstStringPart

class AstNameRef(val name: String, override val span: Span) : AstExpr

/** 无 `in` 的块作为表达式时也走这里：零参闭包，或者单参短闭包（见 [implicitIt]）。 */
class AstLambda(
    val params: List<AstParam>,
    val body: AstBlock,
    /**
     * 书写时没有参数列表。sema 判定：体里自由引用了 `it` → 单参；
     * 期望类型恰好是一元函数 → 也按单参（参数可不用）；否则零参。
     */
    val implicitIt: Boolean,
    override val span: Span,
) : AstExpr

class AstParam(
    val name: String,
    val typeHint: AstTypeRef?,
    override val span: Span,
    /** 默认值表达式；只有直接声明的函数会使用。 */
    val default: AstExpr? = null,
) : AstNode

class AstArg(
    val name: String?,
    val value: AstExpr,
    override val span: Span,
    /** 尾随闭包语法糖产生的实参：调用时绑定到最后一个形参（Kotlin 语义）。 */
    val trailing: Boolean = false,
) : AstNode

/** 调用。`recv.f(a)` 在语法上表示为 `AstCall(AstFieldAccess(recv, "f"), [a])`。 */
class AstCall(val callee: AstExpr, val args: List<AstArg>, override val span: Span) : AstExpr

class AstFieldAccess(val receiver: AstExpr, val name: String, override val span: Span) : AstExpr

class AstIf(
    val cond: AstExpr,
    val thenBlock: AstBlock,
    /** `else if` 链的下一环；与 [elseBlock] 至多有一个非空。 */
    val elseIf: AstIf?,
    /** `else { … }`；与 [elseIf] 至多有一个非空。 */
    val elseBlock: AstBlock?,
    override val span: Span,
) : AstExpr

/**
 * `match`。两种形态共用一颗节点：
 *
 * - 中缀 `expr match { 模式 do … }`：subject 非空，臂是 [AstPatternArm]；
 * - 无主体 `match { 条件 do … }`：subject 为空，臂是 [AstConditionArm]。
 */
class AstMatch(val subject: AstExpr?, val arms: List<AstArm>, override val span: Span) : AstExpr

sealed interface AstArm : AstNode

class AstPatternArm(val pattern: AstPattern, val body: AstBlock, override val span: Span) : AstArm

class AstConditionArm(
    /** null 表示兜底臂 `_`。 */
    val condition: AstExpr?,
    val body: AstBlock,
    override val span: Span,
) : AstArm

class AstForIn(val variable: String, val iterable: AstExpr, val body: AstBlock, override val span: Span) : AstExpr

class AstForCond(val cond: AstExpr, val body: AstBlock, override val span: Span) : AstExpr

/** `1..10` / `1..<10`；`step` 是 `10..1 step -1` 里的步长。 */
class AstRange(
    val start: AstExpr,
    val end: AstExpr,
    val inclusive: Boolean,
    val step: AstExpr?,
    override val span: Span,
) : AstExpr

class AstBinary(val op: AstBinaryOp, val left: AstExpr, val right: AstExpr, override val span: Span) : AstExpr

class AstUnary(val op: AstUnaryOp, val operand: AstExpr, override val span: Span) : AstExpr

/** `()`：Unit 的唯一显式字面量。 */
class AstUnit(override val span: Span) : AstExpr

/**
 * 早退。它是**表达式**而不是语句，因为 `xs.first() alt return None` 要求
 * `return` 能出现在任意表达式位置。类型为 `Nothing`。
 */
class AstReturn(val value: AstExpr?, override val span: Span) : AstExpr

class AstBreak(override val span: Span) : AstExpr

class AstContinue(override val span: Span) : AstExpr

enum class AstBinaryOp(val symbol: String) {
    ADD("+"), SUB("-"), MUL("*"), DIV("/"), MOD("%"),
    EQ("=="), NE("!="), LT("<"), LE("<="), GT(">"), GE(">="),
    AND("and"), OR("or"), ALT("alt"),
    ;

    val isArithmetic: Boolean
        get() = when (this) {
            ADD, SUB, MUL, DIV, MOD -> true
            else -> false
        }

    val isComparison: Boolean
        get() = when (this) {
            EQ, NE, LT, LE, GT, GE -> true
            else -> false
        }
}

enum class AstUnaryOp(val symbol: String) { NEG("-"), NOT("not") }

// ====================================================================== 类型注解

/** 可选的类型注解「逃生舱」：日常不写，写了也只是给推断加一条约束。 */
sealed interface AstTypeRef : AstNode

class AstTypeName(val name: String, val args: List<AstTypeRef>, override val span: Span) : AstTypeRef

/** 函数类型注解：`(Int, String) -> Bool`、`(Int) -> String`、`() -> Int`。 */
class AstTypeFun(
    val params: List<AstTypeRef>,
    val result: AstTypeRef,
    override val span: Span,
) : AstTypeRef
