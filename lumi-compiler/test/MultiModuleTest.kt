package lumi.testing

import lumi.diag.Diags
import lumi.diag.SourceFile
import lumi.eval.runProgram
import lumi.parse.parseModule
import lumi.sema.checkProgram
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 多模块程序：`import 模块.*` 与入口的唯一性。
 *
 * 这是编译器里唯一「跨文件」的能力，也是最容易在改动里悄悄坏掉的部分：
 * 单个模块的用例都通过，但它一旦退化就没人发现。
 */
class MultiModuleTest {

    /** 把若干份源码一起编译；返回（程序，诊断）。 */
    private fun compileAll(vararg sources: Pair<String, String>): Pair<lumi.core.CoreProgram?, Diags> {
        var diags = Diags()
        val asts = ArrayList<lumi.ast.AstModule>()
        for ((name, text) in sources) {
            val (ast, afterParse) = parseModule(SourceFile(name, text), diags)
            diags = afterParse
            assertTrue(ast != null, "解析失败：${diags.render()}")
            asts += ast!!
        }
        return checkProgram(asts, diags)
    }

    @Test
    fun 可以导入别的模块的类型与函数() {
        val lib = "lib.lm" to """
            module Lib

            val Point = type {
                val x: Int
                val y: Int
            }

            val origin() = {
                Point(0, 0)
            }
        """.trimIndent()
        val app = "app.lm" to """
            module App

            import Lib.*

            val main = {
                println(origin())
                println(Point(1, 2))
            }
        """.trimIndent()

        val (program, diags) = compileAll(lib, app)
        assertTrue(!diags.hasErrors, diags.render())
        val console = MemoryConsole()
        assertEquals(0, runProgram(program!!, console.console))
        assertEquals(listOf("Point(0, 0)", "Point(1, 2)"), console.out)
    }

    @Test
    fun 可以导入别的模块的变体构造子() {
        val lib = "lib.lm" to """
            module Lib

            val Shape = type {
                Circle(r: Int)
                Dot
            }
        """.trimIndent()
        val app = "app.lm" to """
            module App

            import Lib.*

            val area(s) = {
                s match {
                    Circle(r) do r * r
                    Dot do 0
                }
            }

            val main = {
                println(area(Circle(3)))
                println(area(Dot))
            }
        """.trimIndent()

        val (program, diags) = compileAll(lib, app)
        assertTrue(!diags.hasErrors, diags.render())
        val console = MemoryConsole()
        assertEquals(0, runProgram(program!!, console.console))
        assertEquals(listOf("9", "0"), console.out)
    }

    @Test
    fun 可以导入扩展方法() {
        val lib = "lib.lm" to """
            module Lib

            val Point = type {
                val x: Int
            }

            val Point.twice = {
                Point(this.x * 2)
            }
        """.trimIndent()
        val app = "app.lm" to """
            module App

            import Lib.*

            val main = {
                println(Point(3).twice())
            }
        """.trimIndent()

        val (program, diags) = compileAll(lib, app)
        assertTrue(!diags.hasErrors, diags.render())
        val console = MemoryConsole()
        assertEquals(0, runProgram(program!!, console.console))
        assertEquals(listOf("Point(6)"), console.out)
    }

    @Test
    fun 导入不存在的模块会报错() {
        val app = "app.lm" to """
            module App

            import Missing.*

            val main = {
                1
            }
        """.trimIndent()
        val (program, diags) = compileAll(app)
        assertTrue(program == null)
        assertTrue(diags.render().contains("找不到模块"), diags.render())
    }

    @Test
    fun 名字冲突会报错而不是静默覆盖() {
        val lib = "lib.lm" to "module Lib\n\nval shared = {\n    1\n}\n"
        val app = "app.lm" to """
            module App

            import Lib.*

            val shared = {
                2
            }

            val main = {
                println(shared)
            }
        """.trimIndent()
        val (program, diags) = compileAll(lib, app)
        assertTrue(program == null)
        assertTrue(diags.render().contains("不能再经"), diags.render())
    }

    @Test
    fun 两个模块都有main会报错() {
        val a = "a.lm" to "module A\n\nval main = {\n    1\n}\n"
        val b = "b.lm" to "module B\n\nval main = {\n    2\n}\n"
        val (program, diags) = compileAll(a, b)
        assertTrue(program == null)
        assertTrue(diags.render().contains("多个 `main`"), diags.render())
    }

    @Test
    fun 前奏模块可以显式导入而不报错() {
        // `lumi.io` 本来是隐式打开的；显式写出来只是表达依赖，不该被当成重复导入。
        val app = "app.lm" to """
            module App

            import lumi.io.*

            val main = {
                println("ok")
            }
        """.trimIndent()
        val (program, diags) = compileAll(app)
        assertTrue(!diags.hasErrors, diags.render())
        val console = MemoryConsole()
        assertEquals(0, runProgram(program!!, console.console))
        assertEquals(listOf("ok"), console.out)
    }

    @Test
    fun 同名的两个模块算重复声明() {
        val text = "module Same\n\nval main = {\n    1\n}\n"
        val (program, diags) = compileAll("a.lm" to text, "b.lm" to text)
        assertTrue(program == null)
        assertTrue(diags.render().contains("重复声明"), diags.render())
    }
}
