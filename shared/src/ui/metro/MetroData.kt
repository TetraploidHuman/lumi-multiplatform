package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Metroversal 网格里显示的一个文件系统条目。
 *
 * [kind] 决定图块的绘制方式；带照片预览的文件携带 [thumbnail] 资源名，
 * 其余渲染类型图标。
 */
enum class MetroFileKind {
    Folder,
    Image,
    Code,
    Text,
    Archive,
    Audio,
    Video,
    Binary,
    Config,
}

data class MetroTile(
    val name: String,
    val kind: MetroFileKind = MetroFileKind.Text,
    val thumbnail: String? = null,
    /** 列表视图与信息行里显示。 */
    val detail: String = "",
    /** 文件夹的子项；文件恒为空，因此整棵树不可变。 */
    val children: List<MetroTile> = emptyList(),
    /** 在所属文件夹里的录入次序，数值越大越晚创建。只在按日期排序时参与比较。 */
    val created: Int = 0,
    /**
     * 文件内容；仅代码文件有值，目录与其余类型为 null。
     *
     * 编辑器打开文件时需要它，因此内容跟着文件走，而不是另建一张表。
     */
    val source: String? = null,
) {
    val isFolder: Boolean get() = kind == MetroFileKind.Folder

    companion object {
        /**
         * 建一个文件夹。
         *
         * 子项在这里按录入顺序补上创建次序：目录数据本身是手写的，
         * 没有真实时间戳，用「越靠后越晚创建」的约定给日期排序一个稳定的依据。
         */
        fun folder(name: String, children: List<MetroTile> = emptyList()) =
            MetroTile(
                name,
                MetroFileKind.Folder,
                children = children.mapIndexed { index, tile -> tile.copy(created = index + 1) },
            )

        /** 源码文件；内容由 [sampleSource] 按文件名生成。 */
        fun code(name: String) =
            MetroTile(name, MetroFileKind.Code, detail = "Lumi source", source = sampleSource(name))

        /** 纯文本文档。 */
        fun text(name: String, detail: String = "Text document") =
            MetroTile(name, MetroFileKind.Text, detail = detail)

        /** 配置文件。 */
        fun config(name: String) = MetroTile(name, MetroFileKind.Config, detail = "Configuration")

        /** 归档包；[detail] 形如 `ZIP archive 18.2 MB`。 */
        fun archive(name: String, detail: String) = MetroTile(name, MetroFileKind.Archive, detail = detail)

        /** 二进制文件；[detail] 说明它的实际类型。 */
        fun binary(name: String, detail: String) = MetroTile(name, MetroFileKind.Binary, detail = detail)

        /** 音频；[detail] 形如 `FLAC 04:12`。 */
        fun audio(name: String, detail: String) = MetroTile(name, MetroFileKind.Audio, detail = detail)

        /** 视频；[detail] 形如 `MP4 00:42`。 */
        fun video(name: String, detail: String) = MetroTile(name, MetroFileKind.Video, detail = detail)

        /** 图片，[thumb] 是缩略图编号。 */
        fun image(name: String, thumb: Int) = MetroTile(
            name,
            MetroFileKind.Image,
            if (thumb < 10) "thumb_0$thumb" else "thumb_$thumb",
            "JPEG image",
        )
    }
}

/**
 * 一个可导航位置。
 *
 * [levels] 从根到当前文件夹逐层给出条目集合，[crumbs] 是同一串层级对应的名字。
 * 位置自带整条层级链，因此「回到第 n 层面包屑」只是取前缀，
 * 不需要再回到目录树里按名字回查——这正是以往最脆弱的一环。
 */
data class MetroLocation(
    val crumbs: List<String>,
    val levels: List<List<MetroTile>>,
) {
    /** 当前位置包含的条目。 */
    val entries: List<MetroTile> get() = levels.lastOrNull().orEmpty()

    /** 进入 [tile] 这个子文件夹后的位置。 */
    fun enter(tile: MetroTile): MetroLocation =
        MetroLocation(crumbs + tile.name, levels + listOf(tile.children))

    /** 回到第 [index] 层面包屑，前缀之外的层级被丢弃。 */
    fun upTo(index: Int): MetroLocation {
        val keep = (index + 1).coerceIn(1, levels.size)
        return MetroLocation(crumbs.take(keep), levels.take(keep))
    }

    /** 上一级；已在顶层时返回自身。 */
    fun up(): MetroLocation = upTo(crumbs.lastIndex - 1)

    companion object {
        /** 从一页的根条目建立位置。 */
        fun root(label: String, entries: List<MetroTile>): MetroLocation =
            MetroLocation(listOf(label), listOf(entries))
    }
}

