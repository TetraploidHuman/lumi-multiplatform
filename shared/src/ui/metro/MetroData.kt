package org.tetraploid.lumimultiplatform.ui.metro

import org.tetraploid.lumimultiplatform.ui.design.LumiStrings

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import org.tetraploid.lumimultiplatform.currentTimeMillis

/**
 * 示例源码里的一句注释：按界面语言给出中文或英文。
 *
 * 示例是**给人读的**，注释若只有中文，英文界面下就是一半中文一半英文。
 * 但示例同时又是被测对象（`SampleSourceTest` 会编译并执行它们），
 * 因此这里只切注释与少量字符串字面量，程序结构完全一致——
 * 两种语言下都必须能跑通、且输出符合各自预期。
 */
private fun codeComment(key: SampleComment, chinese: Boolean): String =
    if (chinese) key.zh else key.en

/** 示例里随语言变化的注释与文案。 */
private enum class SampleComment(val zh: String, val en: String) {
    MainEntry("Lumi 的入口是一个叫 main 的零参数块。", "The entry point is a zero-argument block named main."),
    Recursion("递归与模式匹配：最直接的 Lumi 写法。", "Recursion and pattern matching, written the direct way."),
    Closure("闭包：函数可以返回函数。", "Closures: a function can return a function."),
    ListLoop("列表与循环。", "Lists and loops."),
    Option("Option：Some / None 与 match。", "Option: Some / None with match."),
    Stdlib("字符串与数字格式化。", "Strings and number formatting."),
    Pi("圆周率约等于 ", "pi is about "),
    Plus(" 加 ", " + "),
    Equals(" 等于 ", " = "),
    EmptyValue("空", "none"),
    Value("值 ", "some "),
    Greet("你好，", "Hello, "),
}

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
 *
 * @param chinese 为 true 时注释与示例文案用中文，否则用英文。
 *   默认中文，因为测试与既有调用都按中文断言；界面语言由调用方传入。
 */
