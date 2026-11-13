package lumi.core

import lumi.diag.Span

/**
 * ============================ Core IR ============================
 *
 * Core IR 是**前端与执行层之间唯一的契约**。四个性质决定了执行层可以很薄：
 *
 * 1. **名字已解析**：没有标识符，只有局部位（slot）、全局 id、内建名。
 * 2. **类型已定**：每个节点都带 [CoreExpr.type]；运算符在这一层已经被解析成内建原语
 *    （`CoreOpExpr`）或内建调用。推断期留下的替换表已经**整体 zonk 掉**，
 *    所以这里的类型是自足的，不需要任何推断状态就能读懂。
 * 3. **语法糖已消除**：尾随闭包、`it`、`.` 链、范围、字符串插值、`alt`、`for`、
 *    无主体 `match`……在 Core 里都不存在，只剩下面这些节点。
 * 4. **不可变**：Core 一旦产出就不再修改，执行层可以安全地只读遍历，也可以
 *    在其上再跑自己的分析（活跃变量、捕获分析、常量折叠……）。
 *
 * 于是换执行方式只需要提供「读 Core 的执行函数」，完全不碰 lexer / parser / 类型推断。
 */

/** 一个编译单元（可能是多个源文件、多个模块）。 */
class CoreProgram(
    val moduleNames: List<String>,
    val globals: List<CoreGlobal>,
    val types: List<TypeDecl>,
    /** `main` 所在的全局 id；缺失时为 null（此时只能 `check`，不能 `run`）。 */
    val entryGlobal: Int?,
)

/**
 * 模块顶层的一个绑定。
 *
 * 所有顶层 `val`（包括函数、变体构造子）都统一是「一个值」；
 * [CoreProgram.globals] 已按依赖顺序排列，解释器按此顺序求值。
 * 相互递归的闭包在初始化时只构造函数值，调用时才去查全局表。
 */
class CoreGlobal(
    val id: Int,
    /** 展示名，例如 `Demo.square`、`Option.Some`。 */
    val name: String,
    val body: CoreExpr,
    val type: Type,
)

class CoreParam(val slot: Int, val name: String, val type: Type)

// ==================================================================== 表达式

sealed interface CoreExpr {
    val type: Type

    /** 源码位置；Core 本身可脱离源码存在，因此允许为空。 */
    val span: Span?
}

/** 字面量。 */
class CoreLit(val value: CoreLiteral, override val type: Type, override val span: Span?) : CoreExpr

/** 字面量的形状。和 Lumi 的 `type` 一样是平铺的变体列表。 */
sealed interface CoreLiteral

class CoreLitInt(val value: Long) : CoreLiteral
class CoreLitFloat(val value: Double) : CoreLiteral
class CoreLitBool(val value: Boolean) : CoreLiteral
class CoreLitChar(val value: Char) : CoreLiteral
class CoreLitString(val value: String) : CoreLiteral
object CoreLitUnit : CoreLiteral

/**
 * 读取局部变量。
 *
 * [slot] 在整个程序中唯一；每个 [CoreLambda] 拥有自己的一组槽位（见 [CoreCapture]），
 * 因此运行时只要在本帧的槽位表里查即可，无需名字查找、也天然支持 letrec。
 */
class CoreLocalGet(val slot: Int, val name: String, override val type: Type, override val span: Span?) : CoreExpr

/** 写入局部变量（仅 `var`）。值为 `Unit`。 */
class CoreLocalSet(val slot: Int, val value: CoreExpr, override val span: Span?) : CoreExpr {
    override val type: Type get() = TypeUnit
}

class CoreGlobalGet(val id: Int, val name: String, override val type: Type, override val span: Span?) : CoreExpr

/** 内建函数 / 方法的引用。名字在 `lumi.sema.Prelude` 里登记。 */
class CoreBuiltinRef(val name: String, override val type: Type, override val span: Span?) : CoreExpr

/**
 * 闭包。
 *
 * [captures]：§4.1 按创建时值拷贝进本帧；运行时帧无父链，`CoreLocalGet` 只查本帧。
 * 执行层可以直接把它们当 upvalue 用，不必再做捕获分析。
 */
class CoreLambda(
    val params: List<CoreParam>,
    val body: CoreExpr,
    val captures: List<CoreCapture>,
    override val type: Type,
    override val span: Span?,
) : CoreExpr

/** §4.1 一条捕获（按创建时值拷贝）：把 [sourceSlot] 拷进新帧的 [targetSlot]。 */
class CoreCapture(val name: String, val sourceSlot: Int, val targetSlot: Int)

