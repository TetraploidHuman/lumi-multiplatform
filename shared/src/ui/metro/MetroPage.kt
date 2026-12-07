package org.tetraploid.lumimultiplatform.ui.metro

import org.tetraploid.lumimultiplatform.ui.design.LumiStrings

/**
 * 文件浏览器里的页面。
 *
 * 侧栏的每一条都对应一个页面；以前它们是若干「文件夹根目录」，
 * 但项目 / 编辑器 / 开始菜单 / 关于 这些其实是不同的界面，
 * 用页面来建模比用假的文件夹更诚实，也让右侧内容的穷举分派成为可能。
 *
 * **顺序即侧栏顺序**，[About] 例外：它固定在最下方。
 * 页面滑入方向按这里的先后判断，所以这个顺序必须与侧栏一致，
 * 否则从侧栏往下点一格，内容却从左侧滑进来。
 */
enum class MetroPage {
    Projects,
    Editor,
    StartMenu,
    Settings,
    About,
    ;

    /**
     * 当前界面语言下的页面标题。
     *
     * 由 [LumiStrings] 提供而不是挂在枚举上：枚举是导航层的东西，
     * 不该知道界面正用哪种语言；而且它以前被当作「导航键」用，
     * 换语言之后从开始屏幕点图块就找不到目标页了。
     */
    fun title(s: LumiStrings): String = when (this) {
        Projects -> s.pageProjects
        Editor -> s.pageEditor
        StartMenu -> s.pageStartMenu
        Settings -> s.pageSettings
        About -> s.pageAbout
    }
}
