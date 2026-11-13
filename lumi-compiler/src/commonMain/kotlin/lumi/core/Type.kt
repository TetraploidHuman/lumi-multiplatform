package lumi.core

import lumi.diag.Span

/**
 * Lumi 的类型。
 *
 * 全部**不可变**：类型变量的「是否已解出」与「当前层级」都不挂在类型节点上，而在
 * [Subst] 这份替换表里。于是推断过程不会偷偷修改已经构造出来的类型，任何一层都可以
 * 安全地共享同一棵类型树，Core IR 里的类型也可以被反复只读遍历。
 *
 * Kotlin 侧变体用平铺长名（`TypeInt`、`TypeList`…），避免 `TInt` 这类单字母前缀难读。
 * 形状仍对应 Lumi 的 `type Type { Int; Float; …; List(t); Adt(…) }`。
 */
sealed interface Type

object TypeInt : Type
object TypeFloat : Type
object TypeBool : Type
object TypeChar : Type
object TypeString : Type
object TypeUnit : Type

/** `return` / `break` / `continue` 的类型：不产生值，可以与任何类型相容。 */
object TypeNever : Type

class TypeList(val element: Type) : Type

class TypeFun(val params: List<Type>, val result: Type) : Type

/**
 * 名义类型：`Option[Int]`、`Point[a, b]`、`Color`。
 *
 * 只记**类型键**（全程序唯一的 `模块名.类型名`）与实参，不记声明对象本身：声明表是按
 * 不动点整体重建的（隐式类型参数要迭代到稳定），按名字引用才不会在重建后指向过期的声明。
 * 名义性也比键：两个模块里同名的 `Point` 是不同类型。
 */
class TypeAdt(
    /** 名义标识，如 `Demo.Point`；`unify` 按它判断「是不是同一个类型」。 */
    val key: String,
    /** 展示名，如 `Point`；诊断、转储、运行时的类型名都用它。 */
    val name: String,
    val args: List<Type>,
) : Type

/**
 * 类型变量。只带 id 与**出生层级**；解出的类型与层级改动都在 [Subst] 里。
 *
 * 出生层级配合层级式泛化使用：进入一层 `val` 时抬升当前层级，推断完把出生/当前层级仍
 * 高于外层的变量泛化掉——不必显式计算环境里所有类型的自由变量集合。
 */
class TypeVar(val id: Int, val birthLevel: Int) : Type

/** 带全称量化的类型：`forall vars. type`。 */
class TypeScheme(
    val vars: List<TypeVar>,
    val type: Type,
)

/** 单态类型：没有任何全称变量。 */
fun monoType(type: Type): TypeScheme = TypeScheme(emptyList(), type)

/**
 * 替换表 —— 经典的 Algorithm W 里的那一份「替换」。
 *
 * - [refs]：类型变量 id -> 已解出的类型；
 * - [levels]：类型变量 id -> 改动过的层级（泛化抬高、剪枝压低）；没记的取 [TypeVar.birthLevel]。
 *
 * 它是一趟推断里的**可变状态**：`unify`/`generalize` 直接往里写。类型节点本身仍然不可变。
 */
class Subst(
    val refs: MutableMap<Int, Type> = HashMap(),
    val levels: MutableMap<Int, Int> = HashMap(),
) {
    fun withRef(id: Int, type: Type): Subst {
        refs[id] = type
        return this
    }

    fun withLevel(id: Int, level: Int): Subst {
        levels[id] = level
        return this
    }

    fun clone(): Subst = Subst(HashMap(refs), HashMap(levels))
}

/** 泛型变量的层级：一旦泛化，任何联合都不能再把它实例化回去。 */
const val GENERIC_LEVEL: Int = Int.MAX_VALUE

/** 顺着替换表剪枝：一路走到类型变量最终解出的类型。 */
fun prune(sub: Subst, t: Type): Type {
    var cur = t
    while (cur is TypeVar) {
        val next = sub.refs[cur.id] ?: return cur
        cur = next
    }
    return cur
}

