package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.runtime.remember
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
import org.tetraploid.lumimultiplatform.AppWindow
import org.tetraploid.lumimultiplatform.captionDragRegion
import org.tetraploid.lumimultiplatform.ui.design.InteractionState
import org.tetraploid.lumimultiplatform.ui.design.animateLumiColorAsState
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
 *
 * 底色变化会做插值：悬停、按下、选中之间的切换若直接跳变，整条栏会闪一下。
 * Metro 本身也没有过渡动画，但深色底上的硬切比浅色底显眼得多，
 * 因此这里统一给一个短过渡。所有外壳控件都经过这一个入口，改一处就全部生效。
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
    val target = background(interaction.hovered)

    // 插值按预乘 alpha 进行（见 animateLumiColorAsState）：
    // 目标里既有「选中」的不透明主题色，也有「悬停」的白色半透明膜，
    // 两者之间的过渡必须让 RGB 与 alpha 同步，否则点下去的一瞬间会闪白。
    val animated by animateLumiColorAsState(
        targetValue = target,
        animationSpec = MetroTintSpec,
        label = "cellTint",
    )
    Box(
        modifier = modifier
            .background(animated)
            .metroClickable(interaction, enabled = enabled, onClick = onClick)
            .padding(contentPadding),
        contentAlignment = contentAlignment,
    ) {
        content(interaction.hovered)
    }
}

/**
 * 交互底色的过渡规格。
 *
 * 进入比离开稍快：指针扫过一整列时，底色迅速跟上、缓慢消退，
 * 观感比两头等长更利落。
 */
