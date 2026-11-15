package org.tetraploid.lumimultiplatform

/**
 * 当前时间戳（毫秒）。
 *
 * 标准库的 `TimeSource.Monotonic` 是单调时钟，只适合测耗时，
 * 不能当成日历时间——它没有「1970 年以来的毫秒数」这个含义。
 * 因此这里按平台各给一个实现。
 */
expect fun currentTimeMillis(): Long

/**
 * 把时间戳格式化成 `2026-11-15` 这样的日期。
 *
 * 返回 null 表示当前平台给不出日期（实现失败时宁可让调用方退回
 * 「N 天前」，也不要显示一个假日期）。
 */
expect fun localDateLabel(timestamp: Long): String?
