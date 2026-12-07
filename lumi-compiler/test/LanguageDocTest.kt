package lumi.testing

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * `lumi-compiler/LANGUAGE.md` 里的每个例子。
 *
 * 文档最容易腐烂的地方就是示例代码：语言一变，示例悄悄失效，读者照抄却跑不通。
 * 这里逐条编译并执行，把「文档说的」和「编译器做的」钉在一起。
 */
class LanguageDocTest {

    @Test
    fun 值语义_列表不会被修改() {
        assertEquals(
            listOf("[9, 2, 3]", "[1, 2, 3]"),
            Lumi.runBoth(
                """
                module T

                val main = {
                    val xs = listOf(1, 2, 3)
                    println(xs.set(0, 9))
                    println(xs)
                }
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun 结构相等() {
        assertEquals(
            listOf("true", "true", "true"),
            Lumi.runBoth(
                """
                module T

                val P = type { val x: Int }

                val main = {
                    println(P(1) == P(1))
                    println(listOf(1, 2) == listOf(1, 2))
                    println('a' == 'a')
                }
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun var只存在于块内() {
        assertEquals(
            listOf("6"),
            Lumi.runBoth(
                """
                module T

                val main = {
                    var total = 0
                    for i in 1..3 do total = total + i
                    println(total)
                }
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun if是表达式() {
        assertEquals(
            listOf("10", "10"),
            Lumi.runBoth(
                """
                module T

                val main = {
                    val x = if 1 < 2 do 10 else 20
                    println(x)
                    val y = if 1 < 2 do {
                        10
                    } else {
                        20
                    }
                    println(y)
                }
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun 积类型与命名实参() {
        assertEquals(
            listOf("0", "Point(1, 2)"),
            Lumi.runBoth(
                """
                module T

                val Point = type {
                    val x: Int
                    val y: Int
                }

                val main = {
                    val origin = Point(0, 0)
                    println(origin.x)
                    println(Point(y = 2, x = 1))
                }
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun 类型参数由使用处推断() {
        assertEquals(
            listOf("Box(1)", "Box(s)"),
            Lumi.runBoth(
                """
                module T

                val Box = type {
                    val v: a
                }

                val main = {
                    println(Box(1))
                    println(Box("s"))
                }
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun 和类型与穷尽的match() {
        assertEquals(
            listOf("9", "0", "值 2", "空"),
            Lumi.runBoth(
                """
                module T

                val Shape = type {
                    Circle(r: Int)
                    Empty
                }

                val area(s) = {
                    s match {
                        Circle(r) do r * r
                        Empty do 0
                    }
                }

                val describe(x) = {
                    x match {
                        Some(v) do "值 ${'$'}{v}"
                        None do "空"
                    }
                }

                val main = {
                    println(area(Circle(3)))
                    println(area(Empty))
                    println(describe(Some(2)))
                    println(describe(None))
                }
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun 函数_默认值与命名实参() {
        assertEquals(
            listOf("hi x", "yo x"),
            Lumi.runBoth(
                """
                module T

                val greet(name, greeting: String = "hi") = {
                    greeting + " " + name
                }

                val main = {
                    println(greet("x"))
                    println(greet(name = "x", greeting = "yo"))
                }
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun 函数返回函数() {
        assertEquals(
            listOf("3"),
            Lumi.runBoth(
                """
                module T

                val add(a) = {
                    { b in a + b }
                }

                val main = {
                    println(add(1)(2))
                }
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun 类型注解是可选的() {
        assertEquals(
            listOf("2", "2"),
            Lumi.runBoth(
                """
                module T

                val f(x: Int) = { x + 1 }

                val main = {
                    println(f(1))
                    val g: (Int) -> Int = { x in x + 1 }
                    println(g(1))
                }
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun 扩展方法() {
        assertEquals(
            listOf("Point(6)"),
            Lumi.runBoth(
                """
                module T

                val Point = type { val x: Int }

                val Point.doubled = {
                    Point(this.x * 2)
                }

                val main = {
                    println(Point(3).doubled())
                }
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun 列表方法() {
        assertEquals(
            listOf("3", "1", "false", "[3, 2, 1]", "[2, 4, 6]", "[2, 3]", "6", "true", "true"),
            Lumi.runBoth(
                """
                module T

                val main = {
                    val xs = listOf(1, 2, 3)
                    println(xs.len())
                    println(xs.get(0))
                    println(xs.isEmpty())
                    println(xs.reverse())
                    println(xs.map { it * 2 })
                    println(xs.filter { it > 1 })
                    println(xs.fold(0) { acc, x in acc + x })
                    println(xs.any { it > 2 })
                    println(xs.all { it > 0 })
                }
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun 范围与步长() {
        assertEquals(
            listOf("1", "2", "3", "1", "2", "3", "2", "1", "1", "4", "7", "10"),
            Lumi.runBoth(
                """
                module T

                val main = {
                    for i in 1..3 do println(i)
                    for i in 1..<3 do println(i)
                    for i in 3..1 step -1 do println(i)
                    for i in 1..10 step 3 do println(i)
                }
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun 条件形式的循环() {
        assertEquals(
            listOf("3"),
            Lumi.runBoth(
                """
                module T

                val main = {
                    var n = 0
                    for n < 3 do n = n + 1
                    println(n)
                }
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun alt在None时才兜底() {
        assertEquals(
            listOf("1", "0"),
            Lumi.runBoth(
                """
                module T

                val main = {
                    println(listOf(1).first() alt 0)
                    println(listOf().first() alt 0)
                }
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun 内置类型的方法() {
        assertEquals(
            listOf("3", "3.0", "A", "3", "65", "5", "e"),
            Lumi.runBoth(
                """
                module T

                val main = {
                    println(3.abs())
                    println(3.toFloat())
                    println(65.toChar())
                    println(3.7.toInt())
                    println('A'.toInt())
                    println("hello".len())
                    println("hello".charAt(1))
                }
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun 字面量与插值() {
        assertEquals(
            listOf("255", "1.0E7", "-7", "()", "值是 3"),
            Lumi.runBoth(
                """
                module T

                val main = {
                    println(0xFF)
                    println(1e7)
                    println(-7)
                    println(())
                    val v = 3
                    println("值是 ${'$'}{v}")
                }
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun return可以出现在任意位置() {
        assertEquals(
            listOf("100", "5"),
            Lumi.runBoth(
                """
                module T

                val f(x) = {
                    x match {
                        0 do return 100
                        _ do x
                    }
                }

                val main = {
                    println(f(0))
                    println(f(5))
                }
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun 跨模块导入() {
        val lib = """
            module Greeting

            val greet(name) = {
                "hi " + name
            }
        """.trimIndent()
        val app = """
            module Main

            import Greeting.*

            val main = {
                println(greet("lumi"))
            }
        """.trimIndent()

        var diags = lumi.diag.Diags()
        val asts = listOf("greeting.lumi" to lib, "main.lumi" to app).mapNotNull { (name, text) ->
            val (ast, next) = lumi.parse.parseModule(lumi.diag.SourceFile(name, text), diags)
            diags = next
            ast
        }
        val (program, afterSema) = lumi.sema.checkProgram(asts, diags)
        kotlin.test.assertFalse(afterSema.hasErrors, afterSema.render())

        val console = MemoryConsole()
        assertEquals(0, lumi.eval.runProgram(program!!, console.console))
        assertEquals(listOf("hi lumi"), console.out)
    }
}
