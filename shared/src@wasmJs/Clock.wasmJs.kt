package org.tetraploid.lumimultiplatform

/**
 * Web 的实现：时间戳直接用 JS 的 `Date.now()`。
 *
 * 日期格式化走 `Date` 的本地方法，但只取年／月／日，
 * 不依赖 `toLocaleDateString`——它的输出随浏览器语言变化，
 * 而卡片上需要的是稳定的 `YYYY-MM-DD`。
 */
@JsFun("() => Date.now()")
private external fun jsNow(): Double

@JsFun(
    """(ms) => {
        try {
            var d = new Date(ms);
            if (isNaN(d.getTime())) return null;
            var p = function (n) { return (n < 10 ? '0' : '') + n; };
            return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate());
        } catch (e) { return null; }
    }""",
)
private external fun jsDateLabel(ms: Double): String?

actual fun currentTimeMillis(): Long = jsNow().toLong()

actual fun localDateLabel(timestamp: Long): String? = jsDateLabel(timestamp.toDouble())
