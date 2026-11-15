package org.tetraploid.lumimultiplatform.ui.metro

import org.tetraploid.lumimultiplatform.ProjectStorage

/**
 * 项目存档的读写口子。
 *
 * [MetroState] 不直接调用 [ProjectStorage]，而是依赖这个接口，有两个原因：
 *
 * 1. **测试隔离**：真实存储写在用户目录／localStorage 里，是全局的。
 *    如果状态层直接用它，测试之间会互相看到对方留下的项目，
 *    出现「上一次跑残留了一个 demo 项目」这种莫名其妙的失败。
 *    测试里注入 [InMemoryProjectStore] 即可互不干扰。
 * 2. **将来换存储**：接入真实文件系统或云端时，只换实现，状态层不动。
 *
 * 这和后端 `lumi.platform.Console` 的思路一致：差异来自「谁提供」，
 * 而不是「跑在哪个平台」，因此用注入而不是 `expect`/`actual`。
 */
interface ProjectStore {
    /** 读取一条记录；不存在或读取失败时返回 null。 */
    fun read(key: String): String?

    /** 写入一条记录（覆盖）。 */
    fun write(key: String, value: String)

    /** 删除一条记录；不存在时静默忽略。 */
    fun remove(key: String)

    /** 列出以 [prefix] 开头的全部 key，用于启动时重建项目列表。 */
    fun keys(prefix: String): List<String>
}

/**
 * 生产实现：直接转发到各平台的 [ProjectStorage]。
 */
object PlatformProjectStore : ProjectStore {
    override fun read(key: String): String? = ProjectStorage.read(key)
    override fun write(key: String, value: String) = ProjectStorage.write(key, value)
    override fun remove(key: String) = ProjectStorage.remove(key)
    override fun keys(prefix: String): List<String> = ProjectStorage.keys(prefix)
}

/**
 * 内存实现：测试用，也在需要「临时试用」的场合使用。
 *
 * 内部用普通 [MutableMap]，不做任何持久化——进程结束即消失，
 * 这正是测试需要的语义。
 */
class InMemoryProjectStore(initial: Map<String, String> = emptyMap()) : ProjectStore {
    private val entries = initial.toMutableMap()

    override fun read(key: String): String? = entries[key]

    override fun write(key: String, value: String) {
        entries[key] = value
    }

    override fun remove(key: String) {
        entries.remove(key)
    }

    override fun keys(prefix: String): List<String> =
        entries.keys.filter { it.startsWith(prefix) }

    /** 当前内容的快照，供断言使用。 */
    fun snapshot(): Map<String, String> = entries.toMap()
}
