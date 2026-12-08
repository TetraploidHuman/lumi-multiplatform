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

    /**
     * 英文界面下的示例同样必须能跑。
     *
     * 注释按语言切换这件事本身不难，难的是**两份代码都保持合法**：
     * 中文那份一直被测着，英文那份很容易在某个 `println` 的引号或插值上写岔，
     * 而用户切到英文才看得见。这里把英文示例也逐份执行一遍。
     */
    @Test
    fun 英文示例同样能跑通并输出英文() {
        val expected = mapOf(
            "main.lumi" to listOf("Hello, Lumi", "7", "2 + 4 = 6", "42"),
            "bytecode.lumi" to listOf("some 42", "none"),
            "stdlib.lumi" to listOf("3.14159", "pi is about 3.14159"),
        )
        for ((name, lines) in expected) {
            val result = LumiCompilerImpl.run(LumiSource(name, sampleSource(name, chinese = false)))
            assertEquals(0, result.exitCode, "$name 应当以 0 退出：${result.output}")
            assertEquals(lines, result.output, "$name 的英文输出")
        }
        // 其余示例没有随语言的文案，只要仍然可运行。
        for (name in listOf("lexer.lumi", "parser.lumi", "vm.lumi")) {
            val result = LumiCompilerImpl.run(LumiSource(name, sampleSource(name, chinese = false)))
            assertEquals(0, result.exitCode, "$name 应当以 0 退出：${result.output}")
        }
    }

    @Test
    fun 英文示例的注释是英文() {
        // 中文那份不该出现在英文源码里，否则切换语言就成了摆设。
        val english = sampleSource("main.lumi", chinese = false)
        assertFalse(english.contains("Lumi 的入口"), english)
        assertTrue(english.contains("The entry point"), english)
    }

    @Test
    fun 每个项目模板建出来的文件都能跑通() {
        for (template in MetroData.ProjectTemplate.entries) {
            val files = template.files("Demo Project")
            // 空项目没有文件，其余至少有一个 main 入口。
            assertEquals(
                template != MetroData.ProjectTemplate.Empty,
                files.isNotEmpty(),
                template.name,
            )

            // 适配层只收单文件，因此这里逐份做语法与类型检查。
            // 多文件模板的跨模块 import 由 lumi-compiler 的 MultiModuleTest 覆盖，
            // 那条路径必须在编译器模块里跑（shared 看不到 lumi.*）。
            for ((name, source) in files) {
                val checked = LumiCompilerImpl.check(LumiSource(name, source))
                assertFalse(
                    checked.hasErrors,
                    "${template.name}/$name 应当能通过检查：${checked.issues.joinToString { it.label }}",
                )
            }
        }
    }

    @Test
    fun Hello模板建出来就能运行() {
        val files = MetroData.ProjectTemplate.Hello.files("Demo Project")
        val (name, source) = files.single()
        val result = LumiCompilerImpl.run(LumiSource(name, source))
        assertEquals(0, result.exitCode, result.output.toString())
        assertEquals(listOf("Hello, Lumi"), result.output)
    }

    @Test
    fun 多文件模板的入口引用的是库模块的名字() {
        // 这条只核对数据一致性：入口必须 import 那个库模块、并调用它导出的函数。
        val files = MetroData.ProjectTemplate.MultiFile.files("Demo Project").toMap()
        val entry = files.getValue("main.lumi")
        assertTrue(entry.contains("import Greeting.*"), entry)
        assertTrue(entry.contains("greet("), entry)
        assertTrue(files.getValue("greeting.lumi").contains("module Greeting"), files.getValue("greeting.lumi"))
        // 项目名只影响入口的模块名，库模块名固定。
        assertFalse(entry.contains("module Greeting"), "入口不能与库模块同名：$entry")
    }

    @Test
    fun 多文件模板整体能运行() {
        // 关键点：两个文件必须一起交给编译器，`import Greeting.*` 才解析得开。
        val sources = MetroData.ProjectTemplate.MultiFile.files("Demo Project")
            .map { (name, text) -> LumiSource(name, text) }
        val result = LumiCompilerImpl.runAll(sources)
        assertFalse(result.hasErrors, "多文件模板不该有诊断：${result.issues}")
        assertEquals(listOf("你好，Lumi"), result.output)
    }

    @Test
    fun 只提交入口文件会报找不到模块() {
        // 反证：这正是「只跑当前文件」时的症状，说明整体运行不是多余的。
        val entry = MetroData.ProjectTemplate.MultiFile.files("Demo Project")
            .first { it.first == "main.lumi" }
        val result = LumiCompilerImpl.run(LumiSource(entry.first, entry.second))
        assertTrue(result.hasErrors, "缺少库模块时应当报错：${result.output}")
        assertTrue(
            result.issues.any { it.message.contains("找不到模块") },
            "应当明确指出找不到模块：${result.issues.map { it.message }}",
        )
    }

    @Test
    fun 项目名会转成合法的模块名() {
        assertEquals("DemoProject", MetroData.moduleNameOf("Demo Project"))
        assertEquals("Lumisamples", MetroData.moduleNameOf("lumi-samples"))
        // 全是非法字符时退回 Main，而不是产出空模块名。
        assertEquals("Main", MetroData.moduleNameOf("!!!"))
        assertEquals("Main", MetroData.moduleNameOf(""))
    }

    @Test
    fun 未改动的示例项目会跟随语言切换() {
        val chinese = MetroData.helloLumiProject(chinese = true)
        // 从中文切到英文：摘要与源码都要变成英文那一份。
        val switched = MetroData.relocalizedSample(chinese, chinese = false)
        assertTrue(switched != null, "未改动的示例应当能重新本地化")
        assertTrue(switched.summary.contains("minimal runnable sample"), switched.summary)
        assertEquals(sampleSource("main.lumi", chinese = false), switched.files.single().source)
    }

    @Test
    fun 改过的示例项目不会被覆盖() {
        val project = MetroData.helloLumiProject(chinese = true)
        project.files.single().source = "// 我自己改的\nmodule Main\n"
        // 用户动过内容就不再是示例，必须原样保留。
        assertEquals(null, MetroData.relocalizedSample(project, chinese = false))
    }

    @Test
    fun 自定义项目不会被当成示例() {
        val files = MetroData.ProjectTemplate.Hello.files("Mine", chinese = true)
            .map { (name, source) -> MetroProjectFile(name, source) }
        val project = MetroProject(
            name = "Mine",
            summary = "我自己的项目",
            languages = "Lumi",
            updatedAt = 0L,
            accent = androidx.compose.ui.graphics.Color(0xFF000000),
            files = files,
        )
        assertEquals(null, MetroData.relocalizedSample(project, chinese = false))
    }
}
