package org.tetraploid.lumimultiplatform.lumi

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 适配层的集成测试：确认编译器真的被接进来了。
 *
 * 这些测试不关心编译器内部实现，只验证「前端给一段源码、拿回可用的结果」
 * 这条路径成立——这正是适配层存在的意义。
 */
class LumiCompilerTest {

    private val hello = LumiSource(
        name = "hello.lm",
        text = """
            module Hello

            val main = {
                println("hello")
            }
        """.trimIndent(),
    )

    @Test
    fun `合法程序能生成语法树与字节码`() {
        val checked = LumiCompilerImpl.check(hello)
        assertFalse(checked.hasErrors, "示例程序不应有诊断：${checked.issues}")
        assertTrue(checked.syntaxTree.contains("Hello"), "语法树应提到模块名")

        val compiled = LumiCompilerImpl.compile(hello)
        assertFalse(compiled.hasErrors)
        assertTrue(compiled.bytecode.isNotBlank(), "字节码不应为空")
    }

    @Test
    fun `运行程序能拿到它打印的内容`() {
        val result = LumiCompilerImpl.run(hello)
        assertFalse(result.hasErrors)
        assertEquals(0, result.exitCode)
        assertTrue(result.output.contains("hello"), "输出应包含程序打印的行：${result.output}")
    }

    @Test
    fun `语法错误会变成诊断而不是异常`() {
        val broken = LumiSource("broken.lm", "module Broken\n\nval main = {\n")
        val checked = LumiCompilerImpl.check(broken)
        assertTrue(checked.hasErrors, "残缺的程序应当报错")
        // 行列从 1 开始，供 UI 直接使用。
        assertTrue(checked.issues.all { it.line >= 1 && it.column >= 1 })
    }

    @Test
    fun `有错误时不运行`() {
        val broken = LumiSource("broken.lm", "val main = {")
        val result = LumiCompilerImpl.run(broken)
        assertTrue(result.hasErrors)
        assertTrue(result.output.isEmpty(), "编译失败时不应该有程序输出")
    }

    @Test
    fun `多文件时跨模块导入能解析`() {
        val lib = LumiSource(
            "greeting.lm",
            """
            module Greeting

            val greet(name) = {
                "hi " + name
            }
            """.trimIndent(),
        )
        val entry = LumiSource(
            "main.lm",
            """
            module Main

            import Greeting.*

            val main = {
                println(greet("lumi"))
            }
            """.trimIndent(),
        )
        val result = LumiCompilerImpl.runAll(listOf(entry, lib))
        assertFalse(result.hasErrors, "多文件运行不该有诊断：${result.issues}")
        assertEquals(listOf("hi lumi"), result.output)
    }

    @Test
    fun `只给入口时跨模块导入会失败`() {
        // 这条守住「必须整体编译」：只交入口文件时语言找不到被导入的模块。
        val entry = LumiSource(
            "main.lm",
            """
            module Main

            import Greeting.*

            val main = {
                println(greet("lumi"))
            }
            """.trimIndent(),
        )
        val result = LumiCompilerImpl.run(entry)
        assertTrue(result.hasErrors)
        assertTrue(
            result.issues.any { it.message.contains("找不到模块") },
            "应当报找不到模块：${result.issues.map { it.message }}",
        )
    }

    @Test
    fun `诊断带上出错的文件名`() {
        // 多文件项目里「第 3 行出错」不够，得知道是哪个文件。
        // 用语法错误：它在解析阶段就一定带 span。
        val good = LumiSource("ok.lm", "module Ok\n\nval helper = {\n    1\n}\n")
        val bad = LumiSource("bad.lm", "module Bad\n\nval broken = )\n")
        val result = LumiCompilerImpl.checkAll(listOf(bad, good))
        val issue = result.issues.first { it.severity == LumiSeverity.Error }
        assertEquals("bad.lm", issue.file)
        assertTrue(issue.label.contains("bad.lm"), issue.label)
    }

    @Test
    fun `语法树为多文件按顺序分节`() {
        val a = LumiSource("a.lm", "module A\n\nval one = {\n    1\n}\n")
        val b = LumiSource("b.lm", "module B\n\nval two = {\n    2\n}\n")
        val result = LumiCompilerImpl.checkAll(listOf(a, b))
        assertFalse(result.hasErrors, result.issues.toString())
        val firstA = result.syntaxTree.indexOf("A")
        val firstB = result.syntaxTree.indexOf("B")
        assertTrue(firstA >= 0 && firstB > firstA, "语法树应按传入顺序分节：${result.syntaxTree}")
    }
}
