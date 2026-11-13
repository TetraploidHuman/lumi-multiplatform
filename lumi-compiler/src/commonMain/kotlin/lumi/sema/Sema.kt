package lumi.sema

import lumi.ast.*
import lumi.core.*
import lumi.diag.Diags
import lumi.diag.Span

/**
 * 检查期的**状态记录**：值表、模块作用域、局部作用域链、函数帧、[Ty]、诊断。
 *
 * 这里只有数据结构与几个纯粹的读法；所有判断逻辑都在 `Decl*.kt` 与 `Check*.kt` 里。
 *
 * 这一份状态是**可变**的：一趟检查里只有它一个实例，各阶段函数拿到它就就地改
 * （登记名字、推进推断、追加诊断、分配槽位、发布全局……），不再层层 `copy` 出新状态。
 * 阶段顺序是显式的（见 `Checker.checkProgram`），没有藏起来的隐式耦合。
 */
// ==================================================================== 值符号

/** 名字在检查期指向的东西。 */
sealed interface ValueSymbol {
    val scheme: TypeScheme
}

/** 局部绑定：占据当前函数帧里的一个槽位。 */
class LocalSymbol(override val scheme: TypeScheme, val name: String, val slot: Int, val mutable: Boolean) : ValueSymbol

/** 模块顶层的绑定。 */
class GlobalSymbol(override val scheme: TypeScheme, val id: Int, val qualifiedName: String) : ValueSymbol

/** 前奏函数。 */
class BuiltinSymbol(val name: String, override val scheme: TypeScheme) : ValueSymbol

/** 变体构造子（和类型的变体，或积类型的构造子）。 */
class CtorSymbol(val declKey: String, val variant: VariantInfo, override val scheme: TypeScheme) : ValueSymbol

/**
 * 一个可调用者的形参签名。
 *
 * Core 的函数类型只保留类型；命名实参重排与默认值求值都在 sema 阶段完成，
 * 所以执行层完全看不到名字。
 */
class Signature(
    val names: List<String>,
    val defaults: List<AstExpr?>,
    /** 默认值表达式在声明模块的作用域里求值；没有默认值时为 null。 */
    val module: String?,
)

/**
 * 一个模块的可见名字（含 import 进来的）。
 *
 * 四张表都是可变的：登记名字直接写进去，`publishGlobal` 也是原地替换。
 */
class ModuleScope(val name: String) {
    val types: LinkedHashMap<String, TypeDecl> = LinkedHashMap()
    val values: LinkedHashMap<String, ValueSymbol> = LinkedHashMap()

    /** 本模块自己定义的顶层绑定（不含 import 进来的）。 */
    val ownGlobals: LinkedHashMap<String, GlobalSymbol> = LinkedHashMap()

    /**
     * 用户扩展方法：`"Point.magnitude"` → 全局函数（第一形参为接收者）。
     * 含本模块定义与 `import` 进来的。
     */
    val methods: LinkedHashMap<String, GlobalSymbol> = LinkedHashMap()

    fun withType(name: String, decl: TypeDecl) {
        types[name] = decl
    }

    fun withValue(name: String, symbol: ValueSymbol) {
        values[name] = symbol
    }

    fun withOwn(name: String, symbol: GlobalSymbol) {
        values[name] = symbol
        ownGlobals[name] = symbol
    }

    fun withMethod(receiver: String, name: String, symbol: GlobalSymbol) {
        methods["$receiver.$name"] = symbol
    }
}

/**
 * 局部作用域链。查不到就落到模块作用域与前奏。
 *
 * 只记**模块名**而不是模块作用域对象：顶层绑定的类型会被反复泛化替换，
 * 拿到的如果是旧对象就会看到过期的类型。
 */
class Scope(
    val parent: Scope?,
    val module: String,
) {
    val locals: LinkedHashMap<String, LocalSymbol> = LinkedHashMap()

    /** 只查局部名字（含外层局部作用域），不落到模块/前奏。 */
    fun lookupLocal(name: String): LocalSymbol? = locals[name] ?: parent?.lookupLocal(name)

    /** 只查模块顶层与前奏。 */
    fun lookupGlobal(name: String, s: Sema): ValueSymbol? =
        s.modules[module]?.values?.get(name) ?: s.preludeValues[name]

    fun lookup(name: String, s: Sema): ValueSymbol? = lookupLocal(name) ?: lookupGlobal(name, s)

    fun child(): Scope = Scope(this, module)

    fun define(symbol: LocalSymbol) {
        locals[symbol.name] = symbol
    }
}

