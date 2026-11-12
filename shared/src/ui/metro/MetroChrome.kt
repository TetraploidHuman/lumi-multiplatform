package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.tetraploid.lumimultiplatform.ui.design.InteractionState
import org.tetraploid.lumimultiplatform.ui.design.pressable
import org.tetraploid.lumimultiplatform.ui.design.rememberInteractionState
import org.tetraploid.lumimultiplatform.ui.design.selectionBackground
import org.tetraploid.lumimultiplatform.ui.icons.LumiIcon

/**
 * Metro 没有涟漪：按下条目时只改变底色。
 * Compose 默认的 indication 会画一圈径向水波并溢出整个槽位，
 * 之前图块右侧那块突兀的深色就是这么来的。
 */
fun Modifier.metroClickable(
    interaction: InteractionState,
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier = this.hoverable(interaction.source).pressable(interaction, enabled, onClick = onClick)

/**
 * Metro 外壳里的一个可点击条状单元格。
 *
 * 所有外壳控件本质相同：一块命中区域，底色随悬停与「是否为当前项」变化，
 * 内部居中放图标或文字。底色由 [background] 根据悬停状态给出，
 * 各调用点自己声明优先级（例如选中压过悬停）而不重复这套管线；
 * 内容 lambda 也拿到同一个悬停标记，供轨道提示这类仅悬停时出现的元素使用。
 */
@Composable
fun MetroCell(
    modifier: Modifier = Modifier,
    background: (hovered: Boolean) -> Color = Metro.HoverBackground,
    enabled: Boolean = true,
    contentAlignment: Alignment = Alignment.Center,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onClick: () -> Unit,
    content: @Composable BoxScope.(hovered: Boolean) -> Unit,
) {
    val interaction = rememberInteractionState()
    Box(
        modifier = modifier
            .background(background(interaction.hovered))
            .metroClickable(interaction, enabled = enabled, onClick = onClick)
            .padding(contentPadding),
        contentAlignment = contentAlignment,
    ) {
        content(interaction.hovered)
    }
}

// ---- 导航条目

/**
 * 一个导航条目。
 *
 * 两种状态下图标都锚定在 17dp：轨道宽 48dp，17dp 处的图标本来就视觉居中，
 * 所以状态切换时不会跳动。
 *
 * @param collapse 0 表示完全展开，1 表示完全收起
 */
@Composable
fun MetroNavRow(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    collapse: Float,
    onClick: () -> Unit,
) {
    val tint = if (selected) Metro.TextPrimary else Metro.TextNav
    MetroCell(
        modifier = Modifier
            .fillMaxWidth()
            .height(Metro.NavRowHeight),
        background = { hovered ->
            // 导航行有自己的两种底色（选中 / 悬停），仍走同一条优先级规则。
            when {
                selected -> Metro.NavSelected
                hovered -> Metro.NavHover
                else -> Color.Transparent
            }
        },
        onClick = onClick,
    ) { hovered ->
        // 内容被裁切，文字才能滑到图标下方消失。
        Box(Modifier.fillMaxSize().clipToBounds()) {
            // 图标不动，文字一边淡出一边向它滑动，
            // 整行因此收进轨道，而不是生硬跳变。
            val shift = with(LocalDensity.current) { (-30.dp * collapse).toPx() }
            NavRowIcon(icon, tint)
            Text(
                text = label,
                style = Metro.NavText.copy(color = tint),
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = 49.dp)
                    .graphicsLayer {
                        alpha = (1f - collapse).coerceIn(0f, 1f)
                        translationX = shift
                    },
            )
        }

        if (collapse > 0.9f && hovered) RailTooltip(label)
    }
}

/** 锚定在 17dp 的图标：展开面板与轨道中是同一位置。 */
@Composable
private fun BoxScope.NavRowIcon(icon: ImageVector, tint: Color) {
    MetroIcon(
        icon = icon,
        size = 16.dp,
        tint = tint,
        modifier = Modifier.align(Alignment.CenterStart).offset(x = 17.dp),
    )
}

