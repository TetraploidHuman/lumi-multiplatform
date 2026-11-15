package org.tetraploid.lumimultiplatform

import java.time.Instant
import java.time.ZoneId

/**
 * Android 的实现与 JVM 版逻辑相同，但必须独立声明：
 * `src@jvm` 不会被 `src@android` 复用。
 *
 * `java.time` 在 API 26+ 才进系统；低版本由 Gradle 的
 * desugaring 提供，Amper 默认已开启，因此这里可以放心使用。
 */
actual fun currentTimeMillis(): Long = System.currentTimeMillis()

actual fun localDateLabel(timestamp: Long): String? = runCatching {
    Instant.ofEpochMilli(timestamp)
        .atZone(ZoneId.systemDefault())
        .toLocalDate()
        .toString()
}.getOrNull()
