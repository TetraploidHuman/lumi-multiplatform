package org.tetraploid.lumimultiplatform.ui.metro

import org.tetraploid.lumimultiplatform.ui.design.LumiStrings

/**
 * 编辑器底部栏切换的三个视图。
 *
 * 它们是同一份源码的三种呈现，而不是三个独立页面：
 * 因此用枚举描述，切换时编辑区只换渲染方式。
 *
 * 显示名由界面层按语言取（见 [label]），枚举本身不带文案。
 */
enum class EditorPanel {
    Source,
    SyntaxTree,
    Bytecode,
    ;

    /** 当前界面语言下的显示名。 */
    fun label(s: LumiStrings): String = when (this) {
        Source -> s.panelSource
        SyntaxTree -> s.panelSyntaxTree
        Bytecode -> s.panelBytecode
    }
}

/**
 * 光标位置，行列都从 1 开始。
 *
 * 状态栏用它显示「行 N，列 M」，与桌面 IDE 的读数一致。
 */
data class EditorCursor(val line: Int, val column: Int) {
    /** 状态栏里的展示形式。 */
    fun label(s: LumiStrings): String = s.cursorPosition(line, column)
}
