package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.ui.graphics.Color

/**
 * 「项目」页里的一张项目卡片。
 *
 * 与文件图块不同，项目不是目录树上的节点：它有自己的名字、一句说明、
 * 语言构成与最近改动时间，点开后才进入那个仓库的文件树。
 * 因此项目用独立的数据类型描述，而不是复用 [MetroTile]。
 */
data class MetroProject(
    val name: String,
    /** 一句话说明，卡片上只显示一行。 */
    val summary: String,
    /** 使用的语言，例如 `Kotlin、Gradle`；只列名字，不写占比。 */
    val languages: String,
    /** 最近改动时间的展示串。 */
    val updated: String,
    /** 卡片左上角的强调色块，用来区分项目。 */
    val accent: Color,
    /** 点开后进入的文件树根节点。 */
    val root: MetroTile,
    /** 仓库里的文件数，卡片右下角显示。 */
    val fileCount: Int,
) {
    /** 卡片上没有图标时，用名字首字作为标记。 */
    val initial: String get() = name.take(1).uppercase()
}
