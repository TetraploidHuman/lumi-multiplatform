package org.tetraploid.lumimultiplatform

/**
 * Web 的剪贴板，用一小段 JS 实现。
 *
 * 之所以不在 Kotlin 里拼 DOM 调用：Kotlin/Wasm 的 dynamic 互操作已经收紧，
 * `asDynamic()` 上的任意成员都不再能编译；而 `@JsFun` 只需声明一个函数签名，
 * 里面就是普通 JS，两条回退路径写在一起更清楚。
 *
 * 两个分支都必须有：浏览器只在 HTTPS 或 localhost 下提供 `navigator.clipboard`，
 * 而 `execCommand("copy")` 虽然旧，在 http 下仍可用。
 */
@JsFun(
    """(text) => {
        try {
            if (navigator.clipboard && navigator.clipboard.writeText) {
                navigator.clipboard.writeText(text);
                return;
            }
        } catch (e) { }
        try {
            var area = document.createElement('textarea');
            area.value = text;
            area.style.position = 'fixed';
            area.style.opacity = '0';
            document.body.appendChild(area);
            area.select();
            document.execCommand('copy');
            document.body.removeChild(area);
        } catch (e) { }
    }""",
)
private external fun writeClipboard(text: String)

actual object Clipboard {
    actual fun write(text: String) {
        runCatching { writeClipboard(text) }
    }
}
