package org.tetraploid.lumimultiplatform.ui.metro

import org.tetraploid.lumimultiplatform.ui.design.LumiStrings

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import org.tetraploid.lumimultiplatform.currentTimeMillis

/**
 * 示例源码：都是能被 Lumi 编译器直接跑通的真实程序。
 *
 * 之所以是 `internal` 而不是 `private`：编辑器里给用户看的示例必须和语言实现同步演进，
 * 因此由 `SampleSourceTest` 逐份编译并运行、**并断言精确输出**。
 *
 * 断言输出而不只是断言「能编译」，是因为这两种偏差都出现过：
 * - `[1, 2]` 字面量、小写 `some`/`none` 构造子会让示例直接报错；
 * - `"$name"` 在这门语言里不是插值（只认 `${…}`），`$` 会原样打印出来——
 *   示例能跑，但答案悄悄是错的，比红字更难发现。
 */
internal fun sampleSource(fileName: String): String = when (fileName) {
    "main.lumi" -> """
        // Lumi 的入口是一个叫 main 的零参数块。
        module Main

        val main = {
            println("Hello, Lumi")
            println(1 + 2 * 3)

            val a = 1 + 1
            val b = 2 + 2
            println("${'$'}{a} 加 ${'$'}{b} 等于 ${'$'}{a + b}")

            println(twice(21))
        }

        val twice(x) = {
            x * 2
        }
    """.trimIndent()

    "lexer.lumi" -> """
        // 递归与模式匹配：最直接的 Lumi 写法。
        module Lexer

        val fib(n) = {
            n match {
                0 do 0
                1 do 1
                _ do fib(n - 1) + fib(n - 2)
            }
        }

        val main = {
            println(fib(10))
            println(fib(20))
        }
    """.trimIndent()

    "parser.lumi" -> """
        // 闭包：函数可以返回函数。
        module Parser

        val makeAdder(n) = {
            { x in x + n }
        }

        val main = {
            val add5 = makeAdder(5)
            println(add5(10))
            println(add5(32))
        }
    """.trimIndent()

    "vm.lumi" -> """
        // 列表与循环。
        module Vm

        val main = {
            val xs = listOf(1, 2, 3, 4, 5)
            for x in xs do {
                println(x * x)
            }
        }
    """.trimIndent()

    "bytecode.lumi" -> """
        // Option：Some / None 与 match。
        module Bytecode

        val describe(x) = {
            x match {
                None do "空"
                Some(v) do "值 ${'$'}{v}"
            }
        }

        val main = {
            println(describe(Some(42)))
            println(describe(None))
        }
    """.trimIndent()

    "stdlib.lumi" -> """
        // 字符串与数字格式化。
        module Stdlib

        val main = {
            val pi = 3.14159
            println(pi)
            println("圆周率约等于 ${'$'}{pi}")
        }
    """.trimIndent()

    // 文件名要拼进 Lumi 源码：这里用 `${'$'}{...}` 只是 Kotlin 侧的转义，
    // 真正写进源码的是 `"Hello from <名字>"` —— 不能把 `fileName` 当 Lumi 变量。
    else -> """
        // ${fileName}
        module Sample

        val main = {
            println("Hello from $fileName")
        }
    """.trimIndent()
}

object MetroData {

    // ---------------------------------------------------------------- 项目卡片

    /**
     * 首次启动时给出的唯一示例项目。
     *
     * 之后完全由用户创建：新建、导入都不会再注入默认内容，
     * 因此「项目页里有一堆不是自己建的项目」这种困扰不会出现。
     *
     * 时间戳取启动时刻，卡片上显示「刚刚」。
     */
    fun helloLumiProject(): MetroProject = MetroProject(
        name = "Hello Lumi",
        summary = "一个最小可运行示例：打印、算术与函数调用。",
        languages = "Lumi",
        updatedAt = currentTimeMillis(),
        accent = Color(0xFF4A9BD8),
        files = listOf(lumiFile("main.lumi")),
    )

    /** 一个带示例源码的项目文件。 */
    private fun lumiFile(name: String) = MetroProjectFile(name, sampleSource(name))

