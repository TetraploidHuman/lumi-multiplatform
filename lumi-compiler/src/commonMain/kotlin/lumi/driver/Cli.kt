package lumi.driver

import lumi.ast.AstModule
import lumi.ast.printAstModule
import lumi.core.BUILTIN_IDS
import lumi.core.CoreProgram
import lumi.core.printCore
import lumi.diag.Diags
import lumi.diag.SourceFile
import lumi.parse.parseModule
import lumi.platform.Console
import lumi.platform.FileSystem
import lumi.sema.Ty
import lumi.sema.buildPrelude
import lumi.sema.checkProgram
import lumi.sema.preludeRuntimeNames
import lumi.vm.VmCodeLimit
import lumi.vm.compile
import lumi.vm.disassemble

/**
 * 驱动需要的一切：控制台与文件系统。
 *
 * 这是一个纯数据记录，随参数逐层传递——没有「命令对象」在背后记状态，
 * 因此同一组函数可以在测试里用内存实现反复调用。
 */
data class Driver(val io: Console, val fs: FileSystem)

/** Lumi 命令行驱动。所有输出都走 [Driver.io]，因此能在测试里完整捕获。 */
fun runCli(args: List<String>, driver: Driver): Int {
    if (args.isEmpty()) {
        printUsage(driver)
        return 2
    }
    return when (val command = args[0]) {
        "parse" -> parseCommand(args.drop(1), driver)
        "check" -> checkCommand(args.drop(1), driver)
        "core" -> coreCommand(args.drop(1), driver)
        "bytecode" -> bytecodeCommand(args.drop(1), driver)
        "run" -> runCommand(args.drop(1), driver)
        "doctor" -> doctorCommand(driver)
        "version", "--version" -> {
            driver.io.writeLine(VERSION)
            0
        }
        "help", "--help", "-h" -> {
            printUsage(driver)
            0
        }
        else -> {
            driver.io.errorLine("未知命令：$command")
            printUsage(driver)
            2
        }
    }
}

/** 核对前奏名表与 [Builtin] 是否一一对应。两端实现靠枚举穷尽，不再各维护一份名字。 */
private fun doctorCommand(driver: Driver): Int {
    val gaps = builtinCoverageGaps()
    if (gaps.isEmpty()) {
        driver.io.writeLine("ok")
        return 0
    }
    for (line in gaps) driver.io.errorLine(line)
    return 1
}

/** 返回空表示对齐；否则是可读的缺口说明。 */
fun builtinCoverageGaps(): List<String> {
    val prelude = buildPrelude(Ty())
    val expected = preludeRuntimeNames(prelude)
    val ids = BUILTIN_IDS
    val missing = (expected - ids).sorted()
    val extra = (ids - expected).sorted()
    return buildList {
        if (missing.isNotEmpty()) add("内建枚举缺少：${missing.joinToString(", ")}")
        if (extra.isNotEmpty()) add("内建枚举多出（前奏/降级未声明）：${extra.joinToString(", ")}")
    }
}

// ---------------------------------------------------------------- 命令
//
// 四个命令的前半段完全一样：读源码 → 词法语法 → 类型检查。这一段收在 [analyze] 里，
// 各命令只负责「拿结果做什么」和自己的一行用法提示。

/** 只跑词法 + 语法，打印语法树。用于观察前端产出、也便于定位语法问题。 */
private fun parseCommand(paths: List<String>, driver: Driver): Int {
    if (paths.isEmpty()) return usage(driver, "parse")
    val (sources, afterLoad) = loadSources(paths, Diags(), driver)
    val (parsed, diags) = parseAll(sources, afterLoad)
    for (p in parsed) {
        val module = p.module ?: continue
        driver.io.writeLine(";; ${p.source.name}")
        driver.io.writeLine(printAstModule(module))
    }
    report(diags, driver)
    return if (parsed.any { it.module == null } || diags.hasErrors) 1 else 0
}

/** 词法 + 语法 + 类型检查，不产出任何可执行结果。 */
private fun checkCommand(paths: List<String>, driver: Driver): Int {
    if (paths.isEmpty()) return usage(driver, "check")
    val (program, diags) = analyze(paths, driver)
    report(diags, driver)
    val checked = program ?: return 1
    driver.io.writeLine("检查通过：${checked.moduleNames.joinToString(", ")}，共 ${checked.globals.size} 个顶层定义。")
    return 0
}

