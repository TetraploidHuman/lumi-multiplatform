package lumi.sema

import lumi.core.*

/**
 * 前奏（prelude）：语言内置的类型、函数与方法。
 *
 * 它既是**类型环境的一部分**（`println`、`listOf`、`List.map` 的类型从哪来），也是
 * **运行时的名字表**（每个内建都有一个字符串名字，解释器按名字实现）。前奏是隐式打开的
 * ——`listOf` 不需要 import 就能用；`import lumi.core.listOf` 这类写法照样接受，只是为了
 * 让代码显式表达依赖。
 *
 * 整个前奏由 [buildPrelude] 一次构造出来，之后只读。
 */
class Prelude(
    /** 前奏模块：模块名 -> 该模块导出的值名。 */
    val modules: Map<String, Set<String>>,
    /** 内建函数：名字 -> 类型。 */
    val functions: Map<String, TypeScheme>,
    /** 内建方法：`"List.map"` -> 类型。第一个参数固定是接收者。 */
    val methods: Map<String, TypeScheme>,
    /** 内建函数/方法的形参名（方法不含接收者）；键是 `println` 或 `"List.get"`。 */
    val params: Map<String, List<String>>,
    /** `Option` 是唯一由前奏声明、但和用户 `type` 完全同构的和类型。 */
    val optionDecl: TypeDecl,
) {
    val someVariant: VariantInfo get() = optionDecl.variants[0]
    val noneVariant: VariantInfo get() = optionDecl.variants[1]

    /** 哪些类型名是内建的（用户不能重新声明）。 */
    val builtinTypeNames: Set<String> = setOf(
        "Int", "Float64", "Bool", "Char", "String", "Unit", "List", "Option",
    )

    /** 方法名 -> 拥有它的接收者集合（用于接收者类型未知时的反推）。 */
    private val ownersByName: Map<String, Set<String>> = methods.keys
        .groupBy({ it.substringAfter('.') }, { it.substringBefore('.') })
        .mapValues { (_, receivers) -> receivers.toSet() }

    /** 哪些内建接收者拥有这个方法名。 */
    fun ownersOf(name: String): List<String> = ownersByName[name]?.toList() ?: emptyList()

    fun lookupMethod(receiver: String, name: String): TypeScheme? =
        methods["$receiver.$name"]

    /** 某个内建函数/方法的形参名；没有登记则返回 null（不支持命名实参）。 */
    fun lookupParams(key: String): List<String>? = params[key]
}

/** `Option` 类型在全程序里的名义键。 */
const val OPTION_KEY: String = "Option"

/**
 * 构造前奏；[ty] 的号源会被一起推进（前奏自己占掉一批已泛化的变量 id）。
 */
fun buildPrelude(ty: Ty): Prelude {
    val builder = PreludeBuilder(ty)
    val optionDecl = builder.buildOption()
    builder.buildFunctions()
    builder.buildMethods()
    return builder.finish(optionDecl)
}

/** 前奏构建器：按「Option → 函数 → 方法」的顺序装表，并推进类型变量号。 */
private class PreludeBuilder(private val ty: Ty) {

    private val fns = LinkedHashMap<String, TypeScheme>()
    private val params = LinkedHashMap<String, List<String>>()
    private val mods = LinkedHashMap<String, MutableSet<String>>()
    private val ms = LinkedHashMap<String, TypeScheme>()

    // `Option` 是内建和类型；`==` / `show` 走结构语义；`isSome` / `map` 等便利方法挂在前奏表。
    private val optionParam = freshVar()
    private val mapped = freshVar()
    private val optionSelf = TypeAdt(OPTION_KEY, "Option", listOf(optionParam))

    private fun freshVar(): TypeVar = ty.fresh()

    private fun polyOf(arity: Int, build: (List<TypeVar>) -> Type): TypeScheme = poly(ty, arity, build)

    private fun export(module: String, name: String, scheme: TypeScheme, names: List<String> = emptyList()) {
        fns[name] = scheme
        if (names.isNotEmpty()) params[name] = names
        mods.getOrPut(module) { LinkedHashSet() }.add(name)
    }

    private fun method(receiver: String, name: String, scheme: TypeScheme, names: List<String> = emptyList()) {
        ms["$receiver.$name"] = scheme
        if (names.isNotEmpty()) params["$receiver.$name"] = names
    }

    fun buildOption(): TypeDecl = TypeDecl(
        key = OPTION_KEY,
        name = "Option",
        builtin = true,
        params = listOf(optionParam),
        kind = TypeKind.SUM,
        variants = listOf(
            VariantInfo("Some", 0, listOf(FieldInfo("value", optionParam))),
            VariantInfo("None", 1, emptyList()),
        ),
    )

