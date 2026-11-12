package org.tetraploid.lumimultiplatform.ui.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.tetraploid.lumimultiplatform.ui.design.LumiThemeMode

/**
 * 一个打开的文档。path 用于面包屑，最后一段是文件名。
 */
class LumiDocument(
    val id: String,
    val path: List<String>,
    initialText: String,
) {
    val name: String = path.lastOrNull() ?: id

    var text by mutableStateOf(initialText)
    var savedText by mutableStateOf(initialText)

    val isDirty: Boolean get() = text != savedText

    fun markSaved() {
        savedText = text
    }
}

/**
 * 输出级别，决定日志行首符号和颜色。
 */
enum class LumiLogLevel { Info, Success, Warning, Error }

data class LumiLogLine(
    val level: LumiLogLevel,
    val text: String,
)

/**
 * 编译/运行结果。真正实现由 Lumi 的 KMP 虚拟机提供，
 * UI 只消费这个最小的契约。
 */
sealed interface LumiToolResult {
    data class Success(val output: List<String>) : LumiToolResult
    data class Failure(val message: String, val diagnostics: List<LumiDiagnostic> = emptyList()) : LumiToolResult
}

data class LumiDiagnostic(
    val level: LumiLogLevel,
    val message: String,
    val file: String? = null,
    val line: Int? = null,
    val column: Int? = null,
)

/**
 * 与 Lumi 工具链的桥接点。等虚拟机接进来时提供一个实现即可，
 * UI 层完全不需要改动。
 */
interface LumiToolchain {
    suspend fun compile(source: String, fileName: String): LumiToolResult
    suspend fun run(source: String, fileName: String): LumiToolResult

    companion object {
        /** 在虚拟机接入前使用的占位实现，保证界面可用。 */
        val Placeholder: LumiToolchain = object : LumiToolchain {
            override suspend fun compile(source: String, fileName: String): LumiToolResult =
                LumiToolResult.Failure(
                    "尚未连接 Lumi 工具链：请用 LumiToolchain 的实现替换当前占位。",
                )

            override suspend fun run(source: String, fileName: String): LumiToolResult =
                LumiToolResult.Failure(
                    "尚未连接 Lumi 虚拟机：请用 LumiToolchain 的实现替换当前占位。",
                )
        }
    }
}

/**
 * 编辑器状态：文档、当前页、输出缓冲、面板可见性、主题设置。
 * 通过 [rememberLumiEditorState] 创建，避免在 Composable 里散落状态。
 */
