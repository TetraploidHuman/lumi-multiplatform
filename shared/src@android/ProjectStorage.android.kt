package org.tetraploid.lumimultiplatform

import android.content.Context

/**
 * Android 的持久化实现：写在应用私有的 `filesDir` 下。
 *
 * 与 JVM 的区别只在目录来源：桌面取用户目录，Android 取应用沙箱。
 * 文件格式与 JVM 保持一致（转义后的 key→value 行式文件），
 * 因此解析逻辑是对称的。
 *
 * [context] 由宿主在启动时通过 [installAndroidContext] 注入；
 * 注入前调用读写只会得到空结果，不会崩溃。
 */
actual object ProjectStorage {

    private var appContext: Context? = null

    /** 宿主在 `Application.onCreate` 或 `Activity.onCreate` 里调用一次。 */
    fun install(context: Context) {
        appContext = context.applicationContext
    }

    private val store: java.io.File?
        get() = appContext?.let { java.io.File(it.filesDir, "projects.txt") }

    actual fun read(key: String): String? = load()[key]

    actual fun write(key: String, value: String) {
        save(load() + (key to value))
    }

    actual fun remove(key: String) {
        save(load() - key)
    }

    actual fun keys(prefix: String): List<String> = load().keys.filter { it.startsWith(prefix) }

    private fun load(): Map<String, String> {
        val file = store ?: return emptyMap()
        if (!file.isFile) return emptyMap()
        return runCatching {
            file.readLines()
                .filter { it.contains('\t') }
                .associate { line ->
                    val index = line.indexOf('\t')
                    line.substring(0, index) to unescape(line.substring(index + 1))
                }
        }.getOrDefault(emptyMap())
    }

    private fun save(entries: Map<String, String>) {
        val file = store ?: return
        runCatching {
            file.writeText(
                entries.entries.joinToString("\n") { (key, value) -> "$key\t${escape(value)}" },
            )
        }
    }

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
