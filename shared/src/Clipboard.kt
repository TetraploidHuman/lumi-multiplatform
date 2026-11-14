package org.tetraploid.lumimultiplatform

/**
 * 剪贴板：各平台实现不同，因此抽成 expect。
 *
 * 导出项目时把文本放进剪贴板，用户可以直接粘到聊天窗口或文件里，
 * 不需要为「保存到哪」再设计一套文件选择流程。
 */
expect object Clipboard {
    /** 把 [text] 写进系统剪贴板。 */
    fun write(text: String)
}
