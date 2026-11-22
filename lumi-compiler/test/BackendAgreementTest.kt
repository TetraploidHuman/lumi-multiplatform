package lumi.testing

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 两个执行后端的一致性。
 *
 * 解释器与虚拟机各自实现一遍语义，最容易出现「一边对、一边错」却没人发现的情况。
 * 这里每个用例都跑两遍并要求**逐字节相同**（含标准错误），
 * 因此任何一侧改动语义而没有同步另一侧都会立刻失败。
 */
class BackendAgreementTest {

    @Test
    fun 算术与运算符优先级一致() {
        assertEquals(listOf("7", "-1", "2.5", "true"), Lumi.runBoth(program("""
            println(1 + 2 * 3)
            println(2 - 3)
            println(1.5 + 1.0)
            println(1 < 2 and not (3 < 2))
        """)))
    }

    @Test
    fun 整数除法与取模向零截断() {
        // 与 Kotlin / C 一致：商向零截断，余数与被除数同号（不是向下取整）。
        assertEquals(listOf("3", "1", "-3", "-1", "-1", "1"), Lumi.runBoth(program("""
            println(7 / 2)
            println(7 % 2)
            println(-7 / 2)
            println(-7 % 2)
            println(-7 % 2)
            println(7 % -2)
        """)))
    }

    @Test
    fun 浮点除零得到无穷与NaN而不是崩溃() {
        assertEquals(listOf("Infinity", "-Infinity", "NaN"), Lumi.runBoth(program("""
            println(1.0 / 0.0)
            println(-1.0 / 0.0)
            println(0.0 / 0.0)
        """)))
    }

    @Test
    fun 闭包按创建时的值捕获外层变量() {
        // 先取 n 的值建闭包，之后再改 n 不影响已建好的闭包。
        assertEquals(listOf("2", "10"), Lumi.runBoth(program("""
            var n = 1
            val f = { x in x + n }
            n = 10
            println(f(1))
            println(n)
        """)))
    }

    @Test
    fun 多层嵌套闭包逐层捕获() {
        assertEquals(listOf("6"), Lumi.runBoth(program("""
            val a = 1
            val f = {
                val b = 2
                { c in a + b + c }
            }
            println(f()(3))
        """)))
    }

    @Test
    fun 自递归与互递归都一样() {
        assertEquals(
            listOf("3628800", "true", "false"),
            Lumi.runBoth("""
                module Test

                val fact(n) = {
                    if n <= 1 do 1 else n * fact(n - 1)
                }

                val isEven(n) = {
                    if n == 0 do true else isOdd(n - 1)
                }

                val isOdd(n) = {
                    if n == 0 do false else isEven(n - 1)
                }

                val main = {
                    println(fact(10))
                    println(isEven(10))
                    println(isOdd(10))
                }
            """.trimIndent()),
        )
    }

    @Test
    fun 列表方法一致() {
        assertEquals(
            listOf("[1, 2, 3]", "[2, 4, 6]", "6", "[2, 3]", "3", "true", "false", "false"),
            Lumi.runBoth(program("""
                val xs = listOf(1, 2, 3)
                println(xs)
                println(xs.map { it * 2 })
                println(xs.fold(0) { a, x in a + x })
                println(xs.filter { it > 1 })
                println(xs.len())
                println(xs.any { it > 2 })
                println(xs.all { it > 2 })
                println(xs.isEmpty())
            """)),
        )
    }

    @Test
    fun 值语义的列表不会被修改() {
        // `set` 返回新列表，原列表保持不变——这是语言的可观测契约。
        assertEquals(listOf("[9, 2, 3]", "[1, 2, 3]"), Lumi.runBoth(program("""
            val xs = listOf(1, 2, 3)
            println(xs.set(0, 9))
            println(xs)
        """)))
    }

    @Test
    fun 结构相等对积类型和列表都成立() {
        assertEquals(
            listOf("true", "false", "true", "true"),
            Lumi.runBoth("""
                module Test

                val P = type {
                    val x: Int
                }

                val main = {
                    println(P(1) == P(1))
                    println(P(1) == P(2))
                    println(listOf(1, 2) == listOf(1, 2))
                    println('a' == 'a')
                }
            """.trimIndent()),
        )
    }

    @Test
    fun 和类型的模式匹配与穷尽性一致() {
        assertEquals(
            listOf("red", "green", "shade", "空", "值 42"),
            Lumi.runBoth("""
                module Test

                val Color = type {
                    Red
                    Green
                    Shade(v: Int)
                }

                val name(c) = {
                    c match {
                        Red do "red"
                        Green do "green"
                        Shade(v) do "shade"
                    }
                }

                val describe(x) = {
                    x match {
                        None do "空"
                        Some(v) do "值 ${'$'}{v}"
                    }
                }

                val main = {
                    println(name(Red))
                    println(name(Green))
                    println(name(Shade(3)))
                    println(describe(None))
                    println(describe(Some(42)))
                }
            """.trimIndent()),
        )
    }

    @Test
    fun 循环与break_continue一致() {
        // 1、3 打印后遇到 break；再算一次 1+2+3。
        assertEquals(listOf("1", "3", "6"), Lumi.runBoth(program("""
            for i in 1..5 do {
                if i == 2 do continue
                if i == 4 do break
                println(i)
            }
            var total = 0
            for i in 1..3 do total = total + i
            println(total)
        """)))
    }

    @Test
    fun 范围的开闭区间与负步长一致() {
        assertEquals(
            listOf("1", "2", "3", "1", "2", "3", "2", "1"),
            Lumi.runBoth(program("""
                for i in 1..3 do println(i)
                for i in 1..<3 do println(i)
                for i in 3..1 step -1 do println(i)
            """)),
        )
    }

