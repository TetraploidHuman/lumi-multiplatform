package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.tetraploid.lumimultiplatform.ui.navigation.LumiDestination
import org.tetraploid.lumimultiplatform.ui.navigation.LocalNavigate

/** 开始屏幕（Windows 10 Mobile 风格）。
 *
 * 布局取自参考截图（1632x564）：
 * - 两个图块分组（「高效工作」/「浏览」），每组上方一行小标题，
 *   宽窗口时并排、窄窗口时上下堆叠；
 * - 最底层是一张实时壁纸。
 *
 * 图块自己通过 [LocalNavigate] 派发跳转，因此这里不需要任何回调参数。
 */
@Composable
fun MetroStartScreen(
    wallpaper: MetroWallpaper,
    state: MetroState,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize()) {
        MetroWallpaperBackground(wallpaper)

        // 一层浅色遮罩让图块在明亮壁纸上依然清晰，参考图也是这么把照片稍微压暗的。
        // 系统自己画亚克力时跳过：遮罩会把模糊一起压暗，还会让 tint 出现色差。
        if (!systemBackdropSupported) {
            Box(Modifier.fillMaxSize().background(Color(0x26000000)))
        }

        Column(Modifier.fillMaxSize()) {
            // 和文件浏览器共用同一条标题栏，切换页面时按钮因此不会跳位。
            MetroCaptionBar()
            StartContent(
                groupTitles = listOf("功能", "项目"),
                projects = state.projectCards,
                state = state,
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
        }
    }
}

/** 以图块为单位描述的开始屏幕网格。
 *
 * 参考图实测：1x1 图块 105px，图块间沟槽 8px，即沟槽为 0.076 个单位。
 * 每组恰好 6 个单位宽 —— `6 * 105 + 5 * 8 = 670px`，与参考图两组实测一致 ——
 * 因为组内每一行的单位数之和都是 6：
 *
 *   mail(4) + 沟槽 + word/excel(2)          = 6
 *   edge(2) + nvidia(2) + intel(2)          = 6
 *   photo(4) + twitter(2)                   = 6
 *   bilibili(4) + anime(2)                  = 6
 *
 * 因此一组是 `6 + 5 * 沟槽` 个单位，两组之间相距 `1.657` 个单位（参考图 174px）。
 */
private const val TILE_GAP_RATIO = 0.076f
private const val GROUP_UNITS = 6f + 5f * TILE_GAP_RATIO
private const val GROUP_GAP_RATIO = 1.657f

/**
 * 各组高度（单位数）。
 *
 * 两个分组现在都是 2 行（4 单位 + 3 条沟槽），因此是同一个值；
 * 合并成一个常量，避免以后只改其中一个导致两组高度不齐。
 */
private const val GROUP_UNITS_H = 4f + 3f * TILE_GAP_RATIO

/** 板面最多允许占用的窗口宽度比例。
 *
 * 这是整体图块尺寸的唯一旋钮：图块由宽度解出，因此缩放它等于缩放整个板面。
 * 取值小于 1，图块才不会在宽桌面窗口里被拉满。
 */
private const val BoardWidthRatio = 0.62f

/** 一组里最多放几个项目：再多就该去项目页看，而不是塞满开始屏幕。 */
private const val MAX_PROJECT_TILES = 4

/** 1x1 图块的尺寸上限，防止超大窗口在比例之后仍然过大。 */
private val MaxTileUnit = 96.dp

/** 1x1 图块的尺寸下限。
 *
 * [BoardWidthRatio] 的作用是阻止图块在宽桌面窗口里被拉长；用在窄窗口上却适得其反，
 * 会把板面饿瘦：图块一路缩小，直到固定尺寸的图标与标题放不进去，
 * 表现就是「图块很小、字母很大」。给图块尺寸兜底才能保住可读性。
 */
private val MinTileUnit = 56.dp

/** 一行分组标题，加上它下方的间距。 */
private val GroupTitleHeight = 30.dp
private val GroupTitleGap = 10.dp

/** 板面四周的留白。 */
private val BoardPadding = 24.dp

/** 图块板面。
 *
 * 一个数字——单位，即 1x1 图块的边长——同时驱动图块尺寸、沟槽与组间距，
 * 因此板面只可能整体等比缩放：图块保持正方、保持比例，
 * 也就不会被压扁或被裁掉。
 *
 * 单位取三个上限中的最小值：横向放下 [BoardWidthRatio] 的窗口宽度、
 * 纵向放得下、以及 [MaxTileUnit]。高度上限阻止窄窗口产出比视口还高的图块；
 * 由于每个上限都保证了放得下，板面只需居中即可。
 *
 * 窄窗口会把第二组重排到第一组下方，Windows 就是这样让开始屏幕适配更少列的。
 */