private val MetroTintSpec = tween<Color>(durationMillis = 120, easing = LinearEasing)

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
    // 选中行铺的是实心强调色，文字必须跟着换成压在该色上的前景色。
    // 不能沿用主题主文字色：浅色主题下它是近黑色，压在深蓝上只有 3.1:1。
    val tint = if (selected) Metro.OnAccent else Metro.TextNav
    // 先取色：background lambda 不在组合作用域内。
    val selectedFill = Metro.NavSelected
    val hoverWash = Metro.NavHover
    MetroCell(
        modifier = Modifier
            .fillMaxWidth()
            .height(Metro.NavRowHeight),
        background = { hovered ->
            // 导航行有自己的两种底色（选中 / 悬停），仍走同一条优先级规则。
            when {
                selected -> selectedFill
                hovered -> hoverWash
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

// 三种宽度验证命令栏的降级：宽屏全显示，620~820dp 去掉搜索，窄屏再省掉新建。
@Preview(name = "Full Width (Desktop)", widthDp = 1000, showBackground = true)
@Preview(name = "Medium Width", widthDp = 750, showBackground = true)
@Preview(name = "Compact Width", widthDp = 400, showBackground = true)
@Composable
private fun MetroCommandBarPreview() {
    MetroCommandBar(
        leading = { MetroCrumbTrail(mockCrumbs) {} },
        buttons = listOf(
            MetroBarButton(MetroIcons.Refresh, 17.dp, Metro.TextSecondary) {},
            MetroBarButton(MetroIcons.ArrowUp, 15.dp, dividerBefore = true) {},
            MetroBarButton(MetroIcons.Plus, 15.dp) {},
            MetroBarButton(MetroIcons.Search, 18.dp) {},
        ),
    )
}

// ---- 命令栏

/**
 * 命令栏里的一个快捷按钮。
 *
 * 不做宽度降级：所有按钮在任何窗口宽度下都显示。
 * Metro 的磁贴式界面靠横向留白与图标节距维持秩序，
 * 少显示一个按钮反而让功能变得不可预期。
 */
data class MetroBarButton(
    val icon: ImageVector,
    val size: Dp,
    /** null 表示用主题的主文字色；显式给出时以给出的为准。 */
    val tint: Color? = null,
    val enabled: Boolean = true,
    /** 在这个按钮之前画一条分隔线，用来划分命令组。 */
    val dividerBefore: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * 各页面共用的命令栏框架。
 *
 * 一条 40dp 高的工具条：左侧交给调用方（页面标题、面包屑，或什么都不放），
 * 右侧是 [buttons] 里的快捷按钮组。按钮是占满栏高的 56dp 方块、间距 6dp，
 * 对应参考图实测的 68dp 图标节距。
 *
 * 把「横向排列 + 分隔线」这套结构收在这里之后，
 * 每个页面只需要声明自己需要哪几个按钮。
 */
@Composable
fun MetroCommandBar(
    buttons: List<MetroBarButton>,
    modifier: Modifier = Modifier,
    leading: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(Metro.ToolBarHeight)
            // 与文件标签栏同一个底色，两者连成一条完整的外壳。
            .background(Metro.ChromeBg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
            content = leading,
        )

        buttons.forEachIndexed { index, button ->
            if (index > 0) Spacer(Modifier.width(Metro.CommandButtonGap))
            if (button.dividerBefore) {
                Box(Modifier.width(1.dp).height(20.dp).background(Metro.Divider))
                Spacer(Modifier.width(Metro.CommandButtonGap))
            }
            CommandIcon(button)
        }
    }
}

/** 命中区域占满整条命令栏的高度，悬停底色因此铺满一条而不是图标周围的小方块。 */
@Composable
private fun CommandIcon(button: MetroBarButton) {
    MetroCell(
        modifier = Modifier.size(Metro.CommandButtonWidth, Metro.ToolBarHeight),
        background = Metro.enabledBackground(button.enabled),
        enabled = button.enabled,
        onClick = button.onClick,
    ) {
        MetroIcon(button.icon, button.size, button.tint ?: Metro.TextPrimary)
    }
}

/**
 * 命令栏左侧的页面标题：只有文字，没有图标。
 *
 * [subtitle] 与标题**并列**呈现，同一档字号、同一种颜色——
 * 它并不是副标题，而是标题的一部分（例如「编辑器 · Lumi」）。
 * 两者之间用一个弱化的间隔符分开，靠留白与间隔符而不是字号差来分组。
 *
 * 与面包屑的区别是它不可点击——项目、编辑器这类页面没有层级可回溯。
 */
@Composable
fun MetroBarTitle(title: String, subtitle: String? = null) {
    Spacer(Modifier.width(20.dp))
    Text(title, style = Metro.PageTitle, maxLines = 1)
    if (subtitle != null) {
        Spacer(Modifier.width(10.dp))
        Text(
            text = "·",
            style = Metro.PageTitle.copy(color = Metro.TextMuted),
            maxLines = 1,
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = subtitle,
            style = Metro.PageTitle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 面包屑整条：段与段之间用右箭头分隔，最后一段为当前目录。 */
@Composable
fun MetroCrumbTrail(
    crumbs: List<String>,
    onCrumb: (Int) -> Unit,
) {
    Spacer(Modifier.width(16.dp))
    MetroIcon(MetroIcons.Computer, 16.dp, Metro.TextSecondary)
    crumbs.forEachIndexed { index, crumb ->
        val first = index == 0
        Spacer(Modifier.width(if (first) 15.dp else 13.dp))
        MetroIcon(MetroIcons.ChevronRight, 4.dp, Metro.TextMuted)
        Spacer(Modifier.width(if (first) 12.dp else 11.dp))
        CrumbLabel(crumb, index == crumbs.lastIndex) { onCrumb(index) }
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

// ---- 标题栏

/**
 * 应用自己画的窗口标题栏。
 *
 * 去掉原生标题栏之后，这条栏就是唯一的标题栏，因此每个页面都共用它，
 * 切换页面时按钮不会跳位。
 *
 * **只有中间的空白**交给 [AppWindow.captionDragRegion]：系统把这块区域当标题栏，
 * 按住拖动、双击最大化、拖到边缘吸附都是原生行为。左侧内容与右侧窗口按钮留在
 * 拖动区之外，否则画布会把这些按下当拖动吞掉——返回按钮点了没反应、连点两下
 * 反而最大化，就是这么来的。
 *
 * @param leading 标题栏左侧的内容，一般是标题或面包屑
 */
@Composable
fun MetroCaptionBar(
    modifier: Modifier = Modifier,
    leading: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth().height(Metro.TitleHeight).background(Metro.ChromeBg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            content = leading,
        )
        // 空白处才是拖动区：权重 1 让它占满剩余宽度，同时把两侧控件排除在外。
        Spacer(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .captionDragRegion(),
        )
        if (AppWindow.supportsControls) {
            MetroWindowButtons(
                isMaximized = AppWindow.isMaximized,
                onMinimize = AppWindow::minimize,
                onToggleMaximize = AppWindow::toggleMaximize,
                onClose = AppWindow::close,
            )
        }
    }
}

/**
 * 标题栏右侧的窗口按钮。
 *
 * 和真正的 Windows 一样只有三个：最大化与还原共用同一个位置，
 * 由窗口状态决定画哪个。
 */
@Composable
fun MetroWindowButtons(
    isMaximized: Boolean,
    onMinimize: () -> Unit,
    onToggleMaximize: () -> Unit,
    onClose: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        WindowButton(MetroIcons.Minimize, onMinimize)
        if (isMaximized) {
            WindowButton(MetroIcons.Restore, onToggleMaximize)
        } else {
            WindowButton(MetroIcons.Maximize, onToggleMaximize)
        }
        WindowButton(MetroIcons.Close, onClose, dangerous = true)
    }
}

@Composable
private fun WindowButton(icon: ImageVector, onClick: () -> Unit, dangerous: Boolean = false) {
    // 先取出颜色再交给 lambda：lambda 不是组合函数，不能在里面对令牌取值。
    val closeWash = Metro.CloseHover
    val hoverWash = Metro.HoverWash
    MetroCell(
        modifier = Modifier.size(48.dp, Metro.TitleHeight),
        background = { hovered ->
            when {
                !hovered -> Color.Transparent
                dangerous -> closeWash
                else -> hoverWash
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
 *
 * [showPreview] 为 false 时连图片也退回类型图标——这是设置页
 * 「缩略图预览」开关的效果：关掉后网格不再解码任何位图，滚动更轻。
 */
@Composable
fun MetroThumbnail(tile: MetroTile, showPreview: Boolean = true) {
    val res = tile.thumbnail?.takeIf { showPreview }?.let { metroThumbnails[it] }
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
    showThumbnail: Boolean = true,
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
            MetroThumbnail(tile, showPreview = showThumbnail)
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
