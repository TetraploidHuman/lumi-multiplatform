package org.tetraploid.lumimultiplatform

import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

/**
 * JVM 的剪贴板：走 AWT，桌面端与 IDE 内嵌运行都可用。
 *
 * 失败时静默忽略——剪贴板在某些无头环境里不可用，
 * 但导出功能本身不该因此崩掉。
 */
actual object Clipboard {
    actual fun write(text: String) {
        runCatching {
            Toolkit.getDefaultToolkit().systemClipboard
                .setContents(StringSelection(text), null)
        }
    }
}
