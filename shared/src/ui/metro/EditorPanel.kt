package org.tetraploid.lumimultiplatform.ui.metro

/**
 * 编辑器底部栏切换的三个视图。
 *
 * 它们是同一份源码的三种呈现，而不是三个独立页面：
 * 因此用枚举描述，切换时编辑区只换渲染方式。
 */
enum class EditorPanel(val label: String, val description: String) {
    Source("源码", "编辑器里的源代码"),
    SyntaxTree("语法树", "解析后的语法结构"),
    Bytecode("字节码", "编译产生的指令序列"),
}

/**
 * 光标位置，行列都从 1 开始。
 *
 * 状态栏用它显示「行 N，列 M」，与桌面 IDE 的读数一致。
 */
data class EditorCursor(val line: Int, val column: Int) {
    /** 状态栏里的展示形式。 */
    val label: String get() = "行 $line，列 $column"
}
