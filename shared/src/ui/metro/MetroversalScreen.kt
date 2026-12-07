package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.Dp
import org.jetbrains.compose.resources.imageResource
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiStrings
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
    MetroversalScreen(wallpaper = MetroWallpaper.default, state = rememberMetroState())
}

@Composable
fun MetroversalScreen(
    wallpaper: MetroWallpaper,
    state: MetroState,
    initialNav: MetroPage? = null,
) {

    // 从开始屏幕的图块进入时，跳到指定的页面。
    LaunchedEffect(initialNav) {
        initialNav?.let(state::openPage)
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

            // 对话框统一挂在最外层：它们是覆盖层，必须铺满整个窗口
            // （含左侧导航面板），不能只盖住右侧内容区。
            MetroDialogHost(state)
        }
    }
}

/**
 * 全屏对话框宿主。
 *
 * 所有对话框都在这里按状态渲染。放在根 `Box` 最上层，因此能盖住导航面板、
 * 标题栏与内容区；页面内部不再各自渲染对话框，否则会被页面的
 * `clipToBounds` 裁掉，遮罩只能覆盖半个窗口。
 *
 * 每个对话框都套一层 [AnimatedVisibility]：关闭时状态会立刻变 false，
 * 但组件先播完淡出再卸载，用户看到的是「收回」而不是硬消失。
 */
