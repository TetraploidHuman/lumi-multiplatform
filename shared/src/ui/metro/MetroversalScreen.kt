package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.Dp
import org.jetbrains.compose.resources.imageResource
import org.tetraploid.lumimultiplatform.AppWindow
import org.tetraploid.lumimultiplatform.ui.metro.MetroBlur.drawAcrylic
import org.tetraploid.lumimultiplatform.ui.navigation.LumiDestination
import org.tetraploid.lumimultiplatform.ui.navigation.LocalNavigate

/** Metroversal 文件浏览器的可交互复刻。
 *
 * 分层：
 * 1. 一张真实壁纸铺满窗口；
 * 2. 281dp 的亚克力导航面板，画在同一张照片的模糊采样之上，
 *    因此能透出壁纸的明暗结构；
 * 3. 不透明的内容区（#1F1F1F），含标题栏、命令栏、排序行、
 *    缩略图网格与底部命令栏。
 */
@Preview
@Composable
fun MetroversalScreenPreview() {
    MetroversalScreen(wallpaper = MetroWallpaper.default)
}

@Composable
fun MetroversalScreen(
    wallpaper: MetroWallpaper,
    initialNav: String? = null,
) {
    val state = rememberMetroState()

    // 从开始屏幕的图块进入时，跳到指定的侧栏条目。
    LaunchedEffect(initialNav) {
        initialNav?.let { label ->
            MetroPage.entries.firstOrNull { it.title == label }?.let(state::openPage)
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val aspect = constraints.maxWidth.toFloat() / constraints.maxHeight.coerceAtLeast(1)
        val wallpaperBitmap = rememberWallpaperBitmap(wallpaper, aspect)

        // 一个动画值同时驱动面板宽度、文字过渡和工具行，
        // 两种布局之间因此没有生硬跳变。
        val collapse by animateFloatAsState(
            targetValue = if (state.navExpanded) 0f else 1f,
            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
            label = "navCollapse",
        )
        val navWidth = lerp(Metro.NavWidth, Metro.NavRailWidth, collapse)

        Box(Modifier.fillMaxSize()) {
            MetroWallpaperBackground(wallpaper)

            Column(Modifier.fillMaxSize()) {
                // 标题栏横跨整个窗口：侧栏从它下方开始，不再占用它的空间。
                CaptionBar(state)

                Row(Modifier.fillMaxSize()) {
                    AcrylicNavPanel(state, wallpaperBitmap, navWidth, collapse)

                    // 内容区裁到自己的边界：页面滑动时新页从侧面进入，
                    // 若不裁剪会越界压到左侧的导航面板上。
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Metro.ContentBg)
                            .clipToBounds(),
                    ) {
                        PageContent(state)
                    }
                }
            }

            BlockingToast(state.toastText)
        }
    }
}

/**
 * 右侧内容区：页面之间横向滑入滑出。
 *
 * 方向跟着页面在侧栏里的先后顺序走：往下面的页面走时新页从右侧进，
 * 往上走时从左侧进，和文件网格的翻页手感一致。
 */
@Composable
private fun PageContent(state: MetroState) {
    AnimatedContent(
        targetState = state.page,
        transitionSpec = {
            val forward = targetState.ordinal >= initialState.ordinal
            val sign = if (forward) 1 else -1
            val enter = fadeIn(tween(220)) + slideInHorizontally(tween(220)) { sign * it / 18 }
            val exit = fadeOut(tween(160)) + slideOutHorizontally(tween(160)) { -sign * it / 18 }

            (enter togetherWith exit).using(SizeTransform(clip = false) { _, _ -> tween(0) })
        },
        label = "page",
    ) { page ->
        when (page) {
            MetroPage.Projects -> ProjectListPage(state)
            MetroPage.Editor -> MetroEditorPane(state)
            MetroPage.StartMenu -> StartMenuPage(state)
            MetroPage.About -> AboutPage(state)
            MetroPage.Settings -> SettingsPage(state)
        }
    }
}

// ------------------------------------------------------------------ 各页面

/**
 * 项目页：卡片列表 + 「新建项目」对话框。
 *
 * 这一页的命令面是「项目」本身：新建、排序、切换视图。刷新在这里没有意义
 * （数据是内存里的），因此不放刷新。
 */