/** 轨道条目悬停时在右侧弹出的文字气泡。 */
@Composable
private fun RailTooltip(label: String) {
    androidx.compose.ui.window.Popup(
        offset = IntOffset(
            x = with(LocalDensity.current) { (Metro.NavRailWidth + 6.dp).roundToPx() },
            y = 0,
        ),
    ) {
        Box(
            modifier = Modifier
                .background(Metro.ChromeBg)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Text(label, style = Metro.NavText.copy(color = Metro.TextPrimary), maxLines = 1)
        }
    }
}

private val mockCrumbs = listOf("Lumi Multipath", "master", "src", "components")

// 三种宽度验证命令栏的降级：宽屏全显示，620~820dp 去掉搜索，窄屏再省掉新建与向上。
@Preview(name = "Full Width (Desktop)", widthDp = 1000, showBackground = true)
@Preview(name = "Medium Width", widthDp = 750, showBackground = true)
@Preview(name = "Compact Width", widthDp = 400, showBackground = true)
@Composable
private fun MetroCommandBarPreview() {
    MetroCommandBar(
        crumbs = mockCrumbs,
        onCrumb = {},
        onRefresh = {},
        onNew = {},
        onUp = {},
        canGoUp = true,
        onSearch = {},
        onMore = {},
    )
}

// ---- 命令栏

/**
 * 一条命令栏按钮：图标、尺寸、着色、动作，以及「多窄开始隐藏」。
 *
 * [minWidth] 是 Metro 的降级规则：窗口变窄时先丢低优先级命令，
 * 面包屑因此总能保留空间。三档宽度对应预览里的三个 @Preview。
 */
private data class BarCommand(
    val icon: ImageVector,
    val size: Dp,
    val tint: Color,
    val minWidth: Dp,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
)

/** 命令栏：电脑图标 + 面包屑，右侧是工具按钮组。 */
@Composable
fun MetroCommandBar(
    crumbs: List<String>,
    onCrumb: (Int) -> Unit,
    onRefresh: () -> Unit,
    onNew: () -> Unit,
    onUp: () -> Unit,
    canGoUp: Boolean,
    onSearch: () -> Unit,
    onMore: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth().height(Metro.ToolBarHeight)) {
        val width = maxWidth

        // 按钮是占满高度的 56dp 方块，间距 6dp，对应参考图实测的 68dp 图标节距。
        val trailing = listOf(
            BarCommand(MetroIcons.ChevronDown, 7.dp, Metro.TextSecondary, 0.dp, onMore),
            BarCommand(MetroIcons.Refresh, 17.dp, Metro.TextSecondary, 0.dp, onRefresh),
            // 向上返回上一级文件夹；已在顶层时仍然显示，但不可点。
            BarCommand(MetroIcons.ArrowUp, 15.dp, if (canGoUp) Metro.TextPrimary else Metro.TextMuted, 620.dp, onUp, canGoUp),
            BarCommand(MetroIcons.Plus, 15.dp, Metro.TextPrimary, 620.dp, onNew),
            BarCommand(MetroIcons.Search, 18.dp, Metro.TextPrimary, 820.dp, onSearch),
            BarCommand(MetroIcons.More, 15.dp, Metro.TextPrimary, 0.dp, onMore),
        )

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(16.dp))
            MetroIcon(MetroIcons.Computer, 16.dp, Metro.TextSecondary)
            CrumbTrail(crumbs, onCrumb, Modifier.weight(1f))

            trailing.filter { width >= it.minWidth }.forEachIndexed { index, command ->
                if (index > 0) Spacer(Modifier.width(Metro.CommandButtonGap))
                // 分隔线只出现在新增分组之前，也就是 Plus 之前。
                if (command.icon === MetroIcons.Plus) {
                    Box(Modifier.width(1.dp).height(20.dp).background(Metro.Divider))
                    Spacer(Modifier.width(Metro.CommandButtonGap))
                }
                CommandIcon(command)
            }
        }
    }
}