/** 类型变量的当前层级。 */
fun levelOf(sub: Subst, v: TypeVar): Int = sub.levels[v.id] ?: v.birthLevel

/**
 * 剪枝后结构类型的子节点（变量与原子类型没有子节点）。
 * 遍历 / 重建共用这一份，避免各处手写 `when`。
 */
fun typeChildren(p: Type): List<Type> = when (p) {
    is TypeList -> listOf(p.element)
    is TypeFun -> p.params + p.result
    is TypeAdt -> p.args
    else -> emptyList()
}

/** 用已处理好的子节点重建 [p]（[p] 须是剪枝后的结构类型）。 */
fun rebuildType(p: Type, children: List<Type>): Type = when (p) {
    is TypeList -> TypeList(children[0])
    is TypeFun -> TypeFun(children.dropLast(1), children.last())
    is TypeAdt -> TypeAdt(p.key, p.name, children)
    else -> p
}

/** 对类型里每个（剪枝后的）类型变量应用 [f]，并重建结构。 */
fun mapType(sub: Subst, t: Type, f: (TypeVar) -> Type): Type {
    val p = prune(sub, t)
    return when (p) {
        is TypeVar -> f(p)
        else -> {
            val kids = typeChildren(p)
            if (kids.isEmpty()) p
            else rebuildType(p, kids.map { mapType(sub, it, f) })
        }
    }
}

/** 把 [t] 里已解出的类型变量全部替换掉，得到一棵不再依赖替换表的类型树。 */
fun zonk(sub: Subst, t: Type): Type = mapType(sub, t) { it }

// ==================================================================== 类型声明

enum class TypeKind { PRODUCT, SUM }

class FieldInfo(val name: String, val type: Type)

/**
 * 一个变体（和类型的变体，或积类型唯一的那个构造子）。
 *
 * 只记形状：名字、标签、载荷。构造子的类型由 [ctorScheme] 现算——它需要所属声明的
 * 类型参数，而参数是迭代到不动点才定下来的，所以不能存在变体里。
 */
class VariantInfo(val name: String, val tag: Int, val fields: List<FieldInfo>) {

    /** 构造子的类型：`forall params. (载荷类型…) -> 本类型`；无载荷时是纯值。 */
    fun ctorScheme(decl: TypeDecl): TypeScheme {
        val self = decl.selfType
        return TypeScheme(decl.params, if (fields.isEmpty()) self else TypeFun(fields.map { it.type }, self))
    }
}

/**
 * 一个 `type` 声明的完整内容。
 *
 * 字段（积）与变体（和）互斥。类型参数是隐式的：由字段与载荷里剩下的自由类型变量
 * 按首次出现顺序构成，用户日常不写类型参数。
 */
data class TypeDecl(
    /** 全程序唯一的名义键：`模块名.类型名`。 */
    val key: String,
    /** 展示名：`Point`。 */
    val name: String,
    val builtin: Boolean = false,
    val params: List<TypeVar> = emptyList(),
    val kind: TypeKind = TypeKind.PRODUCT,
    val fields: List<FieldInfo> = emptyList(),
    val variants: List<VariantInfo> = emptyList(),
    /** 源码位置（内建为 null）；构造子冲突等诊断用。 */
    val span: Span? = null,
) {
    /** 字段名 -> 声明顺序里的下标。纯派生数据，算一次记住。 */
    val fieldIndex: Map<String, Int> by lazy { fields.withIndex().associate { (i, f) -> f.name to i } }

    /** 自引用类型：`Point[a, b]`。 */
    val selfType: TypeAdt get() = TypeAdt(key, name, params)

    /** 积类型唯一的构造子；和类型没有。 */
    val productCtor: VariantInfo? by lazy { if (kind == TypeKind.PRODUCT) VariantInfo(name, 0, fields) else null }

    /** 所有构造子，顺序即声明顺序。 */
    val allCtors: List<VariantInfo> get() = productCtor?.let { listOf(it) + variants } ?: variants
}