/**
 * 按创建日期排列：新创建的排前面。
 *
 * 目录数据是手写的，没有真实时间戳，因此 [MetroTile.folder] 在构建时
 * 会给每个子项写入它在录入顺序里的位置作为 [MetroTile.created]。
 * 数值越大表示越晚创建，倒序排列即「新的在前」。
 *
 * 排序只是显示层的事，不改动目录树本身，所以是纯函数。
 */
fun List<MetroTile>.sortedByNewest(): List<MetroTile> =
    sortedWith(compareByDescending { it.created })

/**
 * 为示例文件生成一段可读的源码。
 *
 * 目录数据是手写的，没有真实文件内容；编辑器需要看到东西，
 * 因此按文件名挑一段有代表性的示例，而不是给每个文件都塞同一段文本。
 * 未知文件名回落到一段最小的模块骨架。
 */
private fun sampleSource(fileName: String): String = when (fileName) {
    "main.lumi" -> """
        // Lumi 入口：把词法分析、语法分析与虚拟机串起来
        module main

        import std.console
        import lumi.lexer
        import lumi.parser
        import lumi.vm

        const greeting = "Hello, Windows 10 Mobile"

        fun main() {
            console.println(greeting)

            val samples = [0x1F, 42, 3.14, 1_000]
            for (value in samples) {
                console.println("value = " + value)
            }

            runPipeline()
        }

        // 一条完整的编译链路：源码 -> token -> 语法树 -> 字节码
        fun runPipeline() {
            val source = "fun twice(x: Int) = x * 2"
            val tokens = Lexer(source).tokenize()
            val module = Parser(tokens).parseModule()
            val bytecode = Compiler(module).emit()
            Vm().run(bytecode)
        }
    """.trimIndent()

    "lexer.lumi" -> """
        // 词法分析：把源码切成 token
        module lumi.lexer

        enum TokenKind {
            Identifier, Keyword, Number, String, Comment, Symbol
        }

        class Token(val kind: TokenKind, val text: String, val offset: Int)

        class Lexer(private val source: String) {
            fun tokenize(): List<Token> {
                val tokens = []
                var index = 0
                while (index < source.length) {
                    val next = readToken(index)
                    if (next != null) {
                        tokens = tokens + next
                        index = next.offset + next.text.length
                    } else {
                        index = index + 1
                    }
                }
                return tokens
            }

            fun readToken(index: Int): Token? {
                val c = source[index]
                return when {
                    c == '/' -> readComment(index)
                    c == '"' -> readString(index)
                    c >= '0' && c <= '9' -> readNumber(index)
                    isIdentifierStart(c) -> readIdentifier(index)
                    else -> null
                }
            }
        }
    """.trimIndent()

    "parser.lumi" -> """
        // 语法分析：token 流 -> 抽象语法树
        module lumi.parser

        import lumi.lexer
        import lumi.ast

        class Parser(private val tokens: List<Token>) {
            private var cursor = 0

            fun parseModule(): Module {
                val declarations = []
                while (cursor < tokens.size) {
                    declarations = declarations + parseDeclaration()
                }
                return Module(declarations)
            }

            private fun parseDeclaration(): Declaration = when (peek()) {
                "module" -> parseModuleHeader()
                "import" -> parseImport()
                "fun" -> parseFunction()
                "class" -> parseClass()
                else -> parseConstant()
            }
        }
    """.trimIndent()

    "vm.lumi" -> """
        // 虚拟机：执行字节码
        module lumi.vm

        import std.console
        import lumi.bytecode

        class Vm {
            private val stack = []

            fun run(program: Bytecode) {
                for (instruction in program.instructions) {
                    when (instruction.op) {
                        "push" -> stack = stack + instruction.argument
                        "add" -> binary { a, b -> a + b }
                        "mul" -> binary { a, b -> a * b }
                        "print" -> console.println(stack.pop())
                        else -> error("unknown opcode: " + instruction.op)
                    }
                }
            }

            private fun binary(apply: (Int, Int) -> Int) {
                val b = stack.pop()
                val a = stack.pop()
                stack = stack + apply(a, b)
            }
        }
    """.trimIndent()

    else -> """
        // ${fileName}
        module ${fileName.substringBefore('.').replace('-', '_')}

        // 这个文件还没有实现。
    """.trimIndent()
}

object MetroData {

    const val selectedNav = 2

    val bottomActions = listOf("Home", "Share", "View", "Picture")
    const val selectedBottom = 3

    // ---------------------------------------------------------------- 图片
    // 参考图里的图片库保留了照片预览。