@Stable
class LumiEditorState(
    initialDocuments: List<LumiDocument>,
    val toolchain: LumiToolchain = LumiToolchain.Placeholder,
    private val scope: CoroutineScope,
) {
    val documents = mutableStateListOf<LumiDocument>().apply { addAll(initialDocuments) }
    var activeDocumentId by mutableStateOf(initialDocuments.firstOrNull()?.id)

    val output = mutableStateListOf<LumiLogLine>()
    val problems = mutableStateListOf<LumiDiagnostic>()
    val bytecode = mutableStateListOf<String>()
    val vmLog = mutableStateListOf<LumiLogLine>()

    var outputChannel by mutableStateOf(LumiOutputChannel.Output)
    var isOutputVisible by mutableStateOf(true)

    /** 桌面/中屏下导航窗格是否停靠显示。 */
    var isNavVisible by mutableStateOf(true)

    /** 紧凑布局下的抽屉状态，默认关闭。 */
    var isDrawerOpen by mutableStateOf(false)

    var themeMode by mutableStateOf(LumiThemeMode.System)
    var accentHex by mutableStateOf<Long?>(null)

    var isBusy by mutableStateOf(false)
        private set

    var lastRunSummary by mutableStateOf<String?>(null)
        private set

    val activeDocument: LumiDocument?
        get() = documents.firstOrNull { it.id == activeDocumentId }

    internal fun beginWork() {
        isBusy = true
    }

    internal fun endWork() {
        isBusy = false
    }

    fun open(document: LumiDocument) {
        if (documents.none { it.id == document.id }) documents += document
        activeDocumentId = document.id
    }

    fun close(id: String) {
        val index = documents.indexOfFirst { it.id == id }
        if (index < 0) return
        documents.removeAt(index)
        // 关掉当前页时，优先选中同一位置的下一份，否则退回最后一份。
        if (activeDocumentId == id) {
            activeDocumentId = documents.getOrNull(index)?.id ?: documents.lastOrNull()?.id
        }
    }

    fun saveActive() {
        val document = activeDocument ?: return
        document.markSaved()
        appendLog(LumiLogLevel.Success, "已保存 ${document.name}")
    }

    fun appendLog(level: LumiLogLevel, text: String, channel: LumiOutputChannel = outputChannel) {
        when (channel) {
            LumiOutputChannel.Output -> output += LumiLogLine(level, text)
            LumiOutputChannel.Problems -> problems += LumiDiagnostic(level, text)
            LumiOutputChannel.Bytecode -> bytecode += text
            LumiOutputChannel.VmLog -> vmLog += LumiLogLine(level, text)
        }
    }

    fun clearOutput() {
        listOf(output, problems, bytecode, vmLog).forEach { it.clear() }
        lastRunSummary = null
    }

    /** 当前是否可以做一次编译或运行：有活动文档且不在忙碌中。 */
    val canRun: Boolean get() = activeDocument != null && !isBusy

    /**
     * 编译与运行共用的启动管线：后台执行、消费结果、结束时收起忙碌态。
     *
     * 两者只差动词和调用哪个工具链函数，因此收成一个私有入口；
     * 外部只看到 [runActive] 与 [compileActive] 两个动作。
     */
    private fun invoke(verb: String, action: suspend LumiToolchain.(LumiDocument) -> LumiToolResult) {
        val document = activeDocument?.takeIf { !isBusy } ?: return
        beginWork()
        scope.launch {
            try {
                consume(toolchain.action(document), verb)
            } finally {
                endWork()
            }
        }
    }

    fun runActive() = invoke("运行") { run(it.text, it.name) }

    fun compileActive() = invoke("编译") { compile(it.text, it.name) }

    /** 把一次编译/运行结果并入输出面板，并把摘要写进状态栏。 */
    fun consume(result: LumiToolResult, verb: String) {
        lastRunSummary = when (result) {
            is LumiToolResult.Success -> {
                output += LumiLogLine(LumiLogLevel.Success, "$verb 完成")
                output += result.output.map { LumiLogLine(LumiLogLevel.Info, it) }
                "$verb 完成"
            }

            is LumiToolResult.Failure -> {
                output += LumiLogLine(LumiLogLevel.Error, "$verb 失败：${result.message}")
                problems.clear()
                problems += result.diagnostics
                result.diagnostics.size
                    .takeIf { it > 0 }
                    ?.let { "$verb 失败 · $it 条诊断" }
                    ?: "$verb 失败"
            }
        }
    }
}

enum class LumiOutputChannel(val title: String) {
    Output("输出"),
    Problems("问题"),
    Bytecode("字节码"),
    VmLog("VM 日志"),
}

/**
 * 示例文档：展示 Metro 语法配色。关键字清单待用户提供后再丰富。
 */
private val SampleSource = """
// Lumi 示例：在高亮规则接入前，仅演示注释/字符串/数字的配色
module main

import std.console

const greeting = "Hello, Windows 10 Mobile"

fun main() {
    console.println(greeting)
    val samples = [0x1F, 42, 3.14, 1_000]
    for (value in samples) {
        console.println("value = " + value)
    }
}
""".trimIndent()

@Composable
fun rememberLumiEditorState(
    toolchain: LumiToolchain = LumiToolchain.Placeholder,
): LumiEditorState {
    val scope = rememberCoroutineScope()
    return remember(toolchain, scope) {
        LumiEditorState(
            initialDocuments = listOf(
                LumiDocument(
                    id = "main.lumi",
                    path = listOf("Lumi Samples", "src", "main.lumi"),
                    initialText = SampleSource,
                ),
                LumiDocument(
                    id = "util.lumi",
                    path = listOf("Lumi Samples", "src", "util.lumi"),
                    initialText = "module util\n\nfun twice(value: Int): Int = value * 2\n",
                ),
            ),
            toolchain = toolchain,
            scope = scope,
        )
    }
}