/** 面包屑整条：段与段之间用右箭头分隔，最后一段为当前目录。 */
@Composable
private fun CrumbTrail(
    crumbs: List<String>,
    onCrumb: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.height(Metro.ToolBarHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        crumbs.forEachIndexed { index, crumb ->
            val first = index == 0
            Spacer(Modifier.width(if (first) 15.dp else 13.dp))
            MetroIcon(MetroIcons.ChevronRight, 4.dp, Metro.TextMuted)
            Spacer(Modifier.width(if (first) 12.dp else 11.dp))
            CrumbLabel(crumb, index == crumbs.lastIndex) { onCrumb(index) }
        }
    }
}

@Composable
private fun CrumbLabel(text: String, isCurrent: Boolean, onClick: () -> Unit) {
    MetroCell(
        modifier = Modifier.fillMaxHeight(),
        contentPadding = PaddingValues(horizontal = 3.dp, vertical = 3.dp),
        onClick = onClick,
    ) {
        Text(
            text = text,
            style = if (isCurrent) Metro.CrumbCurrent else Metro.CrumbText,
            maxLines = 1,
        )
    }
}

/** 命中区域占满整条命令栏的高度，悬停底色因此铺满一条而不是图标周围的小方块。 */
@Composable
private fun CommandIcon(command: BarCommand) {
    MetroCell(
        modifier = Modifier.size(Metro.CommandButtonWidth, Metro.ToolBarHeight),
        background = Metro.enabledBackground(command.enabled),
        enabled = command.enabled,
        onClick = command.onClick,
    ) {
        MetroIcon(command.icon, command.size, command.tint)
    }
}

// ---- 标题栏

/** 标题栏右侧的窗口按钮。 */
@Composable
fun MetroWindowButtons(
    onMinimize: () -> Unit,
    onMaximize: () -> Unit,
    onRestore: () -> Unit,
    onClose: () -> Unit,
) {
    // 前三个共用普通悬停底色，关闭按钮用 Windows 的红色实心。
    val buttons = listOf(
        MetroIcons.Minimize to onMinimize,
        MetroIcons.Maximize to onMaximize,
        MetroIcons.Restore to onRestore,
        MetroIcons.Close to onClose,
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        buttons.forEachIndexed { index, (icon, onClick) ->
            WindowButton(icon, onClick, dangerous = index == buttons.lastIndex)
        }
    }
}

@Composable
private fun WindowButton(icon: ImageVector, onClick: () -> Unit, dangerous: Boolean = false) {
    MetroCell(
        modifier = Modifier.size(48.dp, Metro.TitleHeight),
        background = { hovered ->
            when {
                !hovered -> Color.Transparent
                dangerous -> Metro.CloseHover
                else -> Metro.HoverWash
            }
        },
        onClick = onClick,
    ) {
        MetroIcon(icon, 12.dp, Metro.TextPrimary)
    }
}

// ---- 缩略图

/** 把文件类型映射到对应图标。 */
private fun iconFor(kind: MetroFileKind): ImageVector = when (kind) {
    MetroFileKind.Folder -> MetroIcons.Folder
    MetroFileKind.Image -> MetroIcons.ImageView
    MetroFileKind.Code -> MetroIcons.FileCode
    MetroFileKind.Text -> MetroIcons.FileText
    MetroFileKind.Archive -> MetroIcons.FileArchive
    MetroFileKind.Audio -> MetroIcons.FileAudio
    MetroFileKind.Video -> MetroIcons.FileVideo
    MetroFileKind.Binary -> MetroIcons.FileBinary
    MetroFileKind.Config -> MetroIcons.FileConfig
}

/**
 * 单个条目的缩略图：图片显示照片预览，其余显示类型图标。
 */
