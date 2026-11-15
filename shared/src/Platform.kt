package org.tetraploid.lumimultiplatform

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform

/**
 * 项目数据的持久化入口。
 *
 * 三个平台的存储方式完全不同，因此这里只约定「按 key 读写一段文本」：
 * - JVM / Android：落在用户目录下的一个文件里；
 * - Web：落在 localStorage 里。
 *
 * 之所以选同步 API：数据量很小（一个项目的几份源码），
 * 同步读写让状态层不必把每个改动都变成挂起函数，
 * 编辑器因此能在每次按键后直接落盘。
 *
 * [read] 返回之前写入的内容；没有记录时返回 null。
 */
expect object ProjectStorage {
    fun read(key: String): String?
    fun write(key: String, value: String)
    fun remove(key: String)

    /**
     * 列出所有以 [prefix] 开头的 key。
     *
     * 项目列表需要在启动时重建，而重建的依据是「磁盘上存在哪些记录」，
     * 因此存储层必须能按前缀枚举。没有这个能力时，只能把列表本身
     * 也塞进一个 key 里——那样一旦两者不同步就会出现「有文件没项目」的孤儿数据。
     */
    fun keys(prefix: String): List<String>
}