class CoreCall(val callee: CoreExpr, val args: List<CoreExpr>, override val type: Type, override val span: Span?) : CoreExpr

class CoreIf(
    val cond: CoreExpr,
    val thenBranch: CoreExpr,
    val elseBranch: CoreExpr?,
    override val type: Type,
    override val span: Span?,
) : CoreExpr

class CoreMatch(val subject: CoreExpr, val arms: List<CoreArm>, override val type: Type, override val span: Span?) : CoreExpr

class CoreArm(val pattern: CorePattern, val body: CoreExpr)

/** `for 条件 do …`。 */
class CoreWhile(val cond: CoreExpr, val body: CoreExpr, override val type: Type, override val span: Span?) : CoreExpr

/** `for x in xs do …`。循环变量每轮一个新绑定。 */
class CoreForEach(
    val variable: CoreParam,
    val list: CoreExpr,
    val body: CoreExpr,
    override val type: Type,
    override val span: Span?,
) : CoreExpr

class CoreBreak(override val span: Span?) : CoreExpr {
    override val type: Type get() = TypeNever
}

class CoreContinue(override val span: Span?) : CoreExpr {
    override val type: Type get() = TypeNever
}

class CoreReturn(val value: CoreExpr?, override val span: Span?) : CoreExpr {
    override val type: Type get() = TypeNever
}

/**
 * 绑定求值：先算 [value] 放进 [slot]，再求 [body]。
 *
 * 块被降级成一串嵌套的 `CoreLet` 与 [CoreSeq]：这是最容易被执行层消化的形式——
 * 每个 `CoreLet` 直接对应一个局部槽。
 */
class CoreLet(
    val slot: Int,
    val name: String,
    val value: CoreExpr,
    val body: CoreExpr,
    override val type: Type,
    override val span: Span?,
) : CoreExpr

/** 顺序求值，值取最后一个。 [items] 非空。 */
class CoreSeq(val items: List<CoreExpr>, override val type: Type, override val span: Span?) : CoreExpr

/** 构造积类型或和类型的值。[tag] 对积类型恒为 0，对和类型是变体序号。 */
class CoreConstruct(
    val typeName: String,
    val tag: Int,
    val variantName: String,
    val fields: List<CoreExpr>,
    override val type: Type,
    override val span: Span?,
) : CoreExpr

/**
 * 把「带载荷的构造子」当作一等函数值使用（`xs.map(Some)`）。
 *
 * 不能 η-展开成普通闭包：闭包的参数槽位属于它自己的帧，而这里并没有一个真实的帧。
 * 交给执行层生成一个可调用的构造子值更直接，也更省一次调用。
 */
class CoreCtorRef(
    val typeName: String,
    val tag: Int,
    val variantName: String,
    val arity: Int,
    override val type: Type,
    override val span: Span?,
) : CoreExpr

/** 读取积类型的第 [index] 个字段。积类型字段顺序即声明顺序。 */
class CoreFieldGet(
    val receiver: CoreExpr,
    val fieldName: String,
    val index: Int,
    override val type: Type,
    override val span: Span?,
) : CoreExpr

/**
 * 内建原语。语义由运行时值的形状决定（Int / Float64 / Bool / Char / String 以及结构相等），
 * 类型正确性已由 sema 层保证，因此执行层只需按值分派。
 */
enum class CoreOp { ADD, SUB, MUL, DIV, MOD, NEG, LT, LE, EQ, NOT }

class CoreOpExpr(val op: CoreOp, val args: List<CoreExpr>, override val type: Type, override val span: Span?) : CoreExpr

/** 表达式子节点。模式不在其中；[CoreMatch] 只列出主体和各臂的体。 */
fun children(e: CoreExpr): List<CoreExpr> = when (e) {
    is CoreLocalSet -> listOf(e.value)
    is CoreLambda -> listOf(e.body)
    is CoreCall -> listOf(e.callee) + e.args
    is CoreIf -> listOfNotNull(e.cond, e.thenBranch, e.elseBranch)
    is CoreWhile -> listOf(e.cond, e.body)
    is CoreForEach -> listOf(e.list, e.body)
    is CoreReturn -> listOfNotNull(e.value)
    is CoreLet -> listOf(e.value, e.body)
    is CoreSeq -> e.items
    is CoreConstruct -> e.fields
    is CoreFieldGet -> listOf(e.receiver)
    is CoreOpExpr -> e.args
    is CoreMatch -> listOf(e.subject) + e.arms.map { it.body }
    else -> emptyList()
}

