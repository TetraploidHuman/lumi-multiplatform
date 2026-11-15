package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 项目磁贴的宽度。
 *
 * 取「文件图块的两倍宽 + 一个间距」：项目页与文件夹网格的列宽因此对齐，
 * 从项目页进入编辑器后，横向节拍不会突然变化。
 */
private val ProjectTileWidth = Metro.TileWidth * 2 + Metro.TileGap

/**
 * 项目磁贴的高度。
 *
 * 与宽度凑成接近 2:1 的比例：系统开始屏幕里跨两格的中型磁贴就是长条，
 * 而方块状会让项目名与说明挤在一起。
 */
private val ProjectTileHeight = 112.dp

/** 磁贴之间的间距。Metro 的磁贴彼此靠得近，形成连续色块。 */
private val ProjectTileGap = 12.dp

/** 网格与上方命令栏之间的间距，避免磁贴贴着外壳。 */
private val ProjectGridTopGap = 16.dp

/**
 * 「项目」页：以磁贴展示项目。
 *
 * 之所以用磁贴而不是卡片：Windows 10 Mobile 的设计语言里，
 * 代表「一个可进入的对象」的元素是**实心色块磁贴**，不是带边框和阴影的卡片。
 * 系统开始屏幕就是同一套语汇，这里的尺寸也与开始屏幕的单位栅格对齐。
 *
 * 布局复用 [MetroReflowGrid]，因此窗口变窄导致换行时，
 * 磁贴会和文件图块一样滑到新位置，而不是瞬间重排。
 */
@Composable
fun MetroProjectGrid(
    projects: List<MetroProject>,
    onOpen: (MetroProject) -> Unit,
    modifier: Modifier = Modifier,
    onRename: ((MetroProject) -> Unit)? = null,
    onDelete: ((MetroProject) -> Unit)? = null,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val columns = ((maxWidth - Metro.GridLeft) / (ProjectTileWidth + ProjectTileGap))
            .toInt().coerceAtLeast(1)

        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            // 顶部留出与命令栏的呼吸：磁贴不该贴着上边缘。
            Box(Modifier.padding(top = ProjectGridTopGap)) {
                MetroReflowGrid(
                    items = projects,
                    key = { it.name },
                    columns = columns,
                    cellWidth = ProjectTileWidth,
                    // 单元格高度多留一个间距，磁贴之间因此有纵向呼吸。
                    cellHeight = ProjectTileHeight + ProjectTileGap,
                    leading = Metro.GridLeft,
                    gap = ProjectTileGap,
                ) { project ->
                    ProjectTile(
                        project = project,
                        unitHeight = ProjectTileHeight,
                        modifier = Modifier.width(ProjectTileWidth),
                        onClick = { onOpen(project) },
                        onRename = onRename?.let { callback -> { callback(project) } },
                        onDelete = onDelete?.let { callback -> { callback(project) } },
                    )
                }
            }
        }
    }
}