@Composable
private fun StartContent(
    groupTitles: List<String>,
    projects: List<MetroProject>,
    state: MetroState,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        // 先在此取值，嵌套的滚动作用域就能用它们，而无需隐式接收者——
        // `BoxWithConstraintsScope` 在那里不允许隐式接收者。
        val board = solveBoard(maxWidth, maxHeight)
        val scrollX = rememberScrollState()
        val scrollY = rememberScrollState()

        val content: @Composable () -> Unit = {
            Board(
                board.sideBySide,
                groupTitles,
                projects,
                board.unit,
                board.gap,
                board.groupGap,
                state,
            )
        }

        // 两种独立布局，而不是一个布局挂条件修饰符。板面放得下时相对视口居中，
        // 这要求列撑满视口；放不下时由滚动修饰符接管，内容自然从顶部开始。
        // 把两者混在一列上，滚动修饰符的无界测量会胜出，
        // 板面因此贴在左上角而不是居中。
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopStart) {
            if (board.fitsWidth && board.fitsHeight) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(BoardPadding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    content()
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .then(if (board.fitsWidth) Modifier.fillMaxWidth() else Modifier)
                        .then(if (board.fitsWidth) Modifier else Modifier.horizontalScroll(scrollX))
                        .verticalScroll(scrollY)
                        .padding(BoardPadding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Top,
                ) {
                    content()
                }
            }
        }
    }
}

/** 解算后的板面几何，供布局直接使用。 */
private data class BoardGeometry(
    val sideBySide: Boolean,
    val unit: Dp,
    val gap: Dp,
    val groupGap: Dp,
    val fitsWidth: Boolean,
    val fitsHeight: Boolean,
)

/**
 * 由视口尺寸解算板面几何——纯计算，不涉及组合。
 *
 * 单位取三个上限中的最小值：横向放下 [BoardWidthRatio] 的窗口宽度、纵向放得下、
 * 以及 [MaxTileUnit]；随后再用 [MinTileUnit, MaxTileUnit] 夹取。
 */
private fun solveBoard(
    viewportWidth: Dp,
    viewportHeight: Dp,
): BoardGeometry {
    val available = (viewportWidth - BoardPadding * 2).coerceAtLeast(1.dp)

    // 排版由实际可用空间决定，因此调整 [BoardWidthRatio] 只会改变板面尺寸，
    // 不会顺带在一列与两列之间来回切换。
    val sideBySideUnits = GROUP_UNITS * 2 + GROUP_GAP_RATIO
    val sideBySide = available / sideBySideUnits >= MinTileUnit

    // 这个比例是板面观感大小的总开关：它限制图块能占用多少窗口宽度，
    // 宽屏桌面因此不会把图块拉满整行。
    val allowedWidth = (viewportWidth * BoardWidthRatio).coerceAtMost(available)
    val unitsWide = if (sideBySide) sideBySideUnits else GROUP_UNITS
    val unitsTall = if (sideBySide) {
        GROUP_UNITS_H
    } else {
        GROUP_UNITS_H * 2 + GROUP_GAP_RATIO
    }

    // 同一个未知量受两个约束：板面要**同时**横竖放得下。
    // 取较小值才能让图块保持正方——只按宽度计算，会让窄窗口产出比视口还高的图块。
    // 标题行与板面留白是固定值，先从高度预算里扣掉。
    val widthUnit = allowedWidth / unitsWide
    val titleLines = if (sideBySide) 1 else 2
    val heightUnit = (viewportHeight - BoardPadding * 2 - GroupTitleHeight * titleLines) / unitsTall

    // 用 [MinTileUnit] 兜底才能让局促的窗口仍然可读：图标与标题是固定尺寸，
    // 图块小于它们只会溢出而不是「看起来小」。兜底值可能超出窗口，
    // 因此板面允许滚动。
    val unit = minOf(widthUnit, heightUnit, MaxTileUnit).coerceIn(MinTileUnit, MaxTileUnit)

    // 板面现在可能大于窗口，因此要可滚动，同时在放得下时仍居中。
    // 可滚动列会用无界高度测量，`Arrangement.Center` 因此失效，
    // 所以拆成两种情况：放得下就用普通 Box 居中，放不下才滚动。
    val boardWidth = unit * unitsWide
    val boardHeight = unit * unitsTall + GroupTitleHeight * titleLines

    return BoardGeometry(
        sideBySide = sideBySide,
        unit = unit,
        gap = unit * TILE_GAP_RATIO,
        groupGap = unit * GROUP_GAP_RATIO,
        fitsWidth = boardWidth + BoardPadding * 2 <= viewportWidth,
        fitsHeight = boardHeight + BoardPadding * 2 <= viewportHeight,
    )
}

/**
 * 分组：并排或上下堆叠。
 *
 * 两组内容本身与排列方向无关，因此先收成一个 lambda，
 * 两个分支只负责「横排还是竖排」，不必各写一遍内容。
 */
@Composable
private fun Board(
    sideBySide: Boolean,
    groupTitles: List<String>,
    projects: List<MetroProject>,
    unit: Dp,
    gap: Dp,
    groupGap: Dp,
    state: MetroState,
) {
    val groups: @Composable () -> Unit = {
        StartGroup(groupTitles[0]) { FeatureTiles(unit, gap, state) }
        StartGroup(groupTitles[1]) { ProjectTiles(projects, unit, gap, state) }
    }

    if (sideBySide) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(groupGap),
            verticalAlignment = Alignment.Top,
            content = { groups() },
        )
    } else {
        Column(
            // 撑满可用宽度，图块才会相对窗口居中，
            // 而不是相对两个分组标题中较窄的那个居中。
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(groupGap),
            content = { groups() },
        )
    }
}

