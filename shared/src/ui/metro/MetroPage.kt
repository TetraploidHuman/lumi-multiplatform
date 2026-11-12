package org.tetraploid.lumimultiplatform.ui.metro

/**
 * 文件浏览器里的页面。
 *
 * 侧栏的每一条都对应一个页面；以前它们是若干「文件夹根目录」，
 * 但项目 / 编辑器 / 开始菜单 / 关于 这些其实是不同的界面，
 * 用页面来建模比用假的文件夹更诚实，也让右侧内容的穷举分派成为可能。
 *
 * 顺序即侧栏顺序，[Settings] 例外：它固定在最下方。
 */
enum class MetroPage(val title: String) {
    Projects("项目"),
    Editor("编辑器"),
    StartMenu("开始菜单"),
    About("关于"),
    Settings("设置"),
}
