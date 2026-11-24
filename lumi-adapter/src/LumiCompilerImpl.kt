package org.tetraploid.lumimultiplatform.lumi

import lumi.ast.AstModule
import lumi.ast.printAstModule
import lumi.core.printCore
import lumi.diag.Diags
import lumi.diag.Severity
import lumi.diag.SourceFile
import lumi.eval.runProgram
import lumi.parse.parseModule
import lumi.platform.Console
import lumi.sema.checkProgram
import lumi.vm.compile
import lumi.vm.disassemble

/**
 * 用 Lumi 编译器实现 [LumiCompiler]。
 *
 * 这里只做「串管线 + 翻译类型」：
 * 词法/语法 -> 语义 -> Core IR -> 字节码/解释执行，
 * 每一步的产物都换成前端自己的数据模型。
 *
 * 单文件方法全部委托给多文件版：一个项目可能有好几个文件，
 * 而 `import 模块.*` 只有在同一趟检查里才解析得开。
 *
 * 编译器本身没有状态，因此这个类也无状态，可以安全地重复调用。
 */
object LumiCompilerImpl : LumiCompiler {

    override fun check(source: LumiSource): LumiCheckResult = checkAll(listOf(source))

    override fun compile(source: LumiSource): LumiCompileResult = compileAll(listOf(source))

    override fun run(source: LumiSource): LumiRunResult = runAll(listOf(source))

    override fun checkAll(sources: List<LumiSource>): LumiCheckResult {
        val parsed = parseAll(sources)
        val tree = parsed.asts
            .map { printAstModule(it) }
            .joinToString("\n")
            .ifEmpty { "（语法错误，无法生成语法树）" }
        return LumiCheckResult(tree, parsed.diags.toIssues())
    }

    override fun compileAll(sources: List<LumiSource>): LumiCompileResult {
        val parsed = parseAll(sources)
        if (parsed.diags.hasErrors) {
            return LumiCompileResult("（语法错误，无法生成字节码）", parsed.diags.toIssues())
        }
        val (core, afterSema) = checkProgram(parsed.asts, parsed.diags)
        if (core == null || afterSema.hasErrors) {
            return LumiCompileResult("（语义错误，无法生成字节码）", afterSema.toIssues())
        }
        // compile 直接返回 VmModule，没有「失败」这一态：语义检查已保证输入合法。
        val text = runCatching { disassemble(compile(core)) }
            .getOrElse { error -> "（字节码生成失败：${error.message}）" }
        return LumiCompileResult(text, afterSema.toIssues())
    }

    override fun runAll(sources: List<LumiSource>): LumiRunResult {
        val parsed = parseAll(sources)
        if (parsed.diags.hasErrors) {
            return LumiRunResult(emptyList(), 1, parsed.diags.toIssues())
        }
        val (core, afterSema) = checkProgram(parsed.asts, parsed.diags)
        if (core == null || afterSema.hasErrors) {
            return LumiRunResult(emptyList(), 1, afterSema.toIssues())
        }

        val lines = mutableListOf<String>()
        val exitCode = runCatching { runProgram(core, memoryConsole(lines)) }
            .getOrElse { error ->
                lines += "运行失败：${error.message ?: error::class.simpleName}"
                1
            }
        return LumiRunResult(lines, exitCode, afterSema.toIssues())
    }

    /** 一次解析的产物：成功解析出的模块，以及累积的诊断。 */
    private class Parsed(val asts: List<AstModule>, val diags: Diags)

    private fun parseAll(sources: List<LumiSource>): Parsed {
        var diags = Diags()
        val asts = ArrayList<AstModule>(sources.size)
        for (source in sources) {
            val (ast, afterParse) = parseModule(SourceFile(source.name, source.text), diags)
            diags = afterParse
            if (ast != null) asts += ast
        }
        return Parsed(asts, diags)
    }

    /**
     * 收集程序输出的内存控制台。
     *
     * 编译器只认 [Console] 记录，因此这里注入一个实现：输出收进 [lines]，
     * 诊断与运行时错误也走同一份列表（用户既想看输出，也想看报错）。
     */
    private fun memoryConsole(lines: MutableList<String>): Console = Console(
        writeLine = { lines += it },
        // `print` 不换行，接到上一行；没有上一行时新起一行。
        write = { text ->
            if (lines.isEmpty()) lines += text else lines[lines.lastIndex] += text
        },
        errorLine = { lines += it },
        readLine = { null },
    )
}

/**
 * 把编译器的诊断翻成前端的 [LumiIssue]。
 *
 * 行列加一：编译器内部从 0 开始，面向用户的读数从 1 开始。
 * 没有 span 的诊断（例如整体性错误）落在第 1 行第 1 列。
 * 文件名一并带上：多文件项目里「第 3 行出错」不够，得知道是哪个文件。
 */
private fun Diags.toIssues(): List<LumiIssue> = ordered.map { diagnostic ->
    val span = diagnostic.span
    LumiIssue(
        severity = when (diagnostic.severity) {
            Severity.ERROR -> LumiSeverity.Error
            Severity.WARNING -> LumiSeverity.Warning
            Severity.NOTE -> LumiSeverity.Info
        },
        message = diagnostic.message,
        line = span?.let { it.line + 1 } ?: 1,
        column = span?.let { it.column + 1 } ?: 1,
        file = span?.source?.name,
    )
}
