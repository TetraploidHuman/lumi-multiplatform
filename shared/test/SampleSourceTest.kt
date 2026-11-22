package org.tetraploid.lumimultiplatform.ui.metro

import org.tetraploid.lumimultiplatform.lumi.LumiCompilerImpl
import org.tetraploid.lumimultiplatform.lumi.LumiSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 编辑器里的内置示例必须真的能跑。
 *
 * 这些示例是用户点开「Hello Lumi」项目看到的第一段代码，也是他按下「运行」的第一份输入。
 * 一旦示例用了编译器不认的写法（`[1, 2]` 字面量、小写 `some`、`$name` 简写插值），
 * 用户看到的第一屏就是红色诊断——所以在这里逐份编译并执行。
 *
 * 走的是前端唯一允许的入口 [LumiCompilerImpl]，因此这条测试同时也守着
 * 「适配层确实把编译器接进去了」这件事。
 */
class SampleSourceTest {

    private val names = listOf(
        "main.lumi",
        "lexer.lumi",
        "parser.lumi",
        "vm.lumi",
        "bytecode.lumi",
        "stdlib.lumi",
        "unknown.lumi",
    )

    @Test
    fun 每个示例都能通过语法与类型检查() {
        for (name in names) {
            val result = LumiCompilerImpl.check(LumiSource(name, sampleSource(name)))
            assertFalse(
                result.hasErrors,
                "$name 应当能通过检查：${result.issues.joinToString { it.label }}",
            )
            assertTrue(result.syntaxTree.isNotBlank(), "$name 应当产出语法树")
        }
    }

    @Test
    fun 每个示例都能生成字节码() {
        for (name in names) {
            val result = LumiCompilerImpl.compile(LumiSource(name, sampleSource(name)))
            assertFalse(
                result.hasErrors,
                "$name 应当能编译：${result.issues.joinToString { it.label }}",
            )
            assertTrue(result.bytecode.contains("proto"), "$name 的字节码应该非空：${result.bytecode}")
        }
    }

    @Test
    fun 每个示例都能执行并产生预期输出() {
        val expected = mapOf(
            "main.lumi" to listOf("Hello, Lumi", "7", "2 加 4 等于 6", "42"),
            "lexer.lumi" to listOf("55", "6765"),
            "parser.lumi" to listOf("15", "37"),
            "vm.lumi" to listOf("1", "4", "9", "16", "25"),
            "bytecode.lumi" to listOf("值 42", "空"),
            "stdlib.lumi" to listOf("3.14159", "圆周率约等于 3.14159"),
        )
        for ((name, lines) in expected) {
            val result = LumiCompilerImpl.run(LumiSource(name, sampleSource(name)))
            assertEquals(0, result.exitCode, "$name 应当以 0 退出：${result.output}")
            assertEquals(lines, result.output, "$name 的输出")
        }
    }

    @Test
    fun 未知文件名回落到可运行的骨架() {
        val source = sampleSource("whatever.lumi")
        assertTrue(source.contains("module Sample"), source)
        val result = LumiCompilerImpl.run(LumiSource("whatever.lumi", source))
        assertEquals(0, result.exitCode, result.output.toString())
        assertEquals(listOf("Hello from whatever.lumi"), result.output)
    }
}
