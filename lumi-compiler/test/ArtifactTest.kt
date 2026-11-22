package lumi.testing

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 中间产物的形状。
 *
 * 这些测试不追求「逐字符黄金文件」（那种断言一改就全红，反而没人看），
 * 只钉住**结构约定**：Core 里不该残留语法糖、字节码要有稳定的入口与指令。
 * 它们是「换执行方式只改一层」这个承诺的体检。
 */
class ArtifactTest {

    @Test
    fun core里不再有语法糖节点() {
        // 插值、范围、`for`、`alt`、尾随闭包都在 Core 之前被消解掉。
        val core = Lumi.core(
            """
            module Test

            val main = {
                val a = 1
                val xs = listOf(1, 2, 3)
                for x in xs do println("${'$'}{a + x}")
                println(xs.first() alt 0)
            }
            """.trimIndent(),
        )
        assertTrue(!core.contains("interp"), "插值应已降级：\n$core")
        assertTrue(core.contains("(for "), "`for` 应降级成 CoreForEach：\n$core")
        assertTrue(core.contains("(match "), "`alt` 应降级成 match：\n$core")
    }

    @Test
    fun 每个顶层绑定都出现在core里() {
        val core = Lumi.core(
            """
            module Test

            val helper(x) = {
                x + 1
            }

            val main = {
                println(helper(1))
            }
            """.trimIndent(),
        )
        assertTrue(core.contains("helper"), core)
        assertTrue(core.contains("main"), core)
        // 顶层绑定按依赖顺序编号，`helper` 必须在 `main` 之前。
        assertTrue(core.indexOf("helper") < core.indexOf("main"), core)
    }

    @Test
    fun 字节码有常量表与proto() {
        val asm = Lumi.bytecode(
            """
            module Test

            val main = {
                println("hello")
                1 + 2
            }
            """.trimIndent(),
        )
        assertTrue(asm.contains(";; constants"), asm)
        assertTrue(asm.contains("\"hello\""), asm)
        assertTrue(asm.contains("proto"), asm)
        assertTrue(asm.contains("CALL"), asm)
        assertTrue(asm.contains("RETURN"), asm)
    }

    @Test
    fun 字节码的proto以顶层绑定名命名() {
        // 调用栈里显示的就是这些名字，因此名字规则变了必须能察觉。
        val asm = Lumi.bytecode(
            """
            module Test

            val helper(x) = {
                x + 1
            }

            val main = {
                println(helper(1))
            }
            """.trimIndent(),
        )
        assertTrue(asm.contains("Test.helper") || asm.contains("helper"), asm)
        assertTrue(!asm.contains(".<闭包>.<闭包>"), "名字不该按嵌套层数越叠越长：\n$asm")
    }

    @Test
    fun 同一程序两次编译得到完全相同的字节码() {
        // 常量表与 Proto 顺序由遍历顺序决定；如果引入了哈希表迭代，这条会随机变红。
        val source = """
            module Test

            val f(a, b) = {
                a + b
            }

            val main = {
                println(f(1, 2))
                println("x")
                println(listOf(1, 2))
            }
        """.trimIndent()
        assertEquals(Lumi.bytecode(source), Lumi.bytecode(source))
    }

    @Test
    fun 浮点常量保留精确比特() {
        // 用 `toBits()` 做去重键；若退回字符串比较，`0.1` 会被并成另一个值。
        val out = Lumi.runBoth(program("""
            println(0.1 + 0.2)
            println(0.1 == 0.1)
        """))
        assertEquals(listOf("0.30000000000000004", "true"), out)
    }

    @Test
    fun 大整数与负数常量都能进常量表() {
        assertEquals(
            listOf("9223372036854775807", "-9223372036854775807", "-7"),
            Lumi.runBoth(program("""
                println(9223372036854775807)
                println(-9223372036854775807)
                println(0 - 7)
            """)),
        )
    }
}
