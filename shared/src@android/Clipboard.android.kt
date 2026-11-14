package org.tetraploid.lumimultiplatform

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context

/**
 * Android 的剪贴板：需要 Context，因此从 Compose 的 LocalContext 取。
 *
 * 与 JVM 版一样失败即忽略：没有前台 Activity 时剪贴板不可写，
 * 但导出面板仍然会把文本显示出来，用户可以手动复制。
 */
actual object Clipboard {
    /** 由宿主在启动时注入，避免 expect 声明里出现 Android 类型。 */
    var context: Context? = null

    actual fun write(text: String) {
        val manager = context?.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return
        runCatching { manager.setPrimaryClip(ClipData.newPlainText("Lumi 项目", text)) }
    }
}
