package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/** 一个开始图块会打开什么。 */
sealed interface MetroStartAction {
    /** 跳到导航面板里的某一页（项目、编辑器、设置…）。 */
    data class OpenPage(val page: MetroPage) : MetroStartAction

    /**
     * 打开某个具体项目：跳到文件浏览器并把它设为当前项目。
     *
     * 用项目名而不是对象引用：图块描述是静态数据，项目却是可增删改的。
     */
    data class OpenProject(val name: String) : MetroStartAction

    /** 尚未实现的功能占位。 */
    data object Placeholder : MetroStartAction
}

/**
 * 一个开始图块的外观与去向。
 *
 * [accent] 为空表示跟随主题强调色。这里不再为每个功能编一个品牌色——
 * 同一屏里颜色只承担「是不是重点」这一个含义，而不是给每个图标配个底色。
 */
data class MetroStartTile(
    val label: String,
    val accent: Color? = null,
    val action: MetroStartAction = MetroStartAction.Placeholder,
    val icon: ImageVector? = null,
    val caption: String? = null,
)

/**
 * 开始屏幕的内容。
 *
 * 每一项都对应应用里真实存在的页面或项目，不再放与功能无关的占位图块。
 * 项目类图块由 [projectTile] 依据真实项目列表生成，
 * 因此新建项目后回到开始屏幕就能看到它。
 */
object MetroStartData {

    // ---- 固定入口 -------------------------------------------------------

    val projects = MetroStartTile(
        label = "项目",
        action = MetroStartAction.OpenPage(MetroPage.Projects),
        icon = MetroIcons.Folder,
        caption = "项目",
    )

    val editor = MetroStartTile(
        label = "编辑器",
        action = MetroStartAction.OpenPage(MetroPage.Editor),
        icon = MetroIcons.Edit,
        caption = "编辑器",
    )

    val startMenu = MetroStartTile(
        label = "开始菜单",
        action = MetroStartAction.OpenPage(MetroPage.StartMenu),
        icon = MetroIcons.Menu,
        caption = "开始菜单",
    )

    val settings = MetroStartTile(
        label = "设置",
        action = MetroStartAction.OpenPage(MetroPage.Settings),
        icon = MetroIcons.Settings,
        caption = "设置",
    )

    val about = MetroStartTile(
        label = "关于",
        action = MetroStartAction.OpenPage(MetroPage.About),
        icon = MetroIcons.Computer,
        caption = "关于",
    )

    /** 第一组的固定项，顺序即开始屏幕上的顺序。 */
    val fixedTiles: List<MetroStartTile> = listOf(projects, editor, startMenu, settings, about)

    // ---- 项目图块 -------------------------------------------------------

    /**
     * 把一个真实项目变成图块。
     *
     * 标题与说明都来自项目本身；图块底色跟随主题——颜色在这里不是信息，
     * 项目之间靠名字区分就够了。
     */
    fun projectTile(project: MetroProject): MetroStartTile = MetroStartTile(
        label = project.name,
        action = MetroStartAction.OpenProject(project.name),
        icon = MetroIcons.FileCode,
        caption = project.name,
    )
}