// ==================================================================== 模式

sealed interface CorePattern {
    val type: Type
}

class CorePatWild(override val type: Type) : CorePattern

class CorePatBind(val slot: Int, val name: String, override val type: Type) : CorePattern

class CorePatLit(val value: CoreLiteral, override val type: Type) : CorePattern

class CorePatCtor(
    val typeName: String,
    val tag: Int,
    val variantName: String,
    val args: List<CorePattern>,
    override val type: Type,
) : CorePattern

// ==================================================================== zonk

/**
 * 把推断期留下的替换表应用到整棵 Core 上。
 *
 * 做完这一步，Core IR 里的类型就是自足的：执行层不需要、也拿不到推断状态。
 * 已解出的类型变量被替换成解，仍未解出的（即泛型函数的形参）保持原样。
 */
fun zonkProgram(sub: Subst, program: CoreProgram): CoreProgram = CoreProgram(
    program.moduleNames,
    program.globals.map { zonkGlobal(sub, it) },
    program.types,
    program.entryGlobal,
)

private fun zonkGlobal(sub: Subst, g: CoreGlobal): CoreGlobal =
    CoreGlobal(g.id, g.name, zonkExpr(sub, g.body), zonk(sub, g.type))

private fun zonkParam(sub: Subst, p: CoreParam): CoreParam = CoreParam(p.slot, p.name, zonk(sub, p.type))

private fun zonkPattern(sub: Subst, p: CorePattern): CorePattern = when (p) {
    is CorePatWild -> CorePatWild(zonk(sub, p.type))
    is CorePatBind -> CorePatBind(p.slot, p.name, zonk(sub, p.type))
    is CorePatLit -> CorePatLit(p.value, zonk(sub, p.type))
    is CorePatCtor -> CorePatCtor(p.typeName, p.tag, p.variantName, p.args.map { zonkPattern(sub, it) }, zonk(sub, p.type))
}

private fun zonkExpr(sub: Subst, e: CoreExpr): CoreExpr {
    // 子表达式只从 children 取，模式和槽位仍在这里抄。漏掉一个子节点会在这里对不上。
    val kids = children(e).map { zonkExpr(sub, it) }.iterator()
    fun one() = kids.next()
    fun many(n: Int) = List(n) { one() }
    val t = zonk(sub, e.type)
    val out: CoreExpr = when (e) {
        is CoreLit -> CoreLit(e.value, t, e.span)
        is CoreLocalGet -> CoreLocalGet(e.slot, e.name, t, e.span)
        is CoreLocalSet -> CoreLocalSet(e.slot, one(), e.span)
        is CoreGlobalGet -> CoreGlobalGet(e.id, e.name, t, e.span)
        is CoreBuiltinRef -> CoreBuiltinRef(e.name, t, e.span)
        is CoreLambda -> CoreLambda(e.params.map { zonkParam(sub, it) }, one(), e.captures, t, e.span)
        is CoreCall -> CoreCall(one(), many(e.args.size), t, e.span)
        is CoreIf -> CoreIf(one(), one(), e.elseBranch?.let { one() }, t, e.span)
        is CoreMatch -> CoreMatch(
            one(),
            e.arms.map { CoreArm(zonkPattern(sub, it.pattern), one()) },
            t,
            e.span,
        )
        is CoreWhile -> CoreWhile(one(), one(), t, e.span)
        is CoreForEach -> CoreForEach(zonkParam(sub, e.variable), one(), one(), t, e.span)
        is CoreBreak -> CoreBreak(e.span)
        is CoreContinue -> CoreContinue(e.span)
        is CoreReturn -> CoreReturn(e.value?.let { one() }, e.span)
        is CoreLet -> CoreLet(e.slot, e.name, one(), one(), t, e.span)
        is CoreSeq -> CoreSeq(many(e.items.size), t, e.span)
        is CoreConstruct -> CoreConstruct(e.typeName, e.tag, e.variantName, many(e.fields.size), t, e.span)
        is CoreCtorRef -> CoreCtorRef(e.typeName, e.tag, e.variantName, e.arity, t, e.span)
        is CoreFieldGet -> CoreFieldGet(one(), e.fieldName, e.index, t, e.span)
        is CoreOpExpr -> CoreOpExpr(e.op, many(e.args.size), t, e.span)
    }
    check(!kids.hasNext()) { "zonk 与 children 不一致" }
    return out
}
