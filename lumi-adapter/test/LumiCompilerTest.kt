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
}