@Composable
private fun ProjectListPage(state: MetroState) {
    MetroPageScaffold(
        title = MetroPage.Projects.title,
        // 标题右侧显示当前排序方式：切换是循环的，写出来才知道现在按什么排。
        subtitle = state.projectSort.label,
        buttons = listOf(
            MetroBarButton(MetroIcons.Plus, 15.dp, onClick = state::openNewProjectDialog),
            MetroBarButton(
                icon = MetroIcons.Import,
                size = 15.dp,
                dividerBefore = true,
                onClick = state::openImportDialog,
            ),
            MetroBarButton(
                icon = MetroIcons.Sort,
                size = 18.dp,
                dividerBefore = true,
                onClick = state::cycleProjectSort,
            ),
            MetroBarButton(
                icon = MetroIcons.Search,
                size = 18.dp,
                onClick = state::toggleProjectSearch,
            ),
        ),
    ) {
        // 搜索框：只在点过搜索按钮后占一行，不挤占默认视图。
        if (state.projectSearchOpen) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Metro.GridLeft, vertical = 6.dp),
            ) {
                MetroTextField(
                    value = state.projectQuery,
                    onValueChange = state::updateProjectQuery,
                    placeholder = "搜索项目名或说明",
                )
            }
        }

        Box(Modifier.fillMaxWidth().weight(1f)) {
            val visible = state.visibleProjects
            if (visible.isEmpty()) {
                // 搜索无结果时说明原因，而不是留一片空白。
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (state.projectQuery.isBlank()) {
                            "还没有项目。点右上角的加号新建一个。"
                        } else {
                            "没有匹配「${state.projectQuery}」的项目。"
                        },
                        style = Metro.BodyText.copy(color = Metro.TextMuted),
                    )
                }
            } else {
                MetroProjectGrid(
                    projects = visible,
                    onOpen = state::enterProject,
                    onRename = { project -> state.openRenameProjectDialog(project.name) },
                    onDelete = { project -> state.requestDeleteProject(project.name) },
                )
            }
        }
    }

    if (state.newProjectOpen) {
        NewProjectDialog(state)
    }

    if (state.renamingProject != null) {
        RenameProjectDialog(state)
    }

    if (state.importOpen) {
        ImportProjectDialog(state)
    }

    ProjectDeleteConfirmDialog(state)
}

/** 项目页的删除确认；与编辑器里的文件删除共用同一个待确认状态。 */
@Composable
private fun ProjectDeleteConfirmDialog(state: MetroState) {
    val pending = state.pendingDelete as? PendingDelete.Project ?: return
    MetroDialog(
        title = "删除确认",
        confirmLabel = "删除",
        onConfirm = state::confirmPendingDelete,
        onDismiss = state::dismissPendingDelete,
    ) {
        Text("确定要删除项目「${pending.name}」吗？", style = Metro.BodyText)
        Spacer(Modifier.height(8.dp))
        Text(
            text = "项目里的所有文件都会一起删除，此操作不可撤销。",
            style = Metro.TileLabel.copy(color = Metro.TextMuted),
        )
    }
}

/** 重命名项目的对话框。 */
@Composable
private fun RenameProjectDialog(state: MetroState) {
    MetroDialog(
        title = "重命名项目",
        confirmLabel = "重命名",
        onConfirm = state::confirmRenameProject,
        onDismiss = state::dismissRenameProjectDialog,
        confirmEnabled = state.canRenameProject,
    ) {
        Text("项目名称", style = Metro.BodyText.copy(color = Metro.TextSecondary))
        Spacer(Modifier.height(6.dp))
        MetroTextField(
            value = state.renameProjectDraft,
            onValueChange = state::updateRenameProjectDraft,
            placeholder = "例如 demo",
            onSubmit = state::confirmRenameProject,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "项目里的文件会一起保留。",
            style = Metro.TileLabel.copy(color = Metro.TextMuted),
        )
    }
}

/**
 * 导入项目的对话框。
 *
 * 粘贴导出的文本即可；解析失败时把原因显示在输入框下方，
 * 而不是弹一个独立的错误提示——用户需要边改边看到问题。
 */