    private fun img(name: String, thumb: Int) = MetroTile.image(name, thumb)

    private val pictures: List<MetroTile> = listOf(
        img("cirque", 0), img("dly", 1), img("eye", 2), img("guardians", 3),
        img("hopscotch", 4), img("itsalwaysmay", 5), img("linesaredrawnweverywhere", 6),
        img("madnessstirs", 7), img("muse", 8), img("needleandthread", 9),
        img("sinkbeneath", 10), img("sleepless", 11), img("slowingtime", 12),
        img("squareroot", 13), img("steppingback", 14), img("summerexpedition", 15),
        img("tengri", 16), img("thefeelingsmutual", 17), img("treading", 18),
        img("waiting", 19),
    )

    // ---------------------------------------------------------------- 源码

    private fun code(name: String) = MetroTile.code(name)
    private fun text(name: String, detail: String = "Text document") = MetroTile.text(name, detail)
    private fun cfg(name: String) = MetroTile.config(name)

    private val lumiSrc = MetroTile.folder(
        "src",
        listOf(
            code("main.lumi"), code("lexer.lumi"), code("parser.lumi"),
            code("bytecode.lumi"), code("vm.lumi"), code("stdlib.lumi"),
        ),
    )

    private val lumiQt = MetroTile.folder(
        "native",
        listOf(code("vm.android.lumi"), code("vm.desktop.lumi"), code("vm.wasm.lumi")),
    )

    private val lumiTests = MetroTile.folder(
        "tests",
        listOf(
            code("lexer_test.lumi"), code("parser_test.lumi"),
            code("vm_test.lumi"), code("bytecode_test.lumi"),
        ),
    )

    private val lumiDocs = MetroTile.folder(
        "docs",
        listOf(text("language.md"), text("bytecode.md"), text("embedding.md")),
    )

    private val lumiRepo = MetroTile.folder(
        "Lumi",
        listOf(
            lumiSrc,
            lumiQt,
            lumiTests,
            lumiDocs,
            code("build.lumi"),
            cfg("lumi.toml"),
            text("README.md"),
            text("CHANGELOG.md", "Markdown"),
        ),
    )

    private val compilerRepo = MetroTile.folder(
        "lumi-compiler",
        listOf(
            MetroTile.folder("src", listOf(code("Codegen.kt"), code("Optimizer.kt"), code("Linker.kt"))),
            MetroTile.folder("test", listOf(code("CodegenTest.kt"), code("LinkerTest.kt"))),
            code("build.gradle.kts"),
            cfg("settings.toml"),
        ),
    )

    private val editorRepo = MetroTile.folder(
        "lumi-editor",
        listOf(
            MetroTile.folder(
                "ui",
                listOf(
                    MetroTile.folder("metro", listOf(code("MetroChrome.kt"), code("MetroState.kt"))),
                    MetroTile.folder("editor", listOf(code("CodeEditor.kt"), code("Highlighter.kt"))),
                    code("EditorScreen.kt"),
                ),
            ),
            text("NOTES.md"),
            cfg("lumi.toml"),
        ),
    )

    private val projects = MetroTile.folder(
        "Projects",
        listOf(lumiRepo, compilerRepo, editorRepo, text("index.md")),
    )

    // ---------------------------------------------------------------- 项目卡片

