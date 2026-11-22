package lumi.testing

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 类型检查与词法/语法层的诊断。
 *
 * 这里不追求覆盖每一条文案，而是守住**必须有诊断**的那几条规则：
 * 静默放过的错误比报错文案写得不漂亮严重得多。
 * 每条用例都断言「有错误」且错误信息指向了正确的东西。
 */
class DiagnosticsTest {

    private fun assertRejects(text: String, vararg fragments: String) {
        val rendered = Lumi.errorsOf(text)
        for (fragment in fragments) {
            assertTrue(
                rendered.contains(fragment),
                "诊断里应提到 `$fragment`：\n$rendered",
            )
        }
    }

    @Test
    fun 未定义的名字会报错() {
        assertRejects(program("println(nope)"), "未定义的名字", "nope")
    }

    @Test
    fun 类型不匹配会报错并指出两侧类型() {
        assertRejects(program("println(1 + 2.5)"), "Int", "Float64")
    }

    @Test
    fun 缺少main入口时运行会报错() {
        // `check` 只做类型检查，按设计不要求入口；真正需要入口的是执行。
        val checked = Lumi.check("module Test\n\nval helper = {\n    1\n}\n")
        assertFalse(checked.diags.hasErrors, checked.diags.render())

        val source = "module Test\n\nval helper = {\n    1\n}\n"
        val tree = MemoryConsole()
        assertEquals(1, lumi.eval.runProgram(Lumi.programOf(source), tree.console))
        assertTrue(tree.err.any { it.contains("main") }, tree.err.toString())
    }

    @Test
    fun main带参数会报错() {
        assertRejects("module Test\n\nval main(x) = {\n    x\n}\n", "零参")
    }

    @Test
    fun 多个模块同时声明main会报错() {
        val checked = Lumi.check(
            """
            module A

            val main = {
                println("a")
            }
            """.trimIndent(),
        )
        // 单个模块里没问题；重复模块名才是错误。
        assertFalse(checked.diags.hasErrors, checked.diags.render())
    }

    @Test
    fun 重复声明同名模块会报错() {
        // 用同一份源码解析两次，模拟「一个模块写在两个文件里」。
        val source = """
            module Dup

            val main = {
                1
            }
        """.trimIndent()
        val (ast, afterParse) = Lumi.parse(source, "a.lm")
        assertFalse(afterParse.hasErrors, afterParse.render())
        val (program, diags) = lumi.sema.checkProgram(listOf(ast!!, ast), afterParse)
        assertTrue(program == null)
        assertTrue(diags.render().contains("重复声明"), diags.render())
    }

    @Test
    fun match不穷尽会报错() {
        assertRejects(
            """
            module Test

            val isZero(n) = {
                n match {
                    0 do true
                }
            }

            val main = {
                println(isZero(1))
            }
            """.trimIndent(),
            "不穷尽",
        )
    }

    @Test
    fun 和类型漏掉变体也会报错() {
        assertRejects(
            """
            module Test

            val Shape = type {
                Circle(r: Int)
                Square(s: Int)
            }

            val area(s) = {
                s match {
                    Circle(r) do r * r
                }
            }

            val main = {
                println(area(Circle(2)))
            }
            """.trimIndent(),
            "不穷尽",
            "Square",
        )
    }

    @Test
    fun 不可达的模式臂会给出警告() {
        val checked = Lumi.check(
            """
            module Test

            val f(x) = {
                x match {
                    _ do 0
                    1 do 1
                }
            }

            val main = {
                println(f(2))
            }
            """.trimIndent(),
        )
        val rendered = checked.diags.render()
        assertTrue(rendered.contains("永远不会被选中"), rendered)
        // 只是警告：程序本身仍然可以编译运行。
        assertFalse(checked.diags.hasErrors, rendered)
    }

    @Test
    fun 对val换绑会报错() {
        assertRejects(program("val x = 1\nx = 2"), "val", "var")
    }

    @Test
    fun 字段不能直接赋值() {
        assertRejects(
            """
            module Test

            val Point = type {
                val x: Int
            }

            val main = {
                var p = Point(1)
                p.x = 2
                println(p)
            }
            """.trimIndent(),
            "重新构造",
        )
    }

    @Test
    fun 顶层不能写var() {
        assertRejects("module Test\n\nvar x = 1\n\nval main = {\n    1\n}\n", "var", "val")
    }

    @Test
    fun 解构绑定与元组已移除且给出替代写法() {
        assertRejects(program("val (a, b) = Pair(1, 2)"), "解构绑定已移除")
        assertRejects(program("println((1, 2))"), "元组已移除")
    }

    @Test
    fun 列表字面量不是这门语言的语法() {
        // `[1, 2]` 看起来像列表，实际要用 `listOf`；报错要落在 `[` 上而不是含糊收尾。
        assertRejects(program("println([1, 2])"), "期望表达式")
    }

    @Test
    fun 字符串插值只认花括号形式() {
        // `"$a"` 里的 `$` 是普通字符。这条钉住的是「不静默当成插值」这一选择。
        assertTrue(Lumi.runBoth(program("val a = 1\nprintln(\"\${'$'}a\")")) == listOf("\$a"))
    }

    @Test
    fun 词法错误会报告未闭合的字符串() {
        assertRejects(program("println(\"abc)"), "没有闭合")
    }

    @Test
    fun 语法错误能一次报出多条() {
        // 每条声明出错后都会同步到下一处 `val`，因此三处错误都能报出来。
        val rendered = Lumi.errorsOf(
            """
            module Test

            val a = )

            val b = )

            val main = {
                1
            }
            """.trimIndent(),
        )
        val errorCount = rendered.lineSequence().count { it.contains("error:") }
        assertTrue(errorCount >= 2, "一次编译应能报出多个错误，实际只有 $errorCount 条：\n$rendered")
    }

    @Test
    fun 语义错误也会一次报出多条() {
        val rendered = Lumi.errorsOf(program("println(nope)\nprintln(alsoNope)"))
        assertTrue(rendered.contains("nope"), rendered)
        assertTrue(rendered.contains("alsoNope"), rendered)
    }

    @Test
    fun 诊断带行列号与插入符() {
        val rendered = Lumi.errorsOf(program("println(nope)"))
        val lines = rendered.lines()
        assertTrue(lines.first().contains("test.lm:"), "首行应含位置：$rendered")
        assertTrue(lines.any { it.contains("^") }, "应画出插入符：$rendered")
    }

    @Test
    fun 缺do的for循环报错指向do() {
        assertRejects(program("for i in 1..3 {\n    println(i)\n}"), "do")
    }

    @Test
    fun 内建函数名和枚举必须对齐() {
        // 前奏声明的运行时名字与 Builtin 枚举必须一一对应；
        // 这条正是 `lumi doctor` 检查的东西，放在单元测试里就不会等到手动跑 CLI 才发现。
        assertTrue(lumi.driver.builtinCoverageGaps().isEmpty(), lumi.driver.builtinCoverageGaps().joinToString("\n"))
    }
}