@Composable
private fun ImportProjectDialog(state: MetroState) {
    MetroDialog(
        title = "导入项目",
        confirmLabel = "导入",
        onConfirm = state::confirmImport,
        onDismiss = state::dismissImportDialog,
        confirmEnabled = state.importText.isNotBlank(),
    ) {
        Text("粘贴导出的项目文本", style = Metro.BodyText.copy(color = Metro.TextSecondary))
        Spacer(Modifier.height(6.dp))
        MetroTextArea(
            value = state.importText,
            onValueChange = state::updateImportText,
            placeholder = "lumi-project\t1\nname\t…",
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = state.importError ?: "重名时会自动加上序号，不会覆盖已有项目。",
            style = Metro.TileLabel.copy(
                color = if (state.importError != null) Metro.ErrorText else Metro.TextMuted,
            ),
        )
    }
}

/** 新建项目的对话框：填名字，回车或确认创建。 */
@Composable
private fun NewProjectDialog(state: MetroState) {
    MetroDialog(
        title = "新建项目",
        confirmLabel = "创建",
        onConfirm = state::confirmNewProject,
        onDismiss = state::dismissNewProjectDialog,
        confirmEnabled = state.canCreateProject,
    ) {
        Text("项目名称", style = Metro.BodyText.copy(color = Metro.TextSecondary))
        Spacer(Modifier.height(6.dp))
        MetroTextField(
            value = state.newProjectName,
            onValueChange = state::updateNewProjectName,
            placeholder = "例如 lumi-samples",
            onSubmit = state::confirmNewProject,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (state.newProjectName.isNotBlank() && !state.canCreateProject) {
                "已经有同名项目。"
            } else {
                "创建后可以在项目里添加文件。"
            },
            style = Metro.TileLabel.copy(color = Metro.TextMuted),
        )
    }
}

/**
 * 开始菜单页：开始屏幕的图块布局预览。
 *
 * 命令面是「打开哪个开始屏幕分组」，因此给的是切换分组与刷新预览。
 */
@Composable
private fun StartMenuPage(state: MetroState) {
    MetroPageScaffold(
        title = MetroPage.StartMenu.title,
        buttons = listOf(
            // 只保留真正有行为的按钮；「高效工作」「浏览」没有后端，
            // 与其留一个点了只弹提示的图标，不如不显示。
            MetroBarButton(MetroIcons.Refresh, 17.dp, onClick = state::refresh),
        ),
    ) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = 24.dp, top = 16.dp, end = 24.dp),
        ) {
            Text("开始屏幕", style = Metro.StartGroupTitle)
            Spacer(Modifier.height(6.dp))
            Text(
                "开始屏幕是应用的入口，右侧的图块布局在这里预览。",
                style = Metro.BodyText.copy(color = Metro.TextMuted),
            )
        }
    }
}

/**
 * 关于页：版本与项目说明。
 *
 * 命令面是「了解这个应用」：文档、仓库、以及反馈入口。
 */
@Composable
private fun AboutPage(state: MetroState) {
    MetroPageScaffold(
        title = MetroPage.About.title,
        buttons = listOf(
            // 文档、仓库、反馈都需要外部链接或网络，当前没有接入，
            // 因此这一页不放按钮，只把信息陈列出来。
        ),
    ) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = 24.dp, top = 16.dp, end = 24.dp),
        ) {
            Text("Lumi Multiplatform", style = Metro.StartGroupTitle)
            Spacer(Modifier.height(6.dp))
            Text("版本 0.1 · Compose Multiplatform", style = Metro.BodyText.copy(color = Metro.TextMuted))
            Spacer(Modifier.height(14.dp))
            Text(
                "一个用 Kotlin 与 Compose 复刻的 Windows 10 Mobile 风格界面，" +
                    "包含开始屏幕、文件浏览器与 Lumi 语言编辑器。",
                style = Metro.BodyText.copy(color = Metro.TextSecondary),
            )
        }
    }
}

/**
 * 设置页：外观与浏览行为。
 *
 * 命令面是「改完怎么办」：恢复默认。开关本身在内容里。
 */
@Composable
private fun SettingsPage(state: MetroState) {
    MetroPageScaffold(
        title = MetroPage.Settings.title,
        buttons = listOf(
            MetroBarButton(
                icon = MetroIcons.Refresh,
                size = 17.dp,
                onClick = state::resetSettings,
            ),
        ),
    ) {
        MetroSettingsPane(state, Modifier.weight(1f).fillMaxWidth())
    }
}

// ------------------------------------------------------------------ 面板

