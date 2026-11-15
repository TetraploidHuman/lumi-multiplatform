package org.tetraploid.lumimultiplatform

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * JVM 与 Android 共用这份实现：`java.time` 在两个平台都存在，
 * 因此不需要像持久化那样各写一份。
 */
actual fun currentTimeMillis(): Long = System.currentTimeMillis()

actual fun localDateLabel(timestamp: Long): String? = runCatching {
    Instant.ofEpochMilli(timestamp)
        .atZone(ZoneId.systemDefault())
        .toLocalDate()
        .toString()
}.getOrNull()