    @Test
    fun 提前返回在循环里生效() {
        assertEquals(listOf("5"), Lumi.runBoth("""
            module Test

            val firstBig(xs) = {
                for x in xs do {
                    if x > 2 do return x
                }
                0
            }

            val main = {
                println(firstBig(listOf(1, 5, 9)))
            }
        """.trimIndent()))
    }

    @Test
    fun 运行时错误的消息与调用栈一致() {
        // 两侧的错误文案由同一份 `printTrap` 渲染，这里守住「真的走了那条路」。
        val program = """
            module Test

            val inner() = {
                panic("boom")
            }

            val middle() = {
                inner()
            }

            val main = {
                middle()
            }
        """.trimIndent()
        val treeErr = stderrOf(program, ::runTreeForStack)
        assertEquals(treeErr, stderrOf(program, ::runVmForStack), "两个后端的调用栈必须一致")

        assertEquals("运行时错误: boom", treeErr.first())
        // 每层显示的是「它在哪一行把内层调起来」，而不是函数声明的行号。
        assertTrue(treeErr[1].contains("test.lm:4:5"), "最内层应在 panic 处：$treeErr")
        assertTrue(treeErr[2].contains("Test.inner"), "第二层应是 inner：$treeErr")
        assertTrue(treeErr[2].contains("test.lm:8:5"), "inner 的调用点在 middle 里：$treeErr")
        assertTrue(treeErr[3].contains("Test.middle"), "第三层应是 middle：$treeErr")
        assertTrue(treeErr[3].contains("test.lm:12:5"), "middle 的调用点在 main 里：$treeErr")
        assertEquals("  在 main", treeErr.last())
    }

    /** 跑一遍，返回标准错误行。 */
    private fun stderrOf(program: String, run: (lumi.core.CoreProgram, lumi.platform.Console) -> Int): List<String> {
        val console = MemoryConsole()
        assertEquals(1, run(Lumi.programOf(program), console.console))
        return console.err.toList()
    }

    private fun runTreeForStack(program: lumi.core.CoreProgram, console: lumi.platform.Console): Int =
        lumi.eval.runProgram(program, console)

    private fun runVmForStack(program: lumi.core.CoreProgram, console: lumi.platform.Console): Int =
        lumi.vm.runVm(program, console)

    @Test
    fun 溢出的整数运算会trap而不是静默回绕() {
        assertEquals(1, Lumi.runBothExit(program("println(9223372036854775807 + 1)")))
    }

    @Test
    fun 整数除以零会trap() {
        assertEquals(1, Lumi.runBothExit(program("println(1 / 0)")))
    }

    @Test
    fun 越界索引会trap() {
        assertEquals(1, Lumi.runBothExit(program("println(listOf(1).get(5))")))
    }

    @Test
    fun 浮点数按JVM的格式显示() {
        // 与 `diag.Format` 的约定一致：各平台输出同一份文本，黄金文件才不会漂移。
        assertEquals(
            listOf("1.0", "1.5", "1000000.0", "1.0E7", "0.001", "1.0E-4", "-0.0"),
            Lumi.runBoth(program("""
                println(1.0)
                println(1.5)
                println(1000000.0)
                println(10000000.0)
                println(0.001)
                println(0.0001)
                println(-0.0)
            """)),
        )
    }

    @Test
    fun 字符串插值与转义一致() {
        // `println("x\n")` 仍是一行 "x"：换行在行尾不产生空行，因为行是按 writeLine 计的。
        assertEquals(listOf("2 + 3 = 5", "nested in", "a\tb", "x"), Lumi.runBoth(program("""
            val a = 2
            val b = 3
            println("${'$'}{a} + ${'$'}{b} = ${'$'}{a + b}")
            println("nested ${'$'}{"in"}")
            println("a\tb")
            println("x")
        """)))
    }

    @Test
    fun 命名实参与默认值一致() {
        assertEquals(
            listOf("9", "hi x", "yo x"),
            Lumi.runBoth("""
                module Test

                val sub(a, b) = {
                    a - b
                }

                val greet(name, greeting: String = "hi") = {
                    greeting + " " + name
                }

                val main = {
                    println(sub(b = 1, a = 10))
                    println(greet("x"))
                    println(greet("x", "yo"))
                }
            """.trimIndent()),
        )
    }

    @Test
    fun alt在None时才求值右侧() {
        // 右侧有副作用：左侧是 Some 时它不该被求值，因此 "side" 只出现一次。
        assertEquals(
            listOf("3", "side", "0"),
            Lumi.runBoth("""
                module Test

                val probe(x) = {
                    println("side")
                    x
                }

                val main = {
                    println(listOf(3).first() alt 0)
                    println(listOf().first() alt probe(0))
                }
            """.trimIndent()),
        )
    }

    @Test
    fun 深递归不会崩掉宿主() {
        // 只是确认两端都算得对；深度上限由 LUMI_MAX_DEPTH 管，不在这个用例里试探。
        assertEquals(listOf("300"), Lumi.runBoth("""
            module Test

            val f(n) = {
                if n == 0 do 0 else 1 + f(n - 1)
            }

            val main = {
                println(f(300))
            }
        """.trimIndent()))
    }
}

/** 让两个后端各跑一遍，返回树遍历那一侧的退出码（断言相等后，取哪个都一样）。 */
private fun Lumi.runBothExit(text: String): Int {
    val treeExit = runTreeWalk(text).second
    val vmExit = runVm(text).second
    assertEquals(treeExit, vmExit, "两个后端的退出码必须一致")
    return treeExit
}
