package org.tetraploid.lumimultiplatform

import java.io.File

/**
 * JVM 的持久化实现：写在用户目录下的一个纯文本文件里。
 *
 * 用一个「key=value」行式文件而不是多个文件：项目数量很小，
 * 集中在一处便于整体排查，也避免了跨平台文件路径的差异。
 * 内容经过转义，因此源码里的换行不会破坏格式。
 */
actual object ProjectStorage {

    private val store: File by lazy {
        File(System.getProperty("user.home"), ".lumi-multiplatform/projects.txt").apply {
            parentFile?.mkdirs()
        }
    }

    actual fun read(key: String): String? = load()[key]

    actual fun write(key: String, value: String) {
        val entries = load() + (key to value)
        save(entries)
    }

    actual fun remove(key: String) {
        save(load() - key)
    }

    actual fun keys(prefix: String): List<String> =
        load().keys.filter { it.startsWith(prefix) }

    /** 读出整张表；文件不存在或读失败时返回空表，而不是抛异常。 */
    private fun load(): Map<String, String> {
        if (!store.isFile) return emptyMap()
        return runCatching {
            store.readLines()
                .filter { it.contains('\t') }
                .associate { line ->
                    val index = line.indexOf('\t')
                    line.substring(0, index) to unescape(line.substring(index + 1))
                }
        }.getOrDefault(emptyMap())
    }

    private fun save(entries: Map<String, String>) {
        runCatching {
            store.parentFile?.mkdirs()
            store.writeText(
                entries.entries.joinToString("\n") { (key, value) -> "$key\t${escape(value)}" },
            )
        }
    }

    // 把换行与制表符换成转义序列，值是单行的，行式存储才安全。
    private fun escape(value: String): String = value
        .replace("\\", "\\\\")
        .replace("\n", "\\n")
        .replace("\t", "\\t")

    private fun unescape(value: String): String {
        val builder = StringBuilder(value.length)
        var index = 0
        while (index < value.length) {
            val char = value[index]
            if (char == '\\' && index + 1 < value.length) {
                when (value[index + 1]) {
                    'n' -> builder.append('\n')
                    't' -> builder.append('\t')
                    '\\' -> builder.append('\\')
                    else -> builder.append(value[index + 1])
                }
                index += 2
            } else {
                builder.append(char)
                index++
            }
        }
        return builder.toString()
    }
}
