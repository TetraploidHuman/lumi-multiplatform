package org.tetraploid.lumimultiplatform

/**
 * Web 的持久化实现：写在浏览器的 `localStorage` 里。
 *
 * 这是 Web 上最合适的默认选择：
 * - 同步 API，与 expect 声明一致，编辑器每次改动都能立即落盘；
 * - 按源（origin）隔离，用户刷新页面、关掉标签页后数据仍在；
 * - 容量约 5MB，对几份源码绰绰有余。
 *
 * 局限要说清楚：清空浏览器数据或换浏览器就没了。
 * 真要做「本地文件夹」那种级别的持久化，需要 File System Access API
 * （仅 Chromium 支持）或 IndexedDB，后者仍是浏览器沙箱内的存储，
 * 只有前者能落到用户真正看得见的目录。
 *
 * Kotlin/Wasm 通过 `kotlinx.browser.localStorage` 访问，失败时静默返回 null，
 * 隐私模式下 localStorage 会被禁用。
 */
actual object ProjectStorage {

    private const val PREFIX = "lumi.project."

    actual fun read(key: String): String? =
        runCatching { kotlinx.browser.localStorage.getItem(PREFIX + key) }.getOrNull()

    actual fun write(key: String, value: String) {
        runCatching { kotlinx.browser.localStorage.setItem(PREFIX + key, value) }
    }

    actual fun remove(key: String) {
        runCatching { kotlinx.browser.localStorage.removeItem(PREFIX + key) }
    }

    actual fun keys(prefix: String): List<String> {
        val storage = runCatching { kotlinx.browser.localStorage }.getOrNull() ?: return emptyList()
        val result = mutableListOf<String>()
        for (i in 0 until storage.length) {
            val key = storage.key(i) ?: continue
            if (key.startsWith(PREFIX + prefix)) result += key.removePrefix(PREFIX)
        }
        return result
    }
}