    /**
     * 新建项目的可选强调色，按顺序取用，避免新建的卡片都长一个样。
     */
    val projectAccents: List<Color> = listOf(
        Color(0xFF4A9BD8),
        Color(0xFF39825A),
        Color(0xFF7160E8),
        Color(0xFFDC6141),
        Color(0xFFD76789),
        Color(0xFF76B900),
    )

    // ---------------------------------------------------------------- 项目模板

    /**
     * 新建项目时可选的模板。
     *
     * 模板只决定「建出来有哪些文件、内容是什么」；名字、配色与时间戳仍由
     * [MetroState.confirmNewProject] 统一决定，因此新增模板不必改状态层。
     *
     * 每份内容都必须能被编译器直接跑通——`SampleSourceTest` 会把它们和内置示例
     * 一起编译并执行，模板里写错语法会立刻变红。
     */
    enum class ProjectTemplate(val label: String, val description: String) {
        Empty("空项目", "不预置文件，按需添加"),
        Hello("Hello Lumi", "一个 main 入口，建好即可运行"),
        MultiFile("多文件示例", "库 + 入口，演示 import 模块"),
        ;

        /** 这个模板建出来的文件（名字与初始内容），按标签页顺序排列。 */
        fun files(projectName: String): List<Pair<String, String>> = when (this) {
            Empty -> emptyList()
            Hello -> listOf("main.lumi" to helloProgram(moduleNameOf(projectName)))
            // 入口排在前面：进入项目时默认选中的是第一个文件，
            // 用户应当落在可以直接运行的 main 上，而不是被导入的库。
            MultiFile -> listOf(
                "main.lumi" to multiFileEntry(moduleNameOf(projectName)),
                "greeting.lumi" to greetingModule(),
            )
        }
    }

    /** 项目名 → 模块名：去掉不能出现在标识符里的字符，再让首字母大写。 */
    fun moduleNameOf(projectName: String): String {
        val cleaned = projectName.filter { it.isLetterOrDigit() || it == '_' }
        return cleaned.ifEmpty { "Main" }.replaceFirstChar { it.uppercase() }
    }

    private fun helloProgram(module: String): String = """
        module $module

        val main = {
            println("Hello, Lumi")
        }
    """.trimIndent()

    /** 被导入的模块：没有 main，只有可复用的函数。 */
    private fun greetingModule(): String = """
        module Greeting

        val greet(name) = {
            "你好，${'$'}{name}"
        }
    """.trimIndent()

    private fun multiFileEntry(module: String): String = """
        module $module

        import Greeting.*

        val main = {
            println(greet("Lumi"))
        }
    """.trimIndent()


    // ---------------------------------------------------------------- 侧栏

    /**
     * 侧栏条目：一个页面与它的图标。
     *
     * 名称取自 [page]，因此增删页面时不会出现名字与内容错位。
     */
    data class MetroNavItem(
        val page: MetroPage,
        val icon: ImageVector,
    ) {
        fun label(s: LumiStrings): String = page.title(s)
    }

    /** 侧栏里按顺序排列的页面；「设置」不在此列，它被钉在面板最下方。 */
    /** 侧栏里按顺序排列的页面；「关于」不在此列，它被钉在面板最下方。 */
    val navItems: List<MetroNavItem> = listOf(
        MetroNavItem(MetroPage.Projects, MetroIcons.Folder),
        MetroNavItem(MetroPage.Editor, MetroIcons.FileCode),
        MetroNavItem(MetroPage.StartMenu, MetroIcons.Monitor),
        MetroNavItem(MetroPage.Settings, MetroIcons.Settings),
    )

    /** 固定在面板最下方的「关于」。 */
    val pinnedNav: MetroNavItem = MetroNavItem(MetroPage.About, MetroIcons.Computer)

    /** 按页面查侧栏条目；未知页面退回第一项。 */
    fun navItemFor(page: MetroPage): MetroNavItem =
        (navItems + pinnedNav).firstOrNull { it.page == page } ?: navItems.first()
}