    fun buildFunctions() {
        // `println` / `print` 的 `show` 约束在 Checker 里特判，这里的签名只是占位。
        export("lumi.io", "println", polyOf(1) { a -> TypeFun(listOf(a[0]), TypeUnit) }, listOf("value"))
        export("lumi.io", "print", polyOf(1) { a -> TypeFun(listOf(a[0]), TypeUnit) }, listOf("value"))
        export("lumi.io", "readLine", polyOf(0) { TypeFun(emptyList(), TypeString) })

        export("lumi.core", "listOf", polyOf(1) { a -> TypeFun(emptyList(), TypeList(a[0])) }) // 变长，特判
        export("lumi.core", "assert", monoType(TypeFun(listOf(TypeBool), TypeUnit)), listOf("condition"))
        export("lumi.core", "panic", polyOf(1) { a -> TypeFun(listOf(TypeString), a[0]) }, listOf("message"))
        export("lumi.core", "show", polyOf(1) { a -> TypeFun(listOf(a[0]), TypeString) }, listOf("value")) // 特判
    }

    fun buildMethods() {
        val list = "List"
        method(list, "len", polyOf(1) { a -> TypeFun(listOf(TypeList(a[0])), TypeInt) })
        method(list, "get", polyOf(1) { a -> TypeFun(listOf(TypeList(a[0]), TypeInt), a[0]) }, listOf("index"))
        method(
            list, "set",
            polyOf(1) { a -> TypeFun(listOf(TypeList(a[0]), TypeInt, a[0]), TypeList(a[0])) },
            listOf("index", "value"),
        )
        method(
            list, "first",
            polyOf(1) { a -> TypeFun(listOf(TypeList(a[0])), TypeAdt(OPTION_KEY, "Option", listOf(a[0]))) },
        )
        method(
            list, "concat",
            polyOf(1) { a -> TypeFun(listOf(TypeList(a[0]), TypeList(a[0])), TypeList(a[0])) },
            listOf("other"),
        )
        method(list, "isEmpty", polyOf(1) { a -> TypeFun(listOf(TypeList(a[0])), TypeBool) })
        method(list, "reverse", polyOf(1) { a -> TypeFun(listOf(TypeList(a[0])), TypeList(a[0])) })
        method(
            list, "map",
            polyOf(2) { a -> TypeFun(listOf(TypeList(a[0]), TypeFun(listOf(a[0]), a[1])), TypeList(a[1])) },
            listOf("f"),
        )
        method(
            list, "filter",
            polyOf(1) { a -> TypeFun(listOf(TypeList(a[0]), TypeFun(listOf(a[0]), TypeBool)), TypeList(a[0])) },
            listOf("predicate"),
        )
        method(
            list, "fold",
            polyOf(2) { a -> TypeFun(listOf(TypeList(a[1]), a[0], TypeFun(listOf(a[0], a[1]), a[0])), a[0]) },
            listOf("init", "f"),
        )
        for (name in listOf("any", "all")) {
            method(list, name, polyOf(1) { a ->
                TypeFun(listOf(TypeList(a[0]), TypeFun(listOf(a[0]), TypeBool)), TypeBool)
            }, listOf("predicate"))
        }

        // 标量 / 字符串：只留读写与类型桥，不挂宿主工具库式方法。
        method("String", "len", monoType(TypeFun(listOf(TypeString), TypeInt)))
        method("String", "charAt", monoType(TypeFun(listOf(TypeString, TypeInt), TypeChar)), listOf("index"))

        method("Int", "toFloat", monoType(TypeFun(listOf(TypeInt), TypeFloat)))
        method("Int", "abs", monoType(TypeFun(listOf(TypeInt), TypeInt)))
        method("Int", "toChar", monoType(TypeFun(listOf(TypeInt), TypeChar)))

        method("Float64", "toInt", monoType(TypeFun(listOf(TypeFloat), TypeInt)))
        method("Float64", "abs", monoType(TypeFun(listOf(TypeFloat), TypeFloat)))

        method("Char", "toInt", monoType(TypeFun(listOf(TypeChar), TypeInt)))

        // Option：缺省用 `alt` / `match`；只留谓词与 map 作小便利。
        method("Option", "show", TypeScheme(listOf(optionParam), TypeFun(listOf(optionSelf), TypeString)))
        val optionPred = TypeScheme(listOf(optionParam), TypeFun(listOf(optionSelf), TypeBool))
        for (name in listOf("isSome", "isNone")) method("Option", name, optionPred)
        method(
            "Option", "map",
            TypeScheme(
                listOf(optionParam, mapped),
                TypeFun(
                    listOf(optionSelf, TypeFun(listOf(optionParam), mapped)),
                    TypeAdt(OPTION_KEY, "Option", listOf(mapped)),
                ),
            ),
            listOf("f"),
        )
    }

    fun finish(optionDecl: TypeDecl): Prelude {
        // 前奏聚合模块：`lumi.*` 等于「全部内建」。
        mods["lumi"] = LinkedHashSet(mods.values.flatten())
        return Prelude(mods, fns, ms, params, optionDecl)
    }
}

/**
 * 运行时会按名字查找的内建集合：前奏函数（`listOf`→`List.of`）+ 方法 +
 * 仅由降级注入的原语（`List.range`、`String.concat`）。
 */
fun preludeRuntimeNames(prelude: Prelude): Set<String> = buildSet {
    for (name in prelude.functions.keys) add(if (name == "listOf") "List.of" else name)
    addAll(prelude.methods.keys)
    addAll(listOf("List.range", "String.concat"))
}