@Composable
private fun MetroDialogHost(state: MetroState) {
    // 遮罩与面板共用一套时长，看起来像一次整体的弹出／收回。
    // **缩放只作用在面板上**：全屏遮罩如果一起缩放，边缘会露出一圈没被压暗的界面。
    val enter = fadeIn(tween(150))
    val exit = fadeOut(tween(110))

    AnimatedVisibility(state.newProjectOpen, enter = enter, exit = exit) {
        NewProjectDialog(state)
    }
    AnimatedVisibility(state.renamingProject != null, enter = enter, exit = exit) {
        RenameProjectDialog(state)
    }
    AnimatedVisibility(state.importOpen, enter = enter, exit = exit) {
        ImportProjectDialog(state)
    }
    AnimatedVisibility(
        state.pendingDelete is PendingDelete.Project,
        enter = enter,
        exit = exit,
    ) {
        ProjectDeleteConfirmDialog(state)
    }

    AnimatedVisibility(state.newFileOpen, enter = enter, exit = exit) {
        NewFileDialog(state)
    }
    AnimatedVisibility(state.renamingFile != null, enter = enter, exit = exit) {
        RenameFileDialog(state)
    }
    AnimatedVisibility(state.exportText != null, enter = enter, exit = exit) {
        ExportProjectDialog(state)
    }
    AnimatedVisibility(
        state.pendingDelete is PendingDelete.File,
        enter = enter,
        exit = exit,
    ) {
        FileDeleteConfirmDialog(state)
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
    val s = LocalLumiStrings.current
    MetroPageScaffold(
        title = MetroPage.Projects.title(s),
        // 标题右侧显示当前排序方式：切换是循环的，写出来才知道现在按什么排。
        subtitle = state.projectSort.label(s),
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
                    placeholder = s.searchProjectsHint,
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
                            s.noProjectsYet
                        } else {
                            s.noProjectMatches(state.projectQuery)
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
}

/** 项目页的删除确认；与编辑器里的文件删除共用同一个待确认状态。 */
@Composable
private fun ProjectDeleteConfirmDialog(state: MetroState) {
    val s = LocalLumiStrings.current
    val pending = state.pendingDelete as? PendingDelete.Project ?: return
    MetroDialog(
        title = s.deleteConfirmTitle,
        confirmLabel = s.delete,
        onConfirm = state::confirmPendingDelete,
        onDismiss = state::dismissPendingDelete,
    ) {
        Text(s.deleteConfirmQuestion(pending.name), style = Metro.BodyText)
        Spacer(Modifier.height(8.dp))
        Text(
            text = s.deleteProjectNote,
            style = Metro.TileLabel.copy(color = Metro.TextMuted),
        )
    }
}

/** 重命名项目的对话框。 */
@Composable
private fun RenameProjectDialog(state: MetroState) {
    val s = LocalLumiStrings.current
    MetroDialog(
        title = s.renameProjectTitle,
        confirmLabel = s.rename,
        onConfirm = state::confirmRenameProject,
        onDismiss = state::dismissRenameProjectDialog,
        confirmEnabled = state.canRenameProject,
    ) {
        Text(s.labelProjectName, style = Metro.BodyText.copy(color = Metro.TextSecondary))
        Spacer(Modifier.height(6.dp))
        MetroTextField(
            value = state.renameProjectDraft,
            onValueChange = state::updateRenameProjectDraft,
            placeholder = s.placeholderProjectNameShort,
            onSubmit = state::confirmRenameProject,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = s.renameProjectHint,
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
    val s = LocalLumiStrings.current
    MetroDialog(
        title = s.importProjectTitle,
        confirmLabel = s.importLabel,
        onConfirm = state::confirmImport,
        onDismiss = state::dismissImportDialog,
        confirmEnabled = state.importText.isNotBlank(),
    ) {
        Text(s.importProjectHint, style = Metro.BodyText.copy(color = Metro.TextSecondary))
        Spacer(Modifier.height(6.dp))
        MetroTextArea(
            value = state.importText,
            onValueChange = state::updateImportText,
            placeholder = "lumi-project\t1\nname\t…",
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = state.importError ?: s.importConflictHint,
            style = Metro.TileLabel.copy(
                color = if (state.importError != null) Metro.ErrorText else Metro.TextMuted,
            ),
        )
    }
}

/** 新建项目的对话框：填名字，回车或确认创建。 */
@Composable
private fun NewProjectDialog(state: MetroState) {
    val s = LocalLumiStrings.current
    MetroDialog(
        title = s.newProjectTitle,
        confirmLabel = s.create,
        onConfirm = state::confirmNewProject,
        onDismiss = state::dismissNewProjectDialog,
        confirmEnabled = state.canCreateProject,
    ) {
        Text(s.labelProjectName, style = Metro.BodyText.copy(color = Metro.TextSecondary))
        Spacer(Modifier.height(6.dp))
        MetroTextField(
            value = state.newProjectName,
            onValueChange = state::updateNewProjectName,
            placeholder = s.placeholderProjectName,
            onSubmit = state::confirmNewProject,
        )
        Spacer(Modifier.height(14.dp))
        Text(s.labelTemplate, style = Metro.BodyText.copy(color = Metro.TextSecondary))
        Spacer(Modifier.height(6.dp))
        // 三个模板各占一行：名字与一句说明并排，选中的一行用强调色底。
        MetroData.ProjectTemplate.entries.forEach { template ->
            MetroSelectableRow(
                label = template.label,
                selected = state.newProjectTemplate == template,
                onClick = { state.updateNewProjectTemplate(template) },
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (state.newProjectName.isNotBlank() && !state.canCreateProject) {
                s.projectNameTaken
            } else {
                state.newProjectTemplate.description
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
    val s = LocalLumiStrings.current
    MetroPageScaffold(
        title = MetroPage.StartMenu.title(s),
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
            Text(s.startMenuPreviewTitle, style = Metro.StartGroupTitle)
            Spacer(Modifier.height(6.dp))
            Text(
                s.startMenuPreviewHint,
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
    val s = LocalLumiStrings.current
    MetroPageScaffold(
        title = MetroPage.About.title(s),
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
            Text(s.aboutVersion, style = Metro.BodyText.copy(color = Metro.TextMuted))
            Spacer(Modifier.height(14.dp))
            Text(
                s.aboutDescription,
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
    val s = LocalLumiStrings.current
    MetroPageScaffold(
        title = MetroPage.Settings.title(s),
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
    val s = LocalLumiStrings.current
    // 系统画出亚克力时面板让出背景，模糊才透得出来；同时垫一层 alpha 1 的底，
    // 否则分层窗口里这块区域会点击穿透。其它平台面板自己对壁纸做一次模糊。
    Box(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .clipToBounds()
            .acrylicSurface(wallpaper),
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
                    label = item.label(s),
                    icon = item.icon,
                    selected = state.page == item.page,
                    collapse = collapse,
                    onClick = { state.openPage(item.page) },
                )
            }

            // 「关于」固定在面板最下方：它不属于页面列表，用弹簧把上面的列表撑开。
            // 条目本身贴住面板底边，因此不再留尾部间距。
            Spacer(Modifier.weight(1f))
            MetroNavRow(
                label = MetroData.pinnedNav.label(s),
                icon = MetroData.pinnedNav.icon,
                selected = state.page == MetroData.pinnedNav.page,
                collapse = collapse,
                onClick = { state.openPage(MetroData.pinnedNav.page) },
            )
        }
    }
}

@Composable
private fun CaptionBar(state: MetroState) {
    val navigate = LocalNavigate.current
    MetroCaptionBar(
        leading = {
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
        },
    )
}

@Composable
private fun WallpaperLabel(state: MetroState) {
    // 先取色：background lambda 不在组合作用域内。
    val fill = Metro.IconItemSelected
    MetroCell(
        modifier = Modifier.height(22.dp),
        background = { fill },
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
