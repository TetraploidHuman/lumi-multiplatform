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
}
