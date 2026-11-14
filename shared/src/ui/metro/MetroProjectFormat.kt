package org.tetraploid.lumimultiplatform.ui.metro

/**
 * 项目的导入／导出格式。
 *
 * 用一个极简的行式格式而不是 JSON：项目只有「名字 + 若干文件」，
 * 手写解析器比引入序列化库更轻，出错时也能给出可读的原因。
 *
 * 格式（每行一条记录，字段用制表符分隔）：
 *
 * ```
 * lumi-project	1
 * name	我的项目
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

/** 导出结果的魔数行，导入时用来确认文件类型。 */
private const val MAGIC = "lumi-project"

/** 当前格式版本；将来改格式时用它判断兼容性。 */
private const val VERSION = "1"

/** 一个可以导入导出的项目快照。 */
data class ProjectSnapshot(
    val name: String,
    val files: List<FileSnapshot>,
)

data class FileSnapshot(val name: String, val source: String)

/** 把一个项目序列化成可分享的文本。 */
fun encodeProject(project: MetroProject): String = buildString {
    append(MAGIC).append('\t').append(VERSION).append('\n')
    append("name").append('\t').append(project.name).append('\n')
    project.files.forEach { file ->
        append("file").append('\t').append(file.name).append('\n')
        append(file.source)
        // 内容末尾补一个换行，下一段才能从行首开始。
        if (!file.source.endsWith('\n')) append('\n')
    }
}

/**
 * 解析导入的文本。
 *
 * 返回 [Result] 而不是抛异常：导入是用户操作，格式不对应该给一句说明，
 * 而不是让界面崩掉。
 */
fun decodeProject(text: String): Result<ProjectSnapshot> {
    val lines = text.split('\n')
    if (lines.isEmpty()) return Result.failure(IllegalArgumentException("文件是空的"))

    val header = lines.first().split('\t')
    if (header.firstOrNull() != MAGIC) {
        return Result.failure(IllegalArgumentException("不是 Lumi 项目文件"))
    }
    if (header.getOrNull(1) != VERSION) {
        return Result.failure(IllegalArgumentException("不支持的版本：${header.getOrNull(1)}"))
    }

    var name: String? = null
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
        when {
            line.startsWith("name\t") && name == null ->
                name = line.removePrefix("name\t")

            line.startsWith("file\t") -> {
                flush()
                currentName = line.removePrefix("file\t")
            }

            currentName != null -> {
                if (currentSource.isNotEmpty()) currentSource.append('\n')
                currentSource.append(line)
            }
            // 文件块之外的散行直接忽略，容忍手工编辑留下的空行。
        }
    }
    flush()

    val projectName = name?.trim().orEmpty()
    if (projectName.isEmpty()) return Result.failure(IllegalArgumentException("缺少项目名"))
    if (files.isEmpty()) return Result.failure(IllegalArgumentException("项目里没有文件"))

    return Result.success(ProjectSnapshot(projectName, files))
}

/**
 * 名字里不能出现制表符与换行——它们是格式的分隔符，混进来会把文件写坏。
 */
fun isExportableName(name: String): Boolean =
    name.isNotBlank() && '\t' !in name && '\n' !in name
