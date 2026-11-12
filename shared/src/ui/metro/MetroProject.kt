package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.ui.graphics.Color

/**
 * 一个项目。
 *
 * 项目只有**一层**：它直接持有一组文件，没有子目录。
 * 因此这里用 `files` 而不是文件树，编辑器把全部文件排成标签页展示。
 */
data class MetroProject(
    val name: String,
    /** 一句话说明，卡片上最多显示两行。 */
    val summary: String,
    /** 使用的语言，例如 `Kotlin、Gradle`；只列名字，不写占比。 */
    val languages: String,
    /** 最近改动时间的展示串。 */
    val updated: String,
    /** 卡片顶部色带与首字标记的颜色。 */
    val accent: Color,
    /** 项目里的文件，顺序即标签页顺序。 */
    val files: List<MetroProjectFile> = emptyList(),
) {
    /** 卡片上没有图标时，用名字首字作为标记。 */
    val initial: String get() = name.take(1).uppercase()

    /** 文件数，卡片右下角显示。 */
    val fileCount: Int get() = files.size
}

/**
 * 项目里的一个文件。
 *
 * 项目只有一层，因此 [name] 就是标签页上显示的全部信息，不需要目录。
 */
data class MetroProjectFile(
    val name: String,
    val source: String = "",
) {
    /** 扩展名，状态栏用它显示文件类型。 */
    val extension: String get() = name.substringAfterLast('.', missingDelimiterValue = "")
}
