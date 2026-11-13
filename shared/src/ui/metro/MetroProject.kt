package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.graphics.Color

/**
 * 一个项目。
 *
 * 项目只有**一层**：它直接持有一组文件，没有子目录。
 * 因此这里用 `files` 而不是文件树，编辑器把全部文件排成标签页展示。
 *
 * [files] 是可观察的列表：新建文件后标签条要立即多出一个标签，
 * 因此不能是构造后就不再变化的 `List`。
 */
class MetroProject(
    val name: String,
    /** 一句话说明，卡片上最多显示两行。 */
    val summary: String,
    /** 使用的语言，例如 `Kotlin、Gradle`；只列名字，不写占比。 */
    val languages: String,
    /** 最近改动时间的展示串。 */
    val updated: String,
    /** 卡片顶部色带与首字标记的颜色。 */
    val accent: Color,
    files: List<MetroProjectFile> = emptyList(),
) {
    /** 项目里的文件，顺序即标签页顺序。 */
    val files: SnapshotStateList<MetroProjectFile> = mutableStateListOf<MetroProjectFile>().apply {
        addAll(files)
    }

    /** 卡片上没有图标时，用名字首字作为标记。 */
    val initial: String get() = name.take(1).uppercase()

    /** 文件数，卡片右下角显示。 */
    val fileCount: Int get() = files.size
}

/**
 * 项目里的一个文件。
 *
 * 项目只有一层，因此 [name] 就是标签页上显示的全部信息，不需要目录。
 * [source] 是可变状态：编辑器直接在它上面输入，因此文件本身是「活」的，
 * 而不是每次编辑都重建整棵树。
 */
class MetroProjectFile(
    val name: String,
    initialSource: String = "",
) {
    var source by mutableStateOf(initialSource)

    /** 最后一次保存时的内容，用来判断是否有未保存改动。 */
    private var savedSource by mutableStateOf(initialSource)

    /** 是否有未保存的改动。 */
    val isDirty: Boolean get() = source != savedSource

    fun markSaved() {
        savedSource = source
    }

    /** 扩展名，状态栏用它显示文件类型。 */
    val extension: String get() = name.substringAfterLast('.', missingDelimiterValue = "")
}
