package org.tetraploid.lumimultiplatform.lumi

/**
 * 前端与 Lumi 编译器之间的唯一接口。
 *
 * 前端**不** import `lumi.*` 里的任何东西：编译器的 AST、Core IR、字节码
 * 都有自己的类型体系，直接暴露会把编辑器的数据结构绑死在当前实现上。
 * 这里把它们收成三个纯数据结果，编译器的内部演进因此不会波及 UI。
 *
 * 三个方法对应编辑器的三个面板：
 * - [check]：语法树 + 诊断（源码面板与问题列表）
 * - [compile]：字节码（字节码面板）
 * - [run]：执行输出（运行按钮）
 *
 * 多文件版本（[checkAll] / [compileAll] / [runAll]）与单文件版共用同一条管线；
 * 单文件版就是「只有一个模块」的特例。项目可以有多个文件，
 * 而 Lumi 的 `import 模块.*` 只有把它们一起交给编译器才成立。
 */
interface LumiCompiler {

    /**
     * 只做词法/语法/语义检查，返回语法树文本与诊断。
     *
     * 即使有错误也会返回结果：编辑器需要在输入过程中持续显示问题，
     * 而不是等代码完全正确才给反馈。
     */
    fun check(source: LumiSource): LumiCheckResult

    /** 编译到字节码，返回反汇编文本与诊断。 */
    fun compile(source: LumiSource): LumiCompileResult

    /**
     * 执行程序，返回标准输出与退出码。
     *
     * 执行前会先跑一遍 [check]：有错误就不执行，直接把诊断作为失败原因。
     */
    fun run(source: LumiSource): LumiRunResult

    /** 多文件检查：每个文件的语法树按文件名分节。 */
    fun checkAll(sources: List<LumiSource>): LumiCheckResult

    /** 多文件编译；跨模块的 `import` 在这一层才解析得开。 */
    fun compileAll(sources: List<LumiSource>): LumiCompileResult

    /** 多文件执行。入口是其中某个文件的 `main`，全程序只能有一个。 */
    fun runAll(sources: List<LumiSource>): LumiRunResult
}

/** 一份待编译的源码。 */
data class LumiSource(
    val name: String,
    val text: String,
)

/**
 * 一条诊断。
 *
 * 行列都从 1 开始（编译器的 [lumi.diag.SourceFile] 从 0 开始，适配层换算），
 * 这样 UI 可以直接显示给用户，不需要每处再 +1。
 *
 * [file] 是多文件检查时出错的文件名；单文件时为 null（编辑器已经知道是哪个文件）。
 */
data class LumiIssue(
    val severity: LumiSeverity,
    val message: String,
    val line: Int,
    val column: Int,
    val file: String? = null,
) {
    /** 状态栏与问题列表里的展示形式。多文件时带上文件名，否则用户不知道去哪找。 */
    val label: String
        get() = (if (file == null) "" else "$file  ") + "$line:$column  $message"
}

enum class LumiSeverity { Error, Warning, Info }

/**
 * 检查结果。
 *
 * [syntaxTree] 是语法树的缩进文本——编辑器不需要可交互的树，
 * 只把它当作「这一份源码被理解成了什么」的只读视图。
 */
data class LumiCheckResult(
    val syntaxTree: String,
    val issues: List<LumiIssue>,
) {
    val hasErrors: Boolean get() = issues.any { it.severity == LumiSeverity.Error }
}

/** 编译结果；[bytecode] 是反汇编后的指令文本。 */
data class LumiCompileResult(
    val bytecode: String,
    val issues: List<LumiIssue>,
) {
    val hasErrors: Boolean get() = issues.any { it.severity == LumiSeverity.Error }
}

/**
 * 运行结果。
 *
 * [output] 收集程序自己打印的内容，[issues] 是编译期诊断，
 * 两者分开保存：运行失败时用户既想看到报错，也想看到失败前已经打印的内容。
 */
data class LumiRunResult(
    val output: List<String>,
    val exitCode: Int,
    val issues: List<LumiIssue>,
) {
    val hasErrors: Boolean get() = exitCode != 0 || issues.any { it.severity == LumiSeverity.Error }
}
