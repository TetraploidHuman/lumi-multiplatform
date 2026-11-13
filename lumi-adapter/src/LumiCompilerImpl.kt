package org.tetraploid.lumimultiplatform.lumi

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
 * 编译器本身没有状态，因此这个类也无状态，可以安全地重复调用。
 */
object LumiCompilerImpl : LumiCompiler {

    override fun check(source: LumiSource): LumiCheckResult {
        val file = SourceFile(source.name, source.text)
        val (ast, afterParse) = parseModule(file, Diags())

        // 语法树文本：解析失败时给出说明而不是空字符串，
        // 用户至少知道「没解析出来」而不是「树是空的」。
        val tree = ast?.let(::printAstModule) ?: "（语法错误，无法生成语法树）"
        return LumiCheckResult(tree, afterParse.toIssues(file))
    }

    override fun compile(source: LumiSource): LumiCompileResult {
        val file = SourceFile(source.name, source.text)
        val (ast, afterParse) = parseModule(file, Diags())
        if (ast == null || afterParse.hasErrors) {
            return LumiCompileResult("（语法错误，无法生成字节码）", afterParse.toIssues(file))
        }

        val (core, afterSema) = checkProgram(listOf(ast), afterParse)
        if (core == null || afterSema.hasErrors) {
            return LumiCompileResult("（语义错误，无法生成字节码）", afterSema.toIssues(file))
        }

        // compile 直接返回 VmModule，没有「失败」这一态：语义检查已保证输入合法。
        val text = runCatching { disassemble(compile(core)) }
            .getOrElse { error -> "（字节码生成失败：${error.message}）" }
        return LumiCompileResult(text, afterSema.toIssues(file))
    }

    override fun run(source: LumiSource): LumiRunResult {
        val file = SourceFile(source.name, source.text)
        val (ast, afterParse) = parseModule(file, Diags())
        if (ast == null || afterParse.hasErrors) {
            return LumiRunResult(emptyList(), 1, afterParse.toIssues(file))
        }

        val (core, afterSema) = checkProgram(listOf(ast), afterParse)
        if (core == null || afterSema.hasErrors) {
            return LumiRunResult(emptyList(), 1, afterSema.toIssues(file))
        }

        // 收集程序输出：编译器只认 Console 记录，因此这里注入一个内存实现。
        val lines = mutableListOf<String>()
        val console = Console(
            writeLine = { lines += it },
            // `print` 不换行，接到上一行；没有上一行时新起一行。
            write = { text ->
                if (lines.isEmpty()) lines += text else lines[lines.lastIndex] += text
            },
            errorLine = { lines += it },
            readLine = { null },
        )

        val exitCode = runCatching { runProgram(core, console) }
            .getOrElse { error ->
                lines += "运行失败：${error.message ?: error::class.simpleName}"
                1
            }
        return LumiRunResult(lines, exitCode, afterSema.toIssues(file))
    }
}

/**
 * 把编译器的诊断翻成前端的 [LumiIssue]。
 *
 * 行列加一：编译器内部从 0 开始，面向用户的读数从 1 开始。
 * 没有 span 的诊断（例如整体性错误）落在第 1 行第 1 列。
 */
private fun Diags.toIssues(file: SourceFile): List<LumiIssue> = ordered.map { diagnostic ->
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
    )
}
