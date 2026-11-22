package lumi.testing

import lumi.driver.DEFAULT_BACKEND
import lumi.driver.Driver
import lumi.driver.KNOWN_BACKENDS
import lumi.driver.VERSION
import lumi.driver.runCli
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 命令行驱动。
 *
 * 驱动层只负责「读参数 → 串流水线 → 把结果写给控制台」，因此这里全部通过
 * 内存 [Console] / [FileSystem] 驱动，不碰真实终端与磁盘。
 */
class CliTest {

    private val hello = """
        module Hello

        val main = {
            println("hi")
        }
    """.trimIndent()

    /** 跑一次 CLI，返回（退出码，标准输出，标准错误）。 */
    private fun cli(
        args: List<String>,
        files: Map<String, String> = mapOf("hello.lm" to hello),
        input: List<String> = emptyList(),
    ): Triple<Int, List<String>, List<String>> {
        val console = MemoryConsole(input)
        val fs = MemoryFileSystem(files)
        val exit = runCli(args, Driver(console.console, fs.fs))
        return Triple(exit, console.out.toList(), console.err.toList())
    }

    @Test
    fun 没有参数时打印用法并以2退出() {
        val (exit, out, _) = cli(emptyList())
        assertEquals(2, exit)
        assertTrue(out.any { it.contains("命令") }, out.toString())
    }

    @Test
    fun 未知命令以2退出并提示未知() {
        val (exit, out, err) = cli(listOf("frobnicate"))
        assertEquals(2, exit)
        assertTrue(err.any { it.contains("未知命令") }, err.toString())
        assertTrue(out.isNotEmpty())
    }

    @Test
    fun version与help都以0退出() {
        assertEquals(0, cli(listOf("version")).first)
        val (exit, out, _) = cli(listOf("--help"))
        assertEquals(0, exit)
        assertTrue(out.any { it.contains("用法") }, out.toString())
        assertEquals(VERSION, cli(listOf("version")).second.first())
    }

    @Test
    fun doctor核对内建表并返回ok() {
        val (exit, out, err) = cli(listOf("doctor"))
        assertEquals(0, exit, err.toString())
        assertEquals(listOf("ok"), out)
    }

    @Test
    fun check通过时报告模块名与定义数() {
        val (exit, out, err) = cli(listOf("check", "hello.lm"))
        assertEquals(0, exit, err.toString())
        assertTrue(out.single().contains("检查通过") && out.single().contains("Hello"), out.toString())
    }

    @Test
    fun check失败时把诊断写到标准错误() {
        val (exit, out, err) = cli(
            listOf("check", "bad.lm"),
            files = mapOf("bad.lm" to "module Bad\n\nval main = {\n    println(nope)\n}\n"),
        )
        assertEquals(1, exit)
        assertTrue(out.isEmpty(), "失败时不应有标准输出：$out")
        assertTrue(err.any { it.contains("未定义的名字") }, err.toString())
    }

    @Test
    fun parse打印语法树且不执行() {
        val (exit, out, err) = cli(listOf("parse", "hello.lm"))
        assertEquals(0, exit, err.toString())
        assertTrue(out.first().startsWith(";; hello.lm"), out.toString())
        assertTrue(out.any { it.contains("module") || it.contains("Hello") }, out.toString())
        // `parse` 只到语法层，绝不产生程序输出。
        assertTrue(out.none { it == "hi" }, out.toString())
    }

    @Test
    fun run默认用树遍历后端打印程序输出() {
        val (exit, out, err) = cli(listOf("run", "hello.lm"))
        assertEquals(0, exit, err.toString())
        assertEquals(listOf("hi"), out)
        assertEquals(DEFAULT_BACKEND, "tree-walk")
    }

    @Test
    fun run的两个后端输出相同() {
        for (backend in KNOWN_BACKENDS) {
            val (exit, out, err) = cli(listOf("run", "--backend=$backend", "hello.lm"))
            assertEquals(0, exit, "$backend 应当运行成功：$err")
            assertEquals(listOf("hi"), out, "$backend 的输出")
        }
    }

    @Test
    fun 未知后端以2退出并列出可用后端() {
        val (exit, _, err) = cli(listOf("run", "--backend=nope", "hello.lm"))
        assertEquals(2, exit)
        assertTrue(err.any { it.contains("未知后端") && it.contains("tree-walk") }, err.toString())
    }

    @Test
    fun 没有入口时run报出明确的错误() {
        val (exit, _, err) = cli(
            listOf("run", "lib.lm"),
            files = mapOf("lib.lm" to "module Lib\n\nval answer = {\n    42\n}\n"),
        )
        assertEquals(1, exit)
        assertTrue(err.any { it.contains("没有找到入口") }, err.toString())
    }

    @Test
    fun 找不到源文件时报错而不是静默成功() {
        val (exit, _, err) = cli(listOf("check", "missing.lm"))
        assertEquals(1, exit)
        assertTrue(err.any { it.contains("找不到可编译") }, err.toString())
    }

    @Test
    fun 可以传入目录并按文件展开() {
        val (exit, out, err) = cli(
            listOf("check", "src"),
            files = mapOf(
                "src/hello.lm" to hello,
                "src/notes.txt" to "not source",
            ),
        )
        assertEquals(0, exit, err.toString())
        assertTrue(out.single().contains("Hello"), out.toString())
    }

    @Test
    fun bytecode输出反汇编而不是执行结果() {
        val (exit, out, err) = cli(listOf("bytecode", "hello.lm"))
        assertEquals(0, exit, err.toString())
        val text = out.joinToString("\n")
        assertTrue(text.contains(";; constants"), text)
        assertTrue(text.contains("proto"), text)
        assertTrue(out.none { it == "hi" }, "不该执行程序：$out")
    }

    @Test
    fun core输出类型化中间表示() {
        val (exit, out, err) = cli(listOf("core", "hello.lm"))
        assertEquals(0, exit, err.toString())
        assertTrue(out.any { it.contains("global") || it.contains("#") }, out.toString())
    }

    @Test
    fun 程序里的readLine能从注入的输入读取() {
        val (exit, out, err) = cli(
            listOf("run", "echo.lm"),
            files = mapOf(
                "echo.lm" to "module Echo\n\nval main = {\n    println(readLine())\n}\n",
            ),
            input = listOf("typed"),
        )
        assertEquals(0, exit, err.toString())
        assertEquals(listOf("typed"), out)
    }

    @Test
    fun 运行时错误以1退出并写标准错误() {
        val (exit, out, err) = cli(
            listOf("run", "boom.lm"),
            files = mapOf(
                "boom.lm" to "module Boom\n\nval main = {\n    println(\"before\")\n    panic(\"bang\")\n}\n",
            ),
        )
        assertEquals(1, exit)
        assertEquals(listOf("before"), out)
        assertTrue(err.any { it.contains("运行时错误") && it.contains("bang") }, err.toString())
    }

    @Test
    fun 缺少参数时给出该命令的用法() {
        val (exit, _, err) = cli(listOf("check"))
        assertEquals(2, exit)
        assertTrue(err.any { it.contains("用法：lumi check") }, err.toString())
    }
}