internal fun sampleSource(fileName: String, chinese: Boolean = true): String = when (fileName) {
    "main.lumi" -> """
        // ${codeComment(SampleComment.MainEntry, chinese)}
        module Main

        val main = {
            println("Hello, Lumi")
            println(1 + 2 * 3)

            val a = 1 + 1
            val b = 2 + 2
            println("${'$'}{a}${codeComment(SampleComment.Plus, chinese)}${'$'}{b}${codeComment(SampleComment.Equals, chinese)}${'$'}{a + b}")

            println(twice(21))
        }

        val twice(x) = {
            x * 2
        }
    """.trimIndent()

    "lexer.lumi" -> """
        // ${codeComment(SampleComment.Recursion, chinese)}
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
        // ${codeComment(SampleComment.Closure, chinese)}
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
        // ${codeComment(SampleComment.ListLoop, chinese)}
        module Vm

        val main = {
            val xs = listOf(1, 2, 3, 4, 5)
            for x in xs do {
                println(x * x)
            }
        }
    """.trimIndent()

    "bytecode.lumi" -> """
        // ${codeComment(SampleComment.Option, chinese)}
        module Bytecode

        val describe(x) = {
            x match {
                None do "${codeComment(SampleComment.EmptyValue, chinese)}"
                Some(v) do "${codeComment(SampleComment.Value, chinese)}${'$'}{v}"
            }
        }

        val main = {
            println(describe(Some(42)))
            println(describe(None))
        }
    """.trimIndent()

    "stdlib.lumi" -> """
        // ${codeComment(SampleComment.Stdlib, chinese)}
        module Stdlib

        val main = {
            val pi = 3.14159
            println(pi)
            println("${codeComment(SampleComment.Pi, chinese)}${'$'}{pi}")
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
     *
     * @param chinese 卡片介绍与文件内注释都用这种语言，与界面语言一致。
     */
    fun helloLumiProject(chinese: Boolean = true): MetroProject = MetroProject(
        name = "Hello Lumi",
        summary = if (chinese) {
            "一个最小可运行示例：打印、算术与函数调用。"
        } else {
            "A minimal runnable sample: printing, arithmetic, and a function call."
        },
        languages = "Lumi",
        updatedAt = currentTimeMillis(),
        accent = Color(0xFF4A9BD8),
        files = listOf(lumiFile("main.lumi", chinese)),
    )

    /** 一个带示例源码的项目文件。 */
    private fun lumiFile(name: String, chinese: Boolean) =
        MetroProjectFile(name, sampleSource(name, chinese))

    /**
     * 把项目里的示例源码换成 [chinese] 对应的那份语言。
     *
     * 为什么要这一步：示例项目是**存到磁盘上的真实项目**，它的卡片介绍与源码
     * 在首次启动时就写死了当时的语言。只让「创建时取当前语言」是不够的——
     * 用户切换语言后，旧项目仍然是一半中文一半英文。
     *
     * 只替换**内容与内置示例逐字相同**的文件：用户改过一个字符就不再算示例，
     * 原样保留，绝不覆盖用户的编辑。摘要同理，只在文件全部匹配时才改。
     *
     * @return 需要更新时返回新的项目，否则返回 null。
     */
    fun relocalizedSample(project: MetroProject, chinese: Boolean): MetroProject? {
        if (project.files.isEmpty()) return null
        // 每个文件都必须与「另一种语言」的示例完全一致，才认定它是未改动的示例。
        val matchesSample = project.files.all { file ->
            sampleSource(file.name, !chinese) == file.source
        }
        if (!matchesSample) return null

        val localized = helloLumiProject(chinese)
        return MetroProject(
            name = project.name,
            summary = localized.summary,
            languages = project.languages,
            updatedAt = project.updatedAt,
            accent = project.accent,
            files = project.files.map { file ->
                MetroProjectFile(file.name, sampleSource(file.name, chinese))
            },
        )
    }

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
    enum class ProjectTemplate(
        private val labelZh: String,
        private val descriptionZh: String,
        private val labelEn: String,
        private val descriptionEn: String,
    ) {
        Empty("空项目", "不预置文件，按需添加", "Empty", "Start with no files and add as needed"),
        Hello("Hello Lumi", "一个 main 入口，建好即可运行", "Hello Lumi", "A main entry, runnable as soon as it is created"),
        MultiFile("多文件示例", "库 + 入口，演示 import 模块", "Multi-file", "A library plus an entry, showing module import"),
        ;

        /** 模板名，随界面语言变化。 */
        fun label(s: LumiStrings): String = if (s.isChinese) labelZh else labelEn

        /** 模板说明，随界面语言变化。 */
        fun description(s: LumiStrings): String = if (s.isChinese) descriptionZh else descriptionEn

        /** 这个模板建出来的文件（名字与初始内容），按标签页顺序排列。 */
        fun files(projectName: String, chinese: Boolean = true): List<Pair<String, String>> = when (this) {
            Empty -> emptyList()
            Hello -> listOf("main.lumi" to helloProgram(moduleNameOf(projectName), chinese))
            // 入口排在前面：进入项目时默认选中的是第一个文件，
            // 用户应当落在可以直接运行的 main 上，而不是被导入的库。
            MultiFile -> listOf(
                "main.lumi" to multiFileEntry(moduleNameOf(projectName)),
                "greeting.lumi" to greetingModule(chinese),
            )
        }
    }

    /** 项目名 → 模块名：去掉不能出现在标识符里的字符，再让首字母大写。 */
    fun moduleNameOf(projectName: String): String {
        val cleaned = projectName.filter { it.isLetterOrDigit() || it == '_' }
        return cleaned.ifEmpty { "Main" }.replaceFirstChar { it.uppercase() }
    }

    private fun helloProgram(module: String, chinese: Boolean): String = """
        module $module

        val main = {
            println("Hello, Lumi")
        }
    """.trimIndent()

    /** 被导入的模块：没有 main，只有可复用的函数。 */
    private fun greetingModule(chinese: Boolean): String = """
        module Greeting

        val greet(name) = {
            "${codeComment(SampleComment.Greet, chinese)}${'$'}{name}"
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