    /**
     * 「项目」页默认展示的项目。
     *
     * 项目只有一层：每个项目直接持有一组文件，编辑器把它们排成标签页。
     * 目录树（[MetroTile]）仍用于侧栏里浏览系统盘那种场合，
     * 但项目不再借用它。
     *
     * 运行时的新增由 [MetroState] 维护的可变列表负责，这里只提供初始内容。
     */
    val defaultProjects: List<MetroProject> = listOf(
        MetroProject(
            name = "Lumi",
            summary = "Lumi 语言的主仓库：词法、语法、字节码与虚拟机。",
            languages = "Kotlin、Lumi",
            updated = "2 小时前",
            accent = Color(0xFF4A9BD8),
            files = listOf(
                lumiFile("main.lumi"),
                lumiFile("lexer.lumi"),
                lumiFile("parser.lumi"),
                lumiFile("bytecode.lumi"),
                lumiFile("vm.lumi"),
                lumiFile("stdlib.lumi"),
            ),
        ),
        MetroProject(
            name = "lumi-compiler",
            summary = "独立编译器：代码生成、优化与链接。",
            languages = "Kotlin、Gradle",
            updated = "昨天",
            accent = Color(0xFF39825A),
            files = listOf(
                lumiFile("Codegen.kt"),
                lumiFile("Optimizer.kt"),
                lumiFile("Linker.kt"),
                lumiFile("build.gradle.kts"),
            ),
        ),
        MetroProject(
            name = "lumi-editor",
            summary = "编辑器界面：Metro 外壳与代码高亮。",
            languages = "Kotlin、TOML",
            updated = "3 天前",
            accent = Color(0xFF7160E8),
            files = listOf(
                lumiFile("MetroChrome.kt"),
                lumiFile("MetroState.kt"),
                lumiFile("CodeEditor.kt"),
                lumiFile("Highlighter.kt"),
            ),
        ),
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

    // ---------------------------------------------------------------- 文档

    private val documents = MetroTile.folder(
        "Documents",
        listOf(
            MetroTile.folder(
                "Specs",
                listOf(
                    text("metro-ui.md"),
                    text("navigation.md"),
                    text("acrylic.md"),
                    text("api-reference.pdf", "PDF document"),
                ),
            ),
            MetroTile.folder(
                "Invoices",
                listOf(
                    text("2026-01.pdf", "PDF document"),
                    text("2026-02.pdf", "PDF document"),
                    text("2026-03.pdf", "PDF document"),
                ),
            ),
            text("meeting-notes.md"),
            text("todo.txt"),
            text("contract.docx", "Word document"),
        ),
    )

    // ---------------------------------------------------------------- 下载

    private val downloads = MetroTile.folder(
        "Downloads",
        listOf(
            MetroTile.archive("lumi-sdk-1.4.0.zip", "ZIP archive 18.2 MB"),
            MetroTile.archive("metro-icons.zip", "ZIP archive 2.4 MB"),
            MetroTile.archive("wallpaper-pack.7z", "7z archive 96 MB"),
            MetroTile.binary("installer.msi", "Windows installer"),
            MetroTile.binary("lumi-vm.exe", "Application 4.1 MB"),
            text("release-notes.pdf", "PDF document"),
            MetroTile.folder(
                "font-pack",
                listOf(
                    MetroTile.binary("SegoeUI.ttf", "TrueType font"),
                    MetroTile.binary("Consolas.ttf", "TrueType font"),
                ),
            ),
        ),
    )

    // ---------------------------------------------------------------- 音乐

    private val music = MetroTile.folder(
        "Music",
        listOf(
            MetroTile.folder(
                "Neon Drift",
                listOf(
                    MetroTile.audio("01 overture.flac", "FLAC 04:12"),
                    MetroTile.audio("02 skyline.flac", "FLAC 03:48"),
                    MetroTile.audio("03 afterglow.flac", "FLAC 05:31"),
                ),
            ),
            MetroTile.folder(
                "Night Lane",
                listOf(
                    MetroTile.audio("01 headlights.mp3", "MP3 03:20"),
                    MetroTile.audio("02 rain.mp3", "MP3 04:05"),
                ),
            ),
            MetroTile.audio("demo-take-3.wav", "WAV 02:58"),
            img("cover.png", 16),
        ),
    )

    // ---------------------------------------------------------------- 视频

    private val videos = MetroTile.folder(
        "Videos",
        listOf(
            MetroTile.folder(
                "Captures",
                listOf(
                    MetroTile.video("2026-10-12 21-04-11.mp4", "MP4 00:42"),
                    MetroTile.video("2026-10-14 18-22-03.mp4", "MP4 01:18"),
                ),
            ),
            MetroTile.video("metro-demo.mp4", "MP4 02:14"),
            MetroTile.video("vm-overview.mkv", "MKV 06:35"),
            MetroTile.video("trailer.mov", "MOV 00:58"),
        ),
    )

    // ---------------------------------------------------------------- 图片目录树

    private val backgrounds = MetroTile.folder(
        "Backgrounds",
        listOf(img("cirque", 0), img("sinkbeneath", 10), img("steppingback", 14), img("summerexpedition", 15)),
    )

    private val cameraRoll = MetroTile.folder("Camera Roll", pictures.take(8))
    private val savedPictures = MetroTile.folder("Saved Pictures", pictures.drop(8).take(6))
    private val screenshots = MetroTile.folder("Screenshots", listOf(img("eye", 2), img("hopscotch", 4)))
    private val people = MetroTile.folder(
        "people",
        listOf(img("muse", 8), img("tengri", 16), img("waiting", 19)),
    )

    private val picturesRoot = MetroTile.folder(
        "Pictures",
        listOf(
            MetroTile.folder("Metroversal", pictures),
            people,
            backgrounds,
            cameraRoll,
            savedPictures,
            screenshots,
        ),
    )

    // ---------------------------------------------------------------- 驱动器

    private val usersLgvp2 = MetroTile.folder(
        "LGVP2",
        listOf(picturesRoot, documents, downloads, music, videos),
    )

    private val cDrive = MetroTile.folder(
        "Local Disk (C:)",
        listOf(
            MetroTile.folder(
                "Program Files",
                listOf(
                    MetroTile.folder(
                        "Lumi",
                        listOf(
                            MetroTile.binary("lumi-vm.exe", "Application"),
                            MetroTile.binary("runtime.dll", "Library"),
                            MetroTile.binary("ui.skia.dll", "Library"),
                        ),
                    ),
                ),
            ),
            MetroTile.folder(
                "Users",
                listOf(
                    usersLgvp2,
                    MetroTile.folder("Public", listOf(text("shared.txt"), img("waiting", 19))),
                ),
            ),
            MetroTile.folder(
                "Windows",
                listOf(
                    MetroTile.folder(
                        "System32",
                        listOf(
                            MetroTile.binary("kernel32.dll", "Library"),
                            MetroTile.binary("shell32.dll", "Library"),
                        ),
                    ),
                    MetroTile.folder("Fonts", listOf(MetroTile.binary("segoeui.ttf", "TrueType font"))),
                ),
            ),
            MetroTile.binary("pagefile.sys", "System file"),
        ),
    )

    private val dDrive = MetroTile.folder(
        "Storage Disk (D:)",
        listOf(
            projects,
            MetroTile.folder(
                "Backups",
                listOf(
                    MetroTile.archive("2026-09.zip", "ZIP archive 240 MB"),
                    MetroTile.archive("2026-10.zip", "ZIP archive 255 MB"),
                ),
            ),
            MetroTile.folder("Media", listOf(videos, music)),
        ),
    )

    private val eDrive = MetroTile.folder(
        "DVD Drive (E:)",
        listOf(MetroTile.folder("VIDEO_TS", listOf(MetroTile.video("VTS_01_1.VOB", "VOB 1.0 GB")))),
    )

    // ---------------------------------------------------------------- 其他

    private val quickAccess = MetroTile.folder(
        "Quick access",
        listOf(picturesRoot, documents, downloads, projects, music),
    )

    private val oneDrive = MetroTile.folder(
        "OneDrive",
        listOf(
            MetroTile.folder("Documents", listOf(text("shared_notes.md"), cfg("sync.toml"))),
            MetroTile.folder("Pictures", pictures.take(6)),
            MetroTile.folder("Projects", listOf(lumiRepo)),
        ),
    )

    private val network = MetroTile.folder(
        "Network",
        listOf(
            MetroTile.folder("NAS-01", listOf(MetroTile.folder("Media", listOf(videos)))),
            MetroTile.folder("OFFICE-PC", listOf(MetroTile.folder("Shared", listOf(text("plan.md"))))),
        ),
    )

    private val thisPc = MetroTile.folder("This PC", listOf(cDrive, dDrive, eDrive))

    /**
     * 侧栏条目：一个页面、它的图标，以及该页打开时的初始位置。
     *
     * 名称取自 [page]，位置自带层级，因此条目只是把两者摆在一起，
     * 增删页面时不会出现名字与内容错位。
     */
    data class MetroNavItem(
        val page: MetroPage,
        val icon: ImageVector,
        val location: MetroLocation,
    ) {
        val label: String get() = page.title
    }

    /** 侧栏里按顺序排列的页面；「设置」不在此列，它被钉在面板最下方。 */
    val navItems: List<MetroNavItem> = listOf(
        MetroNavItem(
            MetroPage.Projects,
            MetroIcons.Folder,
            MetroLocation.root("项目", projects.children),
        ),
        MetroNavItem(
            MetroPage.Editor,
            MetroIcons.FileCode,
            MetroLocation.root("编辑器", lumiRepo.children),
        ),
        MetroNavItem(
            MetroPage.StartMenu,
            MetroIcons.Monitor,
            MetroLocation.root("开始菜单", pictures),
        ),
        MetroNavItem(
            MetroPage.About,
            MetroIcons.Computer,
            MetroLocation.root("关于", emptyList()),
        ),
    )

    /** 固定在面板最下方的「设置」。 */
    val settingsNav: MetroNavItem = MetroNavItem(
        MetroPage.Settings,
        MetroIcons.Settings,
        MetroLocation.root("设置", emptyList()),
    )

    /** 按页面查侧栏条目；未知页面退回第一项。 */
    fun navItemFor(page: MetroPage): MetroNavItem =
        (navItems + settingsNav).firstOrNull { it.page == page } ?: navItems.first()
}
