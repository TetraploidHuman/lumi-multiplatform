package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiColors
import org.tetraploid.lumimultiplatform.ui.design.rememberInteractionState
import org.tetraploid.lumimultiplatform.ui.design.tappable

/**
 * 项目卡片的宽度：两个文件图块再加中间的间距。
 *
 * 这样卡片与文件网格的列宽对齐，从项目进入仓库后视觉节拍不会跳。
 */
private val ProjectCardWidth = Metro.TileWidth * 2 + Metro.TileGap

/** 项目卡片的高度，比图块高一些，容纳说明与元信息两行。 */
private val ProjectCardHeight = 148.dp

/** 卡片之间的间距；横向与纵向都用它，重排时行列节距一致。 */
private val ProjectCardGap = 12.dp

/** 网格与上方命令栏之间的间距，避免卡片贴着外壳。 */
private val ProjectGridTopGap = 16.dp

/**
 * 「项目」页：以卡片展示仓库，而不是文件夹网格。
 *
 * 布局复用 [MetroReflowGrid]，因此窗口变窄导致换行时，卡片会和文件图块
 * 一样滑到新位置，而不是瞬间重排。
 *
 * 文件夹那套网格与面包屑仍然保留，用于进入某个项目之后浏览它的文件树；
 * 这里只是项目的入口。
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
        val columns = ((maxWidth - Metro.GridLeft) / (ProjectCardWidth + ProjectCardGap))
            .toInt().coerceAtLeast(1)

        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            // 顶部留出与命令栏的呼吸：卡片不该贴着上边缘。
            Box(Modifier.padding(top = ProjectGridTopGap)) {
                MetroReflowGrid(
                    items = projects,
                    key = { it.name },
                    columns = columns,
                    cellWidth = ProjectCardWidth,
                    // 单元格高度多留一个间距，卡片之间因此有纵向呼吸。
                    cellHeight = ProjectCardHeight + ProjectCardGap,
                    leading = Metro.GridLeft,
                    gap = ProjectCardGap,
                ) { project ->
                    ProjectCard(
                        project = project,
                        onClick = { onOpen(project) },
                        onRename = onRename?.let { callback -> { callback(project) } },
                        onDelete = onDelete?.let { callback -> { callback(project) } },
                    )
                }
            }
        }
    }
}

/**
 * 一张项目卡片。
 *
 * 结构参考 Metro 的磁贴：顶部一条强调色带表明项目身份，中间是名字与说明，
 * 底部一行放语言与文件数。底色与图块一致，悬停时同样只改底色。
 *
 * 重命名与删除按钮只在卡片被悬停或聚焦时出现——常驻两个图标会让卡片
 * 变得嘈杂，而这两个操作本来就很少用。
 */
@Composable
private fun ProjectCard(
    project: MetroProject,
    onClick: () -> Unit,
    onRename: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    val colors = LocalLumiColors.current

    MetroCell(
        modifier = Modifier
            .width(ProjectCardWidth)
            .height(ProjectCardHeight),
        background = Metro.selectedBackground(selected = false, fill = Metro.TileSelected),
        contentAlignment = Alignment.TopStart,
        onClick = onClick,
    ) { hovered ->
        Column(Modifier.fillMaxSize()) {
            // 顶部强调色带：与开始屏幕的图块同一个语汇。
            Box(Modifier.fillMaxWidth().height(4.dp).background(project.accent))
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // 首字标记：没有图标时也能一眼分辨项目。
                    Box(
                        modifier = Modifier.size(26.dp).background(project.accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(project.initial, style = Metro.BodyText, maxLines = 1)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = project.name,
                        style = Metro.BodyText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    // 悬停时才出现：不打扰平铺浏览。
                    if (hovered) {
                        onRename?.let { CardAction(MetroIcons.Edit, it) }
                        onDelete?.let { CardAction(MetroIcons.Delete, it) }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    text = project.summary,
                    style = Metro.TileLabel.copy(color = Metro.TextSecondary),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(Modifier.weight(1f))
                Text(
                    text = project.languages,
                    style = Metro.TileLabel.copy(color = Metro.TextMuted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = project.updatedLabel,
                        style = Metro.TileLabel.copy(color = Metro.TextMuted),
                        maxLines = 1,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "${project.fileCount} 个文件",
                        style = Metro.TileLabel.copy(color = Metro.TextMuted),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** 卡片右上角的图标按钮：点击只触发它自己，不会顺带打开项目。 */
@Composable
private fun CardAction(icon: ImageVector, onClick: () -> Unit) {
    val interaction = rememberInteractionState()
    Box(
        modifier = Modifier
            .size(22.dp)
            .tappable(interaction, Metro.HoverWash, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        MetroIcon(icon = icon, size = 12.dp, tint = Metro.TextPrimary)
    }
}