/**
 * 一个函数帧。
 *
 * 槽位 id 在整个程序里唯一，但各帧之间会交错分配，所以帧不保存「区间」，而是保存
 * 自己拥有哪些槽位。被内层闭包引用的外层槽位在这里就地解析成一条捕获（§4.1 按创建时值拷贝）。
 */
class Frame(
    /** 闭包的返回值变量；`return` 与函数体最终类型都联合到它。 */
    var resultVar: TypeVar? = null,
    var loopDepth: Int = 0,
) {
    val owned: MutableSet<Int> = HashSet()

    /**
     * 按「最终外层变量槽位」索引的捕获。
     * 查重用 [Capture.originSlot]；写 Core 时用 [Capture.fromSlot] / [Capture.targetSlot]。
     */
    val captures: MutableMap<Int, Capture> = HashMap()

    fun addSlot(slot: Int) {
        owned += slot
    }

    fun addCapture(originSlot: Int, targetSlot: Int, fromSlot: Int, name: String) {
        captures[originSlot] = Capture(originSlot, targetSlot, fromSlot, name)
        owned += targetSlot
    }
}

/**
 * 本帧对某个外层变量的捕获（§4.1：按创建时值拷贝）。
 *
 * - [originSlot]：最外层那份变量的槽位（用于「是否已捕获过」）；
 * - [fromSlot]：创建闭包时从**直接外层帧**读取的槽位；
 * - [targetSlot]：拷进本帧后的槽位。
 */
class Capture(
    val originSlot: Int,
    val targetSlot: Int,
    val fromSlot: Int,
    val name: String,
)

// ==================================================================== 检查状态

/** 待推断的顶层绑定。 */
class PendingValue(val module: String, val decl: AstValDecl, val symbol: GlobalSymbol)

/**
 * ============================ sema：检查 + 降级 ============================
 *
 * 一趟遍历同时做三件事：**名字解析**、**Hindley–Milner 类型推断**、**降到 Core IR**。
 * 合成一遍而不是「先建类型化 AST 再降级」，是因为运算符、尾随闭包这些
 * 决定本来就依赖类型；写下来的时候就知道类型，就不必在树之间来回搬信息。
 *
 * [Sema] 是这一趟的**全部状态**：类型推断状态、诊断、槽位与全局的号源、当前帧栈、
 * 已经产出的全局定义……它是一份可变记录，各阶段函数就地修改它。
 */
