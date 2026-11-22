package lumi.testing

import lumi.ast.AstModule
import lumi.core.CoreProgram
import lumi.core.printCore
import lumi.diag.Diags
import lumi.diag.SourceFile
import lumi.eval.runProgram
import lumi.parse.parseModule
import lumi.platform.Console
import lumi.platform.FileSystem
import lumi.sema.checkProgram
import lumi.vm.compile
import lumi.vm.disassemble
import lumi.vm.runVm
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 捕获全部输出的内存控制台。
 *
 * [out] 与 [err] 分开记：诊断和运行时错误必须走 `errorLine`，
 * 测试因此能分清「程序打印了什么」和「编译器抱怨了什么」。
 */
class MemoryConsole(private val input: List<String> = emptyList()) {
    /** 标准输出，按行。`print` 会接在最后一行后面，不会新起一行。 */
    val out: MutableList<String> = mutableListOf()

    /** 标准错误，按行。 */
    val err: MutableList<String> = mutableListOf()

    private var index = 0

    val console: Console = Console(
        writeLine = { out += it },
        write = { text ->
            // 与真实终端一致：没有上一行时 `print` 自己起一行。
            if (out.isEmpty()) out += text else out[out.lastIndex] += text
        },
        errorLine = { err += it },
        readLine = { input.getOrNull(index++) },
    )

    /** 标准输出拼回一段文本，行尾统一用 `\n`。 */
    fun text(): String = out.joinToString("\n")
}

/** 内存文件系统：把路径直接映射到源码，供 CLI 的 `loadSources` 使用。 */
class MemoryFileSystem(private val files: Map<String, String>) {
    val fs: FileSystem = FileSystem(
        readText = { path -> files[path] },
        collectSources = { path ->
            // 与真实实现的约定一致：一个路径要么是文件本身，要么是含 .lm 文件的目录。
            if (files.containsKey(path)) {
                listOf(path)
            } else {
                files.keys.filter { it.startsWith("$path/") && it.endsWith(".lm") }.sorted()
            }
        },
    )
}

/** 一次类型检查的产物。检查失败时 [program] 为 null；语法就失败时 [ast] 也为 null。 */
class Checked(val ast: AstModule?, val program: CoreProgram?, val diags: Diags)

/** 编译流水线的各阶段，测试只关心「哪一步失败、失败信息是什么」。 */
object Lumi {
    /** 只做词法与语法；语法树为 null 表示没能解析出完整模块。 */
    fun parse(text: String, name: String = "test.lm"): Pair<AstModule?, Diags> =
        parseModule(SourceFile(name, text), Diags())

    /** 词法 + 语法 + 类型检查。 */
    fun check(text: String, name: String = "test.lm"): Checked {
        val (ast, afterParse) = parse(text, name)
        if (ast == null) return Checked(null, null, afterParse)
        val (program, afterSema) = checkProgram(listOf(ast), afterParse)
        return Checked(ast, program, afterSema)
    }

    /** 类型检查必须通过，否则把诊断原文贴出来。 */
    fun programOf(text: String): CoreProgram {
        val checked = check(text)
        assertTrue(!checked.diags.hasErrors, "示例程序不该有错误：\n${checked.diags.render()}")
        return checked.program ?: error("没有错误却拿到了空程序：\n${checked.diags.render()}")
    }

    /** 树遍历解释器跑一遍，返回（标准输出，退出码）。 */
    fun runTreeWalk(text: String): Pair<List<String>, Int> {
        val console = MemoryConsole()
        val exit = runProgram(programOf(text), console.console)
        return console.out to exit
    }

    /** 字节码虚拟机跑一遍。 */
    fun runVm(text: String): Pair<List<String>, Int> {
        val console = MemoryConsole()
        val exit = runVm(programOf(text), console.console)
        return console.out to exit
    }

    /** 反汇编字节码。 */
    fun bytecode(text: String): String = disassemble(compile(programOf(text)))

    /** 打印 Core IR。 */
    fun core(text: String): String = printCore(programOf(text))

    /** 类型检查必须失败，返回渲染后的诊断文本。 */
    fun errorsOf(text: String): String {
        val checked = check(text)
        assertTrue(checked.diags.hasErrors, "这段源码本应报错：\n$text")
        return checked.diags.render()
    }

    /**
     * 两个后端必须**完全一致**：退出码、标准输出、标准错误。
     *
     * 这是编译器最容易悄悄退化的一处——VM 与解释器各自实现一遍语义，
     * 只测一边的话，另一边跑偏了没人知道。
     */
    fun runBoth(text: String): List<String> {
        val treeConsole = MemoryConsole()
        val treeExit = runProgram(programOf(text), treeConsole.console)
        val vmConsole = MemoryConsole()
        val vmExit = runVm(programOf(text), vmConsole.console)
        assertEquals(treeExit, vmExit, "两个后端的退出码必须一致")
        assertEquals(treeConsole.out, vmConsole.out, "两个后端的标准输出必须一致")
        assertEquals(treeConsole.err, vmConsole.err, "两个后端的标准错误必须一致")
        return treeConsole.out
    }
}

/** 包一层 `module X` + `main`，让测试片段只写自己关心的部分。 */
fun program(body: String, module: String = "Test"): String =
    """
    module $module

    val main = {
    ${body.trimIndent().prependIndent("    ")}
    }
    """.trimIndent()