@Composable
private fun AcrylicNavPanel(
    state: MetroState,
    wallpaper: ImageBitmap,
    width: Dp,
    collapse: Float,
) {
    Box(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .clipToBounds()
            .drawBehind {
                drawAcrylic(
                    rect = Rect(0f, 0f, size.width, size.height),
                    wallpaper = wallpaper,
                )
            },
    ) {
        Column(Modifier.fillMaxSize()) {
            // 汉堡按钮在侧栏自己的顶部：它只影响侧栏，因此不属于横跨全宽的标题栏。
            //
            // 命中区域与导航条目里的图标一样限定在 48dp 方块内，
            // 否则按钮会撑满整条侧栏宽度，悬停底色也铺成一整条。
            Box(Modifier.fillMaxWidth().height(Metro.TitleHeight)) {
                MetroCell(
                    modifier = Modifier.size(Metro.NavRailWidth, Metro.TitleHeight),
                    onClick = state::toggleNav,
                ) {
                    MetroIcon(MetroIcons.Menu, 13.dp, Metro.TextPrimary)
                }
            }

            MetroData.navItems.forEach { item ->
                MetroNavRow(
                    label = item.label,
                    icon = item.icon,
                    selected = state.page == item.page,
                    collapse = collapse,
                    onClick = { state.openPage(item.page) },
                )
            }

            // 设置固定在面板最下方：它不属于页面列表，用弹簧把上面的列表撑开。
            // 条目本身贴住面板底边，因此不再留尾部间距。
            Spacer(Modifier.weight(1f))
            MetroNavRow(
                label = MetroData.settingsNav.label,
                icon = MetroData.settingsNav.icon,
                selected = state.page == MetroPage.Settings,
                collapse = collapse,
                onClick = { state.openPage(MetroPage.Settings) },
            )
        }
    }
}

@Composable
private fun CaptionBar(state: MetroState) {
    val navigate = LocalNavigate.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(Metro.TitleHeight)
            .background(Metro.ChromeBg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 返回箭头固定在标题栏最左侧。
        //
        // 优先级：先退回项目卡片列表（若正停在某个项目里），
        // 再沿页面栈回退，最后退回开始屏幕。
        MetroCell(
            modifier = Modifier.size(48.dp, Metro.TitleHeight),
            onClick = {
                when {
                    state.canGoBackPage -> state.goBackPage()
                    else -> navigate(LumiDestination.Start)
                }
            },
        ) {
            MetroIcon(MetroIcons.Back, 14.dp, Metro.TextPrimary)
        }

        WallpaperLabel(state)
        Spacer(Modifier.weight(1f))
        // 只有真正能控制窗口的平台才显示这三个按钮：
        // 浏览器与 Android 上它们点了不会有任何反应，不如不显示。
        if (AppWindow.supportsControls) {
            MetroWindowButtons(
                onMinimize = AppWindow::minimize,
                onMaximize = AppWindow::toggleMaximize,
                onRestore = AppWindow::toggleMaximize,
                onClose = AppWindow::close,
            )
        }
    }
}

@Composable
private fun WallpaperLabel(state: MetroState) {
    MetroCell(
        modifier = Modifier.height(22.dp),
        background = { Metro.IconItemSelected },
        contentPadding = PaddingValues(horizontal = 8.dp),
        onClick = state::cycleWallpaper,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MetroIcon(MetroIcons.ImageView, 13.dp, Metro.TextSecondary)
            Spacer(Modifier.width(6.dp))
            Text(
                text = state.wallpaper.label,
                style = Metro.MenuText.copy(color = Metro.TextSecondary),
                maxLines = 1,
            )
            Spacer(Modifier.width(5.dp))
            MetroIcon(MetroIcons.ChevronDown, 8.dp, Metro.TextMuted)
        }
    }
}

// ------------------------------------------------------------------ 网格