/** 类型检查后交给选定的执行器执行（§9）。 */
private fun runCommand(args: List<String>, driver: Driver): Int {
    var backendName = DEFAULT_BACKEND
    val paths = ArrayList<String>()
    for (arg in args) {
        when {
            arg.startsWith("--backend=") -> backendName = arg.removePrefix("--backend=")
            arg.startsWith("--") -> {
                driver.io.errorLine("未知选项：$arg（run 只支持 --backend=NAME）")
                return 2
            }
            else -> paths.add(arg)
        }
    }
    if (paths.isEmpty()) return usage(driver, "run", " [--backend=$DEFAULT_BACKEND]")
    val backend = createBackend(backendName)
    if (backend == null) {
        driver.io.errorLine("未知后端：$backendName（当前可用：${KNOWN_BACKENDS.joinToString(", ")}）")
        return 2
    }
    val (program, diags) = analyze(paths, driver)
    report(diags, driver)
    val checked = program ?: return 1
    if (checked.entryGlobal == null) {
        driver.io.errorLine("没有找到入口 `val main = { … }`（§2.2）")
        return 1
    }
    return backend.execute(checked, driver.io)
}

/** 打印类型化并脱糖之后的 Core IR。 */
private fun coreCommand(paths: List<String>, driver: Driver): Int {
    if (paths.isEmpty()) return usage(driver, "core")
    val (program, diags) = analyze(paths, driver)
    report(diags, driver)
    val checked = program ?: return 1
    driver.io.writeLine(printCore(checked))
    return 0
}

/** 编译到寄存器字节码并反汇编（不执行）。 */
private fun bytecodeCommand(paths: List<String>, driver: Driver): Int {
    if (paths.isEmpty()) return usage(driver, "bytecode")
    val (program, diags) = analyze(paths, driver)
    report(diags, driver)
    val checked = program ?: return 1
    val code = try {
        compile(checked)
    } catch (limit: VmCodeLimit) {
        driver.io.errorLine("字节码编译失败：${limit.message}")
        return 1
    }
    driver.io.writeLine(disassemble(code))
    return 0
}

// ---------------------------------------------------------------- 输入

/** 一个源文件的解析结果；[module] 为 null 表示这个文件没能解析出完整的模块。 */
private class Parsed(val source: SourceFile, val module: AstModule?)

/** 一次「读源码 → 词法语法 → 类型检查」的结果；[program] 为 null 表示检查失败。 */
private data class Analysis(val program: CoreProgram?, val diags: Diags)

/**
 * 读源码 → 词法语法 → 类型检查。`parse` 之外的命令共用这条前奏。
 *
 * 返回 [checkProgram] 的原样结果：降级后的程序（出错时为 null）与全部诊断。
 */
private fun analyze(paths: List<String>, driver: Driver): Analysis {
    val (sources, afterLoad) = loadSources(paths, Diags(), driver)
    val (parsed, afterParse) = parseAll(sources, afterLoad)
    val (program, diags) = checkProgram(parsed.mapNotNull { it.module }, afterParse)
    return Analysis(program, diags)
}

/** 逐文件解析。保留 [Parsed.source]，因为 `lumi parse` 要按文件名分节打印。 */
private fun parseAll(sources: List<SourceFile>, diags: Diags): Pair<List<Parsed>, Diags> {
    var ds = diags
    val out = ArrayList<Parsed>()
    for (source in sources) {
        val (module, afterParse) = parseModule(source, ds)
        ds = afterParse
        out.add(Parsed(source, module))
    }
    return out to ds
}

/** 有诊断就打印到标准错误。 */
private fun report(diags: Diags, driver: Driver) {
    if (diags.isNotEmpty) driver.io.errorLine(diags.render())
}

/** 参数不够时的统一用法提示。 */
private fun usage(driver: Driver, command: String, options: String = ""): Int {
    driver.io.errorLine("用法：lumi $command$options <文件或目录>...")
    return 2
}

private fun loadSources(paths: List<String>, diags: Diags, driver: Driver): Pair<List<SourceFile>, Diags> {
    var ds = diags
    val sources = ArrayList<SourceFile>()
    for (path in paths) {
        val files = driver.fs.collectSources(path)
        if (files.isEmpty()) {
            ds = ds.error("找不到可编译的 .lm 源文件：$path")
            continue
        }
        for (file in files) {
            val text = driver.fs.readText(file)
            if (text == null) {
                ds = ds.error("无法读取文件：$file")
                continue
            }
            sources.add(SourceFile(file, text))
        }
    }
    return sources to ds
}

private fun printUsage(driver: Driver) {
    driver.io.writeLine(
        """
        Lumi 语言工具链

        用法：lumi <命令> [参数...]

        命令：
          parse <路径>...   只做词法与语法分析，打印语法树
          check <路径>...   完整类型检查，不执行
          core  <路径>...   打印类型化后的 Core IR
          bytecode <路径>... 编译到寄存器字节码并反汇编
          run   <路径>...   类型检查后交给后端执行（--backend=NAME，默认 tree-walk）
          doctor            核对前奏名表与内建枚举是否对齐
          version           显示版本

        路径可以是单个 .lm 文件，也可以是包含源文件的目录。
        """.trimIndent()
    )
}

const val VERSION = "LumiLite 0.2.0 (Lumi 语言 v0.2)"