class Sema(
    var prelude: Prelude,
    var preludeTypes: Map<String, TypeDecl>,
    var preludeValues: Map<String, ValueSymbol>,
    /** 类型键（`模块名.类型名`）-> 声明。 */
    // 用 LinkedHashMap：类型声明的输出顺序必须跨平台确定（Core 转储是共享黄金）。
    val decls: MutableMap<String, TypeDecl> = LinkedHashMap(),
    /** 类型键 -> 它所在的模块名。 */
    val declModule: MutableMap<String, String> = HashMap(),
    val modules: LinkedHashMap<String, ModuleScope> = LinkedHashMap(),
    val pendingValues: MutableList<PendingValue> = ArrayList(),
    /** 构造器默认值：`"声明键#变体标签"` -> 与变体载荷同序的默认值（`null` 为必填）。 */
    val ctorDefaults: MutableMap<String, List<AstExpr?>> = HashMap(),
    val globals: MutableList<CoreGlobal> = ArrayList(),
    var nextGlobal: Int = 0,
    var nextSlot: Int = 0,
    /** 当前函数帧栈，最内层在前。 */
    val frames: MutableList<Frame> = ArrayList(),
    var diags: Diags = Diags(),
    val ty: Ty = Ty(),
    /**
     * 顶层绑定 id -> 直接声明函数的调用签名（形参名、默认值、声明模块）。
     *
     * Core 的函数类型只保留类型；只有直接声明的函数
     * （顶层 `val f = { a, b in … }`）才有签名，函数值调用仍是位置实参。
     */
    val valueSignatures: MutableMap<Int, Signature> = HashMap(),
) {
    fun error(message: String, span: Span?) {
        diags = diags.error(message, span)
    }

    fun warning(message: String, span: Span?) {
        diags = diags.warning(message, span)
    }

    fun note(message: String, span: Span?) {
        diags = diags.note(message, span)
    }

    fun declOf(t: TypeAdt): TypeDecl? = decls[t.key]

    fun withModule(name: String, scope: ModuleScope) {
        modules[name] = scope
    }

    fun withScope(name: String, f: (ModuleScope) -> Unit) {
        modules[name]?.let(f)
    }

    fun withAllScopes(f: (ModuleScope) -> Unit) {
        for (scope in modules.values) f(scope)
    }

    fun withDecl(decl: TypeDecl, module: String) {
        decls[decl.key] = decl
        declModule[decl.key] = module
    }

    /** 替换一个已声明类型的定义（类型体解析、方法登记都靠它）。 */
    fun replaceDecl(key: String, decl: TypeDecl) {
        decls[key] = decl
    }

    /**
     * 顶层绑定的类型定下来之后，把**所有**模块作用域里指向它的条目一起换成新的。
     *
     * 这一步是必需的：别的模块 `import` 过这个绑定，作用域里存的是当时那个符号对象。
     * 就地替换（按全局 id 认人，名字可能因 import 而不同）。
     */
    fun publishGlobal(symbol: GlobalSymbol) {
        withAllScopes { scope ->
            for (name in scope.values.keys.toList()) {
                val v = scope.values[name]
                if (v is GlobalSymbol && v.id == symbol.id) scope.values[name] = symbol
            }
            for (name in scope.ownGlobals.keys.toList()) {
                val g = scope.ownGlobals[name]
                if (g != null && g.id == symbol.id) scope.ownGlobals[name] = symbol
            }
            for (name in scope.methods.keys.toList()) {
                val g = scope.methods[name]
                if (g != null && g.id == symbol.id) scope.methods[name] = symbol
            }
        }
    }

    /** 造一个新类型变量（号源在 [ty] 里）。 */
    fun freshVar(): TypeVar = ty.fresh()

    /** 分配槽位并记入当前帧的拥有集合（普通局部 / 形参）。 */
    fun allocSlot(): Int {
        val slot = nextSlot
        frames.firstOrNull()?.addSlot(slot)
        nextSlot = slot + 1
        return slot
    }

    fun withFrameAt(index: Int, f: (Frame) -> Unit) {
        frames.getOrNull(index)?.let(f)
    }

    fun withTypeLevel(newLevel: Int) {
        ty.level = newLevel
    }
}

/** 连续造 [n] 个类型变量。 */
fun freshVars(s: Sema, n: Int): List<TypeVar> = List(n) { s.freshVar() }

/** 当前是否在 `for` 循环体内（看最内层帧的 loopDepth）。 */
fun inLoop(s: Sema): Boolean = (s.frames.firstOrNull()?.loopDepth ?: 0) > 0

/** 在抬高 loopDepth 的帧里跑 [body]，出来后复原。无帧时直接跑（防御：顶层不应出现 `for`）。 */
fun <A> withLoopDepth(s: Sema, body: (Sema) -> A): A {
    val frame = s.frames.firstOrNull() ?: return body(s)
    val depth = frame.loopDepth
    frame.loopDepth = depth + 1
    try {
        return body(s)
    } finally {
        frame.loopDepth = depth
    }
}

// ==================================================================== 槽位

/**
 * 把「符号所在的帧」解析成「当前帧里的槽位 id」。
 *
 * 同帧直接用原槽位；跨帧则建立捕获（按创建时值拷贝），必要时让中间每一层先捕获一次，
 * 这样运行时闭包帧不需要父链也能取到值。
 */
fun resolveSlot(s: Sema, symbol: LocalSymbol): Int {
    if (s.frames.isEmpty()) return symbol.slot
    return captureAt(s, 0, symbol)
}

private fun captureAt(s: Sema, index: Int, symbol: LocalSymbol): Int {
    val frame = s.frames[index]
    if (symbol.slot in frame.owned) return symbol.slot
    frame.captures[symbol.slot]?.let { return it.targetSlot }
    if (index + 1 >= s.frames.size) return symbol.slot
    // 先让直接外层帧拿到它，本帧才能从这里拷。
    val fromSlot = captureAt(s, index + 1, symbol)
    val target = s.nextSlot
    s.nextSlot = target + 1
    s.frames[index].addCapture(symbol.slot, target, fromSlot, symbol.name)
    return target
}