@Composable
fun MetroThumbnail(tile: MetroTile) {
    val res = tile.thumbnail?.let { metroThumbnails[it] }
    if (res != null) {
        // painterResource 本身按资源缓存，解码后的位图在重排之间复用，
        // 不会每帧重新解码。
        Image(
            painter = painterResource(res),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(Metro.TileWidth, Metro.TileHeight).clipToBounds(),
        )
        return
    }
    Box(
        modifier = Modifier
            .size(Metro.TileWidth, Metro.TileHeight)
            .background(Metro.TileGlyphBg),
        contentAlignment = Alignment.Center,
    ) {
        MetroIcon(
            icon = iconFor(tile.kind),
            size = if (tile.isFolder) 44.dp else 34.dp,
            tint = if (tile.isFolder) Metro.FolderTint else Metro.TextSecondary,
        )
    }
}

/**
 * 单个文件图块。
 *
 * 悬停／选中底色只覆盖图块那一列（缩略图 + 标题），
 * 右侧 36dp 的间隙保持干净，这正是 Metro 的做法。
 */
@Composable
fun MetroTileCell(
    tile: MetroTile,
    selected: Boolean,
    onSelect: () -> Unit,
    onOpen: () -> Unit,
) {
    val interaction = rememberInteractionState()
    Row(
        modifier = Modifier
            .width(Metro.TileWidth + Metro.TileGap)
            .metroClickable(interaction) {
                // 文件夹单击即打开，符合 Metro 触摸优先的交互模型；
                // 文件只是选中。
                if (tile.isFolder) onOpen() else onSelect()
            },
    ) {
        Column(
            modifier = Modifier
                .width(Metro.TileWidth)
                .background(
                    interaction.selectionBackground(
                        selected = selected,
                        selectedColor = Metro.TileSelected,
                        hoverColor = Metro.TileHover,
                    ),
                ),
            horizontalAlignment = Alignment.Start,
        ) {
            MetroThumbnail(tile)
            Spacer(Modifier.height(Metro.LabelGap))
            Text(
                text = tile.name,
                style = Metro.TileLabel,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Clip,
                modifier = Modifier.width(Metro.TileWidth),
            )
            Spacer(Modifier.height(Metro.LabelTail))
        }
    }
}

// ---- 底部栏

/** 底部命令栏：左侧文字动作，右侧条目数与视图切换。 */
@Composable
fun MetroBottomBar(
    actions: List<String>,
    selectedAction: Int,
    itemCount: Int,
    listView: Boolean,
    onAction: (Int) -> Unit,
    onToggleView: (Boolean) -> Unit,
    onCollapse: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(Metro.BottomHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        actions.forEachIndexed { index, label ->
            MetroCell(
                modifier = Modifier.fillMaxHeight(),
                background = Metro.selectedBackground(index == selectedAction, Metro.BarItemSelected),
                contentPadding = PaddingValues(horizontal = 24.dp),
                onClick = { onAction(index) },
            ) {
                Text(label, style = Metro.BarText, maxLines = 1)
            }
        }

        Spacer(Modifier.weight(1f))

        Text("$itemCount elements", style = Metro.BarText)
        Spacer(Modifier.width(33.dp))
        BarIcon(MetroIcons.ListView, selected = listView) { onToggleView(true) }
        Spacer(Modifier.width(6.dp))
        BarIcon(MetroIcons.ImageView, selected = !listView) { onToggleView(false) }
        Spacer(Modifier.width(10.dp))
        BarIcon(MetroIcons.ChevronUp, selected = false, iconSize = 11.dp, onClick = onCollapse)
        Spacer(Modifier.width(12.dp))
    }
}

@Composable
private fun BarIcon(
    icon: ImageVector,
    selected: Boolean,
    iconSize: Dp = 16.dp,
    onClick: () -> Unit,
) {
    MetroCell(
        // 与其他栏按钮一样占满高度，悬停底色铺满整条。
        modifier = Modifier.size(38.dp, Metro.BottomHeight),
        background = Metro.selectedBackground(selected, Metro.IconItemSelected),
        onClick = onClick,
    ) {
        MetroIcon(icon, iconSize, Metro.TextPrimary)
    }
}

// ---- 辅助
