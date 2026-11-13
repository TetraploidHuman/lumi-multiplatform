package lumi.core

/**
 * 运行时按名字实现的内建。
 *
 * 名字只列在这里。解释器对这个枚举做穷尽分支，漏实现是编译错误。
 * 前奏推导出的运行时名必须与 [BUILTIN_IDS] 相同，由 `lumi doctor` 核对。
 */
enum class Builtin(val id: String) {
    Println("println"),
    Print("print"),
    Show("show"),
    ReadLine("readLine"),
    Assert("assert"),
    Panic("panic"),
    ListOf("List.of"),
    ListRange("List.range"),
    ListLen("List.len"),
    ListIsEmpty("List.isEmpty"),
    ListGet("List.get"),
    ListSet("List.set"),
    ListFirst("List.first"),
    ListConcat("List.concat"),
    ListReverse("List.reverse"),
    ListMap("List.map"),
    ListFilter("List.filter"),
    ListFold("List.fold"),
    ListAny("List.any"),
    ListAll("List.all"),
    StringConcat("String.concat"),
    StringLen("String.len"),
    StringCharAt("String.charAt"),
    IntToFloat("Int.toFloat"),
    IntAbs("Int.abs"),
    IntToChar("Int.toChar"),
    FloatToInt("Float64.toInt"),
    FloatAbs("Float64.abs"),
    CharToInt("Char.toInt"),
    OptionShow("Option.show"),
    OptionIsSome("Option.isSome"),
    OptionIsNone("Option.isNone"),
    OptionMap("Option.map"),
    ;
}

/** 延迟初始化，避免枚举还在构造时去读 [Builtin.entries]。 */
private val BUILTIN_BY_ID: Map<String, Builtin> by lazy { Builtin.entries.associateBy { it.id } }

/** 延迟初始化，避免枚举还在构造时去读 [Builtin.entries]。 */
val BUILTIN_IDS: Set<String> by lazy { Builtin.entries.map { it.id }.toSet() }

fun builtinFromId(id: String): Builtin? = BUILTIN_BY_ID[id]
