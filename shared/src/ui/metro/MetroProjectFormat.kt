package org.tetraploid.lumimultiplatform.ui.metro

/**
 * 项目的存储与交换格式。
 *
 * 用极简的行式格式而不是 JSON：一个项目就是「几行元信息 + 若干文件」，
 * 手写解析器比引入序列化库更轻，出错时也能给出可读的原因。
 *
 * 同一个格式同时承担两件事：
 *
 * 1. **落盘**（[encodeProject] / [decodeProject]），每个项目一条记录；
 * 2. **导入导出**（同两个函数），文本直接贴给人看。
 *
 * 复用一套格式的好处是不会出现「存档能读、导出却读不回」这种事。
 *
 * 格式（每行一条记录，字段用制表符分隔）：
 *
 * ```
 * lumi-project	2
 * name	我的项目
 * summary	一句话说明
 * languages	Lumi
 * accent	-16547368
 * updated	1763200000000
 * file	main.lumi
 * module Main
 * val main = { ... }
 * file	lexer.lumi
 * ...
 * ```
 *
 * `file` 行之后紧跟该文件的完整内容，直到下一个 `file` 行或末尾。
 * 换行在内容里原样保留，因此多行源码不需要转义。
 */

/** 格式标识行，读取时用来确认文件类型。 */
private const val MAGIC = "lumi-project"

/**
 * 当前格式版本。
 *
 * v1 只有名字与文件；v2 加了说明、语言、强调色与时间戳。
 * 读取时两个版本都接受——旧存档不能因为升版本就读不回来。
 */
private const val VERSION = "2"

/** 供调用方判断「这条记录是否已经是当前版本」，避免重复迁移。 */
internal const val FORMAT_MAGIC: String = MAGIC
internal const val FORMAT_VERSION: String = VERSION

/** v1 的版本号，仅用于兼容读取。 */
private const val VERSION_V1 = "1"

/** 一个可以落盘、也可以导入导出的项目快照。 */
data class ProjectSnapshot(
    val name: String,
    val files: List<FileSnapshot>,
    val summary: String = "",
    val languages: String = "",
    /** 强调色的 ARGB 值；null 表示文本没带这个字段，由调用方按顺序分配。 */
    val accent: Long? = null,
    /** 最近改动时间戳；null 表示文本没带，按「现在」处理。 */
    val updatedAt: Long? = null,
)

data class FileSnapshot(val name: String, val source: String)

/** 把一个项目序列化成可落盘、可分享的文本。 */
fun encodeProject(project: MetroProject): String = buildString {
    append(MAGIC).append('\t').append(VERSION).append('\n')
    append("name").append('\t').append(project.name).append('\n')
    if (project.summary.isNotEmpty()) {
        append("summary").append('\t').append(project.summary).append('\n')
    }
    if (project.languages.isNotEmpty()) {
        append("languages").append('\t').append(project.languages).append('\n')
    }
    append("accent").append('\t').append(project.accent.toArgbLong()).append('\n')
    append("updated").append('\t').append(project.updatedAt).append('\n')
    project.files.forEach { file ->
        append("file").append('\t').append(file.name).append('\n')
        append(file.source)
        // 内容末尾补一个换行，下一段才能从行首开始。
        if (!file.source.endsWith('\n')) append('\n')
    }
}

/**
 * 解析文本（落盘记录与导入文本共用）。
 *
 * 返回 [Result] 而不是抛异常：内容可能来自用户粘贴，格式不对应该给一句说明，
 * 而不是让界面崩掉。
 */
fun decodeProject(text: String): Result<ProjectSnapshot> {
    val lines = text.split('\n')
    if (lines.isEmpty()) return Result.failure(IllegalArgumentException("文件是空的"))

    val header = lines.first().split('\t')
    if (header.firstOrNull() != MAGIC) {
        return Result.failure(IllegalArgumentException("不是 Lumi 项目文件"))
    }
    val version = header.getOrNull(1)
    if (version != VERSION && version != VERSION_V1) {
        return Result.failure(IllegalArgumentException("不支持的版本：$version"))
    }

    var name: String? = null
    var summary = ""
    var languages = ""
    var accent: Long? = null
    var updatedAt: Long? = null
    val files = mutableListOf<FileSnapshot>()
    var currentName: String? = null
    val currentSource = StringBuilder()

    /** 把正在累积的文件收尾。 */
    fun flush() {
        val fileName = currentName ?: return
        files += FileSnapshot(fileName, currentSource.toString().trimEnd('\n'))
        currentName = null
        currentSource.clear()
    }

    lines.drop(1).forEach { line ->
        // 一旦进入某个文件块，后续所有行都是它的正文；
        // 内容里恰好出现 "name\t" 这样的字样也不该被当成元信息。
        if (currentName != null) {
            if (line.startsWith("file\t")) {
                flush()
                currentName = line.removePrefix("file\t")
            } else {
                if (currentSource.isNotEmpty()) currentSource.append('\n')
                currentSource.append(line)
            }
            return@forEach
        }

        when {
            line.startsWith("name\t") -> name = line.removePrefix("name\t")
            line.startsWith("summary\t") -> summary = line.removePrefix("summary\t")
            line.startsWith("languages\t") -> languages = line.removePrefix("languages\t")
            line.startsWith("accent\t") -> accent = line.removePrefix("accent\t").toLongOrNull()
            line.startsWith("updated\t") -> updatedAt = line.removePrefix("updated\t").toLongOrNull()
            line.startsWith("file\t") -> currentName = line.removePrefix("file\t")
            // 其余散行忽略，容忍手工编辑留下的空行。
        }
    }
    flush()

    val projectName = name?.trim().orEmpty()
    if (projectName.isEmpty()) return Result.failure(IllegalArgumentException("缺少项目名"))
    // 空项目是合法的：新建项目默认没有文件，存档必须能读回这种状态，
    // 否则「刚建的项目重启后消失」。只有导入时才要求有文件（见 confirmImport）。

    return Result.success(
        ProjectSnapshot(
            name = projectName,
            files = files,
            summary = summary,
            languages = languages,
            accent = accent,
            updatedAt = updatedAt,
        ),
    )
}

/**
 * 名字里不能出现制表符与换行——它们是格式的分隔符，混进来会把记录写坏。
 */
fun isExportableName(name: String): Boolean =
    name.isNotBlank() && '\t' !in name && '\n' !in name

/** 单个项目的存储 key。 */
fun projectStorageKey(name: String): String = "project/$name"