/** 板面上的一行图块。 */
@Composable
private fun TileRow(gap: Dp, content: @Composable RowScope.() -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.Top,
        content = content,
    )
}

/** 板面上的一列图块，用于 2x2 区块内部的上下两行。 */
@Composable
private fun TileColumn(gap: Dp, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(gap), content = content)
}

/**
 * 按跨度摆放一个图块。
 *
 * 动作在这里统一派发：图块描述只说明「打开什么」，
 * 具体跳转由 [LocalNavigate] 处理，布局代码因此完全不碰导航。
 */
@Composable
private fun startTile(
    tile: MetroStartTile,
    unit: Dp,
    gap: Dp,
    state: MetroState,
    cols: Int = 1,
    rows: Int = 1,
) {
    val navigate = LocalNavigate.current
    MetroStartCell(tile, unit, cols = cols, rows = rows, gap = gap) {
        when (val action = tile.action) {
            // 图块与侧栏条目是同一个目标，因此直接跳到那一页，
            // 而不是先把用户送回文件浏览器再让他自己点。
            is MetroStartAction.OpenPage -> navigate(LumiDestination.Files(action.page.title))
            is MetroStartAction.OpenProject -> {
                // 顺序很关键：先让状态层打开项目（它会把当前页切到编辑器），
                // 再切到文件浏览器。反之，`navigate` 会带上 `initialNav`，
                // `MetroversalScreen` 随即用 `openPage(项目)` 把页面拉回项目列表，
                // 用户看到的就是「点了却进不去」。
                if (state.openProjectByName(action.name)) {
                    navigate(LumiDestination.Files(MetroPage.Editor.title))
                } else {
                    // 项目已被改名或删除：退回项目页，至少让用户看到现有的项目。
                    navigate(LumiDestination.Files(MetroPage.Projects.title))
                }
            }
            MetroStartAction.Placeholder -> Unit
        }
    }
}

/**
 * 第一组：应用的页面入口，外加一排占位图块。
 *
 * 布局保持原有的 2 行 x 6 单位：
 *
 *   projects(4x2)  editor     startMenu
 *                  settings   about
 *   files(2x2)     nvidia(2x2)   intel(2x2)
 *
 * 第一行是真实入口；第二行是占位——有图标与名字、点击不动，
 * 等对应功能做出来再逐个替换。它们填满栅格，开始屏幕才不会塌成一行。
 */
@Composable
private fun FeatureTiles(unit: Dp, gap: Dp, state: MetroState) {
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        TileRow(gap) {
            startTile(MetroStartData.projects, unit, gap, state, cols = 4, rows = 2)
            TileColumn(gap) {
                TileRow(gap) {
                    startTile(MetroStartData.editor, unit, gap, state)
                    startTile(MetroStartData.startMenu, unit, gap, state)
                }
                TileRow(gap) {
                    startTile(MetroStartData.settings, unit, gap, state)
                    startTile(MetroStartData.about, unit, gap, state)
                }
            }
        }
        TileRow(gap) {
            startTile(MetroStartData.files, unit, gap, state, cols = 2, rows = 2)
            startTile(MetroStartData.nvidia, unit, gap, state, cols = 2, rows = 2)
            startTile(MetroStartData.intel, unit, gap, state, cols = 2, rows = 2)
        }
    }
}

/**
 * 第二组：真实项目。
 *
 * 每行两块（4x2 与 2x2），与第一组的栅格对齐。
 * 项目不足两块时用占位图块补齐，保证这一组不会只剩半行。
 */
@Composable
private fun ProjectTiles(
    projects: List<MetroProject>,
    unit: Dp,
    gap: Dp,
    state: MetroState,
) {
    val slots = projects.take(MAX_PROJECT_TILES)
    // 至少铺满两行，与第一组的高度对齐。
    val rows = maxOf(2, (slots.size + 1) / 2)
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        repeat(rows) { rowIndex ->
            TileRow(gap) {
                repeat(2) { columnIndex ->
                    val project = slots.getOrNull(rowIndex * 2 + columnIndex)
                    // 靠左的块宽、靠右的块窄，与第一行的节奏一致。
                    val cols = if (columnIndex == 0) 4 else 2
                    val tile = project?.let(MetroStartData::projectTile)
                        ?: MetroStartData.placeholderAt(rowIndex, columnIndex)
                    startTile(tile, unit, gap, state, cols = cols, rows = 2)
                }
            }
        }
    }
}

/** 一串图块上方的标题。 */
@Composable
private fun StartGroup(
    title: String,
    content: @Composable () -> Unit,
) {
    Column {
        Text(
            text = title,
            style = Metro.StartGroupTitle,
            modifier = Modifier.padding(bottom = GroupTitleGap),
        )
        content()
    }
}