@Composable
private fun MetroTileGrid(state: MetroState, page: MetroPage, trailKey: Pair<MetroPage, List<String>>) {
    if (state.listView) {
        MetroTileList(state, page)
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = ((maxWidth - Metro.GridLeft) / (Metro.TileWidth + Metro.TileGap))
            .toInt().coerceAtLeast(1)
        val tiles = state.visibleTilesOf(page)

        // 只有切换文件夹才做动画。改变尺寸（收起侧栏、调整窗口）**不能**重启过渡，
        // 否则多层网格会叠在一起，缩略图随之闪烁。
        //
        // 切页由外层 [PageContent] 负责，因此页面变化时用零时长过渡，
        // 不再顺带播一次文件夹滑动。
        AnimatedContent(
            targetState = trailKey,
            transitionSpec = {
                if (initialState.first != targetState.first) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    // 沿前进方向滑入：前进从右侧进，后退从左侧进。
                    val sign = if (state.direction == NavDirection.Back) -1 else 1
                    val enter = fadeIn(tween(190)) + slideInHorizontally(tween(190)) { sign * it / 26 }
                    val exit = fadeOut(tween(120)) + slideOutHorizontally(tween(120)) { -sign * it / 26 }

                    // 尺寸变换会在中间宽度重新测量网格，令列数来回翻转并重启重排动画，
                    // 切换文件夹时的抖动就是这么来的。
                    (enter togetherWith exit).using(SizeTransform(clip = false) { _, _ -> tween(0) })
                }
            },
            label = "grid",
        ) { _ ->
            MetroTileRows(
                tiles = tiles,
                columns = columns,
                selectedTile = state.selectedTile,
                // 缩略图与紧凑排布都只是渲染层的偏好，直接传下去即可。
                showThumbnails = state.thumbnailsEnabled,
                compact = state.compactSpacing,
                onSelect = { state.selectedTile = it },
                onOpen = state::openTile,
            )
        }
    }
}

/** 单个位置的扁平网格内容；[columns] 变化时带动画重排。 */
@Composable
private fun MetroTileRows(
    tiles: List<MetroTile>,
    columns: Int,
    selectedTile: String?,
    showThumbnails: Boolean,
    compact: Boolean,
    onSelect: (String) -> Unit,
    onOpen: (MetroTile) -> Unit,
) {
    if (tiles.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("This folder is empty", style = Metro.CrumbText)
        }
        return
    }
    // 紧凑排布把行列间距压到默认的一半，一屏因此能多放一行一列。
    val gap = if (compact) Metro.TileGap / 2 else Metro.TileGap
    val cellHeight = if (compact) Metro.CellHeight - 8.dp else Metro.CellHeight

    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        MetroReflowGrid(
            items = tiles,
            key = { it.name },
            columns = columns,
            cellWidth = Metro.TileWidth,
            cellHeight = cellHeight,
            modifier = Modifier.fillMaxWidth(),
            leading = Metro.GridLeft,
            gap = gap,
        ) { tile ->
            MetroTileCell(
                tile = tile,
                selected = selectedTile == tile.name,
                showThumbnail = showThumbnails,
                onSelect = { onSelect(tile.name) },
                onOpen = { onOpen(tile) },
            )
        }
    }
}

@Composable
private fun MetroTileList(state: MetroState, page: MetroPage) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = Metro.GridLeft),
    ) {
        state.visibleTilesOf(page).forEach { tile ->
            ListRow(tile, selected = state.selectedTile == tile.name) {
                if (tile.isFolder) state.openTile(tile) else state.selectedTile = tile.name
            }
        }
    }
}

/** 列表视图的一行：缩略图 + 名称。 */
@Composable
private fun ListRow(tile: MetroTile, selected: Boolean, onClick: () -> Unit) {
    MetroCell(
        modifier = Modifier.fillMaxWidth().height(36.dp),
        background = Metro.selectedBackground(
            selected = selected,
            fill = Metro.TileSelected,
            hover = Metro.TileHover,
        ),
        contentAlignment = Alignment.CenterStart,
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp)) { MetroThumbnail(tile) }
            Spacer(Modifier.width(12.dp))
            Text(tile.name, style = Metro.TileLabel, maxLines = 1)
        }
    }
}

// ------------------------------------------------------------------ 辅助

/** 占位动作使用的自动消失小提示。 */
@Composable
private fun BlockingToast(text: String?) {
    if (text == null) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color(0x33000000)),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            modifier = Modifier
                .padding(bottom = 64.dp)
                .background(Metro.ChromeBg)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Text(text, style = Metro.BarText)
        }
    }
}

 /**
  * 解码壁纸并按视口宽高比裁切，与 `ContentScale.Crop` 的可见结果一致，
  * 亚克力采样才能和背后的照片对齐。
  */
@Composable
private fun rememberWallpaperBitmap(wallpaper: MetroWallpaper, viewportAspect: Float): ImageBitmap {
    val original = imageResource(wallpaper.resource)
    return remember(original, viewportAspect) {
        val width = 480
        val height = (width / viewportAspect).toInt().coerceAtLeast(2)
        MetroBlur.coverCrop(original, width, height)
    }
}
