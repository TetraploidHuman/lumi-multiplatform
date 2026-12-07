package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import org.tetraploid.lumimultiplatform.ui.design.LumiStrings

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
    //
    // 这些图块的名字随界面语言变化，因此做成函数而不是常量：
    // 常量会在首次访问时把当时的语言固化下来，切换语言后就再也不更新了。

    fun projects(s: LumiStrings) = MetroStartTile(
        label = s.tileProjects,
        action = MetroStartAction.OpenPage(MetroPage.Projects),
        icon = MetroIcons.Folder,
        caption = s.tileProjects,
    )

    /*
     * 下面这四个都是应用里真实存在的页面，因此放在原来占位图块的位置上。
     *
     * 它们此前只以 1x1 的迷你图块出现过：最小块不显示文字，只剩一个图标，
     * 既看不出是什么、也点不准。现在统一按 2x2 摆放，名字与图标都能看清。
     */

    fun editor(s: LumiStrings) = MetroStartTile(
        label = s.tileEditor,
        action = MetroStartAction.OpenPage(MetroPage.Editor),
        icon = MetroIcons.Edit,
        caption = s.tileEditor,
    )

    fun startMenu(s: LumiStrings) = MetroStartTile(
        label = s.tileStartMenu,
        action = MetroStartAction.OpenPage(MetroPage.StartMenu),
        icon = MetroIcons.Menu,
        caption = s.tileStartMenu,
    )

    fun settings(s: LumiStrings) = MetroStartTile(
        label = s.tileSettings,
        action = MetroStartAction.OpenPage(MetroPage.Settings),
        icon = MetroIcons.Settings,
        caption = s.tileSettings,
    )

    fun about(s: LumiStrings) = MetroStartTile(
        label = s.tileAbout,
        action = MetroStartAction.OpenPage(MetroPage.About),
        icon = MetroIcons.Computer,
        caption = s.tileAbout,
    )

    // ---- 占位 -----------------------------------------------------------
    //
    // 这些图块显示图标与名字，但点击不做任何事：
    // 它们占据栅格、维持开始屏幕的满铺观感，等对应功能做出来再替换。
    // 判断依据是 [MetroStartAction.Placeholder]，不需要额外样式。

    fun nvidia(s: LumiStrings) = MetroStartTile(
        label = s.tileNvidia,
        action = MetroStartAction.Placeholder,
        caption = s.tileNvidiaCaption,
    )

    fun intel(s: LumiStrings) = MetroStartTile(
        label = s.tileIntel,
        action = MetroStartAction.Placeholder,
        caption = s.tileIntelCaption,
    )

    fun word(s: LumiStrings) = MetroStartTile(s.tileWord, action = MetroStartAction.Placeholder)
    fun excel(s: LumiStrings) = MetroStartTile(s.tileExcel, action = MetroStartAction.Placeholder)
    fun store(s: LumiStrings) = MetroStartTile(s.tileStore, action = MetroStartAction.Placeholder)
    fun twitter(s: LumiStrings) = MetroStartTile(s.tileTwitter, action = MetroStartAction.Placeholder)

    /** 第二行左侧那块：与第一行的「项目」同宽。 */
    fun files(s: LumiStrings) = MetroStartTile(
        label = s.tileFiles,
        action = MetroStartAction.Placeholder,
        icon = MetroIcons.Folder,
        caption = s.tileFiles,
    )

    /** 项目不足时补齐用，视觉上与真实项目一致，只是点了不跳转。 */
    fun placeholderAt(row: Int, column: Int, s: LumiStrings): MetroStartTile =
        when ((row * 2 + column) % 4) {
            0 -> word(s)
            1 -> excel(s)
            2 -> store(s)
            else -> twitter(s)
    }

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
